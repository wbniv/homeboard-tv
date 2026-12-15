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
import android.graphics.drawable.Icon;
import android.media.MediaMetadata;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.SystemClock;
import android.net.ConnectivityManager;
import android.net.LinkProperties;
import android.net.LinkAddress;
import android.net.Network;
import android.net.Uri;
import android.net.wifi.WifiManager;
import android.os.Handler;
import android.os.IBinder;
import android.os.Binder;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.os.PowerManager;
import android.util.Log;
import org.json.JSONObject;
import java.io.FileInputStream;
import java.io.File;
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
import java.util.Collections;
import java.util.List;

/**
 * Streams a video from this phone to the TV (docs/plans/2026-12-13-stream-from-phone.md). A foreground service serves the
 * file over the Wi‑Fi with byte ranges ({@link StreamFileServer}), asks the TV to play that address with the session the
 * paired page handed over, and stops by itself when the TV has not asked for the file for two minutes or the user presses Stop.
 * The phone's screen can be off: a Wi‑Fi lock and a wake lock are held while it serves.
 */
public final class StreamService extends Service {
    static final String TAG = "HB_STREAM";
    static final String ACTION_STOP = "com.gathin.tvhome.STREAM_STOP";
    static final String ACTION_BROADCAST_PREPARE = "com.gathin.tvhome.BROADCAST_PREPARE";
    private static final long BROADCAST_STOP_TIMEOUT_MS = 30_000;
    /** The notification's keys, handled by this service while it streams. */
    static final String ACTION_BACK = "com.gathin.tvhome.STREAM_BACK", ACTION_FORWARD = "com.gathin.tvhome.STREAM_FORWARD", ACTION_PLAY_PAUSE = "com.gathin.tvhome.STREAM_PLAY_PAUSE";
    static final String EXTRA_TV = "tv", EXTRA_TOKEN = "token", EXTRA_TV_NAME = "tvName", EXTRA_NAME = "name", EXTRA_CAST = "cast", EXTRA_CAST_ID = "castId";
    private static final String CHANNEL = "stream";
    private static final int NOTIFICATION = 7301;
    /** The TV has not asked for the file for this long (after it has asked at least once): the stream is over. */
    static final long CHECK_MS = 10_000;

    /** What the app screen shows; set from this service's thread, read on the main thread. */
    static volatile String state = "";   // "", "starting", "serving", "ended", "failed"
    static volatile boolean broadcasting;
    static volatile String detail = "";
    static volatile long bytesSent;
    /** The TV refused the session this stream was started with (403): the screen must forget it and ask to be opened from the page again. */
    static volatile boolean sessionEnded;
    /** The TV's player as the last poll saw it, for the screen's VTR row. All of it is zero or false unless the TV is playing this file. */
    static volatile boolean tvActive, tvPlaying;
    /** The file being served, for the screen to show after it was left and reopened. */
    static volatile String currentName = ""; static volatile long currentSize;
    static volatile long tvPositionMs, tvLengthMs;
    static boolean casting() { return castSession != null && castClient != null; }
    /** Only expose stream controls for the current owned media and advertised capabilities. */
    static com.google.android.gms.cast.framework.media.RemoteMediaClient castVolumeClient(com.google.android.gms.cast.framework.CastSession session) {
        try {
            if (session == null || session != castSession || castClient == null || !session.isConnected() || session.getRemoteMediaClient() != castClient) return null;
            com.google.android.gms.cast.MediaInfo info = castClient.getMediaInfo();
            com.google.android.gms.cast.MediaStatus status = castClient.getMediaStatus();
            if (info == null || status == null || !CastPlaybackRules.canControlStreamVolume(castContent, info.getContentId(),
                    status.isMediaCommandSupported(com.google.android.gms.cast.MediaStatus.COMMAND_SET_VOLUME),
                    status.isMediaCommandSupported(com.google.android.gms.cast.MediaStatus.COMMAND_TOGGLE_MUTE))) return null;
            return castClient;
        } catch (RuntimeException disconnected) { return null; }
    }
    /** Where the controls go and the playback instance accepted by the paired TV. */
    private static volatile String ctlHost = "", ctlToken = "", ctlInstance = "";
    private static volatile int ctlPort;
    static String homePlaybackInstance(String target, String token) {
        try {
            URL url = new URL(target);
            return url.getHost().equals(ctlHost) && url.getPort() == ctlPort && token.equals(ctlToken) ? ctlInstance : "";
        } catch (Exception invalid) { return ""; }
    }
    private static volatile com.google.android.gms.cast.framework.CastSession castSession;
    private static volatile com.google.android.gms.cast.framework.media.RemoteMediaClient castClient;
    private static volatile String castContent = "";
    private static final ExecutorService CONTROL = Executors.newSingleThreadExecutor();
    /** Where a seek or skip asked the TV to go, until the TV has got there (docs/plans/2026-12-13-scrubber-pending-target.md). The screen draws it. */
    static final SeekTarget SEEK = new SeekTarget();
    /** Counts of seeks that arrived and seeks given up, so the screen can play the matching animation once per change. */
    static volatile int seekArrivals, seekFailures;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private volatile StreamFileServer server;
    private StreamBroadcastRuntime broadcast;
    private List<StreamBroadcastRuntime.Target> stagedBroadcast;
    private boolean broadcastStopping, singleActive;
    private final BroadcastBinder broadcastBinder = new BroadcastBinder();
    private final java.util.concurrent.atomic.AtomicInteger generation = new java.util.concurrent.atomic.AtomicInteger();
    private final Object lifecycleLock = new Object();
    private WifiManager.WifiLock wifi;
    private PowerManager.WakeLock wake;
    private String tvName = "TV";
    private boolean asked, seen;
    private int notOurs, unreachable;
    private ScheduledExecutorService poller;
    /** Android's media controls for this stream: the notification, the lock screen and a headset button all call back into the same functions as the screen. */
    private MediaSession mediaSession;
    /** Lets the static seek and skip paths refresh the media card at once, on this service's thread; set while the session exists. */
    private static volatile Runnable transportHook;
    private int shownState = -1;
    private boolean broadcastShownReady, broadcastShownPlaying, broadcastShownReference;
    private int broadcastShownSummary = -1;
    private long castStartedAt;

