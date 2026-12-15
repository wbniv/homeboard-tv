package com.gathin.tvhome;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import com.google.android.gms.cast.Cast;
import com.google.android.gms.cast.CastDevice;
import com.google.android.gms.cast.CastMediaControlIntent;
import com.google.android.gms.common.ConnectionResult;
import com.google.android.gms.common.api.GoogleApiClient;
import java.util.concurrent.atomic.AtomicBoolean;
import org.json.JSONArray;
import org.json.JSONObject;

/** One independently owned default-media-receiver connection inside a broadcast group. */
@SuppressWarnings("deprecation")
final class CastBroadcastReceiver implements StreamBroadcast.Receiver, GoogleApiClient.ConnectionCallbacks,
        GoogleApiClient.OnConnectionFailedListener, Cast.MessageReceivedCallback {
    private static final String TAG = "HomeboardCast";
    private static final String MEDIA = "urn:x-cast:com.google.cast.media";
    private static final long STATUS_FRESH_MS = 5_000;
    private final android.content.Context context;
    private final CastDevice device;
    private final String contentUrl;
    private final String contentType;
    private final boolean replaceApproved;
    private final StreamBroadcastRuntime.Release release;
    private final Runnable unconfirmed;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final AtomicBoolean finished = new AtomicBoolean();
    private GoogleApiClient client;
    private StreamBroadcast.Observer observer;
    private String appSession = "";
    private CastPlaybackOwnership ownership;
    private long requestId = 10, mediaSessionId = -1, statusAt, lastPosition = -1, duration;
    private long loadRequest, requestedSeek = -1;
    private long stopDeadline;
    private long pendingVolumeGeneration;
    private int pendingVolumeTarget;
    private String pendingVolumeAction = "";
    private long pendingMediaVolumeRequest = -1;
    private boolean mediaVolumeAvailable, mediaMuteAvailable;
    private boolean owned, stopping;
    private boolean sawPlayback;

    CastBroadcastReceiver(android.content.Context context, CastDevice device, String contentUrl, String filename, boolean replaceApproved,
                          StreamBroadcastRuntime.Release release, Runnable unconfirmed) {
        if (context == null || device == null || contentUrl == null || contentUrl.isEmpty() || release == null || unconfirmed == null)
            throw new IllegalArgumentException("Missing Cast receiver input");
        this.context = context.getApplicationContext(); this.device = device; this.contentUrl = contentUrl;
        this.replaceApproved = replaceApproved;
        String mime = CastPlaybackRules.mime(filename);
        this.contentType = mime == null ? "video/mp4" : mime;
        this.release = release; this.unconfirmed = unconfirmed;
    }

    @Override public void start(StreamBroadcast.Observer observer) {
        if (this.observer != null) throw new IllegalStateException("Cast receiver already started");
        this.observer = observer;
        observer.update(StreamBroadcast.State.CONNECTING, "Connecting to Cast screen");
        Cast.CastOptions options = Cast.CastOptions.builder(device, new Cast.Listener() {
            @Override public void onVolumeChanged() { handler.post(() -> reportVolume()); }
            @Override public void onApplicationDisconnected(int statusCode) {
                handler.post(() -> {
                    boolean wasOwned = owned;
                    owned = false; mediaSessionId = -1; appSession = "";
                    if (ownership != null) ownership.disconnected();
                    if (wasOwned) takenOver();
                    else if (!stopping) fail("Cast receiver disconnected"); else finish(true);
                });
            }
        }).build();
        client = new GoogleApiClient.Builder(context).addApi(Cast.API, options)
            .addConnectionCallbacks(this).addOnConnectionFailedListener(this).build();
        client.connect();
    }

    @Override public void onConnected(Bundle hint) {
        if (finished.get() || stopping) return;
        reportVolume();
        try {
            com.google.android.gms.cast.ApplicationMetadata current = Cast.CastApi.getApplicationMetadata(client);
            if (current != null && !replaceApproved) {
                observer.update(StreamBroadcast.State.BUSY, "A Cast receiver application is already active");
                finish(true);
                return;
            }
        } catch (RuntimeException unavailable) { fail("Could not check the Cast receiver state"); return; }
        Cast.CastApi.launchApplication(client, CastMediaControlIntent.DEFAULT_MEDIA_RECEIVER_APPLICATION_ID)
            .setResultCallback(result -> {
                if (finished.get() || stopping) return;
                if (!result.getStatus().isSuccess() || result.getSessionId() == null || result.getSessionId().isEmpty()) {
                    fail("Could not start Cast receiver"); return;
                }
                appSession = result.getSessionId();
                try { Cast.CastApi.setMessageReceivedCallbacks(client, MEDIA, this); load(); }
                catch (Exception unavailable) { fail("Could not open Cast media channel"); }
            });
    }

    private void load() {
        try {
            loadRequest = ++requestId;
            ownership = new CastPlaybackOwnership(contentUrl, loadRequest);
            JSONObject media = new JSONObject().put("contentId", contentUrl).put("contentType", contentType).put("streamType", "BUFFERED");
            send(new JSONObject().put("type", "LOAD").put("requestId", loadRequest).put("autoplay", true).put("media", media));
            handler.postDelayed(statusTick, 500);
            handler.postDelayed(() -> { if (!owned && !finished.get()) fail("Cast playback did not become ready"); }, 30_000);
        } catch (Exception malformed) { fail("Could not prepare Cast playback"); }
    }

    @Override public void onConnectionSuspended(int cause) { if (!stopping) fail("Cast connection suspended"); }
    @Override public void onConnectionFailed(ConnectionResult result) { fail("Could not connect to Cast screen"); }
    @Override public void onMessageReceived(CastDevice from, String namespace, String message) {
        if (!MEDIA.equals(namespace)) return;
        handler.post(() -> status(message));
    }

    private void status(String message) {
        if (finished.get()) return;
        try {
            JSONObject payload = new JSONObject(message);
            if (stopping) { confirmStopStatus(payload); return; }
            String failure = failureCode(payload);
            if (failure != null) { failReceiver(failure); return; }
            if (!"MEDIA_STATUS".equals(payload.optString("type"))) {
                return;
            }
            JSONArray states = payload.optJSONArray("status");
            if (states == null || states.length() == 0) {
                if (ownership != null) ownership.absent(SystemClock.elapsedRealtime());
                if (owned) takenOver();
                return;
            }
            JSONObject item = states.getJSONObject(0), media = item.optJSONObject("media");
            String content = media == null ? "" : media.optString("contentId", "");
            long session = item.optLong("mediaSessionId", -1);
            long responseTo = payload.optLong("requestId", -1);
            boolean wasOwned = owned;
            if (ownership == null || appSession.isEmpty()) return;
            ownership.status(responseTo, session, content.isEmpty() ? null : content, SystemClock.elapsedRealtime());
            long confirmedSession = ownership.controllableId(SystemClock.elapsedRealtime());
            if (confirmedSession < 0) {
                owned = false; mediaSessionId = -1;
                if (wasOwned) takenOver();
                return;
            }
            owned = true; mediaSessionId = confirmedSession;
            int commands = item.optInt("supportedMediaCommands", 0);
            mediaVolumeAvailable = (commands & com.google.android.gms.cast.MediaStatus.COMMAND_SET_VOLUME) != 0;
            mediaMuteAvailable = (commands & com.google.android.gms.cast.MediaStatus.COMMAND_TOGGLE_MUTE) != 0;
            JSONObject streamVolume = item.optJSONObject("volume");
            if (streamVolume != null && (mediaVolumeAvailable || mediaMuteAvailable)) {
                int level = Math.max(0, Math.min(100, (int) Math.round(streamVolume.optDouble("level", 0) * 100)));
                boolean muted = streamVolume.optBoolean("muted", false);
                long generation = 0;
                if (pendingVolumeGeneration != 0 && pendingMediaVolumeRequest >= 0
                        && mediaVolumeConfirmed(pendingVolumeAction, pendingVolumeTarget, level, muted)) {
                    generation = pendingVolumeGeneration;
                    pendingVolumeGeneration = 0; pendingMediaVolumeRequest = -1; pendingVolumeAction = "";
                }
                observer.volume(true, level, muted, generation, false, true);
            }
            statusAt = SystemClock.elapsedRealtime();
            String state = item.optString("playerState", "UNKNOWN");
            String idleReason = item.optString("idleReason", "");
            lastPosition = Math.max(0, Math.round(item.optDouble("currentTime", 0) * 1000));
            duration = durationMs(media);
            observer.position(lastPosition, duration);
            if (requestedSeek >= 0 && Math.abs(lastPosition - requestedSeek) <= 1500) {
                observer.seekAccepted(requestedSeek); requestedSeek = -1;
            }
            switch (state) {
                case "PLAYING": sawPlayback = true; observer.update(StreamBroadcast.State.PLAYING, ""); break;
                case "PAUSED": sawPlayback = true; observer.update(StreamBroadcast.State.PAUSED, ""); break;
                case "BUFFERING": sawPlayback = true; observer.update(StreamBroadcast.State.BUFFERING, ""); break;
                case "IDLE":
                    if ("FINISHED".equals(idleReason) || sawPlayback) observer.update(StreamBroadcast.State.ENDED, "");
                    else observer.update(StreamBroadcast.State.CONNECTING, "Waiting for Cast playback");
                    break;
                default: observer.update(StreamBroadcast.State.CONNECTING, "Waiting for Cast playback");
            }
        } catch (Exception invalid) {
            Log.w(TAG, "Invalid Cast playback status", invalid);
            fail("Invalid Cast playback status");
        }
    }

    /** The Cast protocol omits media metadata from some valid status updates. */
    static long durationMs(JSONObject media) {
        return media == null ? 0 : Math.max(0, Math.round(media.optDouble("duration", 0) * 1000));
    }

    /** Confirm a command from the media status that the receiver actually reports. */
    static boolean mediaVolumeConfirmed(String action, int target, int level, boolean muted) {
        return "set".equals(action) ? Math.abs(level - target) <= 2
            : ("mute".equals(action) || "unmute".equals(action)) && muted == "mute".equals(action);
    }

    /** Cast reports load errors as message types, and some receivers report them as an IDLE reason. */
    static String failureCode(JSONObject payload) {
        if (payload == null) return null;
        String type = payload.optString("type", "");
        if ("LOAD_FAILED".equals(type) || "LOAD_CANCELLED".equals(type)
                || "INVALID_PLAYER_STATE".equals(type) || "INVALID_REQUEST".equals(type)) return type;
        if (!"MEDIA_STATUS".equals(type)) return null;
        JSONArray states = payload.optJSONArray("status");
        if (states == null || states.length() == 0) return null;
        JSONObject item = states.optJSONObject(0);
        if (item == null || !"IDLE".equals(item.optString("playerState", ""))) return null;
        String reason = item.optString("idleReason", "");
        return "ERROR".equals(reason) ? "IDLE_ERROR" : "CANCELLED".equals(reason) ? "IDLE_CANCELLED" : null;
    }

    private void failReceiver(String code) {
        Log.w(TAG, "Cast receiver rejected media load: " + code);
        fail(context.getString(R.string.hb_group_cast_load_failed));
    }

    private void takenOver() {
        owned = false; mediaSessionId = -1;
        observer.update(StreamBroadcast.State.TAKEN_OVER, "Cast playback was replaced");
        finish(true);
    }

    private void confirmStopStatus(JSONObject payload) {
        if (!"MEDIA_STATUS".equals(payload.optString("type"))) return;
        JSONArray states = payload.optJSONArray("status");
        if (states == null || states.length() == 0) { finish(true); return; }
        JSONObject item = states.optJSONObject(0);
        if (item == null || item.optLong("mediaSessionId", -1) != mediaSessionId || "IDLE".equals(item.optString("playerState"))) {
            finish(true); return;
        }
    }

    private void pollStopStatus() {
        if (finished.get() || !stopping) return;
        if (SystemClock.elapsedRealtime() >= stopDeadline) { unconfirmed.run(); finish(false); return; }
        handler.postDelayed(() -> {
            if (finished.get() || !stopping) return;
            try { send(new JSONObject().put("type", "GET_STATUS").put("requestId", ++requestId)); }
            catch (Exception invalid) { unconfirmed.run(); finish(false); return; }
            pollStopStatus();
        }, 500);
    }

    private final Runnable statusTick = new Runnable() {
        @Override public void run() {
            if (finished.get() || stopping) return;
            try {
                send(new JSONObject().put("type", "GET_STATUS").put("requestId", ++requestId));
                if (pendingVolumeGeneration != 0 && pendingMediaVolumeRequest < 0) reportVolume();
            }
            catch (Exception invalid) { fail("Could not read Cast playback status"); return; }
            handler.postDelayed(this, 2000);
        }
    };

    @Override public void control(String action, long positionMs) {
        handler.post(() -> {
            if (!owned || mediaSessionId <= 0 || SystemClock.elapsedRealtime() - statusAt > STATUS_FRESH_MS || stopping) return;
            try {
                JSONObject command = new JSONObject().put("type", action.toUpperCase(java.util.Locale.ROOT))
                    .put("requestId", ++requestId).put("mediaSessionId", mediaSessionId);
                if ("seek".equals(action)) { requestedSeek = Math.max(0, positionMs); command.put("currentTime", requestedSeek / 1000.0); }
                send(command);
            } catch (Exception invalid) { fail("Could not send Cast playback control"); }
        });
    }

    @Override public void volume(String action, int level, long generation) {
        handler.post(() -> {
            if (!owned || client == null || !client.isConnected() || stopping
                    || SystemClock.elapsedRealtime() - statusAt > STATUS_FRESH_MS) {
                observer.volume(false, -1, false, generation, true); return;
            }
            pendingVolumeGeneration = generation; pendingVolumeAction = action; pendingVolumeTarget = level;
            pendingMediaVolumeRequest = -1;
            try {
                boolean streamControl = "set".equals(action) ? mediaVolumeAvailable : mediaMuteAvailable;
                if (streamControl && mediaSessionId > 0) {
                    pendingMediaVolumeRequest = ++requestId;
                    JSONObject value = new JSONObject();
                    if ("set".equals(action)) value.put("level", level / 100.0);
                    else value.put("muted", "mute".equals(action));
                    send(new JSONObject().put("type", "SET_VOLUME").put("requestId", pendingMediaVolumeRequest)
                        .put("mediaSessionId", mediaSessionId).put("volume", value));
                    return;
                }
                if ("set".equals(action)) Cast.CastApi.setVolume(client, level / 100.0);
                else Cast.CastApi.setMute(client, "mute".equals(action));
                reportVolume();
            } catch (Exception unavailable) {
                failVolumeCommand(generation);
            }
        });
    }

    private void reportVolume() {
        if (finished.get() || client == null || !client.isConnected() || stopping) return;
        long generation = pendingVolumeGeneration;
        try {
            int level = Math.max(0, Math.min(100, (int) Math.round(Cast.CastApi.getVolume(client) * 100)));
            boolean muted = Cast.CastApi.isMute(client);
            boolean confirmed = false;
            if (generation != 0) {
                confirmed = "set".equals(pendingVolumeAction)
                    ? Math.abs(level - pendingVolumeTarget) <= 2
                    : muted == "mute".equals(pendingVolumeAction);
                if (confirmed) { pendingVolumeGeneration = 0; pendingVolumeAction = ""; }
            }
            observer.volume(true, level, muted, confirmed ? generation : 0, false);
        } catch (Exception unavailable) {
            if (generation == 0) observer.volume(false, -1, false, 0, false);
        }
    }

    private void failVolumeCommand(long generation) {
        if (pendingVolumeGeneration != generation) return;
        pendingVolumeGeneration = 0; pendingMediaVolumeRequest = -1; pendingVolumeAction = "";
        observer.volume(false, -1, false, generation, true);
    }

    @Override public void stop() {
        handler.post(() -> {
            if (finished.get() || stopping) return;
            stopping = true; handler.removeCallbacks(statusTick);
            boolean canStop = owned && mediaSessionId > 0 && SystemClock.elapsedRealtime() - statusAt <= STATUS_FRESH_MS;
            if (!canStop) { unconfirmed.run(); finish(false); return; }
            try {
                stopDeadline = SystemClock.elapsedRealtime() + 3000;
                send(new JSONObject().put("type", "STOP").put("requestId", ++requestId).put("mediaSessionId", mediaSessionId));
                pollStopStatus();
            } catch (Exception invalid) { unconfirmed.run(); finish(false); }
        });
    }

    private void send(JSONObject payload) {
        if (client == null || !client.isConnected()) { fail("Cast connection is unavailable"); return; }
        Cast.CastApi.sendMessage(client, MEDIA, payload.toString()).setResultCallback(result -> {
            if (!result.getStatus().isSuccess() && !stopping) fail("Cast command was not delivered");
        });
    }

    private void fail(String message) {
        if (finished.get()) return;
        observer.update(StreamBroadcast.State.FAILED, message);
        unconfirmed.run(); finish(false);
    }

    private void finish(boolean confirmed) {
        if (!finished.compareAndSet(false, true)) return;
        handler.removeCallbacksAndMessages(null);
        GoogleApiClient ownedClient = client; client = null;
        if (ownedClient != null) {
            try { if (ownedClient.isConnected() || ownedClient.isConnecting()) ownedClient.disconnect(); }
            catch (RuntimeException ignored) { }
        }
        release.run();
    }
}
