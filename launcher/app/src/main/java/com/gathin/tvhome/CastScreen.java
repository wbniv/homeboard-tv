package com.gathin.tvhome;

import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import com.google.android.gms.cast.CastMediaControlIntent;
import com.google.android.gms.cast.MediaStatus;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * One Cast screen that plays the stream in Google's default media receiver, spoken to in the Cast media protocol over a {@link Link}.
 * Everything runs on the main thread. A detail passed to the observer is localized and shown; what it is for the log only goes to the log.
 */
final class CastScreen implements StreamScreens.Receiver {
    /** The connection, apart so that this class can be tested without the Cast SDK. */
    interface Link {
        void connect(Events events);
        boolean connected();
        void disconnect();
        /** The app the screen has open, or empty. */
        String openApp();
        /** Opens the media receiver, or joins the one that is open; hands over its session, empty when it failed. */
        void launch(Consumer<String> session);
        void join(String session, Consumer<String> joined);
        /** Closes the receiver app, so the screen goes back to its own display; says whether the screen confirmed it. */
        void closeApp(String session, Consumer<Boolean> closed);
        boolean openChannel();
        void send(String message, Consumer<Boolean> delivered);
        /** The device's own volume, 0 to 100. */
        int volume();
        boolean muted();
        void setVolume(int level) throws Exception;
        void setMuted(boolean muted) throws Exception;
    }
    interface Events {
        /** Connected, for the first time or again; {@code appGone} says the receiver closed while the connection was away. */
        void connected(boolean appGone);
        void connectionFailed();
        void message(String json);
        void appClosed();
        void volumeChanged();
    }

    private static final String TAG = "HomeboardCast";
    static final String RECEIVER = CastMediaControlIntent.DEFAULT_MEDIA_RECEIVER_APPLICATION_ID;
    /** The app an idle Cast screen shows (the clock or photos on a Nest): nobody is watching anything. */
    static final String IDLE_APP = "E8C28D3C";
    private static final long STATUS_FRESH_MS = 5_000, READY_MS = 30_000, STOP_MS = 3_000, RECONNECT_MS = 5_000;
    private static final long LOOK_MS = 1_000, CLOSE_LOOK_MS = 300, QUIET_LIMIT_MS = 10_000;
    private static final long SEEK_NEAR_MS = 1_500;
    /** How near a reported volume must be to the one asked for, in percent. */
    private static final int LEVEL_NEAR = 2;

    private final Link link;
    private final String contentUrl, contentType;
    /** The words for a video this screen would not play, from the receiver's detailedErrorCode (0 when it gives none). */
    private final java.util.function.IntFunction<String> cannotPlay;
    private final boolean replaceApproved;
    /** Null when the video starts here from its beginning, with sound. */
    private final StreamSession.Joining joining;
    private final Runnable release, unconfirmed;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final AtomicBoolean finished = new AtomicBoolean();
    private final Patience patience = new Patience(SystemClock::elapsedRealtime);
    private StreamScreens.Observer observer;
    private String appSession = "";
    private CastPlaybackOwnership ownership;
    private long requestId = 10, mediaSessionId = -1, statusAt, loadRequest = -1, requestedSeek = -1, stopDeadline;
    /** The request that asks whether the receiver is busy, before anything is loaded; -1 when none is open. */
    private long busyRequest = -1;
    private long volumeGeneration, volumeRequest = -1;
    private int volumeTarget;
    private String volumeAction = "";
    private boolean videoVolume, videoMute;
    private volatile boolean owned;
    private boolean stopping, sawPlayback, closely, rejoin;
    /** Closing the receiver after the video ended: nothing more to read from it. */
    private boolean closing;
    /**
     * Loaded paused until it has the sound it starts with (muted, or the level it was left at); when that began; and whether silence had to
     * be asked of the whole device, which is undone at the end.
     */
    private boolean settling, soundAsked, deviceMutedByUs, startMuted;
    private int startLevel = -1;
    private long quietSince;
    /** The volume last written to the log, so each change is logged once. */
    private String volumeLogged = "";

    CastScreen(Link link, String contentUrl, boolean replaceApproved, StreamSession.Joining joining, java.util.function.IntFunction<String> cannotPlay, Runnable release, Runnable unconfirmed) {
        if (link == null || contentUrl == null || contentUrl.isEmpty() || release == null || unconfirmed == null) throw new IllegalArgumentException("Missing Cast screen input");
        this.link = link; this.contentUrl = contentUrl; this.replaceApproved = replaceApproved; this.joining = joining; this.cannotPlay = cannotPlay;
        String mime = CastPlaybackRules.mime(contentUrl);
        contentType = mime == null ? "video/mp4" : mime;
        this.release = release; this.unconfirmed = unconfirmed;
    }