    @Override public void onCreate() { super.onCreate(); MkvPreparation.clearAbandoned(this); }

    /** In-process only: screen approvals never travel in service intents or saved state. */
    final class BroadcastBinder extends Binder {
        boolean isBroadcast() { checkThread(); return broadcast != null; }
        boolean isStopping() { checkThread(); return broadcastStopping; }
        boolean canStart() { checkThread(); return broadcast == null && !singleActive && server == null && stagedBroadcast == null; }
        void stage(List<StreamBroadcastRuntime.Target> targets) {
            checkThread();
            if (!canStart()) throw new IllegalStateException("A stream is already active");
            if (targets == null || targets.isEmpty() || targets.size() > StreamBroadcast.MAX_SCREENS) throw new IllegalArgumentException("Choose screens");
            java.util.HashSet<String> ids = new java.util.HashSet<>();
            for (StreamBroadcastRuntime.Target target : targets) if (target == null || !ids.add(target.id)) throw new IllegalArgumentException("Duplicate screen");
            stagedBroadcast = new java.util.ArrayList<>(targets);
        }
        void unstage() { checkThread(); stagedBroadcast = null; }
        void add(StreamBroadcastRuntime.Target target) { activeBroadcast().add(target); }
        void addAtReference(StreamBroadcastRuntime.Target target) { activeBroadcast().addAtReference(target); }
        void retry(StreamBroadcastRuntime.Target target, boolean atReference) { activeBroadcast().retry(target, atReference); }
        void remove(String id) { activeBroadcast().remove(id); }
        void control(String action, long positionMs) { activeBroadcast().control(action, positionMs); }
        void volume(String id, String action, int level) { activeBroadcast().volume(id, action, level); }
        void stop() { checkThread(); if (broadcast != null) stopBroadcast(); }
        List<StreamBroadcast.Status> statuses() { checkThread(); return broadcast == null ? Collections.emptyList() : broadcast.statuses(); }
        StreamBroadcast.Reference reference() { checkThread(); return broadcast == null ? null : broadcast.reference(); }
        private StreamBroadcastRuntime activeBroadcast() {
            checkThread();
            if (broadcast == null || broadcastStopping) throw new IllegalStateException("Broadcast is unavailable");
            return broadcast;
        }
        private void checkThread() {
            if (Looper.myLooper() != Looper.getMainLooper()) throw new IllegalStateException("Broadcast must be controlled on the main thread");
        }
    }

