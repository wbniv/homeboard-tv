package com.gathin.tvhome;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.net.ConnectivityManager;
import android.net.LinkProperties;
import android.net.LinkAddress;
import android.net.Network;
import android.net.Uri;
import android.net.wifi.WifiManager;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.os.PowerManager;
import android.util.Log;
import org.json.JSONObject;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.URL;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Streams a video from this phone to the TV (docs/plans/2026-12-13-stream-from-phone.md). A foreground service serves the
 * file over the Wi‑Fi with byte ranges ({@link StreamFileServer}), asks the TV to play that address with the session the
 * paired page handed over, and stops by itself when the TV has not asked for the file for two minutes or the user presses Stop.
 * The phone's screen can be off: a Wi‑Fi lock and a wake lock are held while it serves.
 */
public final class StreamService extends Service {
    static final String TAG = "HB_STREAM";
    static final String ACTION_STOP = "com.gathin.tvhome.STREAM_STOP";
    static final String EXTRA_TV = "tv", EXTRA_TOKEN = "token", EXTRA_TV_NAME = "tvName", EXTRA_NAME = "name";
    private static final String CHANNEL = "stream";
    private static final int NOTIFICATION = 7301;
    /** The TV has not asked for the file for this long (after it has asked at least once): the stream is over. */
    static final long IDLE_STOP_MS = 120_000, NEVER_ASKED_MS = 60_000, CHECK_MS = 10_000;

    /** What the app screen shows; set from this service's thread, read on the main thread. */
    static volatile String state = "";   // "", "starting", "serving", "ended", "failed"
    static volatile String detail = "";
    static volatile long bytesSent;
    /** The TV refused the session this stream was started with (403): the screen must forget it and ask to be opened from the page again. */
    static volatile boolean sessionEnded;
    /** The TV's player as the last poll saw it, for the screen's VTR row. All of it is zero or false unless the TV is playing this file. */
    static volatile boolean tvActive, tvPlaying;
    /** The file being served, for the screen to show after it was left and reopened. */
    static volatile String currentName = ""; static volatile long currentSize;
    static volatile long tvPositionMs, tvLengthMs;
    /** Where the controls go: the TV's phone link, the session, and the file name its player shows. Set when the TV accepts the stream. */
    private static volatile String ctlHost = "", ctlToken = "", ctlFile = "";
    private static volatile int ctlPort;
    private static final ExecutorService CONTROL = Executors.newSingleThreadExecutor();