    private boolean over() { return finished.get() || stopping; }

    @Override public void start(StreamScreens.Observer observer) {
        if (this.observer != null) throw new IllegalStateException("Cast screen already started");
        this.observer = observer;
        observer.update(StreamScreens.State.CONNECTING, "");
        handler.post(() -> {
            if (over()) return;
            handler.postDelayed(() -> { if (!owned && !over()) fail("playback did not become ready"); }, READY_MS);
            link.connect(events);
        });
    }

    private final Events events = new Events() {
        @Override public void connected(boolean appGone) { handler.post(() -> { if (!over()) onConnected(appGone); }); }
        @Override public void connectionFailed() { handler.post(() -> { if (!over()) onConnectionFailed(); }); }
        @Override public void message(String json) { handler.post(() -> status(json)); }
        @Override public void appClosed() { handler.post(() -> { if (!finished.get()) onAppClosed(); }); }
        @Override public void volumeChanged() { handler.post(() -> reportDeviceVolume()); }
    };

    private void onConnected(boolean appGone) {
        reportDeviceVolume();
        if (!appSession.isEmpty()) { resume(appGone); return; }
        Use use;
        try { use = use(link.openApp(), replaceApproved); } catch (RuntimeException unavailable) { fail("could not check what the screen shows"); return; }
        if (use == Use.BUSY) { busy(); return; }
        link.launch(session -> {
            if (over()) return;
            if (session.isEmpty()) { fail("the receiver did not start"); return; }
            appSession = session;
            if (!link.openChannel()) { fail("no media channel"); return; }
            if (use == Use.FREE) load();
            else { busyRequest = ++requestId; askStatus(busyRequest); }   // a receiver like ours is open already: is it playing something?
        });
    }

    /** What an app already open on the screen means for a new video. */
    enum Use { FREE, ASK, BUSY }
    static Use use(String openApp, boolean replaceApproved) {
        if (replaceApproved || openApp.isEmpty() || IDLE_APP.equals(openApp)) return Use.FREE;
        return RECEIVER.equals(openApp) ? Use.ASK : Use.BUSY;
    }
    /** Whether a media status shows something playing: a receiver left open after a video has ended is free. */
    static boolean playing(JSONObject mediaStatus) {
        JSONArray states = mediaStatus.optJSONArray("status");
        JSONObject first = states == null ? null : states.optJSONObject(0);
        return first != null && !"IDLE".equals(first.optString("playerState", "IDLE"));
    }
    private void busy() { observer.update(StreamScreens.State.BUSY, ""); finish(); }

    /** The connection is back. The receiver kept playing meanwhile, so pick it up where it is instead of loading again. */
    private void resume(boolean appGone) {
        if (appGone) { takenOver(); return; }
        if (!rejoin) { if (link.openChannel()) askStatus(++requestId); return; }
        rejoin = false;
        link.join(appSession, joined -> {
            if (over()) return;
            if (!appSession.equals(joined)) { takenOver(); return; }
            if (link.openChannel()) askStatus(++requestId);
        });
    }

    /** Before playback this is the end; after it, keep trying, and the look counts how long it takes. */
    private void onConnectionFailed() {
        if (!owned) { fail("could not connect"); return; }
        rejoin = true;
        handler.postDelayed(() -> { if (!over() && !link.connected()) link.connect(events); }, RECONNECT_MS);
    }

    private void onAppClosed() {
        boolean was = owned;
        owned = false; mediaSessionId = -1; appSession = "";
        if (ownership != null) ownership.disconnected();
        if (stopping) finish(); else if (was) takenOver(); else fail("the receiver closed");
    }

    private void load() {
        loadRequest = ++requestId;
        ownership = new CastPlaybackOwnership(contentUrl, loadRequest);
        try {
            JSONObject media = new JSONObject().put("contentId", contentUrl).put("contentType", contentType).put("streamType", "BUFFERED");
            startMuted = joining != null && joining.muted();
            startLevel = joining == null ? -1 : joining.level();
            settling = startMuted || startLevel >= 0 && 100 - startLevel > LEVEL_NEAR;   // a receiver starts each video at 100 %
            JSONObject load = new JSONObject().put("type", "LOAD").put("requestId", loadRequest).put("autoplay", !settling && (joining == null || !joining.paused())).put("media", media);
            if (joining != null) load.put("currentTime", joining.positionMs() / 1000.0);   // asked now, not when the screen was added: preparing may have taken minutes
            send(load);
        } catch (JSONException impossible) { throw new IllegalStateException(impossible); }
        handler.postDelayed(look, CLOSE_LOOK_MS);
    }

