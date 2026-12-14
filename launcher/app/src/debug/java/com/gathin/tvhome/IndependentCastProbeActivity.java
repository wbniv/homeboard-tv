package com.gathin.tvhome;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.widget.TextView;
import androidx.mediarouter.media.MediaRouteSelector;
import androidx.mediarouter.media.MediaRouter;
import com.google.android.gms.cast.Cast;
import com.google.android.gms.cast.CastDevice;
import com.google.android.gms.cast.CastMediaControlIntent;
import com.google.android.gms.common.ConnectionResult;
import com.google.android.gms.common.api.GoogleApiClient;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

/** Debug-only comparison of two independent Google Cast v2 connections; not a product sender. */
@SuppressWarnings("deprecation")
public final class IndependentCastProbeActivity extends Activity {
    private static final String TAG = "HB_CAST_MULTI_PROBE", MEDIA = "urn:x-cast:com.google.cast.media";
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final List<Connection> connections = new ArrayList<>();
    private MediaRouter router;
    private MediaRouter.Callback discovery;
    private TextView output;
    private String firstName, secondName, firstId, secondId, host;
    private byte[] fixture;
    private boolean finishing;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        output = new TextView(this); output.setTextSize(16); setContentView(output);
        firstName = getIntent().getStringExtra("first"); secondName = getIntent().getStringExtra("second");
        firstId = getIntent().getStringExtra("first_id"); secondId = getIntent().getStringExtra("second_id");
        host = getIntent().getStringExtra("host");
        if (firstName == null || secondName == null || firstId == null || secondId == null || firstId.isEmpty() || secondId.isEmpty() || firstId.equals(secondId) || host == null
                || !getIntent().getBooleanExtra("allow_test_playback", false)) {
            say("Refused: two screen names and distinct device IDs, phone address and explicit test playback are required"); return;
        }
        try {
            InetAddress address = InetAddress.getByName(host);
            if (!address.isSiteLocalAddress()) throw new IOException("Phone address is not local");
            try (InputStream in = getAssets().open("stream-probe/fixture.mp4"); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                byte[] buffer = new byte[8192];
                for (int n; (n = in.read(buffer)) != -1;) out.write(buffer, 0, n);
                fixture = out.toByteArray();
            }
            router = MediaRouter.getInstance(this);
            MediaRouteSelector selector = new MediaRouteSelector.Builder().addControlCategory(
                CastMediaControlIntent.categoryForCast(CastMediaControlIntent.DEFAULT_MEDIA_RECEIVER_APPLICATION_ID)).build();
            discovery = new MediaRouter.Callback() {
                @Override public void onRouteAdded(MediaRouter r, MediaRouter.RouteInfo route) { found(route); }
                @Override public void onRouteChanged(MediaRouter r, MediaRouter.RouteInfo route) { found(route); }
            };
            router.addCallback(selector, discovery, MediaRouter.CALLBACK_FLAG_PERFORM_ACTIVE_SCAN);
            for (MediaRouter.RouteInfo route : router.getRoutes()) if (route.isEnabled() && route.matchesSelector(selector)) found(route);
            handler.postDelayed(() -> { if (connections.size() < 2) { say("Timed out discovering both screens"); finishProbe(); } }, 30_000);
            handler.postDelayed(this::finishProbe, 90_000);
            say("Searching for the two named screens");
        } catch (Exception failure) { say("Setup failed: " + failure.getClass().getSimpleName()); finishProbe(); }
    }

    private void found(MediaRouter.RouteInfo route) {
        if (finishing || connections.size() >= 2 || !route.isEnabled()) return;
        String name = route.getName();
        Bundle extras = route.getExtras();
        CastDevice device = extras == null ? null : CastDevice.getFromBundle(extras);
        if (device == null || device.getInetAddress() == null || !device.getInetAddress().isSiteLocalAddress()) return;
        if (!(name.equals(firstName) && device.getDeviceId().equals(firstId)) && !(name.equals(secondName) && device.getDeviceId().equals(secondId))) return;
        for (Connection existing : connections) if (existing.device.getDeviceId().equals(device.getDeviceId())) return;
        try {
            Connection connection = new Connection(name, device); connections.add(connection); connection.connect();
            say("Found " + name + " (" + connections.size() + "/2)");
            if (connections.size() == 2) router.removeCallback(discovery);
        } catch (Exception failure) { say("Connection setup failed: " + failure.getClass().getSimpleName()); finishProbe(); }
    }

    private final class Connection implements GoogleApiClient.ConnectionCallbacks, GoogleApiClient.OnConnectionFailedListener, Cast.MessageReceivedCallback {
        final String name;
        final CastDevice device;
        final StreamFileServer server;
        final String url;
        GoogleApiClient client;
        String appSession = "";
        long requestId = 10, loadRequest;
        boolean ready, connected;
        CastProbeOwnership ownership;

        Connection(String name, CastDevice device) throws Exception {
            this.name = name; this.device = device;
            InetAddress bind = InetAddress.getByName(host);
            server = new StreamFileServer(new Bytes(fixture), bind, device.getInetAddress(), "fixture.mp4", SystemClock::elapsedRealtime);
            url = server.url(host);
        }
        void connect() {
            Cast.CastOptions options = Cast.CastOptions.builder(device, new Cast.Listener() {
                @Override public void onApplicationDisconnected(int statusCode) {
                    handler.post(() -> {
                        if (ownership != null) ownership.disconnected();
                        appSession = ""; say(name + ": receiver application disconnected"); finishProbe();
                    });
                }
            }).build();
            client = new GoogleApiClient.Builder(IndependentCastProbeActivity.this).addApi(Cast.API, options)
                .addConnectionCallbacks(this).addOnConnectionFailedListener(this).build();
            client.connect();
        }
        @Override public void onConnected(Bundle hint) {
            if (finishing) return;
            connected = true; say(name + ": connected"); maybeLaunch();
        }
        void launch() {
            say(name + ": launching default receiver");
            Cast.CastApi.launchApplication(client, CastMediaControlIntent.DEFAULT_MEDIA_RECEIVER_APPLICATION_ID).setResultCallback(result -> {
                if (finishing) return;
                if (!result.getStatus().isSuccess()) { say(name + ": launch failed " + result.getStatus().getStatusCode()); finishProbe(); return; }
                appSession = result.getSessionId();
                if (appSession == null || appSession.isEmpty()) { say(name + ": launch returned no session identity"); finishProbe(); return; }
                try {
                    Cast.CastApi.setMessageReceivedCallbacks(client, MEDIA, this);
                    loadRequest = ++requestId;
                    ownership = new CastProbeOwnership(url, loadRequest);
                    JSONObject media = new JSONObject().put("contentId", url).put("contentType", "video/mp4").put("streamType", "BUFFERED");
                    send(new JSONObject().put("type", "LOAD").put("requestId", loadRequest).put("autoplay", true).put("media", media));
                } catch (Exception failure) { say(name + ": load setup failed"); finishProbe(); }
            });
        }
        @Override public void onConnectionSuspended(int cause) { say(name + ": connection suspended"); finishProbe(); }
        @Override public void onConnectionFailed(ConnectionResult result) { say(name + ": connection failed " + result.getErrorCode()); finishProbe(); }
        @Override public void onMessageReceived(CastDevice from, String namespace, String message) {
            handler.post(() -> handleMessage(namespace, message));
        }
        private void handleMessage(String namespace, String message) {
            if (finishing || !MEDIA.equals(namespace)) return;
            try {
                JSONObject payload = new JSONObject(message);
                if (!"MEDIA_STATUS".equals(payload.optString("type"))) {
                    if (payload.optString("type").contains("ERROR")) say(name + ": receiver error " + payload.optString("type"));
                    return;
                }
                JSONArray items = payload.optJSONArray("status");
                if (items == null || items.length() == 0) { if (ownership != null) ownership.absent(SystemClock.elapsedRealtime()); say(name + ": no active media"); return; }
                JSONObject status = items.getJSONObject(0), media = status.optJSONObject("media");
                long id = status.optLong("mediaSessionId", -1);
                if (ownership == null) return;
                ownership.status(payload.optLong("requestId", -1), id, media == null ? null : media.optString("contentId", ""), SystemClock.elapsedRealtime());
                boolean owned = !appSession.isEmpty() && ownership.controllableId(SystemClock.elapsedRealtime()) >= 0;
                say(name + ": " + (owned ? status.optString("playerState", "UNKNOWN") : "not owned")
                    + " position=" + status.optDouble("currentTime", -1));
                if (owned && "PLAYING".equals(status.optString("playerState"))) { ready = true; maybeRunControls(); }
            } catch (Exception invalid) { say(name + ": invalid receiver status"); }
        }
        void send(JSONObject payload) {
            if (client == null || !client.isConnected()) return;
            Cast.CastApi.sendMessage(client, MEDIA, payload.toString()).setResultCallback(result -> {
                if (!result.isSuccess() && !finishing) say(name + ": message failed " + result.getStatusCode());
            });
        }
        void control(String action, Double position) {
            long mediaSession = ownership == null || appSession.isEmpty() ? -1 : ownership.controllableId(SystemClock.elapsedRealtime());
            if (mediaSession < 0) { say(name + ": " + action + " skipped; current ownership unconfirmed"); return; }
            try {
                JSONObject payload = new JSONObject().put("type", action).put("requestId", ++requestId).put("mediaSessionId", mediaSession);
                if (position != null) payload.put("currentTime", position);
                send(payload);
            } catch (Exception failure) { say(name + ": control failed"); }
        }
        void release() {
            // Send the captured mediaSessionId only while a fresh status still identifies our content.
            control("STOP", null);
            handler.postDelayed(() -> { if (client != null) client.disconnect(); server.close(); }, 1500);
        }
    }

    private boolean controlsStarted;
    private boolean launchesStarted;
    private void maybeLaunch() {
        if (launchesStarted || connections.size() != 2 || !connections.get(0).connected || !connections.get(1).connected) return;
        launchesStarted = true;
        for (Connection connection : connections) connection.launch();
        handler.post(statusTick);
    }
    private final Runnable statusTick = new Runnable() { @Override public void run() {
        if (finishing) return;
        for (Connection connection : connections) {
            if (connection.ownership == null) continue;
            try { connection.send(new JSONObject().put("type", "GET_STATUS").put("requestId", ++connection.requestId)); }
            catch (Exception failure) { say(connection.name + ": status request failed"); }
        }
        handler.postDelayed(this, 2000);
    } };
    private void maybeRunControls() {
        if (controlsStarted || connections.size() != 2 || !connections.get(0).ready || !connections.get(1).ready) return;
        controlsStarted = true;
        Connection a = connections.get(0), b = connections.get(1);
        say("Both screens reported playing; checking independent pause and seek");
        handler.postDelayed(() -> { if (!finishing) { a.control("PAUSE", null); b.control("GET_STATUS", null); } }, 5000);
        handler.postDelayed(() -> { if (!finishing) { a.control("SEEK", 60.0); b.control("GET_STATUS", null); } }, 10_000);
        handler.postDelayed(() -> { if (!finishing) { a.control("PLAY", null); b.control("GET_STATUS", null); } }, 15_000);
        handler.postDelayed(this::finishProbe, 25_000);
    }

    private void say(String message) { Log.i(TAG, message); output.append(message + "\n"); }
    private void finishProbe() {
        if (finishing) return;
        finishing = true; handler.removeCallbacksAndMessages(null);
        if (router != null && discovery != null) router.removeCallback(discovery);
        for (Connection connection : connections) connection.release();
        say("Probe ending; conditional cleanup requested where ownership was confirmed; verify receiver cleanup separately");
    }
    @Override protected void onStop() { finishProbe(); super.onStop(); }
    @Override protected void onDestroy() { finishProbe(); super.onDestroy(); }

    private static final class Bytes implements StreamFileServer.Source {
        private final byte[] data;
        Bytes(byte[] data) { this.data = data; }
        @Override public long size() { return data.length; }
        @Override public String mime() { return "video/mp4"; }
        @Override public int read(long position, byte[] buffer, int offset, int length) {
            if (position >= data.length) return -1;
            int count = Math.min(length, data.length - (int) position);
            System.arraycopy(data, (int) position, buffer, offset, count); return count;
        }
        @Override public void close() { }
    }
}
