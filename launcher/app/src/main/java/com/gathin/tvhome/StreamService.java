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
import android.content.res.AssetFileDescriptor;
import android.graphics.drawable.Icon;
import android.media.MediaMetadata;
import android.media.VolumeProvider;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.net.ConnectivityManager;
import android.net.LinkAddress;
import android.net.LinkProperties;
import android.net.Network;
import android.net.Uri;
import android.net.wifi.WifiManager;
import android.os.Binder;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import java.io.FileInputStream;
import java.io.IOException;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.nio.channels.FileChannel;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Keeps a stream from this phone alive while the phone is locked: a foreground service with a Wi‑Fi lock, the notification and the lock
 * screen controls. The stream itself, on one screen or several, is a {@link StreamSession}; what it looks like at any moment is a
 * {@link StreamState}, which the page, the notification and the lock screen all read (docs/plans/2026-12-17-add-screen-while-streaming.md).
 */
public final class StreamService extends Service {
    /** Plays the video in the intent's data: on the screens staged through {@link Remote}, or, while a stream runs, on the screens it has. */
    static final String ACTION_PLAY = "com.gathin.tvhome.STREAM_PLAY";
    static final String ACTION_STOP = "com.gathin.tvhome.STREAM_STOP";
    /** The notification's keys, handled by this service while it streams. */
    static final String ACTION_BACK = "com.gathin.tvhome.STREAM_BACK", ACTION_FORWARD = "com.gathin.tvhome.STREAM_FORWARD", ACTION_PLAY_PAUSE = "com.gathin.tvhome.STREAM_PLAY_PAUSE";
    static final String EXTRA_NAME = "name";
    /** The file's size, which with its name says which video it is, and whether to start it from the beginning though it stopped part-way. */
    static final String EXTRA_SIZE = "size", EXTRA_FROM_START = "fromStart";
    /** A resumed video counts as there once a screen is within this much of where it was to start. */
    private static final long RESUME_REACH_MS = 15_000;
    static final long BACK_MS = -10_000, FORWARD_MS = 30_000;
    private static final String CHANNEL = "stream";
    private static final int NOTIFICATION = 7301, VOLUME_STEP = 5;
    /** How often the state is looked at, and how often while a jump is on its way; and how often quiet screens are looked for. */
    private static final long TICK_MS = 1_000, CLOSE_TICK_MS = 300, QUIET_CHECK_MS = 10_000;
    private static final long STOP_TIMEOUT_MS = 30_000;

    private static volatile StreamState state = StreamState.NONE;
    /** The stream now, or how the last one ended. */
    static StreamState state() { return state; }

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Remote remote = new Remote();
    private StreamSession session;
    private List<StreamSession.Target> staged;
    private boolean stopping;
    private StreamResume resume; private String resumeKey = ""; private long resumeAt; private boolean resumeReached;
    private WifiManager.WifiLock wifi;
    private PowerManager.WakeLock wake;
    private MediaSession mediaSession;
    private VolumeProvider volumeKeys;
    /** What the notification last showed, so it is posted again only when its words or keys change. */
    private String posted = "";
    private long quietCheckAt, allOverSince;

    @Override public void onCreate() { super.onCreate(); MkvPreparation.clearAbandoned(this); }

    /** In-process only: screen approvals never travel in service intents or saved state. Main thread. */
    final class Remote extends Binder {
        boolean canStart() { checkThread(); return session == null && staged == null; }
        /** The screens for the {@link #ACTION_PLAY} that follows. */
        void stage(List<StreamSession.Target> targets) {
            checkThread();
            if (!canStart()) throw new IllegalStateException("A stream is already active");
            if (targets == null || targets.isEmpty() || targets.size() > StreamScreens.MAX_SCREENS) throw new IllegalArgumentException("Choose screens");
            Set<String> ids = new HashSet<>();
            for (StreamSession.Target target : targets) if (target == null || !ids.add(target.id)) throw new IllegalArgumentException("Duplicate screen");
            staged = new ArrayList<>(targets);
        }
        void unstage() { checkThread(); staged = null; }
        /** A screen joins where the others are, without sound. */
        void join(StreamSession.Target target) { running().join(target, true); look(); }
        void change(String from, StreamSession.Target to) { running().change(from, to); look(); }
        void retry(StreamSession.Target target, boolean withSound) { running().retry(target, withSound); look(); }
        void retry(String id, boolean replace, boolean withSound) { running().retry(id, replace, withSound); look(); }
        boolean putBack() { boolean back = running().putBack(); look(); return back; }
        void remove(String id) { running().remove(id); look(); }
        void control(String action, long positionMs) { running().control(action, positionMs); look(); }
        void skip(long deltaMs) { running().skip(deltaMs); look(); }
        void volume(String id, String action, int level) { running().volume(id, action, level); look(); }
        void stop() { checkThread(); stopStream(); }
        private StreamSession running() {
            checkThread();
            if (session == null || stopping) throw new IllegalStateException("No stream is running");
            return session;
        }
        private void checkThread() {
            if (Looper.myLooper() != Looper.getMainLooper()) throw new IllegalStateException("Streams are controlled on the main thread");
        }
    }