    private void status(String message) {
        if (finished.get() || closing) return;
        try {
            JSONObject payload = new JSONObject(message);
            if (stopping) { confirmStop(payload); return; }
            patience.answered();
            boolean media = "MEDIA_STATUS".equals(payload.optString("type"));
            long answers = payload.optLong("requestId", -1);
            if (busyRequest >= 0) {
                if (!media || answers != busyRequest) return;
                busyRequest = -1;
                if (playing(payload)) busy(); else load();
                return;
            }
            String failure = failureCode(payload);
            if (!media && failure != null && answers != loadRequest) {   // a command the receiver refused, such as a second pause: the video plays on
                Log.i(TAG, "command refused: " + failure);
                if (answers == volumeRequest && volumeGeneration != 0) { long generation = volumeGeneration; volumeGeneration = 0; volumeRequest = -1; volumeAction = ""; observer.volume(false, -1, false, generation, true); }
                return;
            }
            if ("IDLE_CANCELLED".equals(failure)) {
                if (sawPlayback) { ended(mediaSessionId > 0 && firstStatus(payload).optLong("mediaSessionId", -1) == mediaSessionId); return; }   // stopped on the screen itself
                if (answers != loadRequest) return;   // the video this one replaces
            }
            if (failure != null) { fail("the receiver rejected the video: " + failure, cannotPlay.apply(payload.optInt("detailedErrorCode", 0))); return; }
            if (media) observe(payload, answers);
        } catch (JSONException invalid) {
            Log.w(TAG, "unreadable status", invalid);
            fail("unreadable status");
        }
    }

    private void observe(JSONObject payload, long answers) throws JSONException {
        if (ownership == null || appSession.isEmpty()) return;
        long now = SystemClock.elapsedRealtime();
        JSONArray states = payload.optJSONArray("status");
        if (states == null || states.length() == 0) { ownership.absent(now); if (owned) takenOver(); return; }
        JSONObject item = states.getJSONObject(0), media = item.optJSONObject("media");
        String content = media == null ? "" : media.optString("contentId", "");
        ownership.status(answers, item.optLong("mediaSessionId", -1), content.isEmpty() ? null : content, now);
        long session = ownership.controllableId(now);
        boolean was = owned;
        if (session < 0) { owned = false; mediaSessionId = -1; if (was) takenOver(); return; }
        owned = true; mediaSessionId = session; statusAt = now;
        observeVolume(item);
        long position = Math.max(0, Math.round(item.optDouble("currentTime", 0) * 1000));
        observer.position(position, durationMs(media));
        if (settling && !settle(item, now)) return;
        if (requestedSeek >= 0 && Math.abs(position - requestedSeek) <= SEEK_NEAR_MS) { observer.seekAccepted(requestedSeek); requestedSeek = -1; }
        switch (item.optString("playerState", "UNKNOWN")) {
            case "PLAYING": sawPlayback = true; observer.update(StreamScreens.State.PLAYING, ""); break;
            case "PAUSED": sawPlayback = true; observer.update(StreamScreens.State.PAUSED, ""); break;
            case "BUFFERING": observer.update(StreamScreens.State.BUFFERING, ""); break;
            case "IDLE": { boolean finishedHere = "FINISHED".equals(item.optString("idleReason", "")); if (finishedHere || sawPlayback) { ended(finishedHere); break; } }
            default: observer.update(StreamScreens.State.CONNECTING, "");
        }
    }