    private final Handler handler = new Handler(Looper.getMainLooper());
    private StreamFileServer server;
    private WifiManager.WifiLock wifi;
    private PowerManager.WakeLock wake;
    private String tvName = "TV";
    private boolean asked, seen;
    private int notOurs;
    private ScheduledExecutorService poller;

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) { endStream(true); return START_NOT_STICKY; }
        if (intent == null || intent.getData() == null) { stopSelf(); return START_NOT_STICKY; }
        if (server != null) replaceStream();   // one stream at a time: a new one replaces the old, and the service stays up
        tvName = intent.getStringExtra(EXTRA_TV_NAME) == null ? "TV" : intent.getStringExtra(EXTRA_TV_NAME);
        String name = intent.getStringExtra(EXTRA_NAME) == null ? "video" : intent.getStringExtra(EXTRA_NAME);
        Notification first = notification(name, getString(R.string.hb_stream_starting));
        if (android.os.Build.VERSION.SDK_INT >= 29) startForeground(NOTIFICATION, first, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC); else startForeground(NOTIFICATION, first);
        state = "starting"; detail = ""; bytesSent = 0; asked = false; seen = false; notOurs = 0; tvActive = false; tvPlaying = false; tvPositionMs = 0; tvLengthMs = 0;
        Uri uri = intent.getData();
        String tv = intent.getStringExtra(EXTRA_TV), token = intent.getStringExtra(EXTRA_TOKEN);
        new Thread(() -> begin(uri, tv, token, name), "stream-start").start();
        return START_NOT_STICKY;
    }

    private void begin(Uri uri, String tv, String token, String name) {
        try {
            URL tvUrl = new URL(tv);
            InetAddress tvAddress = InetAddress.getByName(tvUrl.getHost());
            InetAddress mine = wifiAddress();
            if (mine == null) throw new IOException("No Wi‑Fi address");
            ContentSource source = new ContentSource(getContentResolver(), uri);
            long size = source.size();
            if (size <= 0) throw new IOException("Empty file");
            StreamFileServer started = new StreamFileServer(source, mine, tvAddress, name, System::currentTimeMillis);
            server = started;
            holdLocks();
            String address = started.url(mine.getHostAddress());
            JSONObject body = new JSONObject().put("url", address);
            LocalHttp.Answer answer = LocalHttp.postJson(tvUrl.getHost(), tvUrl.getPort(), "/api/video-play", token, body.toString());
            if (answer.status == 403 && answer.body.contains("Approval expired")) { sessionEnded = true; throw new IOException(getString(R.string.hb_stream_session_ended)); }
            if (answer.status / 100 != 2) throw new IOException("The TV answered " + answer.status + " " + tvMessage(answer.body));
            ctlHost = tvUrl.getHost(); ctlPort = tvUrl.getPort(); ctlToken = token; ctlFile = name; currentName = name; currentSize = size;
            poller = Executors.newSingleThreadScheduledExecutor();
            poller.scheduleWithFixedDelay(this::poll, 1, 1, TimeUnit.SECONDS);   // a steady once-a-second look at the TV's player, for the screen's position and for noticing it closed
            state = "serving"; detail = tvName;
            Log.i(TAG, "serving " + size + " bytes at port " + started.port() + " to " + tvAddress.getHostAddress());
            handler.post(this::watch);
            handler.post(() -> update(name, getString(R.string.hb_stream_serving, tvName)));
        } catch (Exception failure) {
            Log.w(TAG, "start failed", failure);
            handler.post(() -> finish("failed", String.valueOf(failure.getMessage())));
        }
    }

    /** Every few seconds: update what the app shows, and stop when the TV has gone quiet. */
    private void watch() {
        StreamFileServer s = server;
        if (s == null) return;
        bytesSent = s.bytesSent();
        long quiet = System.currentTimeMillis() - s.lastRequestAt();
        if (s.bytesSent() > 0 || s.activeRequests() > 0) asked = true;
        if (s.activeRequests() == 0 && quiet > (asked ? IDLE_STOP_MS : NEVER_ASKED_MS)) { finish("ended", ""); return; }
        handler.postDelayed(this::watch, CHECK_MS);
    }

    /** The TV's own words for a refusal ({"error": "..."}), or nothing. */
    private static String tvMessage(String body) {
        try { return new JSONObject(body).optString("error", ""); } catch (org.json.JSONException notJson) { return ""; }
    }

    /** One look at the TV's player. Our file playing keeps the stream going; once it has played and then stops being ours (closed on the TV, or another video), the stream is over. */
    private void poll() {
        try {
            LocalHttp.Answer answer = LocalHttp.postJson(ctlHost, ctlPort, "/api/video-status", ctlToken, "{}");
            if (answer.status == 403 && answer.body.contains("Approval expired")) { sessionEnded = true; handler.post(() -> finish("failed", getString(R.string.hb_stream_session_ended))); return; }
            if (answer.status / 100 != 2) return;
            if (applyStatus(new JSONObject(answer.body))) { seen = true; notOurs = 0; }
            else if (seen && ++notOurs >= 2) handler.post(() -> finish("ended", ""));
        } catch (Exception transientFailure) {
            Log.w(TAG, "status poll failed: " + transientFailure.getMessage());
        }
    }

    /** Takes the TV's now-playing answer into the screen's fields; true when the TV is playing the file this phone serves. */
    private static boolean applyStatus(JSONObject status) {
        boolean ours = status.optBoolean("active") && StreamTitle.matches(status.optString("title", ""), ctlFile);
        tvActive = ours; tvPlaying = ours && status.optBoolean("playing");
        tvPositionMs = ours ? status.optLong("positionMs") : 0; tvLengthMs = ours ? status.optLong("lengthMs") : 0;
        return ours;
    }

    /** Sends the TV a control (pause, play, seek with a position, skip with a step, both in milliseconds); the answer updates the screen at once. */
    static void control(String action, long value) {
        final String host = ctlHost, token = ctlToken; final int port = ctlPort;
        if (host.isEmpty()) return;
        CONTROL.execute(() -> {
            try {
                JSONObject body = new JSONObject().put("action", action);
                if (action.equals("seek")) body.put("positionMs", value); else if (action.equals("skip")) body.put("deltaMs", value);
                LocalHttp.Answer answer = LocalHttp.postJson(host, port, "/api/video-control", token, body.toString());
                if (answer.status / 100 == 2) applyStatus(new JSONObject(answer.body));
            } catch (Exception failed) { Log.w(TAG, action + " failed: " + failed.getMessage()); }
        });
    }

    /** Ends the stream. With {@code stopTv}, the TV's player is closed first, but only when it is showing this file. */
    private void endStream(boolean stopTv) {
        new Thread(() -> {
            if (stopTv && !ctlHost.isEmpty()) {
                try {
                    LocalHttp.Answer status = LocalHttp.postJson(ctlHost, ctlPort, "/api/video-status", ctlToken, "{}");
                    if (status.status / 100 == 2 && applyStatus(new JSONObject(status.body)))
                        LocalHttp.postJson(ctlHost, ctlPort, "/api/video-control", ctlToken, "{\"action\":\"stop\"}");
                } catch (Exception unreachable) { Log.w(TAG, "could not stop the TV's player: " + unreachable.getMessage()); }
            }
            handler.post(() -> finish("ended", ""));
        }, "stream-stop").start();
    }

    /** The old stream's file server, poller and locks go; the service and its notification stay for the stream that replaces it. */
    private void replaceStream() {
        if (poller != null) { poller.shutdownNow(); poller = null; }
        StreamFileServer old = server; server = null; if (old != null) old.close();
        releaseLocks(); handler.removeCallbacksAndMessages(null);
        tvActive = false; tvPlaying = false;
    }

    private void finish(String endState, String why) {
        if (poller != null) { poller.shutdownNow(); poller = null; }
        tvActive = false; tvPlaying = false; ctlHost = "";   // controls end with the stream
        handler.removeCallbacksAndMessages(null);
        StreamFileServer s = server; server = null;
        if (s != null) s.close();
        releaseLocks();
        state = endState; detail = why;
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
    }

    @Override public void onDestroy() {
        StreamFileServer s = server; server = null;
        if (s != null) s.close();
        releaseLocks();
        super.onDestroy();
    }

    private void holdLocks() {
        WifiManager wm = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        if (wm != null) { wifi = wm.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "homeboard-stream"); wifi.setReferenceCounted(false); wifi.acquire(); }
        PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
        if (pm != null) { wake = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "homeboard:stream"); wake.setReferenceCounted(false); wake.acquire(4 * 60 * 60 * 1000L); }
    }

    private void releaseLocks() {
        if (wifi != null && wifi.isHeld()) wifi.release();
        if (wake != null && wake.isHeld()) wake.release();
        wifi = null; wake = null;
    }

    /** The phone's own Wi‑Fi (or Ethernet) IPv4 address: the one the TV can reach. */
    private InetAddress wifiAddress() {
        ConnectivityManager cm = getSystemService(ConnectivityManager.class);
        Network active = cm == null ? null : cm.getActiveNetwork();
        LinkProperties props = active == null ? null : cm.getLinkProperties(active);
        if (props != null) for (LinkAddress a : props.getLinkAddresses()) if (a.getAddress() instanceof Inet4Address && a.getAddress().isSiteLocalAddress()) return a.getAddress();
        return null;
    }

    private Notification notification(String name, String text) {
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm.getNotificationChannel(CHANNEL) == null) nm.createNotificationChannel(new NotificationChannel(CHANNEL, getString(R.string.hb_stream_channel), NotificationManager.IMPORTANCE_LOW));
        Intent stop = new Intent(this, StreamService.class).setAction(ACTION_STOP);
        PendingIntent stopIntent = PendingIntent.getService(this, 0, stop, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Intent open = new Intent(this, StreamActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent openIntent = PendingIntent.getActivity(this, 1, open, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        return new Notification.Builder(this, CHANNEL).setSmallIcon(android.R.drawable.stat_sys_upload).setContentTitle(name).setContentText(text)
                .setContentIntent(openIntent).setOngoing(true).addAction(new Notification.Action.Builder(0, getString(R.string.hb_stream_stop), stopIntent).build()).build();
    }

    private void update(String name, String text) { getSystemService(NotificationManager.class).notify(NOTIFICATION, notification(name, text)); }

    /** A content URI as a positional file: reads with {@code pread}, so several reads at once do not disturb each other. */
    private static final class ContentSource implements StreamFileServer.Source {
        private final ParcelFileDescriptor descriptor; private final FileChannel channel; private final String mime;
        ContentSource(ContentResolver resolver, Uri uri) throws IOException {
            descriptor = resolver.openFileDescriptor(uri, "r");
            if (descriptor == null) throw new IOException("Cannot open the file");
            channel = new FileInputStream(descriptor.getFileDescriptor()).getChannel();
            String type = resolver.getType(uri); mime = type == null || !type.startsWith("video/") && !type.startsWith("audio/") ? "video/mp4" : type;
        }
        @Override public long size() throws IOException { long s = descriptor.getStatSize(); return s >= 0 ? s : channel.size(); }
        @Override public String mime() { return mime; }
        @Override public int read(long position, byte[] buffer, int offset, int length) throws IOException {
            return channel.read(ByteBuffer.wrap(buffer, offset, length), position);
        }
        @Override public void close() throws IOException { channel.close(); descriptor.close(); }
    }
}