    @Override public IBinder onBind(Intent intent) { return remote; }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? null : intent.getAction();
        if (ACTION_PLAY.equals(action)) play(intent);
        else if (session == null) stopSelf();   // a key on a notification that is already gone
        else if (ACTION_STOP.equals(action)) stopStream();
        else if (ACTION_BACK.equals(action)) skip(BACK_MS);
        else if (ACTION_FORWARD.equals(action)) skip(FORWARD_MS);
        else if (ACTION_PLAY_PAUSE.equals(action)) control(state.playing() ? "pause" : "play", 0);
        return START_NOT_STICKY;
    }

    private void play(Intent intent) {
        List<StreamSession.Target> targets = staged; staged = null;
        Uri video = intent.getData();
        if (video == null || stopping || (session == null && targets == null)) { if (session == null) stopSelf(); return; }
        String name = intent.getStringExtra(EXTRA_NAME);
        StreamSource source = new StreamSource(name, () -> new ContentSource(getContentResolver(), video),
            (cancelled, progress) -> MkvPreparation.prepare(this, video, size(video), cancelled, progress), getString(R.string.hb_stream_compatible));
        String key = StreamResume.key(name, intent.getLongExtra(EXTRA_SIZE, 0));
        boolean fromStart = intent.getBooleanExtra(EXTRA_FROM_START, false);
        if (session != null) {   // another video for the screens this stream already has
            remember(true);
            session.play(source, resumeFrom(key, fromStart)); allOverSince = 0; look(); return;
        }
        state = new StreamState(StreamState.Phase.STARTING, source.name, "", 0, 0, new ArrayList<>(), 0, 0, -1, 0, 0);
        startControls();
        Notification first = notification();
        if (android.os.Build.VERSION.SDK_INT >= 29) startForeground(NOTIFICATION, first, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC); else startForeground(NOTIFICATION, first);
        InetAddress mine = wifiAddress();
        if (mine == null) { finish(StreamState.Phase.FAILED, getString(R.string.hb_stream_wifi)); return; }
        begin(new StreamSession(this, source, mine, SystemClock::elapsedRealtime));
        session.startAt(resumeFrom(key, fromStart));
        for (StreamSession.Target target : targets) session.add(target);
        look();
    }

    /** Where this video starts: where it stopped the last time, unless it is to start over. From here on its place is remembered under {@code key}. */
    private long resumeFrom(String key, boolean fromStart) {
        if (resume == null) resume = new StreamResume(this);
        if (fromStart) resume.forget(key);
        resumeKey = key; resumeAt = resume.at(key); resumeReached = resumeAt == 0;
        return resumeAt;
    }

    /**
     * Keeps where the video is, so that it can pick up there after a stop, a lost connection or a closed app. Only what a screen that shows the
     * video says counts, and not while a jump is on its way. A resumed video is not remembered until a screen has got to where it was to start:
     * a screen that could not start there must not wipe the place out.
     */
    private void remember(boolean now) {
        if (resume == null || resumeKey.isEmpty() || !state.showing() || state.lengthMs <= 0 || state.targetMs >= 0) return;
        if (!resumeReached) { if (state.positionMs < resumeAt - RESUME_REACH_MS) return; resumeReached = true; }
        resume.note(resumeKey, state.positionMs, state.lengthMs, now);
    }

    /** Takes the session on: it is watched and held awake until it is over. */
    private void begin(StreamSession started) {
        session = started; stopping = false; allOverSince = 0; quietCheckAt = SystemClock.elapsedRealtime() + QUIET_CHECK_MS;
        holdLocks();
    }

    private long size(Uri video) throws IOException { try (StreamFileServer.Source file = new ContentSource(getContentResolver(), video)) { return file.size(); } }

    private void control(String action, long positionMs) { if (session != null && !stopping) { session.control(action, positionMs); look(); } }
    private void skip(long deltaMs) { if (session != null && !stopping) { session.skip(deltaMs); look(); } }

    private final Runnable tick = this::look;

    /** Looks at the stream, shows it, and ends it when every screen is done. Then looks again a little later. */
    private void look() {
        handler.removeCallbacks(tick);
        if (session == null) return;
        long now = SystemClock.elapsedRealtime();
        if (now >= quietCheckAt) { quietCheckAt = now + QUIET_CHECK_MS; session.dropQuietScreens(); }
        session.settleChange();
        state = StreamState.of(session, stopping, state);
        if (!stopping) remember(false);
        show();
        if (!stopping && session.allOver()) {
            StreamScreens.Status trouble = null;
            for (StreamScreens.Status s : state.screens) if (s.state != StreamScreens.State.ENDED && s.state != StreamScreens.State.TAKEN_OVER) trouble = s;
            if (trouble == null) { finish(StreamState.Phase.ENDED, ""); return; }
            // Something went wrong, and the page offers to try again. Not for ever: the phone is being kept awake.
            if (allOverSince == 0) allOverSince = now;
            else if (now - allOverSince >= StreamIdle.IDLE_STOP_MS) { finish(StreamState.Phase.FAILED, trouble.detail); return; }
        } else allOverSince = 0;
        handler.postDelayed(tick, state.targetMs >= 0 || session.changing() ? CLOSE_TICK_MS : TICK_MS);
    }

    /** Stops the video on every screen that still shows it, then ends. */
    private void stopStream() {
        if (session == null) { stopSelf(); return; }
        if (stopping) return;
        remember(true);
        stopping = true;
        StreamSession ending = session;
        Runnable timeout = () -> stopped(ending, true);
        handler.postDelayed(timeout, STOP_TIMEOUT_MS);
        ending.close(() -> handler.post(() -> { handler.removeCallbacks(timeout); stopped(ending, ending.stopUnconfirmed()); }));
        if (session == ending) look();
    }

    private void stopped(StreamSession ending, boolean unconfirmed) {
        if (session != ending) return;
        finish(unconfirmed ? StreamState.Phase.FAILED : StreamState.Phase.ENDED, unconfirmed ? getString(R.string.hb_stream_stop_unconfirmed) : "");
    }

    private void finish(StreamState.Phase how, String why) {
        state = state.over(how, why);
        release();
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
    }

    private void release() {
        handler.removeCallbacksAndMessages(null);
        StreamSession over = session; session = null; stopping = false;
        if (over != null) over.close();
        if (mediaSession != null) { mediaSession.setActive(false); mediaSession.release(); mediaSession = null; volumeKeys = null; }
        releaseLocks(); posted = "";
    }

    @Override public void onDestroy() {
        staged = null;
        boolean interrupted = session != null;
        if (interrupted && !stopping) remember(true);
        release();
        if (interrupted) state = state.over(StreamState.Phase.FAILED, getString(R.string.hb_stream_stop_unconfirmed));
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

    /** Android's media controls: the notification, the lock screen, a headset button and the volume keys call back into the same functions as the page. */
    private void startControls() {
        if (mediaSession != null) return;
        mediaSession = new MediaSession(this, "HomeboardStream");
        mediaSession.setCallback(new MediaSession.Callback() {
            @Override public void onPlay() { control("play", 0); }
            @Override public void onPause() { control("pause", 0); }
            @Override public void onStop() { stopStream(); }
            @Override public void onSeekTo(long positionMs) { control("seek", Math.max(0, positionMs)); }
            @Override public void onRewind() { skip(BACK_MS); }
            @Override public void onFastForward() { skip(FORWARD_MS); }
            @Override public void onCustomAction(String action, android.os.Bundle extras) {   // the media card's back, forward and stop keys
                if (ACTION_BACK.equals(action)) skip(BACK_MS); else if (ACTION_FORWARD.equals(action)) skip(FORWARD_MS); else if (ACTION_STOP.equals(action)) stopStream();
            }
        }, handler);
        mediaSession.setActive(true);
    }

    /** The state, for Android's media controls; the notification is posted again only when its words or keys change. */
    private void show() {
        if (mediaSession == null) return;
        mediaSession.setMetadata(new MediaMetadata.Builder()
            .putString(MediaMetadata.METADATA_KEY_TITLE, state.name)
            .putString(MediaMetadata.METADATA_KEY_ARTIST, where())
            .putLong(MediaMetadata.METADATA_KEY_DURATION, state.lengthMs > 0 ? state.lengthMs : -1).build());
        mediaSession.setPlaybackState(playbackState(state));
        showVolumeKeys();
        String look = words() + state.playing() + state.seekable() + stopping + state.name;
        if (!look.equals(posted)) { posted = look; getSystemService(NotificationManager.class).notify(NOTIFICATION, notification()); }
    }

    /** What the media card is told: the state, the position (the target while a jump is on its way), and the keys. */
    PlaybackState playbackState(StreamState now) {
        boolean jumping = now.targetMs >= 0;
        int shown = StreamTransport.state(now.showing(), now.playing(), jumping);
        PlaybackState.Builder playback = new PlaybackState.Builder().setActions(StreamTransport.keys(now.showing(), now.lengthMs))
            .setState(shown, StreamTransport.position(jumping, now.targetMs, now.positionMs), StreamTransport.speed(shown), SystemClock.elapsedRealtime());
        if (StreamTransport.skipKeys(now.showing(), now.lengthMs)) {
            playback.addCustomAction(ACTION_BACK, getString(R.string.hb_stream_vtr_back), R.drawable.ic_vtr_back);
            playback.addCustomAction(ACTION_FORWARD, getString(R.string.hb_stream_vtr_forward), R.drawable.ic_vtr_forward);
        }
        playback.addCustomAction(ACTION_STOP, getString(R.string.hb_stream_stop), R.drawable.ic_vtr_stop);
        return playback.build();
    }

    /** The phone's volume keys turn up or down every screen that has its sound on; with no such screen they are the phone's own again. */
    private void showVolumeKeys() {
        int level = -1;
        for (StreamScreens.Status s : state.screens) if (s.volumeAvailable && !s.volumeMuted) { level = s.volumeLevel; break; }
        if (level < 0) {
            if (volumeKeys != null) { volumeKeys = null; mediaSession.setPlaybackToLocal(new android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_MEDIA).build()); }
            return;
        }
        if (volumeKeys == null) {
            volumeKeys = new VolumeProvider(VolumeProvider.VOLUME_CONTROL_ABSOLUTE, 100, level) {
                @Override public void onAdjustVolume(int direction) { if (direction != 0) changeVolume(direction * VOLUME_STEP, -1); }
                @Override public void onSetVolumeTo(int volume) { changeVolume(0, volume); }
            };
            mediaSession.setPlaybackToRemote(volumeKeys);
        } else if (volumeKeys.getCurrentVolume() != level) volumeKeys.setCurrentVolume(level);
    }

    private void changeVolume(int step, int to) {
        if (session == null || stopping) return;
        for (StreamScreens.Status s : state.screens) if (s.volumeAvailable && !s.volumeMuted) {
            int from = s.volumePending && "set".equals(s.volumeAction) ? s.volumeTarget : s.volumeLevel;   // quick presses add up
            try { session.volume(s.id, "set", Math.max(1, Math.min(100, to >= 0 ? to : from + step))); } catch (RuntimeException gone) { /* that screen just left */ }
        }
        look();
    }

    /** "Streaming to Project Room", or "Streaming to Project Room and 1 more". */
    private String where() {
        StreamScreens.Status main = state.main();
        if (main == null) return getString(R.string.hb_stream_title);
        int others = Math.max(0, state.live() - 1);
        return others == 0 ? getString(R.string.hb_stream_to_tv, main.name) : getString(R.string.hb_stream_to_more, main.name, others);
    }

    private String words() {
        if (stopping) return getString(R.string.hb_stream_stopping);
        StreamScreens.Status main = state.main();
        if (state.showing() || main == null) return main == null ? getString(R.string.hb_stream_starting) : where();
        return main.state == StreamScreens.State.PREPARING ? (state.preparing != null ? preparing(this, state.preparing) : getString(R.string.hb_stream_preparing)) : main.state.over() ? getString(R.string.hb_stream_could_not_play) : getString(R.string.hb_stream_starting);
    }

    /** "Converting the Dolby audio to stereo · 37 % · about 3 min left", for the page and the notification. */
    static String preparing(android.content.Context context, StreamSource.Preparing now) {
        StringBuilder words = new StringBuilder(context.getString(now.converting ? R.string.hb_stream_converting : R.string.hb_stream_preparing_short));
        words.append(" · ").append(context.getString(R.string.hb_stream_percent, now.percent));
        if (now.leftMs >= 0 && now.percent < 100) words.append(" · ").append(context.getString(R.string.hb_stream_time_left, duration(context, now.leftMs)));
        return words.toString();
    }

    /** "under a minute", "3 min", "1 h 05 min": a time left, rounded up to the minute. */
    static String duration(android.content.Context context, long ms) {
        if (ms < 60_000) return context.getString(R.string.hb_stream_under_minute);
        long minutes = (ms + 59_999) / 60_000;
        return minutes < 60 ? context.getString(R.string.hb_stream_minutes, (int) minutes) : context.getString(R.string.hb_stream_hours_minutes, (int) (minutes / 60), (int) (minutes % 60));
    }

    private Notification.Action key(int icon, int title, String action, int code) {
        PendingIntent pending = PendingIntent.getService(this, code, new Intent(this, StreamService.class).setAction(action), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        return new Notification.Action.Builder(Icon.createWithResource(this, icon), getString(title), pending).build();
    }

    /**
     * A media-style notification over the media session: back 10 s, play or pause, forward 30 s, and stop (the first three show when it is
     * collapsed). It is private on the lock screen, with a public version that names only the screen, so the file name shows only where the
     * user's own lock-screen setting allows it; the channel's setting in system settings still decides whether it shows at all.
     */
    private Notification notification() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm.getNotificationChannel(CHANNEL) == null) {
            NotificationChannel channel = new NotificationChannel(CHANNEL, getString(R.string.hb_stream_channel), NotificationManager.IMPORTANCE_LOW);
            channel.setLockscreenVisibility(Notification.VISIBILITY_PRIVATE);   // the default; the user's own setting for the channel wins
            nm.createNotificationChannel(channel);
        }
        Intent open = new Intent(this, StreamActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent openIntent = PendingIntent.getActivity(this, 1, open, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification publicVersion = new Notification.Builder(this, CHANNEL).setSmallIcon(android.R.drawable.stat_sys_upload).setContentTitle(where()).build();
        Notification.Builder builder = new Notification.Builder(this, CHANNEL).setSmallIcon(android.R.drawable.stat_sys_upload).setContentTitle(state.name).setContentText(words())
            .setContentIntent(openIntent).setOngoing(true).setVisibility(Notification.VISIBILITY_PRIVATE).setPublicVersion(publicVersion);
        if (stopping) return builder.build();
        if (!state.showing()) return builder.addAction(key(R.drawable.ic_vtr_stop, R.string.hb_stream_stop, ACTION_STOP, 0)).build();
        boolean playing = state.playing(), seekable = state.seekable();
        Notification.MediaStyle style = new Notification.MediaStyle().setShowActionsInCompactView(seekable ? new int[]{0, 1, 2} : new int[]{0, 1});
        if (mediaSession != null) style.setMediaSession(mediaSession.getSessionToken());
        builder.setStyle(style);
        if (seekable) builder.addAction(key(R.drawable.ic_vtr_back, R.string.hb_stream_vtr_back, ACTION_BACK, 2));
        builder.addAction(key(playing ? R.drawable.ic_vtr_pause : R.drawable.ic_vtr_play, playing ? R.string.hb_stream_vtr_pause : R.string.hb_stream_vtr_play, ACTION_PLAY_PAUSE, 3));
        if (seekable) builder.addAction(key(R.drawable.ic_vtr_forward, R.string.hb_stream_vtr_forward, ACTION_FORWARD, 4));
        return builder.addAction(key(R.drawable.ic_vtr_stop, R.string.hb_stream_stop, ACTION_STOP, 0)).build();
    }

    /** A content URI as a positional file: reads with {@code pread}, so several reads at once do not disturb each other. */
    private static final class ContentSource implements StreamFileServer.Source {
        private final AssetFileDescriptor descriptor; private final FileChannel channel; private final String mime; private final long from;
        ContentSource(ContentResolver resolver, Uri uri) throws IOException {
            descriptor = resolver.openAssetFileDescriptor(uri, "r");   // some providers hand out a file that lies inside a larger one
            if (descriptor == null) throw new IOException("Cannot open the file");
            channel = new FileInputStream(descriptor.getFileDescriptor()).getChannel(); from = descriptor.getStartOffset();
            String type = resolver.getType(uri); mime = type == null || !type.startsWith("video/") && !type.startsWith("audio/") ? "video/mp4" : type;
        }
        @Override public long size() throws IOException { long length = descriptor.getLength(); return length >= 0 ? length : channel.size() - from; }
        @Override public String mime() { return mime; }
        @Override public int read(long position, byte[] buffer, int offset, int length) throws IOException {
            return StreamSource.readPart(channel, from, size(), position, buffer, offset, length);
        }
        @Override public void close() throws IOException { channel.close(); descriptor.close(); }
    }
}