    /**
     * A screen that starts with a sound of its own is loaded paused, given that sound, and only then played, so it never makes a moment of
     * sound louder than that: a joining screen starts muted, and a screen that was turned down starts at that level. The video's own volume is
     * set where the receiver has one; silence is asked of the device otherwise, and a level is then left to the device. False while that is
     * under way or when it failed.
     */
    private boolean settle(JSONObject item, long now) throws JSONException {
        String state = item.optString("playerState", "");
        if (!"PAUSED".equals(state) && !"PLAYING".equals(state)) { if (quietSince == 0) observer.update(StreamScreens.State.BUFFERING, ""); return false; }
        if (quietSince == 0) quietSince = now;
        JSONObject volume = item.optJSONObject("volume");
        boolean silent = !startMuted || (videoMute ? volume != null && volume.optBoolean("muted") : link.muted());
        boolean level = startLevel < 0 || !videoVolume || volume != null && Math.abs(level(volume) - startLevel) <= LEVEL_NEAR;
        if (silent && level) return play();
        if (now - quietSince >= QUIET_LIMIT_MS) {
            if (!silent) { stopped(StreamScreens.State.CANNOT_MUTE); return false; }
            Log.w(TAG, "the screen did not take the volume it was left at, " + startLevel + "%");   // better its own volume than no video
            return play();
        }
        if (!soundAsked) {
            soundAsked = true;
            JSONObject wanted = new JSONObject();
            if (!level) wanted.put("level", startLevel / 100.0);
            if (startMuted && videoMute) wanted.put("muted", true);
            if (wanted.length() > 0) {
                Log.i(TAG, "start volume " + wanted);
                send(new JSONObject().put("type", "SET_VOLUME").put("requestId", ++requestId).put("mediaSessionId", mediaSessionId).put("volume", wanted));
            }
            if (startMuted && !videoMute) try { link.setMuted(true); deviceMutedByUs = true; } catch (Exception unavailable) { stopped(StreamScreens.State.CANNOT_MUTE); }
        }
        return false;
    }
    /** The sound is right: play, unless the others are paused. */
    private boolean play() throws JSONException {
        settling = false;
        if (joining.paused()) return true;
        send(new JSONObject().put("type", "PLAY").put("requestId", ++requestId).put("mediaSessionId", mediaSessionId));
        return false;
    }
    private static int level(JSONObject volume) { return Math.max(0, Math.min(100, (int) Math.round(volume.optDouble("level", 0) * 100))); }
    /** Gives the screen up and takes our paused video off it. */
    private void stopped(StreamScreens.State why) { observer.update(why, ""); stop(); }

    /** The Cast protocol omits media metadata from some valid status updates. */
    static long durationMs(JSONObject media) { return media == null ? 0 : Math.max(0, Math.round(media.optDouble("duration", 0) * 1000)); }

    /** Cast reports load errors as message types, and some receivers report them as an IDLE reason. */
    static String failureCode(JSONObject payload) {
        if (payload == null) return null;
        String type = payload.optString("type", "");
        if ("LOAD_FAILED".equals(type) || "LOAD_CANCELLED".equals(type)
                || "INVALID_PLAYER_STATE".equals(type) || "INVALID_REQUEST".equals(type)) return type;
        if (!"MEDIA_STATUS".equals(type)) return null;
        JSONArray states = payload.optJSONArray("status");
        JSONObject item = states == null ? null : states.optJSONObject(0);
        if (item == null || !"IDLE".equals(item.optString("playerState", ""))) return null;
        String reason = item.optString("idleReason", "");
        return "ERROR".equals(reason) ? "IDLE_ERROR" : "CANCELLED".equals(reason) ? "IDLE_CANCELLED" : null;
    }

    private static JSONObject firstStatus(JSONObject payload) {
        JSONArray states = payload.optJSONArray("status");
        JSONObject item = states == null ? null : states.optJSONObject(0);
        return item == null ? new JSONObject() : item;
    }

    /**
     * The video is over, so there is nothing to stop; but the receiver it played in is closed, so the screen goes straight back to its own
     * display (a Nest's clock or photos) instead of the receiver's idle screen. Only while the phone still has it ({@code ours}: our media
     * session, finished or stopped on the screen, not replaced by somebody's video) and only when the receiver is still the open app.
     */
    private void ended(boolean ours) {
        stopping = true; handler.removeCallbacks(look);
        observer.update(StreamScreens.State.ENDED, "");
        if (ours) closeAndFinish(); else finish();
    }
    /**
     * Closes the receiver app, then lets the screen go: the screen goes back to its own display instead of sitting on an idle receiver
     * nobody owns. Only while the phone still has the screen and the receiver is still the open app; never after a takeover.
     */
    private void closeAndFinish() {
        if (!owned || appSession.isEmpty() || !receiverOpen()) { finish(); return; }
        closing = true;
        handler.postDelayed(() -> { if (!finished.get()) { Log.w(TAG, "the receiver did not confirm closing"); finish(); } }, STOP_MS);   // a failure guard, not the way out
        link.closeApp(appSession, closed -> handler.post(() -> { if (!closed) Log.w(TAG, "the receiver did not close"); finish(); }));
    }
    private boolean receiverOpen() {
        try { return link.connected() && RECEIVER.equals(link.openApp()); } catch (RuntimeException unavailable) { return false; }
    }

