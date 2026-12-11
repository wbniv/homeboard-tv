package com.gathin.tvhome;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Locale;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONObject;

/**
 * On-device check of Play on the TV (docs/plans/2026-12-11-play-from-phone.md, Phase 2): pairs with this TV's own phone
 * listener over its LAN address, as a phone would, then sends a video in slices or plays a link. Logs HB_SENT_PROBE.
 *
 * <p>Extra {@code mode}: {@code upload} (default) measures slice throughput into the TV, checks the 409 resume offset, a
 * re-send of a kept file, too big, the receiving label, then plays a fixture fetched from {@code fixture} (a LAN URL);
 * {@code link} checks the refused links, then plays {@code fixture} as a link. Changes no household setting.
 */
public final class SentVideoProbeActivity extends MainActivity {
    private static final String TAG = "HB_SENT_PROBE";
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private TextView report;
    private PhoneEditor editor;
    private String origin, credential = "";
    private boolean started;

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        report = new TextView(this);
        report.setTextSize(15); report.setTextColor(0xffffffff); report.setBackgroundColor(0xdd172c3e);
        report.setText("SENT PROBE · waiting for focus");
        addContentView(report, new android.widget.FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
    }

    /** Home has drawn and holds focus: the same moment a person could open Configure from phone. */
    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (!hasFocus || started) return;
        started = true;
        try {
            editor = new PhoneEditor(this);
            java.lang.reflect.Field field = MainActivity.class.getDeclaredField("phoneEditor");
            field.setAccessible(true); field.set(this, editor);
            editor.open();
            if (editor.server == null) throw new IllegalStateException("Listener did not start");
            origin = editor.server.url();
            stage("listener " + origin);
            io.execute(this::run);
        } catch (Exception e) { fail(e); }
    }

    private void run() {
        try {
            pair();
            String fixture = getIntent().getStringExtra("fixture");
            if (fixture == null) fixture = "http://192.168.4.25:8099/seek_faststart_120s.mp4";
            if ("link".equals(getIntent().getStringExtra("mode"))) link(fixture); else upload(fixture);
        } catch (Exception e) { fail(e); }
    }

    private void pair() throws Exception {
        for (int attempt = 0; attempt < 3; attempt++) {
            credential = post("/api/pair", new JSONObject().put("invitation", ""), 200).getString("token");
            ui.post(() -> approveVisible(0));
            long deadline = System.currentTimeMillis() + 15_000;
            while (System.currentTimeMillis() < deadline) {
                String status = post("/api/status", new JSONObject(), 200).getString("status");
                if (status.equals("approved")) { stage("paired (attempt " + (attempt + 1) + ")"); return; }
                if (status.equals("expired")) break;
                Thread.sleep(300); // polling the TV's approval state, with the deadline above as the failure guard
            }
            stage("pairing not approved; Home was busy, retrying after the 10 s rate limit");
            Thread.sleep(10_500); // PhoneEditorSession refuses a new request within 10 s: a rule, not a readiness guess
        }
        throw new IllegalStateException("TV never approved the probe");
    }

    private void upload(String fixture) throws Exception {
        long max = post("/api/video-upload/space", new JSONObject(), 200).getLong("maxBytes");
        stage("SPACE maxBytes=" + max + " (" + max / 1_000_000 + " MB)");
        storageFacts();
        if (max < 64L * 1024 * 1024) {
            JSONObject refused = post("/api/video-upload/start", new JSONObject().put("name", "probe-small.mp4").put("size", 1_000_000).put("lastModified", 9), 200);
            require(!refused.getBoolean("fits"), "a file larger than maxBytes was accepted");
            stage("STORAGE_BLOCKED · 1 MB refused before any byte, maxBytes=" + refused.getLong("maxBytes") + "; upload checks need space");
            return;
        }

        // Throughput into the TV: 64 MiB of filler through the real listener, then cancelled.
        long size = 64L * 1024 * 1024;
        JSONObject start = post("/api/video-upload/start", new JSONObject().put("name", "probe-throughput.bin").put("size", size).put("lastModified", 1), 200);
        require(start.getBoolean("fits"), "64 MiB does not fit");
        String id = start.getString("uploadId");
        byte[] filler = new byte[(int) SentVideoStore.SLICE]; new Random(7).nextBytes(filler);
        long began = System.nanoTime();
        for (long offset = 0; offset < size; offset += SentVideoStore.SLICE) put(id, filler, offset, size, 200);
        double seconds = (System.nanoTime() - began) / 1e9;
        stage(String.format(Locale.ROOT, "THROUGHPUT 64 MiB in %.2f s = %.1f MB/s (on-device client, not Wi-Fi)", seconds, size / 1e6 / seconds));
        post("/api/video-upload/cancel", new JSONObject().put("uploadId", id), 200);

        // Too big by one byte, against the page's own figure (which counts a kept file as freeable): refused, nothing changes.
        long room = post("/api/video-upload/space", new JSONObject(), 200).getLong("maxBytes");
        JSONObject big = post("/api/video-upload/start", new JSONObject().put("name", "too-big.mkv").put("size", room + 1).put("lastModified", 3), 200);
        require(!big.getBoolean("fits"), "too big was accepted");
        stage("TOO_BIG refused " + (room + 1) + " bytes, maxBytes=" + big.getLong("maxBytes"));

        // A real video with a Thai name and a space: wrong offset answers 409 with the TV's offset, then it completes.
        byte[] video = fetch(fixture);
        String name = "ทดสอบ วิดีโอ " + fixture.substring(fixture.lastIndexOf('/') + 1);
        start = post("/api/video-upload/start", new JSONObject().put("name", name).put("size", video.length).put("lastModified", 2), 200);
        id = start.getString("uploadId");
        int first = Math.min(video.length - 1, 1_000_000);
        put(id, Arrays.copyOfRange(video, 0, first), 0, video.length, 200);
        stage("receiving label: " + receivingLabel());
        JSONObject conflict = putRaw(id, Arrays.copyOfRange(video, first + 10, first + 1010), first + 10, video.length);
        require(conflict.optLong("offset") == first, "409 offset " + conflict);
        stage("RESUME 409 offset=" + conflict.getLong("offset") + " matches " + first);
        JSONObject done = put(id, Arrays.copyOfRange(video, first, video.length), first, video.length, 200);
        require(done.getBoolean("complete"), "not complete");
        JSONObject again = post("/api/video-upload/start", new JSONObject().put("name", name).put("size", video.length).put("lastModified", 2), 200);
        require(again.getBoolean("complete") && again.getString("uploadId").equals(id), "re-send did not find the kept file");
        stage("KEPT re-send answered complete with the same id");
        JSONObject play = post("/api/video-play", new JSONObject().put("uploadId", id), 200);
        stage("SENT_PASS play answered " + play + "; the player should open " + name);
    }

    /** What Android reports for the data volume, so the reserve can be judged from real figures. */
    private void storageFacts() {
        try {
            java.io.File dir = getFilesDir();
            android.os.storage.StorageManager sm = getSystemService(android.os.storage.StorageManager.class);
            java.util.UUID uuid = sm.getUuidForPath(dir);
            android.os.StatFs fs = new android.os.StatFs(dir.getPath());
            stage("STORAGE allocatable=" + sm.getAllocatableBytes(uuid) + " usable=" + dir.getUsableSpace() + " free=" + dir.getFreeSpace()
                + " total=" + dir.getTotalSpace() + " statfsAvailable=" + fs.getAvailableBytes() + " cacheQuota=" + sm.getCacheQuotaBytes(uuid)
                + " reserve=" + SentVideoStore.RESERVE);
        } catch (IOException | RuntimeException e) { stage("STORAGE facts failed: " + e); }
    }

    @android.annotation.SuppressLint("AuthLeak") // a fake password URL that the TV must refuse
    private void link(String fixture) throws Exception {
        for (String[] c : new String[][] {{"magnet:?xt=urn:btih:abc", "videoUrlScheme"}, {"https://www.youtube.com/watch?v=abc", "videoUrlPage"},
                {"http://user:secret@192.168.4.25:8099/x.mp4", "videoUrlPassword"}}) {
            JSONObject refused = post("/api/video-play", new JSONObject().put("url", c[0]), 422);
            require(c[1].equals(refused.optString("field")), c[0] + " -> " + refused);
            stage("refused " + c[0] + " as " + c[1]);
        }
        JSONObject play = post("/api/video-play", new JSONObject().put("url", fixture), 200);
        stage("LINK_PASS play answered " + play + "; the player should open " + fixture);
    }

    private String receivingLabel() throws InterruptedException {
        String[] found = {null};
        java.util.concurrent.CountDownLatch done = new java.util.concurrent.CountDownLatch(1);
        ui.post(() -> { found[0] = findText(getWindow().getDecorView(), "Receiving"); done.countDown(); });
        done.await();
        return found[0];
    }

    private static String findText(View view, String prefix) {
        if (view instanceof TextView && view.isShown() && ((TextView) view).getText().toString().startsWith(prefix)) return ((TextView) view).getText().toString();
        if (view instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) view).getChildCount(); i++) {
            String r = findText(((ViewGroup) view).getChildAt(i), prefix); if (r != null) return r;
        }
        return null;
    }

    private void approveVisible(int attempt) {
        if (isFinishing() || editor == null || !editor.running()) return;
        View allow = findAllow(getWindow().getDecorView());
        if (allow != null && editor.server.session.pending()) { allow.performClick(); return; }
        if (attempt < 60) ui.postDelayed(() -> approveVisible(attempt + 1), 150); // waiting for the Allow panel to be drawn
    }

    private View findAllow(View view) {
        if (view instanceof TextView && view.isShown() && view.isClickable() && getString(R.string.hb_phone_accept).contentEquals(((TextView) view).getText())) return view;
        if (view instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) view).getChildCount(); i++) { View r = findAllow(((ViewGroup) view).getChildAt(i)); if (r != null) return r; }
        return null;
    }

    /** A plain socket GET: the app's network security config refuses cleartext HttpURLConnection to the host (libvlc is unaffected). */
    private static byte[] fetch(String url) throws IOException {
        URL u = new URL(url);
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(u.getHost(), u.getPort() < 0 ? 80 : u.getPort()), 5000); socket.setSoTimeout(15000);
            socket.getOutputStream().write(("GET " + u.getFile() + " HTTP/1.0\r\nHost: " + u.getAuthority() + "\r\n\r\n").getBytes(StandardCharsets.UTF_8));
            InputStream in = socket.getInputStream(); String status = line(in); String h; long length = -1;
            while (!(h = line(in)).isEmpty()) if (h.toLowerCase(Locale.ROOT).startsWith("content-length:")) length = Long.parseLong(h.substring(h.indexOf(':') + 1).trim());
            if (!status.contains(" 200 ")) throw new IOException("GET " + url + " -> " + status);
            ByteArrayOutputStream out = new ByteArrayOutputStream(); byte[] b = new byte[65536]; int n;
            while ((n = in.read(b)) > 0) out.write(b, 0, n);
            if (length >= 0 && out.size() != length) throw new IOException("short body " + out.size() + " of " + length);
            return out.toByteArray();
        }
    }

    private JSONObject put(String id, byte[] slice, long offset, long total, int expect) throws Exception {
        return exchange("PUT", PhoneEditorServer.UPLOAD + id, "application/octet-stream", slice,
            "Content-Range: bytes " + offset + "-" + (offset + slice.length - 1) + "/" + total + "\r\n", expect);
    }

    private JSONObject putRaw(String id, byte[] slice, long offset, long total) throws Exception {
        return exchange("PUT", PhoneEditorServer.UPLOAD + id, "application/octet-stream", slice,
            "Content-Range: bytes " + offset + "-" + (offset + slice.length - 1) + "/" + total + "\r\n", 409);
    }

    private JSONObject post(String path, JSONObject body, int expect) throws Exception {
        return exchange("POST", path, "application/json", body.toString().getBytes(StandardCharsets.UTF_8), "", expect);
    }

    /** One request over a plain socket to this TV's LAN address, as a phone's browser would send it. */
    private JSONObject exchange(String method, String path, String type, byte[] body, String extra, int expect) throws Exception {
        URL u = new URL(origin);
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(u.getHost(), u.getPort()), 4000); socket.setSoTimeout(20000);
            OutputStream out = socket.getOutputStream();
            out.write((method + " " + path + " HTTP/1.1\r\nHost: " + u.getAuthority() + "\r\nOrigin: " + origin + "\r\nContent-Type: " + type
                + "\r\nX-Homeboard-Session: " + credential + "\r\nContent-Length: " + body.length + "\r\n" + extra + "Connection: close\r\n\r\n").getBytes(StandardCharsets.UTF_8));
            out.write(body); out.flush();
            InputStream in = socket.getInputStream(); String status = line(in); int length = -1; String h;
            while (!(h = line(in)).isEmpty()) if (h.toLowerCase(Locale.ROOT).startsWith("content-length:")) length = Integer.parseInt(h.substring(h.indexOf(':') + 1).trim());
            ByteArrayOutputStream data = new ByteArrayOutputStream();
            for (int i = 0; i < length; i++) { int c = in.read(); if (c < 0) throw new EOFException(); data.write(c); }
            JSONObject result = new JSONObject(data.toString("UTF-8"));
            if (!status.contains(" " + expect + " ")) throw new IOException(method + " " + path + " -> " + status + " " + result);
            return result;
        }
    }

    private static String line(InputStream in) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        for (int n = 0; n < 8192; n++) { int c = in.read(); if (c < 0) throw new EOFException(); if (c == '\n') return b.toString("UTF-8").replace("\r", ""); b.write(c); }
        throw new IOException("Header too long");
    }

    private void stage(String text) { Log.i(TAG, text); ui.post(() -> { report.setText("SENT PROBE · " + text); report.bringToFront(); }); }
    private void fail(Exception e) { Log.e(TAG, "SENT_FAIL", e); stage("SENT_FAIL · " + e.getClass().getSimpleName() + " · " + e.getMessage()); }
    private static void require(boolean ok, String text) { if (!ok) throw new IllegalStateException(text); }
    @Override protected void onDestroy() { ui.removeCallbacksAndMessages(null); io.shutdownNow(); super.onDestroy(); }
}