    @Override public IBinder onBind(Intent intent) { return broadcastBinder; }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? null : intent.getAction();
        if (ACTION_STOP.equals(action)) {
            if (broadcast != null) stopBroadcast(); else endStream(true);
            return START_NOT_STICKY;
        }
        if (ACTION_BROADCAST_PREPARE.equals(action)) {
            prepareBroadcast(intent);
            return START_NOT_STICKY;
        }
        if (ACTION_BACK.equals(action) || ACTION_FORWARD.equals(action) || ACTION_PLAY_PAUSE.equals(action)) {   // a key on the notification
            if (broadcast != null) {
                if (!broadcastStopping) {
                    if (ACTION_PLAY_PAUSE.equals(action)) broadcastControl(anyBroadcastPlaying() ? "pause" : "play", 0);
                    else broadcastSkip(ACTION_BACK.equals(action) ? -10_000 : 30_000);
                }
                return START_NOT_STICKY;
            }
            if (server == null) return START_NOT_STICKY;   // preparation has no playback controls yet
            if (ACTION_BACK.equals(action)) skip(-10_000); else if (ACTION_FORWARD.equals(action)) skip(30_000); else control(tvPlaying ? "pause" : "play", 0);
            return START_NOT_STICKY;
        }
        if (broadcast != null || stagedBroadcast != null) return START_NOT_STICKY;
        if (intent == null || intent.getData() == null) { stopSelf(); return START_NOT_STICKY; }
        singleActive = true;
        int request;
        synchronized (lifecycleLock) { request = generation.incrementAndGet(); }
        if (server != null || state.equals("starting") || state.equals("preparing") || state.equals("buffering")) replaceStream();
        tvName = intent.getStringExtra(EXTRA_TV_NAME) == null ? "TV" : intent.getStringExtra(EXTRA_TV_NAME);
        String name = intent.getStringExtra(EXTRA_NAME) == null ? "video" : intent.getStringExtra(EXTRA_NAME);
        startSession();
        Notification first = notification(name, getString(R.string.hb_stream_starting));
        if (android.os.Build.VERSION.SDK_INT >= 29) startForeground(NOTIFICATION, first, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC); else startForeground(NOTIFICATION, first);
        state = "starting"; detail = ""; bytesSent = 0; asked = false; seen = false; notOurs = 0; tvActive = false; tvPlaying = false; tvPositionMs = 0; tvLengthMs = 0;
        Uri uri = intent.getData();
        String tv = intent.getStringExtra(EXTRA_TV), token = intent.getStringExtra(EXTRA_TOKEN);
        com.google.android.gms.cast.framework.CastSession selected = null;
        if (intent.getBooleanExtra(EXTRA_CAST, false)) {
            try { selected = com.google.android.gms.cast.framework.CastContext.getSharedInstance(this).getSessionManager().getCurrentCastSession(); }
            catch (RuntimeException | LinkageError unavailable) { /* reported below */ }
            if (selected == null || !selected.isConnected() || selected.getCastDevice() == null || selected.getRemoteMediaClient() == null
                    || !CastPlaybackRules.owns(intent.getStringExtra(EXTRA_CAST_ID), selected.getCastDevice().getDeviceId()) || !(CastPlaybackRules.supported(name) || CastPlaybackRules.mkv(name))) {
                finish("failed", getString(R.string.hb_stream_cast_unavailable)); return START_NOT_STICKY;
            }
        }
        com.google.android.gms.cast.framework.CastSession cast = selected;
        InetAddress castAddress = selected == null ? null : selected.getCastDevice().getInetAddress();
        new Thread(() -> begin(uri, tv, token, name, cast, castAddress, request), "stream-start").start();
        return START_NOT_STICKY;
    }

    /** Starts a foreground owner for a URI grant; approved screens are supplied through the local binder. */
    private void prepareBroadcast(Intent intent) {
        if (broadcast != null || server != null || singleActive) return;
        if (intent == null || intent.getData() == null || stagedBroadcast == null) { stagedBroadcast = null; stopSelf(); return; }
        List<StreamBroadcastRuntime.Target> targets = stagedBroadcast; stagedBroadcast = null;
        Uri uri = intent.getData();
        String name = intent.getStringExtra(EXTRA_NAME);
        if (name == null || name.isEmpty()) name = "video";
        InetAddress mine = wifiAddress();
        if (mine == null) { finish("failed", getString(R.string.hb_stream_wifi)); return; }
        currentName = name; currentSize = 0; tvName = getString(R.string.hb_broadcast_screens);
        state = "starting"; detail = "";
        broadcastStopping = false;
        broadcast = new StreamBroadcastRuntime(this, () -> new ContentSource(getContentResolver(), uri), mine, name, SystemClock::elapsedRealtime);
        broadcasting = true;
        Notification first = notification(name, getString(R.string.hb_stream_starting));
        if (android.os.Build.VERSION.SDK_INT >= 29) startForeground(NOTIFICATION, first, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC); else startForeground(NOTIFICATION, first);
        holdLocks();
        startBroadcastSession();
        for (StreamBroadcastRuntime.Target target : targets) broadcast.add(target);
        handler.post(broadcastMonitor);
    }

    private void stopBroadcast() {
        if (broadcast == null || broadcastStopping) return;
        broadcastStopping = true;
        update(currentName, getString(R.string.hb_group_stopping));
        StreamBroadcastRuntime stopping = broadcast;
        Runnable timeout = () -> finishBroadcast(stopping, true);
        handler.postDelayed(timeout, BROADCAST_STOP_TIMEOUT_MS);
        stopping.close(() -> handler.post(() -> {
            handler.removeCallbacks(timeout);
            finishBroadcast(stopping, stopping.stopUnconfirmed());
        }));
    }

    private void finishBroadcast(StreamBroadcastRuntime stopping, boolean timedOut) {
        if (broadcast != stopping) return;
        broadcast = null; broadcastStopping = false; broadcasting = false;
        finish(timedOut ? "failed" : "ended", timedOut ? getString(R.string.hb_broadcast_stop_unconfirmed) : "");
    }

    private void begin(Uri uri, String tv, String token, String name, com.google.android.gms.cast.framework.CastSession cast, InetAddress castAddress, int request) {
        StreamFileServer.Source source = null;
        try {
            URL tvUrl = cast == null ? new URL(tv) : null;
            InetAddress tvAddress = cast == null ? InetAddress.getByName(tvUrl.getHost()) : castAddress;
            if (tvAddress == null || !tvAddress.isSiteLocalAddress()) throw new IOException(getString(R.string.hb_stream_wifi));
            InetAddress mine = wifiAddress();
            if (mine == null) throw new IOException("No Wi‑Fi address");
            source = new ContentSource(getContentResolver(), uri);
            long size = source.size();
            if (size <= 0) throw new IOException("Empty file");
            if (cast != null && CastPlaybackRules.mkv(name)) {
                source.close(); source = null;
                synchronized (lifecycleLock) {
                    if (generation.get() != request) return;
                    state = "preparing"; currentName = name; currentSize = size;
                    holdLocks();
                }
                handler.post(() -> { if (generation.get() == request) update(name, getString(R.string.hb_stream_preparing)); });
                File prepared = MkvPreparation.remux(this, uri, size, () -> generation.get() != request);
                if (generation.get() != request) { prepared.delete(); return; }
                try { source = new PreparedSource(prepared); }
                catch (IOException unavailable) { prepared.delete(); throw unavailable; }
            }
            String servedName = cast != null && CastPlaybackRules.mkv(name) ? name.substring(0, name.length() - 4) + ".mp4" : name;
            StreamFileServer started = new StreamFileServer(source, mine, tvAddress, servedName, System::currentTimeMillis);
            source = null; // the server owns and closes the source
            synchronized (lifecycleLock) {
                if (generation.get() != request) { started.close(); return; }
                server = started;
                if (wake == null) holdLocks();
            }
            String address = started.url(mine.getHostAddress());
            if (cast != null) {
                currentName = name; currentSize = size;
                handler.post(() -> { if (generation.get() == request) loadCast(cast, address, CastPlaybackRules.mkv(name) ? "video/mp4" : CastPlaybackRules.mime(name), name); });
                return;
            }
            JSONObject body = new JSONObject().put("url", address);
            LocalHttp.Answer answer = LocalHttp.postJson(tvUrl.getHost(), tvUrl.getPort(), "/api/video-play", token, body.toString());
            if (generation.get() != request) { started.close(); return; }
            if (answer.status == 403 && answer.body.contains("Approval expired")) { sessionEnded = true; throw new IOException(getString(R.string.hb_stream_session_ended)); }
            if (answer.status / 100 != 2) throw new IOException("The TV answered " + answer.status + " " + tvMessage(answer.body));
            String acceptedInstance = new JSONObject(answer.body).optString("instanceId", "");
            if (acceptedInstance.isEmpty()) throw new IOException("The TV did not identify the playback");
            synchronized (lifecycleLock) {
                if (generation.get() != request) { started.close(); return; }
                ctlHost = tvUrl.getHost(); ctlPort = tvUrl.getPort(); ctlToken = token; ctlInstance = acceptedInstance; currentName = name; currentSize = size;
                poller = Executors.newSingleThreadScheduledExecutor();
                poller.schedule(this::pollAgain, 1, TimeUnit.SECONDS);   // a look at the TV's player, for the screen's position and for noticing it closed
                state = "serving"; detail = tvName;
            }
            Log.i(TAG, "serving " + size + " bytes at port " + started.port() + " to " + tvAddress.getHostAddress());
            handler.post(this::watch);
            handler.post(() -> update(name, getString(R.string.hb_stream_serving, tvName)));
        } catch (Exception failure) {
            if (generation.get() == request) Log.w(TAG, "stream start failed");
            handler.post(() -> { if (generation.get() == request) finish("failed", String.valueOf(failure.getMessage())); });
        } finally {
            if (source != null) try { source.close(); } catch (IOException ignored) { }
        }
    }

    /** Cast APIs are main-thread only. A load remains starting until receiver status confirms playback. */
    private void loadCast(com.google.android.gms.cast.framework.CastSession selected, String address, String mime, String name) {
        if (server == null || !selected.isConnected()) { finish("failed", getString(R.string.hb_stream_cast_unavailable)); return; }
        castSession = selected; castClient = selected.getRemoteMediaClient(); castContent = address;
        castStartedAt = SystemClock.elapsedRealtime();
        com.google.android.gms.cast.MediaMetadata metadata = new com.google.android.gms.cast.MediaMetadata(com.google.android.gms.cast.MediaMetadata.MEDIA_TYPE_MOVIE);
        metadata.putString(com.google.android.gms.cast.MediaMetadata.KEY_TITLE, name);
        com.google.android.gms.cast.MediaInfo media = new com.google.android.gms.cast.MediaInfo.Builder(address)
            .setContentType(mime).setStreamType(com.google.android.gms.cast.MediaInfo.STREAM_TYPE_BUFFERED).setMetadata(metadata).build();
        castClient.load(new com.google.android.gms.cast.MediaLoadRequestData.Builder().setMediaInfo(media).setAutoplay(true).build())
            .setResultCallback(result -> { if (!result.getStatus().isSuccess() && castSession == selected && address.equals(castContent)) finish("failed", getString(R.string.hb_stream_cast_failed)); });
        handler.post(castTick); handler.post(this::watch);
    }

    private final Runnable castTick = new Runnable() { @Override public void run() {
        com.google.android.gms.cast.framework.CastSession session = castSession;
        com.google.android.gms.cast.framework.media.RemoteMediaClient client = castClient;
        if (session == null || client == null || server == null) return;
        if (!session.isConnected()) { finish("failed", getString(R.string.hb_stream_cast_unavailable)); return; }
        com.google.android.gms.cast.MediaInfo info = client.getMediaInfo();
        boolean ours = info != null && CastPlaybackRules.owns(castContent, info.getContentId());
        boolean ready = CastPlaybackRules.ready(ours, client.isPlaying(), client.isPaused());
        if (ready) {
            seen = true; notOurs = 0; tvActive = true; tvPlaying = client.isPlaying();
            tvPositionMs = client.getApproximateStreamPosition(); tvLengthMs = client.getStreamDuration();
            SeekTarget.Outcome outcome = SEEK.status(tvPositionMs, tvPlaying, System.currentTimeMillis());
            if (outcome == SeekTarget.Outcome.ARRIVED) seekArrivals++; else if (outcome == SeekTarget.Outcome.FAILED) seekFailures++;
            state = "serving"; detail = tvName; refreshTransport();
        } else if (seen && !ours && ++notOurs >= 2) { finish("ended", ""); return; }
        else if (seen && ours && client.getPlayerState() == com.google.android.gms.cast.MediaStatus.PLAYER_STATE_IDLE) { finish("ended", ""); return; }
        else if (!seen && SystemClock.elapsedRealtime() - castStartedAt > 30_000) { finish("failed", getString(R.string.hb_stream_cast_timeout)); return; }
        else if (ours && client.isBuffering()) {
            tvActive = false; tvPlaying = false; state = "buffering";
            if (SEEK.timeout(System.currentTimeMillis()) == SeekTarget.Outcome.FAILED) seekFailures++;
            refreshTransport();
        }
        handler.postDelayed(this, SEEK.pending() ? 300 : 1000);
    } };

    /** Every few seconds: update what the app shows, and stop when the TV has gone quiet. */
    private void watch() {
        StreamFileServer s = server;
        if (s == null) return;
        bytesSent = s.bytesSent();
        if (s.bytesSent() > 0 || s.activeRequests() > 0) asked = true;
        if (StreamIdle.shouldStop(s.activeRequests(), s.lastRequestAt(), System.currentTimeMillis(), asked, tvActive)) { finish("ended", ""); return; }
        handler.postDelayed(this::watch, CHECK_MS);
    }

    /** The TV's own words for a refusal ({"error": "..."}), or nothing. */
    private static String tvMessage(String body) {
        try { return new JSONObject(body).optString("error", ""); } catch (org.json.JSONException notJson) { return ""; }
    }

    /** A look at the TV, then the next one: every second, and every 300 ms while a seek is on its way (the TV cannot push, so this is a cadence). */
    private void pollAgain() {
        poll();
        ScheduledExecutorService next = poller;
        if (next == null || next.isShutdown()) return;
        try { next.schedule(this::pollAgain, SEEK.pending() ? 300 : 1000, TimeUnit.MILLISECONDS); } catch (java.util.concurrent.RejectedExecutionException shutDown) { /* the stream ended */ }
    }

    /** One look at the TV's player. Our file playing keeps the stream going; once it has played and then stops being ours (closed on the TV, or another video), the stream is over. */
    private void poll() {
        String host = ctlHost, token = ctlToken, instance = ctlInstance;
        int port = ctlPort;
        if (host.isEmpty() || instance.isEmpty()) return;
        try {
            // keepAlive: a stream the user started is activity, so the TV does not drop the phone link as idle while the video is paused
            LocalHttp.Answer answer = LocalHttp.postJson(host, port, "/api/video-status", token, "{\"keepAlive\":true}");
            if (!instance.equals(ctlInstance)) return;
            if (answer.status == 403 && answer.body.contains("Approval expired")) { sessionEnded = true; handler.post(() -> finish("failed", getString(R.string.hb_stream_session_ended))); return; }
            if (answer.status / 100 != 2) return;
            unreachable = 0;
            boolean ours = applyStatus(new JSONObject(answer.body));
            handler.post(this::refreshTransport);
            if (ours) { seen = true; notOurs = 0; }
            else if (seen && ++notOurs >= 2) handler.post(() -> finish("ended", ""));
        } catch (Exception transientFailure) {
            if (!instance.equals(ctlInstance)) return;
            Log.w(TAG, "status poll failed: " + transientFailure.getMessage());
            if (++unreachable >= StreamIdle.UNREACHABLE_POLLS) tvActive = false;   // the TV is gone (off, or off the network): the quiet server may now end the stream
        }
    }

    /** Takes the TV's now-playing answer into the screen's fields; true when the TV is playing the file this phone serves. */
    private static boolean applyStatus(JSONObject status) {
        boolean ours = status.optBoolean("active") && !ctlInstance.isEmpty() && ctlInstance.equals(status.optString("instanceId", ""));
        tvActive = ours; tvPlaying = ours && status.optBoolean("playing");
        tvPositionMs = ours ? status.optLong("positionMs") : 0; tvLengthMs = ours ? status.optLong("lengthMs") : 0;
        if (ours) {
            SeekTarget.Outcome outcome = SEEK.status(tvPositionMs, tvPlaying, System.currentTimeMillis());
            if (outcome == SeekTarget.Outcome.ARRIVED) seekArrivals++; else if (outcome == SeekTarget.Outcome.FAILED) seekFailures++;
        }
        return ours;
    }

    /** Seeks to a position. The screen shows it as the target at once and keeps it until the TV arrives. */
    static void seek(long positionMs) { jump(positionMs, 0, false); }

    /** Skips by a step (negative is back). Taps in a row add up, because each starts from the previous target, and the TV is sent the absolute target. */
    static void skip(long deltaMs) { jump(0, deltaMs, true); }

    private static void jump(long positionMs, long deltaMs, boolean relative) {
        if (castClient != null && !tvActive) return;
        long now = System.currentTimeMillis();
        if (relative) SEEK.skip(deltaMs, tvPositionMs, tvLengthMs, now); else SEEK.seek(positionMs, tvLengthMs, now);
        Runnable hook = transportHook;
        if (hook != null) hook.run();   // the card shows the new target now, not after the next poll, so its bar does not fall back to the old position first
        long target = SEEK.target();
        control("seek", target, relative ? deltaMs : 0);   // absolute, so a lagging TV clock cannot make quick taps land short; the step is only what the TV's mark shows
    }

    /** Sends the TV a control (pause, play, or seek with a position in milliseconds); the answer updates the screen at once. */
    static void control(String action, long value) { control(action, value, 0); }

    private static void control(String action, long value, long shownStepMs) {
        com.google.android.gms.cast.framework.media.RemoteMediaClient client = castClient;
        if (client != null) {
            new Handler(Looper.getMainLooper()).post(() -> {
                if (castClient != client || !tvActive) return;
                if (action.equals("pause")) client.pause(); else if (action.equals("play")) client.play();
                else if (action.equals("seek")) client.seek(value);
            });
            return;
        }
        final String host = ctlHost, token = ctlToken, instance = ctlInstance; final int port = ctlPort;
        if (host.isEmpty() || instance.isEmpty()) return;
        CONTROL.execute(() -> {
            try {
                JSONObject body = new JSONObject().put("action", action).put("instanceId", instance);
                if (action.equals("seek")) { body.put("positionMs", value); if (shownStepMs != 0) body.put("skipMs", shownStepMs); }
                LocalHttp.Answer answer = LocalHttp.postJson(host, port, "/api/video-control-conditional", token, body.toString());
                if (answer.status / 100 == 2 && instance.equals(ctlInstance)) applyStatus(new JSONObject(answer.body));
            } catch (Exception failed) { Log.w(TAG, action + " failed: " + failed.getMessage()); }
        });
    }

    /** Ends the stream. With {@code stopTv}, the TV's player is closed first, but only when it is showing this file. */
    private void endStream(boolean stopTv) {
        int request;
        synchronized (lifecycleLock) { request = generation.incrementAndGet(); }
        com.google.android.gms.cast.framework.media.RemoteMediaClient client = castClient;
        if (client != null) {
            handler.post(() -> {
                if (generation.get() != request || castClient != client) return;
                com.google.android.gms.cast.MediaInfo info = client.getMediaInfo();
                if (stopTv && info != null && CastPlaybackRules.owns(castContent, info.getContentId())) {
                    // Keep the selected route connected so another video can start without reselecting it.
                    client.stop();
                }
                finish("ended", "");
            });
            return;
        }
        final String host = ctlHost, token = ctlToken, instance = ctlInstance; final int port = ctlPort;
        new Thread(() -> {
            if (stopTv && !host.isEmpty() && !instance.isEmpty()) {
                try {
                    JSONObject command = new JSONObject().put("action", "stop").put("instanceId", instance);
                    LocalHttp.postJson(host, port, "/api/video-control-conditional", token, command.toString());
                } catch (Exception unreachable) { Log.w(TAG, "could not stop the TV's player: " + unreachable.getMessage()); }
            }
            handler.post(() -> { if (generation.get() == request) finish("ended", ""); });
        }, "stream-stop").start();
    }

    /** The old stream's file server, poller and locks go; the service and its notification stay for the stream that replaces it. */
    private void replaceStream() {
        if (poller != null) { poller.shutdownNow(); poller = null; }
        StreamFileServer old = server; server = null; if (old != null) old.close();
        castSession = null; castClient = null; castContent = "";
        ctlHost = ""; ctlToken = ""; ctlPort = 0; ctlInstance = "";
        releaseLocks(); handler.removeCallbacksAndMessages(null);
        tvActive = false; tvPlaying = false; SEEK.clear(); shownState = -1;
    }

    private void finish(String endState, String why) {
        singleActive = false;
        if (poller != null) { poller.shutdownNow(); poller = null; }
        transportHook = null;
        if (mediaSession != null) { mediaSession.setActive(false); mediaSession.release(); mediaSession = null; }
        tvActive = false; tvPlaying = false; ctlHost = ""; ctlInstance = ""; SEEK.clear();   // controls end with the stream
        castSession = null; castClient = null; castContent = "";
        handler.removeCallbacksAndMessages(null);
        StreamFileServer s = server; server = null;
        if (s != null) s.close();
        releaseLocks();
        state = endState; detail = why;
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
    }

    @Override public void onDestroy() {
        synchronized (lifecycleLock) { generation.incrementAndGet(); }
        singleActive = false;
        StreamBroadcastRuntime runningBroadcast = broadcast; broadcast = null; broadcastStopping = false; broadcasting = false; stagedBroadcast = null;
        if (runningBroadcast != null) {
            runningBroadcast.close();
            state = "failed"; detail = getString(R.string.hb_broadcast_stop_unconfirmed);
        }
        handler.removeCallbacksAndMessages(null);
        StreamFileServer s = server; server = null;
        if (s != null) s.close();
        releaseLocks();
        transportHook = null;
        castSession = null; castClient = null; castContent = "";
        if (mediaSession != null) { mediaSession.release(); mediaSession = null; }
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

    private void startSession() {
        if (mediaSession != null) return;
        mediaSession = new MediaSession(this, "HomeboardStream");
        mediaSession.setCallback(new MediaSession.Callback() {
            @Override public void onPlay() { control("play", 0); }
            @Override public void onPause() { control("pause", 0); }
            @Override public void onStop() { endStream(true); }
            @Override public void onSeekTo(long positionMs) { seek(positionMs); }
            @Override public void onRewind() { skip(-10_000); }
            @Override public void onFastForward() { skip(30_000); }
            @Override public void onCustomAction(String action, android.os.Bundle extras) {   // the media card's back, forward and stop keys
                if (ACTION_BACK.equals(action)) skip(-10_000); else if (ACTION_FORWARD.equals(action)) skip(30_000); else if (ACTION_STOP.equals(action)) endStream(true);
            }
        }, handler);
        mediaSession.setActive(true);
        transportHook = () -> handler.post(this::refreshTransport);
    }

    private void startBroadcastSession() {
        if (mediaSession != null) { mediaSession.release(); mediaSession = null; }
        mediaSession = new MediaSession(this, "HomeboardBroadcast");
        mediaSession.setCallback(new MediaSession.Callback() {
            @Override public void onPlay() { broadcastControl("play", 0); }
            @Override public void onPause() { broadcastControl("pause", 0); }
            @Override public void onStop() { stopBroadcast(); }
            @Override public void onSeekTo(long positionMs) { broadcastControl("seek", Math.max(0, positionMs)); }
            @Override public void onRewind() { broadcastSkip(-10_000); }
            @Override public void onFastForward() { broadcastSkip(30_000); }
            @Override public void onCustomAction(String action, android.os.Bundle extras) {
                if (ACTION_BACK.equals(action)) broadcastSkip(-10_000); else if (ACTION_FORWARD.equals(action)) broadcastSkip(30_000); else if (ACTION_STOP.equals(action)) stopBroadcast();
            }
        }, handler);
        mediaSession.setActive(true);
        broadcastShownReady = false; broadcastShownPlaying = false; broadcastShownReference = false; broadcastShownSummary = -1;
    }

    private boolean anyBroadcastPlaying() {
        if (broadcast == null) return false;
        for (StreamBroadcast.Status item : broadcast.statuses()) if (item.state == StreamBroadcast.State.PLAYING) return true;
        return false;
    }
    private boolean anyBroadcastReady() {
        if (broadcast == null) return false;
        for (StreamBroadcast.Status item : broadcast.statuses()) if (item.state == StreamBroadcast.State.PLAYING || item.state == StreamBroadcast.State.PAUSED) return true;
        return false;
    }
    private void broadcastControl(String action, long position) {
        if (broadcast == null || broadcastStopping) return;
        broadcast.control(action, position);
    }
    private void broadcastSkip(long delta) {
        if (broadcast == null || broadcastStopping) return;
        StreamBroadcast.Reference ref = broadcast.reference();
        if (ref != null) broadcastControl("seek", Math.max(0, Math.min(Math.max(0, ref.lengthMs - 1_000), ref.positionMs + delta)));
    }

    private final Runnable broadcastMonitor = new Runnable() {
        @Override public void run() {
            if (broadcast == null || broadcastStopping || mediaSession == null) return;
            boolean ready = anyBroadcastReady(), playing = anyBroadcastPlaying();
            boolean pending = false;
            for (StreamBroadcast.Status item : broadcast.statuses()) pending |= item.state == StreamBroadcast.State.CONNECTING || item.state == StreamBroadcast.State.BUFFERING;
            StreamBroadcast.Reference ref = broadcast.reference();
            long actions = PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE | PlaybackState.ACTION_PLAY_PAUSE | PlaybackState.ACTION_STOP;
            if (ref != null) actions |= PlaybackState.ACTION_SEEK_TO | PlaybackState.ACTION_REWIND | PlaybackState.ACTION_FAST_FORWARD;
            int observed = !ready ? (pending ? PlaybackState.STATE_BUFFERING : PlaybackState.STATE_ERROR) : playing ? PlaybackState.STATE_PLAYING : PlaybackState.STATE_PAUSED;
            mediaSession.setMetadata(new MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE, currentName)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, getString(R.string.hb_stream_to_tv, tvName))
                .putLong(MediaMetadata.METADATA_KEY_DURATION, ref == null ? -1 : ref.lengthMs).build());
            mediaSession.setPlaybackState(new PlaybackState.Builder().setActions(actions)
                .setState(observed, ref == null ? PlaybackState.PLAYBACK_POSITION_UNKNOWN : ref.positionMs, playing ? 1f : 0f, SystemClock.elapsedRealtime()).build());
            if (ready != broadcastShownReady || playing != broadcastShownPlaying || (ref != null) != broadcastShownReference || observed != broadcastShownSummary) {
                broadcastShownReady = ready; broadcastShownPlaying = playing; broadcastShownReference = ref != null; broadcastShownSummary = observed;
                update(currentName, getString(ready ? R.string.hb_group_active : pending ? R.string.hb_stream_starting : R.string.hb_group_failed));
            }
            handler.postDelayed(this, 1000);
        }
    };

    /** The TV's real state, for Android's media controls; the notification is re-posted only when its keys change (play and pause swap). */
    private void refreshTransport() {
        if (mediaSession == null || server == null) return;
        int state = StreamTransport.state(tvActive, tvPlaying, SEEK.pending());
        mediaSession.setMetadata(new MediaMetadata.Builder()
            .putString(MediaMetadata.METADATA_KEY_TITLE, currentName)
            .putString(MediaMetadata.METADATA_KEY_ARTIST, getString(R.string.hb_stream_to_tv, tvName))
            .putLong(MediaMetadata.METADATA_KEY_DURATION, tvLengthMs > 0 ? tvLengthMs : -1).build());
        mediaSession.setPlaybackState(playbackState());
        if (state == PlaybackState.STATE_PLAYING != (shownState == PlaybackState.STATE_PLAYING) || shownState < 0) { shownState = state; update(currentName, getString(R.string.hb_stream_to_tv, tvName)); }
        shownState = state;
    }

    /** What the media card is told: the state, the position (the target while a seek is on its way), and the keys. */
    PlaybackState playbackState() {
        int state = StreamTransport.state(tvActive, tvPlaying, SEEK.pending());
        PlaybackState.Builder playback = new PlaybackState.Builder().setActions(StreamTransport.keys(tvActive, tvLengthMs))
            .setState(state, StreamTransport.position(SEEK.pending(), SEEK.target(), tvPositionMs), StreamTransport.speed(state), SystemClock.elapsedRealtime());
        if (StreamTransport.skipKeys(tvActive, tvLengthMs)) {
            playback.addCustomAction(ACTION_BACK, getString(R.string.hb_stream_vtr_back), R.drawable.ic_vtr_back);
            playback.addCustomAction(ACTION_FORWARD, getString(R.string.hb_stream_vtr_forward), R.drawable.ic_vtr_forward);
        }
        playback.addCustomAction(ACTION_STOP, getString(R.string.hb_stream_stop), R.drawable.ic_vtr_stop);
        return playback.build();
    }

    private Notification.Action key(int icon, int title, String action, int code) {
        PendingIntent pending = PendingIntent.getService(this, code, new Intent(this, StreamService.class).setAction(action), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        return new Notification.Action.Builder(Icon.createWithResource(this, icon), getString(title), pending).build();
    }

    /**
     * A media-style notification over the media session: back 10 s, play or pause, forward 30 s, and stop (the first three show when it is
     * collapsed). It is private on the lock screen, with a public version that names only the TV, so the file name shows only where the user's own
     * lock-screen setting allows it; the channel's setting in system settings still decides whether it shows at all.
     */
    private Notification notification(String name, String text) {
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm.getNotificationChannel(CHANNEL) == null) {
            NotificationChannel channel = new NotificationChannel(CHANNEL, getString(R.string.hb_stream_channel), NotificationManager.IMPORTANCE_LOW);
            channel.setLockscreenVisibility(Notification.VISIBILITY_PRIVATE);   // the default; the user's own setting for the channel wins
            nm.createNotificationChannel(channel);
        }
        Intent open = new Intent(this, broadcast != null ? BroadcastActivity.class : StreamActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent openIntent = PendingIntent.getActivity(this, 1, open, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification publicVersion = new Notification.Builder(this, CHANNEL).setSmallIcon(android.R.drawable.stat_sys_upload).setContentTitle(getString(R.string.hb_stream_to_tv, tvName)).build();
        Notification.Builder builder = new Notification.Builder(this, CHANNEL).setSmallIcon(android.R.drawable.stat_sys_upload).setContentTitle(name).setContentText(text)
                .setContentIntent(openIntent).setOngoing(true).setVisibility(Notification.VISIBILITY_PRIVATE).setPublicVersion(publicVersion);
        if (broadcast != null && broadcastStopping) return builder.build();
        if (broadcast != null && !broadcastStopping && anyBroadcastReady()) {
            boolean playing = anyBroadcastPlaying(), canSeek = broadcast.reference() != null;
            Notification.MediaStyle groupStyle = new Notification.MediaStyle().setShowActionsInCompactView(canSeek ? new int[]{0, 1, 2} : new int[]{0, 1});
            if (mediaSession != null) groupStyle.setMediaSession(mediaSession.getSessionToken());
            builder.setStyle(groupStyle);
            if (canSeek) builder.addAction(key(R.drawable.ic_vtr_back, R.string.hb_stream_vtr_back, ACTION_BACK, 2));
            builder.addAction(key(playing ? R.drawable.ic_vtr_pause : R.drawable.ic_vtr_play, playing ? R.string.hb_stream_vtr_pause : R.string.hb_stream_vtr_play, ACTION_PLAY_PAUSE, 3));
            if (canSeek) builder.addAction(key(R.drawable.ic_vtr_forward, R.string.hb_stream_vtr_forward, ACTION_FORWARD, 4));
            return builder.addAction(key(R.drawable.ic_vtr_stop, R.string.hb_group_stop, ACTION_STOP, 0)).build();
        }
        if (server == null || state.equals("preparing"))
            return builder.addAction(key(R.drawable.ic_vtr_stop, R.string.hb_stream_stop, ACTION_STOP, 0)).build();
        Notification.MediaStyle style = new Notification.MediaStyle().setShowActionsInCompactView(0, 1, 2);
        if (mediaSession != null) style.setMediaSession(mediaSession.getSessionToken());
        boolean playing = tvPlaying;
        return builder.setStyle(style)
                .addAction(key(R.drawable.ic_vtr_back, R.string.hb_stream_vtr_back, ACTION_BACK, 2))
                .addAction(key(playing ? R.drawable.ic_vtr_pause : R.drawable.ic_vtr_play, playing ? R.string.hb_stream_vtr_pause : R.string.hb_stream_vtr_play, ACTION_PLAY_PAUSE, 3))
                .addAction(key(R.drawable.ic_vtr_forward, R.string.hb_stream_vtr_forward, ACTION_FORWARD, 4))
                .addAction(key(R.drawable.ic_vtr_stop, R.string.hb_stream_stop, ACTION_STOP, 0))
                .build();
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

    private static final class PreparedSource implements StreamFileServer.Source {
        private final File file; private final FileInputStream input; private final FileChannel channel;
        PreparedSource(File file) throws IOException { this.file = file; input = new FileInputStream(file); channel = input.getChannel(); }
        @Override public long size() throws IOException { return channel.size(); }
        @Override public String mime() { return "video/mp4"; }
        @Override public int read(long position, byte[] buffer, int offset, int length) throws IOException { return channel.read(ByteBuffer.wrap(buffer, offset, length), position); }
        @Override public void close() throws IOException { try { input.close(); } finally { file.delete(); } }
    }
}