    private void takenOver() {
        owned = false; mediaSessionId = -1; stopping = true;
        observer.update(StreamScreens.State.TAKEN_OVER, "");
        finish();
    }

    // ---- looking at the screen ------------------------------------------------------------------------------

    private final Runnable look = new Runnable() {
        @Override public void run() {
            if (over()) return;
            if (owned) switch (patience.missed()) {
                case GONE: fail("no answer for too long"); return;
                case QUIET: observer.update(StreamScreens.State.NOT_ANSWERING, ""); break;
                default: break;
            }
            askStatus(++requestId);
            if (volumeGeneration != 0 && volumeRequest < 0) reportDeviceVolume();
            handler.postDelayed(this, closely ? CLOSE_LOOK_MS : LOOK_MS);
        }
    };

    @Override public void watchClosely(boolean watch) {
        handler.post(() -> {
            if (closely == watch || over()) return;
            closely = watch;
            if (watch && owned) { handler.removeCallbacks(look); handler.post(look); }
        });
    }

    private void askStatus(long request) {
        try { send(new JSONObject().put("type", "GET_STATUS").put("requestId", request)); } catch (JSONException impossible) { throw new IllegalStateException(impossible); }
    }

    /** A message that cannot be sent now is dropped: the next look counts the silence, and only a lost LOAD ends the attempt. */
    private void send(JSONObject payload) {
        boolean load = "LOAD".equals(payload.optString("type"));
        try {
            if (!link.connected()) { if (load) fail("the load was not sent"); return; }
            link.send(payload.toString(), delivered -> { if (!delivered && load && !over()) fail("the load was not delivered"); });
        } catch (RuntimeException disconnected) { if (load) fail("the load was not sent"); }
    }

    // ---- commands ------------------------------------------------------------------------------------------

    @Override public void control(String action, long positionMs) {
        handler.post(() -> {
            if (!owned || mediaSessionId <= 0 || over()) return;
            try {
                JSONObject command = new JSONObject().put("type", action.toUpperCase(java.util.Locale.ROOT)).put("requestId", ++requestId).put("mediaSessionId", mediaSessionId);
                if ("seek".equals(action)) { requestedSeek = Math.max(0, positionMs); command.put("currentTime", requestedSeek / 1000.0); }
                send(command);
            } catch (JSONException impossible) { throw new IllegalStateException(impossible); }
        });
    }

    /** The video's own volume where the receiver has one, and the device's otherwise. */
    @Override public void volume(String action, int level, long generation) {
        handler.post(() -> {
            if (!owned || over() || !link.connected() || SystemClock.elapsedRealtime() - statusAt > STATUS_FRESH_MS) { observer.volume(false, -1, false, generation, true); return; }
            boolean set = "set".equals(action), muted = "mute".equals(action);
            volumeGeneration = generation; volumeAction = action; volumeTarget = level; volumeRequest = -1;
            Log.i(TAG, "volume command " + action + ("set".equals(action) ? " " + level : "") + ((set ? videoVolume : videoMute) ? " (video)" : " (device)"));
            try {
                if (set ? videoVolume : videoMute) {
                    volumeRequest = ++requestId;
                    JSONObject value = set ? new JSONObject().put("level", level / 100.0).put("muted", false) : new JSONObject().put("muted", muted);   // moving the slider turns the sound on
                    send(new JSONObject().put("type", "SET_VOLUME").put("requestId", volumeRequest).put("mediaSessionId", mediaSessionId).put("volume", value));
                } else {
                    if (set) { link.setVolume(level); if (link.muted()) link.setMuted(false); } else link.setMuted(muted);
                    deviceMutedByUs = muted; reportDeviceVolume();
                }
            } catch (Exception unavailable) {
                volumeGeneration = 0; volumeRequest = -1; volumeAction = "";
                observer.volume(false, -1, false, generation, true);
            }
        });
    }

    private void observeVolume(JSONObject item) {
        int commands = item.optInt("supportedMediaCommands", 0);
        videoVolume = (commands & MediaStatus.COMMAND_SET_VOLUME) != 0; videoMute = (commands & MediaStatus.COMMAND_TOGGLE_MUTE) != 0;
        JSONObject volume = item.optJSONObject("volume");
        if (volume == null || !videoVolume && !videoMute) return;
        int level = level(volume);
        boolean muted = volume.optBoolean("muted", false);
        logVolume("video", level, muted);
        long generation = 0;
        if (volumeGeneration != 0 && volumeRequest >= 0 && volumeConfirmed(volumeAction, volumeTarget, level, muted)) {
            generation = volumeGeneration; volumeGeneration = 0; volumeRequest = -1; volumeAction = "";
        }
        observer.volume(true, level, muted, generation, false, true);
    }

    private void reportDeviceVolume() {
        if (over() || !link.connected()) return;
        if (volumeGeneration == 0 && (videoVolume || videoMute)) return;   // the video's own volume is what the page shows
        try {
            int level = link.volume(); boolean muted = link.muted();
            logVolume("device", level, muted);
            boolean confirmed = volumeGeneration != 0 && volumeRequest < 0 && volumeConfirmed(volumeAction, volumeTarget, level, muted);
            long generation = confirmed ? volumeGeneration : 0;
            if (confirmed) { volumeGeneration = 0; volumeAction = ""; }
            observer.volume(true, level, muted, generation, false);
        } catch (RuntimeException unavailable) { if (volumeGeneration == 0) observer.volume(false, -1, false, 0, false); }
    }

    /** The receiver's own numbers in the app log, once per change, so a device run can be checked without reading frames. */
    private void logVolume(String which, int level, boolean muted) {
        String now = which + " " + level + (muted ? " muted" : "");
        if (now.equals(volumeLogged)) return;
        volumeLogged = now; Log.i(TAG, "volume " + now);
    }

    /** Confirm a command from the status that the screen actually reports. */
    static boolean volumeConfirmed(String action, int target, int level, boolean muted) {
        return "set".equals(action) ? Math.abs(level - target) <= 2 : ("mute".equals(action) || "unmute".equals(action)) && muted == "mute".equals(action);
    }

    // ---- the end -------------------------------------------------------------------------------------------

    @Override public String playback() { return owned ? contentUrl : ""; }

    @Override public void leave() { handler.post(() -> { if (!finished.get()) { stopping = true; finish(); } }); }

    @Override public void stop() {
        handler.post(() -> {
            if (over()) return;
            stopping = true; handler.removeCallbacks(look);
            if (!owned || mediaSessionId <= 0) { if (loadRequest >= 0) unconfirmed.run(); finish(); return; }
            stopDeadline = SystemClock.elapsedRealtime() + STOP_MS;
            try { send(new JSONObject().put("type", "STOP").put("requestId", ++requestId).put("mediaSessionId", mediaSessionId)); }
            catch (JSONException impossible) { throw new IllegalStateException(impossible); }
            awaitStop();
        });
    }

    /** Our video is off the screen: close the receiver it played in. Somebody else's video in its place is theirs, and stays. */
    private void confirmStop(JSONObject payload) {
        if (!"MEDIA_STATUS".equals(payload.optString("type"))) return;
        JSONArray states = payload.optJSONArray("status");
        JSONObject item = states == null ? null : states.optJSONObject(0);
        if (item != null && item.optLong("mediaSessionId", -1) != mediaSessionId) { owned = false; finish(); return; }
        if (item == null || "IDLE".equals(item.optString("playerState"))) closeAndFinish();
    }

    private void awaitStop() {
        if (finished.get() || closing) return;
        if (SystemClock.elapsedRealtime() >= stopDeadline) { unconfirmed.run(); finish(); return; }
        handler.postDelayed(() -> { if (!finished.get()) { askStatus(++requestId); awaitStop(); } }, 500);
    }

    private void fail(String why) { fail(why, ""); }
    private void fail(String why, String shown) {
        if (finished.get()) return;
        Log.w(TAG, "Cast screen failed: " + why);
        observer.update(StreamScreens.State.FAILED, shown);
        if (loadRequest >= 0) unconfirmed.run();
        finish();
    }

    private void finish() {
        if (!finished.compareAndSet(false, true)) return;
        handler.removeCallbacksAndMessages(null);
        if (deviceMutedByUs && link.connected()) try { link.setMuted(false); } catch (Exception gone) { Log.w(TAG, "could not turn the sound back on"); }   // a Nest is never left silent
        link.disconnect();
        release.run();
    }
}
