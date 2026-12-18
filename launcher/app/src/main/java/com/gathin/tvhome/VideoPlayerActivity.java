package com.gathin.tvhome;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.util.List;
import java.util.function.Function;

/**
 * Full-screen video player (docs/plans/2026-12-10-video-player.md). Opened by ACTION_VIEW on a video, audio or URL
 * (Open with Homeboard) and, later, by the Videos widget. D-pad first: with the controls hidden, left and right
 * seek, OK pauses; up or down shows the controls; Back hides them, then closes. The engine is behind
 * {@link VideoPlayback}, so the logic here runs in tests against a fake.
 */
public class VideoPlayerActivity extends Activity {
    /** Replaced by tests with a fake engine. */
    static Function<Context, VideoPlayback> engineFactory = VideoEngine::new;
    /** Cover art for the audio-only screen, and where it is loaded; tests replace both. */
    static java.util.function.BiFunction<Context, Uri, android.graphics.Bitmap> artLoader = VideoArt::load;
    static java.util.concurrent.Executor artExecutor = java.util.concurrent.Executors.newSingleThreadExecutor();
    /** Boolean intent extra: play from the beginning and ignore the saved place. VLC for Android uses the same name. Scripted
     *  checks pass it, because otherwise each run resumes wherever the previous one left (docs/plans/2026-12-11-player-closes-early.md). */
    static final String EXTRA_FROM_START = "from_start";
    static final String EXTRA_PLAYBACK_INSTANCE = "playback_instance";
    static final String EXTRA_RESERVED_PLAYBACK = "reserved_playback";
    /** A screen that joins a video other screens are playing: where it starts, and whether without sound. */
    static final String EXTRA_START_MS = "start_ms", EXTRA_MUTED = "muted";
    /** Logcat tag for the screen's open, end, error and close decisions, so a failed device job's log says why it closed. */
    static final String TAG = "HB_PLAYER";

    private static final long HIDE_MS = 4_000, PAUSE_NAME_MS = 5_000, SAVE_MS = 10_000, CHIP_MS = 5_000, TICK_MS = 2_000;
    /** Audio-only screen: look for a picture this long after playing starts; drift every minute; dim after 2 minutes idle. */
    static final long AUDIO_CHECK_MS = 1_000, DRIFT_MS = 60_000, DIM_AFTER_MS = 120_000;
    /** Panel width: 440 dp leaves more than half of Cast1's 960 dp picture visible while a value changes live. */
    static final int PANEL_DP = 440;
    private static final int BACKGROUND = 0xFF26323D, STROKE = 0xFF3B4B59, FOCUS = 0xFF7DB3EE, ACCENT = 0xFFE8A33D;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private VideoPlayback playback;
    private VideoStore store;
    private Uri uri;
    private String key, title;
    private long startMs, timeMs, lengthMs, lastSaveMs;
    private int demuxIndex;
    private boolean started, ended, errorShown, overlayVisible, panelShown, heavyNoted, silentNoted, resumeOnGain;
    private FrameLayout root;
    /** The big ▶▶ / ◀◀ mark shown when the video skips, from the remote or from the phone. */
    private SkipMark skipMark;
    /** A pause the phone asked for: the picture is left alone (a small corner mark), because the person is looking at the phone. A pause from the remote opens the overlay. */
    private boolean pausedFromPhone;
    private android.widget.ImageView pauseBadge;
    private TextView pauseTitle;
    private View video;
    private LinearLayout top, bottom, chip, banner, error, panel;
    private ScrollView panelScroll;
    private TextView titleView, elapsed, remaining, opening, bannerText, errorTitle, errorBody;
    private SeekView seek;
    private Button playPause, bannerAction;
    private ButtonRow buttons;
    private TextView focusLabel;
    private View panelOpener;   // the button that opened the panel, focused again when it closes
    /** Which content the side panel shows. */
    private enum PanelKind { TRACKS, MORE, CHAPTERS }
    private PanelKind panelKind;
    private LinearLayout badges;
    private View resetRow;
    /** Playback speed lasts the session: kept across videos opened in this player, back to 1 when it closes (Will, 2026-12-11). */
    private float rate = 1f;
    /** The open video's own picture size and audio delay, from VideoStore; saved when the panel closes. */
    private VideoStore.Settings settings = VideoStore.Settings.NORMAL;
    private boolean settingsDirty;
    /** A notice (No sound, heavy file) that a panel is covering, shown again when the panel closes. */
    private boolean bannerHeld;
    /** When the resume chip's five seconds end, so a panel that covered it can give it back only while it is current. */
    private long chipUntil;
    /** The open file's chapters; empty unless it has two or more. */
    private List<VideoPlayback.Chapter> chapters = List.of();
    private TextView chapterView;
    private boolean audioOnly;
    private FrameLayout audioScreen;
    private LinearLayout audioContent;
    private android.widget.ImageView art;
    private TextView artTile, audioTitle, audioArtist, audioAlbum, audioLine, audioElapsed, audioRemaining;
    private SeekView audioSeek;
    private long lastKeyAt;
    private int driftStep;
    private int lastAudibleVolume = 100;
    /** Opened without sound from the phone, until the phone turns it on; and opened at the place the other screens are. */
    private boolean openMuted, joined;
    private final Runnable checkAudio = this::checkAudioOnly, drift = this::driftAndDim;
    private AudioManager audio;
    private AudioFocusRequest focusRequest;
    private final Runnable hide = () -> { if (playback != null && playback.isPlaying()) hideOverlay(); }, hideChip = () -> chip.setVisibility(View.GONE), tick = this::sample;
    private final Runnable hidePauseTitle = () -> { if (pauseTitle != null) pauseTitle.animate().alpha(0f).setDuration(250).withEndAction(() -> pauseTitle.setVisibility(View.GONE)).start(); };
    private final Runnable hidePausedControls = () -> { if (playback != null && !playback.isPlaying() && !panelShown && banner.getVisibility() != View.VISIBLE) hideOverlay(); };

    @Override protected void onCreate(Bundle saved) {
        // Diagnostic extras (docs/diagnostics, first on-device test): "plain" uses the default theme instead of the manifest's
        // full-screen one, "bare" builds no controls, "late" opens the file after the first layout.
        if (getIntent().getBooleanExtra("plain", false)) setTheme(android.R.style.Theme_DeviceDefault_NoActionBar);
        super.onCreate(saved);
        if (!claimReservedIntent(getIntent())) { finish(); return; }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        uri = getIntent().getData();
        if (uri == null) { finish(); return; }
        VideoEngine.hardwareDecoding = !getIntent().getBooleanExtra("software", false);   // diagnostic, per launch
        VideoEngine.subtitleSurface = getIntent().getBooleanExtra("sub", false);
        String opts = getIntent().getStringExtra("opts");
        VideoEngine.extraOptions = opts == null || opts.isEmpty() ? java.util.List.of() : java.util.List.of(opts.split(","));
        store = new VideoStore(this);
        setSource(uri, getIntent().getBooleanExtra(EXTRA_FROM_START, false)); joinFrom(getIntent());
        audio = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        build();
        playback = engineFactory.apply(this);
        video = playback.view(this);
        root.addView(video, 0, new FrameLayout.LayoutParams(-1, -1));
        if (getIntent().getBooleanExtra("bare", false)) {
            for (int i = root.getChildCount() - 1; i >= 0; i--) if (root.getChildAt(i) != video) root.removeViewAt(i);
        }
        playback.setListener(events);
        attachNowPlaying(getIntent());
        if (getIntent().getBooleanExtra("late", false)) video.post(() -> { if (playback != null) open(null); });
        else open(null);
    }

    /** Opens the current source at {@link #startMs}, forcing {@code demux} when not null. */
    private void open(String demux) {
        Log.i(TAG, "open " + uri + " start=" + startMs + " demux=" + demux);
        keepQuiet();   // before the first sample: a screen that joins must not make a sound
        playback.open(uri, startMs, demux);
    }

    private void joinFrom(Intent intent) {
        joined = intent.hasExtra(EXTRA_START_MS);
        if (joined) startMs = Math.max(0, intent.getLongExtra(EXTRA_START_MS, 0));
        openMuted = intent.getBooleanExtra(EXTRA_MUTED, false);
    }

    /** Puts the player's own volume where this video wants it: at nothing when it was opened muted, and back up when the one before it was. */
    private void keepQuiet() {
        int now = playback.volume();
        if (openMuted) { if (now > 0) lastAudibleVolume = Math.min(100, now); if (now != 0) Log.i(TAG, "muted set=" + playback.setVolume(0) + " was=" + now + " is=" + playback.volume()); }
        else if (now == 0) playback.setVolume(lastAudibleVolume);
    }

    /** Closes the screen, logging why. */
    private void close(String why) {
        Log.i(TAG, "close: " + why + " at=" + timeMs + " length=" + lengthMs);
        finish();
    }

    /**
     * Points the screen at {@code next}: its place, its name, and a clean slate for the per-video state. {@code fromStart}
     * ignores the saved place.
     */
    private void setSource(Uri next, boolean fromStart) {
        dismissPauseTitle();
        uri = next;
        key = uri.toString();
        title = VideoText.displayName(this, uri);
        startMs = fromStart ? 0 : store.start(key, 0);
        settings = store.settings(key);
        settingsDirty = false;
        chapters = List.of();
        if (audioScreen != null) leaveAudioOnly();
        started = ended = errorShown = heavyNoted = silentNoted = false;
        demuxIndex = 0;
        timeMs = lengthMs = lastSaveMs = 0;
    }

    private static boolean hasDiagnosticExtras(Intent intent) {
        for (String extra : new String[] {"software", "sub", "opts", "bare", "plain", "late"}) if (intent.hasExtra(extra)) return true;
        return false;
    }

    /**
     * A second video opened while the player is up replaces the first (the manifest's singleTask would otherwise hand it to
     * this instance and drop it). The old video's place is kept; diagnostic switches need a fresh surface, so they recreate.
     */
    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (intent.getData() == null) return;
        if (!claimReservedIntent(intent)) return;
        setIntent(intent);
        attachNowPlaying(intent);
        if (hasDiagnosticExtras(intent)) { recreate(); return; }
        saveNow();
        saveSettings();
        handler.removeCallbacks(tick);
        setSource(intent.getData(), intent.getBooleanExtra(EXTRA_FROM_START, false)); joinFrom(intent);
        titleView.setText(title);
        updateBadges();
        seek.setMarks(chapters, 0);
        error.setVisibility(View.GONE);
        chip.setVisibility(View.GONE);
        banner.setVisibility(View.GONE);
        opening.setVisibility(View.VISIBLE);
        updateSeek();
        open(null);
    }

    private void attachNowPlaying(Intent intent) {
        String id = intent.getStringExtra(EXTRA_PLAYBACK_INSTANCE);
        NowPlaying.attach(nowPlaying, id == null || id.isEmpty() ? java.util.UUID.randomUUID().toString() : id);
    }

    private boolean claimReservedIntent(Intent intent) {
        if (!intent.getBooleanExtra(EXTRA_RESERVED_PLAYBACK, false)) return true;
        if (!NowPlaying.claimReservation(intent.getStringExtra(EXTRA_PLAYBACK_INSTANCE))) return false;
        intent.removeExtra(EXTRA_RESERVED_PLAYBACK);
        return true;
    }

    // ---- engine events -------------------------------------------------------------------------------------

    private final VideoPlayback.Listener events = new VideoPlayback.Listener() {
        @Override public void onPlaying() {
            ended = false;
            updatePlayButton();
            showPauseBadge(false);
            if (!started) {
                started = true;
                if (openMuted) keepQuiet();   // the sound output exists only now on some devices
                applySettings();
                loadChapters();
                handler.postDelayed(checkAudio, AUDIO_CHECK_MS);   // a picture can arrive a moment after the sound
                opening.setVisibility(View.GONE);
                if (!overlayVisible && !audioOnly) showPauseTitle();
                requestAudioFocus();
                if (startMs > 0 && !joined) showChip();
                handler.postDelayed(tick, TICK_MS);
            }
            scheduleHide();
        }
        @Override public void onPaused() {
            updatePlayButton();
            if (pausedFromPhone) {
                pausedFromPhone = false; showPauseBadge(true);
                if (!overlayVisible && !audioOnly) showPauseTitle();
            } else showOverlay(false);
            if (overlayVisible && !panelShown) { handler.removeCallbacks(hidePausedControls); handler.postDelayed(hidePausedControls, PAUSE_NAME_MS); }
            saveNow();
        }
        @Override public void onTime(long ms) {
            timeMs = ms;
            if (skipMark != null) skipMark.position(ms, playback != null && playback.isPlaying());
            updateSeek();
            if (ms - lastSaveMs >= SAVE_MS) saveNow();
        }
        @Override public void onLength(long ms) { lengthMs = ms; loadChapters(); updateSeek(); }
        @Override public void onEnded() {
            VideoEngine.Health h = playback.health();
            boolean output = producedOutput(h);
            Log.i(TAG, "ended at=" + timeMs + " length=" + lengthMs + " start=" + startMs + " demuxRetries=" + demuxIndex
                    + " output=" + output + " " + h);
            if (output) { store.forget(key); close("end of media"); return; }
            // Ended at once with nothing played: libvlc may only have failed to recognise the start of the file.
            if (demuxIndex < VideoEngine.RETRY_DEMUXERS.size()) {
                open(VideoEngine.RETRY_DEMUXERS.get(demuxIndex++));
                return;
            }
            showNothingPlayable();
        }
        @Override public void onError() { Log.i(TAG, "error at=" + timeMs); showNothingPlayable(); }
        @Override public void onTracksChanged() { checkAudioOnly(); }
    };

    /**
     * True once the engine has decoded anything at all. A clock that moved counts as well, but only with the file's own
     * demuxer: on Cast1 a forced "ps" ran the clock of a TS with a junk prefix to 1.8 s while decoding nothing, and the
     * screen then closed as if the file had played (docs/testing/2026-12-10-video-player.md, "Cast1 coverage gaps").
     */
    private boolean producedOutput(VideoEngine.Health h) {
        boolean decoded = h.displayed() > 0 || h.decodedVideo() > 0 || h.playedAudio() > 0 || h.decodedAudio() > 0;
        return decoded || (demuxIndex == 0 && timeMs >= 500);
    }

    /** Notices that rest on measured numbers: sampled, because libvlc's statistics have no events. */
    private void sample() {
        if (errorShown || isFinishing()) return;
        VideoEngine.Health h = playback.health();
        if (audioOnly) fillAudioMeta();   // tags can arrive after playback starts
        if (!heavyNoted && h.heavy()) { heavyNoted = true; showBanner(getString(R.string.hb_video_heavy), null); }
        if (!silentNoted && timeMs > 3_000 && h.playedAudio() == 0 && realAudioTracks() > 0) {
            silentNoted = true;
            showBanner(getString(R.string.hb_video_silent), getString(R.string.hb_video_choose_audio));
        }
        handler.postDelayed(tick, TICK_MS);
    }

    private int realAudioTracks() {
        int n = 0;
        for (VideoEngine.Track t : playback.audioTracks()) if (t.id() >= 0) n++;
        return n;
    }

    // ---- keys ----------------------------------------------------------------------------------------------

    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        int code = e.getKeyCode();
        boolean down = e.getAction() == KeyEvent.ACTION_DOWN;
        if (down) noteKey();
        if (errorShown) {
            if (code == KeyEvent.KEYCODE_BACK) { if (down) close("Back on the nothing-playable screen"); return true; }
            return super.dispatchKeyEvent(e);
        }
        if (panelShown) {
            if (code == KeyEvent.KEYCODE_BACK) {
                if (down) { if (panelKind == PanelKind.CHAPTERS) openMore(true); else closePanel(); }   // the list is one level below More
                return true;
            }
            if (focused() instanceof ValueRow row && (code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DPAD_RIGHT)) {
                if (down) row.step(code == KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : -1, e.getRepeatCount());
                return true;
            }
            if (focusDirection(code) != 0) { if (down) moveFocus(focusDirection(code)); return true; }
            return super.dispatchKeyEvent(e);   // OK presses the focused option
        }
        if (code == KeyEvent.KEYCODE_BACK) {
            if (down) { if (overlayVisible) hideOverlay(); else close("Back"); }
            return true;
        }
        if (code == KeyEvent.KEYCODE_MEDIA_PLAY) { if (down) playback.play(); return true; }
        if (code == KeyEvent.KEYCODE_MEDIA_PAUSE) { if (down) playback.pause(); return true; }
        // Left, right and OK seek and toggle unless a button holds focus, where they move between buttons and press
        // one. Deciding by "a button has focus", not "the seek bar has focus", keeps seeking the default when focus
        // is unset or still settling after the controls appear.
        boolean onButton = overlayVisible && focused() instanceof Button;
        boolean free = !onButton;
        // Focus moves here, not through Android: the first navigation key that reaches the system while the window is
        // still in touch mode is swallowed just to leave it, which on Cast1 made the first Down do nothing.
        if (onButton && focusDirection(code) != 0) { if (down) moveFocus(focusDirection(code)); return true; }
        if (overlayVisible && !onButton && code == KeyEvent.KEYCODE_DPAD_DOWN) { if (down) { playPause.requestFocus(); scheduleHide(); } return true; }
        if (overlayVisible && !onButton && code == KeyEvent.KEYCODE_DPAD_UP) { if (down) scheduleHide(); return true; }
        int direction = VideoKeys.seekDirection(code);
        if (direction != 0 && (free || code == KeyEvent.KEYCODE_MEDIA_FAST_FORWARD || code == KeyEvent.KEYCODE_MEDIA_REWIND)) {
            if (down) { seekBy(direction * VideoKeys.seekStepMs(e.getRepeatCount())); showOverlay(true); }
            return true;
        }
        if (VideoKeys.toggles(code) && (free || code == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)) {
            if (down && e.getRepeatCount() == 0) { showOverlay(true); togglePlayback(); }
            return true;
        }
        if ((code == KeyEvent.KEYCODE_DPAD_UP || code == KeyEvent.KEYCODE_DPAD_DOWN) && !overlayVisible) {
            if (down) showOverlay(true);
            return true;
        }
        if (down) scheduleHide();
        return super.dispatchKeyEvent(e);
    }

    /** The focused view. Same as getCurrentFocus() on a device; read from the window so host tests see it too (Robolectric
     *  replaces Activity.getCurrentFocus with a field of its own, so the button-row logic never saw a focused button). */
    private View focused() { return getWindow().getDecorView().findFocus(); }

    /** The View focus direction for a D-pad key, or 0. */
    private static int focusDirection(int keyCode) {
        return switch (keyCode) {
            case KeyEvent.KEYCODE_DPAD_UP -> View.FOCUS_UP;
            case KeyEvent.KEYCODE_DPAD_DOWN -> View.FOCUS_DOWN;
            case KeyEvent.KEYCODE_DPAD_LEFT -> View.FOCUS_LEFT;
            case KeyEvent.KEYCODE_DPAD_RIGHT -> View.FOCUS_RIGHT;
            default -> 0;
        };
    }

    /** Moves focus one step. Up from the button row goes back to the seek bar. */
    private void moveFocus(int direction) {
        View current = focused();
        View next = current == null ? null : current.focusSearch(direction);
        if (next != null && next != current && next.isFocusable()) next.requestFocus(direction);
        else if (direction == View.FOCUS_UP && current instanceof Button && !panelShown) seek.requestFocus();
        else if (current == null && panelShown && panel.getChildCount() > 0) {
            for (int i = 0; i < panel.getChildCount(); i++) if (panel.getChildAt(i).isFocusable()) { panel.getChildAt(i).requestFocus(); break; }
        }
        scheduleHide();
    }

    private void togglePlayback() { if (playback.isPlaying()) playback.pause(); else playback.play(); }

    private void seekBy(long deltaMs) {
        if (!playback.seekable()) return;
        jumpTo(skipMark != null ? skipMark.relativeTarget(timeMs, deltaMs) : timeMs + deltaMs);
    }

    private void jumpTo(long requested) {
        if (playback == null || !playback.seekable()) return;
        long target = lengthMs > 0 ? Math.max(0, Math.min(requested, Math.max(0, lengthMs - 1_000))) : Math.max(0, requested);
        if (skipMark != null) skipMark.jump(timeMs, target, lengthMs, playback.isPlaying());
        playback.seekTo(target);
    }

    SkipMark skipMark() { return skipMark; }

    private void showPauseBadge(boolean shown) {
        boolean wasShown = pauseBadgeShown();
        if (pauseBadge != null) pauseBadge.setVisibility(shown ? View.VISIBLE : View.GONE);
        if (!shown) { if (wasShown) dismissPauseTitle(); handler.removeCallbacks(hidePausedControls); }
    }
    private void showPauseTitle() {
        if (pauseTitle == null || title == null || title.isBlank()) return;
        pauseTitle.animate().cancel(); pauseTitle.setAlpha(1f); pauseTitle.setText(title); pauseTitle.setVisibility(View.VISIBLE);
        handler.removeCallbacks(hidePauseTitle); handler.postDelayed(hidePauseTitle, PAUSE_NAME_MS);
    }
    private void dismissPauseTitle() { handler.removeCallbacks(hidePauseTitle); if (pauseTitle != null) { pauseTitle.animate().cancel(); pauseTitle.setVisibility(View.GONE); } }
    boolean overlayShown() { return overlayVisible; }
    boolean pauseBadgeShown() { return pauseBadge != null && pauseBadge.getVisibility() == View.VISIBLE; }

    // ---- overlay, notices, panel ---------------------------------------------------------------------------

    private void showOverlay(boolean focusSeek) {
        if (errorShown) return;
        handler.removeCallbacks(hidePausedControls); dismissPauseTitle();
        overlayVisible = true;
        top.setVisibility(View.VISIBLE);
        bottom.setVisibility(panelShown ? View.GONE : View.VISIBLE);   // a pause or a notice must not bring buttons back under a panel
        if (focusSeek && !panelShown) seek.requestFocus();
        scheduleHide();
    }

    /** Hides the controls now. The automatic hide only calls this while playing; Back always may. */
    private void hideOverlay() {
        handler.removeCallbacks(hide); handler.removeCallbacks(hidePausedControls);
        overlayVisible = false;
        top.setVisibility(View.GONE);
        bottom.setVisibility(View.GONE);
        banner.setVisibility(View.GONE);
        focusLabel.setVisibility(View.GONE);
    }

    private void scheduleHide() {
        handler.removeCallbacks(hide); handler.removeCallbacks(hidePausedControls);
        if (overlayVisible && !panelShown && playback != null && playback.isPlaying()) handler.postDelayed(hide, HIDE_MS);
    }

    private void updatePlayButton() {
        boolean playing = playback != null && playback.isPlaying();
        playPause.setText(playing ? "⏸" : "▶");
        playPause.setContentDescription(getString(playing ? R.string.hb_video_pause : R.string.hb_video_play));
        if (playPause.isFocused()) showFocusLabel(playPause);
    }

    private void updateSeek() {
        seek.set(lengthMs > 0 ? timeMs / (float) lengthMs : 0f);
        elapsed.setText(VideoText.time(timeMs));
        chapterView.setText(chapters.isEmpty() ? "" : chapterLabel(VideoText.chapterAt(chapters, timeMs)));
        if (audioOnly) {
            audioSeek.set(lengthMs > 0 ? timeMs / (float) lengthMs : 0f);
            audioElapsed.setText(VideoText.time(timeMs));
            audioRemaining.setText(lengthMs > 0 ? "−" + VideoText.time(lengthMs - timeMs) : "");
        }
        remaining.setText(lengthMs > 0 ? "−" + VideoText.time(lengthMs - timeMs) : "");
    }

    private void showChip() {
        chip.setVisibility(View.VISIBLE);
        ((TextView) chip.getChildAt(0)).setText(getString(R.string.hb_video_resumed, VideoText.time(startMs)));
        chipUntil = android.os.SystemClock.uptimeMillis() + CHIP_MS;
        handler.postDelayed(hideChip, CHIP_MS);
    }

    private void showBanner(String text, String action) {
        bannerText.setText(text);
        bannerAction.setVisibility(action == null ? View.GONE : View.VISIBLE);
        if (action != null) bannerAction.setText(action);
        if (panelShown) { bannerHeld = true; return; }   // shown when the panel closes
        banner.setVisibility(View.VISIBLE);
        showOverlay(false);
    }

    private void showNothingPlayable() {
        if (errorShown) return;
        errorShown = true;
        handler.removeCallbacksAndMessages(null);
        top.setVisibility(View.GONE);
        bottom.setVisibility(View.GONE);
        banner.setVisibility(View.GONE);
        chip.setVisibility(View.GONE);
        opening.setVisibility(View.GONE);
        Log.i(TAG, "nothing playable: " + uri);
        errorTitle.setText(R.string.hb_video_nothing_title);
        errorBody.setText(getString(R.string.hb_video_nothing_body, title));
        error.setVisibility(View.VISIBLE);
        error.getChildAt(error.getChildCount() - 1).requestFocus();
    }

    private void openPanel() {
        rememberOpener();
        panelKind = PanelKind.TRACKS;
        panel.removeAllViews();
        panel.addView(heading(R.string.hb_video_audio));
        int selected = playback.audioTrack();
        for (VideoEngine.Track t : playback.audioTracks())
            panel.addView(option(t.name(), t.id() == selected, () -> { playback.setAudioTrack(t.id()); closePanel(); }));
        panel.addView(heading(R.string.hb_video_subtitles));
        if (playback.subtitlesAvailable()) {
            int spu = playback.subtitleTrack();
            for (VideoEngine.Track t : playback.subtitleTracks())
                panel.addView(option(t.id() < 0 ? getString(R.string.hb_video_subtitles_off) : t.name(), t.id() == spu,
                        () -> { playback.setSubtitleTrack(t.id()); closePanel(); }));
            panel.addView(option(getString(R.string.hb_video_add_subtitle), false, this::pickSubtitle));
        } else {
            // Cast1 draws no subtitle text in any libvlc variant (docs/testing/2026-12-10-video-player.md), so say so rather than offer a choice that does nothing.
            TextView note = text(getString(R.string.hb_video_subtitles_unavailable), 20);
            note.setTextColor(0xFFAAB7C4);
            note.setPadding(dp(14), dp(8), dp(14), dp(8));
            panel.addView(note);
        }
        View first = null, selectedOption = null;   // focus the chosen track when there is one, so OK does not change it by accident
        for (int i = 0; i < panel.getChildCount(); i++) {
            View child = panel.getChildAt(i);
            if (!child.isFocusable()) continue;
            if (first == null) first = child;
            if (child instanceof TextView t && t.getText().toString().startsWith("✓")) { selectedOption = child; break; }
        }
        showPanel(selectedOption != null ? selectedOption : first);
    }

    /**
     * Shows the side panel and focuses {@code focus}. The bottom controls hide and the top bar ends where the panel starts,
     * so the picture behind shows each change and the badges stay readable (plan, "The More panel").
     */
    private void showPanel(View focus) {
        if (!panelShown) {
            // Notices step aside while a panel is open: their buttons stay focusable behind it, and on Cast1 (build 0.1.269) Down
            // from Speed went to the No sound banner's Choose audio button, which the panel hides, so Right changed nothing.
            if (banner.getVisibility() == View.VISIBLE) bannerHeld = true;
            banner.setVisibility(View.GONE);
            chip.setVisibility(View.GONE);
        }
        panelShown = true;
        handler.removeCallbacks(hide);
        bottom.setVisibility(View.GONE);
        focusLabel.setVisibility(View.GONE);
        ((FrameLayout.LayoutParams) top.getLayoutParams()).rightMargin = dp(PANEL_DP);
        top.requestLayout();
        panelScroll.setVisibility(View.VISIBLE);
        if (focus != null) focus.requestFocus();
    }

    private void closePanel() {
        panelShown = false;
        panelKind = null;
        panelScroll.setVisibility(View.GONE);
        ((FrameLayout.LayoutParams) top.getLayoutParams()).rightMargin = 0;
        top.requestLayout();
        saveSettings();
        View opener = panelOpener;
        panelOpener = null;
        showOverlay(false);
        if (bannerHeld) { bannerHeld = false; banner.setVisibility(View.VISIBLE); }
        if (android.os.SystemClock.uptimeMillis() < chipUntil) chip.setVisibility(View.VISIBLE);
        if (opener != null && opener.isShown()) opener.requestFocus();   // so the same button reopens it with one OK
        else seek.requestFocus();
    }

    // ---- More panel: speed, picture size, audio delay (docs/plans/2026-12-11-video-vlc-parity-extras.md) ----------

    private void openMore() { openMore(false); }

    /** Opens More; {@code focusChapters} puts focus on the Chapters row, as when coming back from the chapter list. */
    private void openMore(boolean focusChapters) {
        rememberOpener();
        panelKind = PanelKind.MORE;
        panel.removeAllViews();
        View chapterRow = null;
        if (!chapters.isEmpty()) {
            int current = VideoText.chapterAt(chapters, timeMs);
            String name = chapters.get(current).name();
            String value = getString(R.string.hb_video_item_of, current + 1, chapters.size()) + (name.isEmpty() ? "" : " · " + name) + "  ›";
            chapterRow = linkRow(getString(R.string.hb_video_chapters), value, this::openChapters);
            panel.addView(chapterRow);
        }
        panel.addView(heading(R.string.hb_video_group_playback));
        ValueRow speed = new ValueRow(getString(R.string.hb_video_speed), new ValueRow.Stepper() {
            @Override public void step(int direction, int repeat) {
                if (repeat > 0) return;   // a preset moves one step per press
                rate = VideoSteps.stepSpeed(rate, direction);
                playback.setRate(rate);
            }
            @Override public String value() { return rate == 1f ? getString(R.string.hb_video_speed_normal) : VideoSteps.speedText(rate); }
            @Override public boolean atEnd(int direction) { return VideoSteps.speedAtEnd(rate, direction); }
        });
        panel.addView(speed);
        panel.addView(heading(R.string.hb_video_group_this_video));
        if (playback.hasVideo()) panel.addView(new ValueRow(getString(R.string.hb_video_picture), new ValueRow.Stepper() {
            @Override public void step(int direction, int repeat) {
                if (repeat > 0) return;
                changeSettings(new VideoStore.Settings(VideoSteps.stepPicture(settings.picture(), direction), settings.audioDelayMs()));
                playback.setPicture(settings.picture());
            }
            @Override public String value() { return settings.picture().label(VideoPlayerActivity.this); }
            @Override public boolean atEnd(int direction) { return VideoSteps.pictureAtEnd(settings.picture(), direction); }
        }));
        if (realAudioTracks() > 0) panel.addView(new ValueRow(getString(R.string.hb_video_audio_delay), new ValueRow.Stepper() {
            @Override public void step(int direction, int repeat) {
                changeSettings(new VideoStore.Settings(settings.picture(), VideoSteps.stepDelay(settings.audioDelayMs(), direction, repeat)));
                playback.setAudioDelayMs(settings.audioDelayMs());
            }
            @Override public String value() { return VideoSteps.delayText(settings.audioDelayMs()); }
            @Override public String sub() {
                long ms = settings.audioDelayMs();
                return ms == 0 ? null : getString(ms > 0 ? R.string.hb_video_sound_later : R.string.hb_video_sound_earlier);
            }
            @Override public boolean atEnd(int direction) { return VideoSteps.delayAtEnd(settings.audioDelayMs(), direction); }
        }));
        TextView reset = option(getString(R.string.hb_video_reset), false, this::resetToNormal);
        reset.setTextColor(0xFFF3C66B);
        resetRow = reset;
        panel.addView(reset);
        refreshMore();
        showPanel(focusChapters && chapterRow != null ? chapterRow : speed);
    }

    // ---- audio-only screen (docs/plans/2026-12-11-video-vlc-parity-extras.md, "Audio-only files") -------------------

    /** Shows the audio-only screen when the file has sound and no picture, and hides it if a picture turns up. */
    private void checkAudioOnly() {
        if (errorShown || playback == null) return;
        boolean next = !playback.hasVideo() && realAudioTracks() > 0;
        if (next == audioOnly) { if (audioOnly) fillAudioMeta(); return; }
        if (next) enterAudioOnly(); else leaveAudioOnly();
    }

    private void enterAudioOnly() {
        audioOnly = true;
        Log.i(TAG, "audio only: " + uri);
        audioScreen.setVisibility(View.VISIBLE);
        fillAudioMeta();
        updateSeek();
        loadArt();
        lastKeyAt = android.os.SystemClock.uptimeMillis();
        driftStep = 0;
        handler.removeCallbacks(drift);
        handler.postDelayed(drift, DRIFT_MS);
    }

    private void leaveAudioOnly() {
        audioOnly = false;
        handler.removeCallbacks(drift);
        handler.removeCallbacks(checkAudio);
        audioScreen.setVisibility(View.GONE);
        audioContent.setAlpha(1f);
        audioContent.setTranslationX(0);
        audioContent.setTranslationY(0);
    }

    private void fillAudioMeta() {
        VideoPlayback.Meta meta = playback.meta();
        audioTitle.setText(VideoText.audioTitle(meta.title(), title));
        audioArtist.setText(meta.artist() == null || meta.artist().isBlank() ? getString(R.string.hb_video_unknown_artist) : meta.artist().trim());
        boolean album = meta.album() != null && !meta.album().isBlank();
        audioAlbum.setText(album ? meta.album().trim() : "");
        audioAlbum.setVisibility(album ? View.VISIBLE : View.GONE);
        String line = VideoText.audioLine(this, meta);
        audioLine.setText(line);
        audioLine.setVisibility(line.isEmpty() ? View.GONE : View.VISIBLE);
    }

    /** Starts with a tile coloured from the name, then swaps in the file's cover art if there is any. */
    private void loadArt() {
        String name = title == null ? "" : title;
        float hue = (name.hashCode() & 0x7fffffff) % 360;
        artTile.setBackground(rounded(Color.HSVToColor(new float[] {hue, 0.45f, 0.55f}), 0x00000000, 0));
        artTile.setVisibility(View.VISIBLE);
        art.setVisibility(View.GONE);
        Uri source = uri;
        Context app = getApplicationContext();
        artExecutor.execute(() -> {
            android.graphics.Bitmap picture = artLoader.apply(app, source);
            if (picture != null) handler.post(() -> {
                if (!audioOnly || !source.equals(uri)) return;   // the screen moved on
                art.setImageBitmap(picture);
                art.setVisibility(View.VISIBLE);
                artTile.setVisibility(View.GONE);
            });
        });
    }

    /** Any key brings a dimmed audio screen back. */
    private void noteKey() {
        lastKeyAt = android.os.SystemClock.uptimeMillis();
        if (audioContent != null && audioContent.getAlpha() < 1f) audioContent.setAlpha(1f);
    }

    /** Moves the audio screen a little each minute and dims it after 2 minutes without a key: the screensaver is held off
     *  during playback, and a still layout would mark the panel (Will, 2026-12-11: drift and dim now). */
    private void driftAndDim() {
        if (!audioOnly) return;
        int[][] offsets = {{0, 0}, {12, -8}, {-10, 10}, {8, 12}, {-12, -6}};
        int[] o = offsets[++driftStep % offsets.length];
        audioContent.setTranslationX(dp(o[0]));
        audioContent.setTranslationY(dp(o[1]));
        if (android.os.SystemClock.uptimeMillis() - lastKeyAt >= DIM_AFTER_MS) audioContent.setAlpha(0.35f);
        handler.postDelayed(drift, DRIFT_MS);
    }

    // ---- chapters ----------------------------------------------------------------------------------------------

    /** Reads the chapters once the engine knows them; one chapter is the same as none. */
    private void loadChapters() {
        List<VideoPlayback.Chapter> found = playback.chapters();
        chapters = found.size() >= 2 ? found : List.of();
        seek.setMarks(chapters, lengthMs);
    }

    /** "Chapter 3 · The heist", or "Chapter 3" when it has no name. */
    private String chapterLabel(int index) {
        String name = chapters.get(index).name();
        return name.isEmpty() ? getString(R.string.hb_video_chapter_n, index + 1) : getString(R.string.hb_video_chapter_named, index + 1, name);
    }

    /** The chapter list, one level below More: OK jumps there and closes the panel; Back returns to More. */
    private void openChapters() {
        panelKind = PanelKind.CHAPTERS;
        panel.removeAllViews();
        TextView header = text("‹  " + getString(R.string.hb_video_chapters), 22);
        header.setPadding(dp(14), 0, 0, dp(8));
        panel.addView(header);
        int current = VideoText.chapterAt(chapters, timeMs);
        View focus = null;
        for (int i = 0; i < chapters.size(); i++) {
            int index = i;
            VideoPlayback.Chapter c = chapters.get(i);
            String name = c.name().isEmpty() ? getString(R.string.hb_video_chapter_n, i + 1) : c.name();
            TextView row = option((i + 1) + "   " + name + "   " + VideoText.time(c.startMs()), i == current,
                    () -> { playback.setChapter(index); closePanel(); });
            row.setSingleLine(true);
            row.setEllipsize(android.text.TextUtils.TruncateAt.END);
            panel.addView(row);
            if (i == current) focus = row;
        }
        showPanel(focus);
    }

    /** A More row that opens something with OK: label on the left, a short summary on the right. */
    private View linkRow(String label, String value, Runnable action) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setFocusable(true);
        row.setFocusableInTouchMode(true);
        row.setClickable(true);
        row.setBackground(focusable());
        row.setPadding(dp(14), dp(12), dp(14), dp(12));
        TextView name = text(label, 22);
        row.addView(name, new LinearLayout.LayoutParams(-2, -2));
        TextView summary = text(value, 20);
        summary.setGravity(Gravity.END);
        summary.setSingleLine(true);
        summary.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1);
        p.setMargins(dp(16), 0, 0, 0);
        row.addView(summary, p);
        row.setOnClickListener(v -> action.run());
        return row;
    }

    private void changeSettings(VideoStore.Settings next) { settings = next; settingsDirty = true; }

    /** Speed back to 1, and this video's picture size and delay back to normal. */
    private void resetToNormal() {
        rate = 1f;
        changeSettings(VideoStore.Settings.NORMAL);
        applySettings();
        refreshMore();
        for (int i = 0; i < panel.getChildCount(); i++) if (panel.getChildAt(i) instanceof ValueRow row) { row.requestFocus(); break; }
    }

    /** Called after any change in the More panel: row texts, the reset row and the badges. */
    private void refreshMore() {
        for (int i = 0; i < panel.getChildCount(); i++) if (panel.getChildAt(i) instanceof ValueRow row) row.refresh();
        if (resetRow != null) resetRow.setVisibility(rate == 1f && settings.normal() ? View.GONE : View.VISIBLE);
        updateBadges();
    }

    /** Applies the session speed and this video's settings to the engine; called once each video starts. */
    private void applySettings() {
        playback.setRate(rate);
        playback.setPicture(settings.picture());
        playback.setAudioDelayMs(settings.audioDelayMs());
        updateBadges();
    }

    private void saveSettings() {
        if (!settingsDirty || key == null) return;
        settingsDirty = false;
        store.saveSettings(key, settings);
    }

    /** Badges in the top bar for whatever is not normal, so a forgotten change explains itself. */
    private void updateBadges() {
        if (badges == null) return;
        badges.removeAllViews();
        if (rate != 1f) badges.addView(badge(VideoSteps.speedText(rate)));
        if (settings.picture() != VideoPicture.FIT) badges.addView(badge(settings.picture().label(this)));
        if (settings.audioDelayMs() != 0) badges.addView(badge(getString(R.string.hb_video_badge_audio, VideoSteps.delayText(settings.audioDelayMs()))));
    }

    private TextView badge(String label) {
        TextView t = text(label, 16);
        t.setTextColor(0xFFF3C66B);
        t.setBackground(rounded(0xAA000000, ACCENT, 1));
        t.setPadding(dp(10), dp(2), dp(10), dp(2));
        t.setSingleLine(true);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
        p.setMargins(dp(10), 0, 0, 0);
        t.setLayoutParams(p);
        return t;
    }

    /**
     * A More panel row whose value changes with ◀ ▶: its label on the left, ‹ value › on the right (a dim arrow marks the end
     * of the range), and an optional line underneath. Focusable, so the remote's focus ring shows which row ◀ ▶ will change.
     */
    final class ValueRow extends LinearLayout {
        interface Stepper {
            void step(int direction, int repeat);
            String value();
            default String sub() { return null; }
            boolean atEnd(int direction);
        }
        private final Stepper stepper;
        private final TextView value, left, right, sub;

        ValueRow(String label, Stepper stepper) {
            super(VideoPlayerActivity.this);
            this.stepper = stepper;
            setOrientation(VERTICAL);
            setFocusable(true);
            setFocusableInTouchMode(true);
            setBackground(focusable());
            setPadding(dp(14), dp(10), dp(14), dp(10));
            LinearLayout line = new LinearLayout(getContext());
            line.setGravity(Gravity.CENTER_VERTICAL);
            TextView name = text(label, 22);
            name.setSingleLine(true);
            name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            line.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
            left = text("‹", 22);
            value = text("", 22);
            value.setPadding(dp(10), 0, dp(10), 0);
            right = text("›", 22);
            line.addView(left);
            line.addView(value);
            line.addView(right);
            addView(line);
            sub = text("", 16);
            sub.setTextColor(0xFFAAB7C4);
            sub.setGravity(Gravity.END);
            addView(sub, new LinearLayout.LayoutParams(-1, -2));
            refresh();
        }

        void step(int direction, int repeat) {
            stepper.step(direction, repeat);
            refreshMore();
        }

        void refresh() {
            value.setText(stepper.value());
            left.setTextColor(stepper.atEnd(-1) ? 0xFF3E4C58 : FOCUS);
            right.setTextColor(stepper.atEnd(1) ? 0xFF3E4C58 : FOCUS);
            String line = stepper.sub();
            sub.setText(line == null ? "" : line);
            sub.setVisibility(line == null ? GONE : VISIBLE);
        }
    }

    /** Remembers the focused button, if any, as the one to return to when the panel closes. */
    private void rememberOpener() {
        View focused = focused();
        if (focused instanceof Button) panelOpener = focused;
    }

    /** Shows {@code button}'s name above it: the icon buttons carry no text of their own (plan, "The overlay and its button row"). */
    private void showFocusLabel(View button) {
        CharSequence label = button.getContentDescription();
        if (label == null || !overlayVisible) { focusLabel.setVisibility(View.GONE); return; }
        focusLabel.setText(label);
        focusLabel.setVisibility(View.VISIBLE);
        focusLabel.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED);
        int[] at = new int[2], origin = new int[2];
        button.getLocationInWindow(at);
        root.getLocationInWindow(origin);
        float x = at[0] - origin[0] + (button.getWidth() - focusLabel.getMeasuredWidth()) / 2f;
        float max = Math.max(0, root.getWidth() - focusLabel.getMeasuredWidth());
        focusLabel.setTranslationX(Math.max(0, Math.min(max, x)));
        focusLabel.setTranslationY(at[1] - origin[1] - focusLabel.getMeasuredHeight() - dp(10));
    }

    private void pickSubtitle() {
        try {
            startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), 7);
        } catch (ActivityNotFoundException noPicker) {
            Toast.makeText(this, R.string.hb_video_no_picker, Toast.LENGTH_LONG).show();
        }
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request == 7 && result == RESULT_OK && data != null && data.getData() != null) playback.addSubtitle(data.getData(), true);
        closePanel();
    }

    // ---- audio focus, saving, lifecycle --------------------------------------------------------------------

    /**
     * One request for the life of this screen. A second one for the next video makes Android take the sound from the first, whose listener
     * then pauses the player, which by that time shows the next video (Cast1, 2026-12-18: a replaced video stood still at its start).
     */
    private void requestAudioFocus() {
        if (focusRequest == null) focusRequest = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE).build())
                .setOnAudioFocusChangeListener(change -> {
                    if (change == AudioManager.AUDIOFOCUS_LOSS) playback.pause();
                    else if (change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT && playback.isPlaying()) { resumeOnGain = true; playback.pause(); }
                    else if (change == AudioManager.AUDIOFOCUS_GAIN && resumeOnGain) { resumeOnGain = false; playback.play(); }
                }).build();
        audio.requestAudioFocus(focusRequest);
    }

    /** What the paired phone sees and controls while this screen is open (docs/plans/2026-12-11-play-from-phone.md). */
    private final NowPlaying.Player nowPlaying = new NowPlaying.Player() {
        public String title() { return title; }
        public long positionMs() { return timeMs; }
        public long lengthMs() { return lengthMs; }
        public boolean playing() { return playback != null && playback.isPlaying(); }
        public boolean ready() { return started && !ended && !errorShown; }
        public void play() { if (playback != null) playback.play(); }
        public void pause() { if (playback != null) { pausedFromPhone = playback.isPlaying(); playback.pause(); } }   // only a pause that will really happen leaves the mark behind
        public void stop() { close("stopped from the phone"); }
        public void seekTo(long ms) { jumpTo(ms); }
        public void skipBy(long deltaMs) { if (playback != null) seekBy(deltaMs); }
        public void showSkip(long deltaMs) { /* seekTo already displays the actual requested target. */ }
        public int volume() { return playback == null ? -1 : playback.volume(); }
        public int unmuteVolume() { return lastAudibleVolume; }
        public boolean setVolume(int level) {
            if (playback == null) return false;
            int old = playback.volume();
            if (old > 0) lastAudibleVolume = Math.min(100, old);
            if (!playback.setVolume(level)) return false;
            if (level > 0) { lastAudibleVolume = level; openMuted = false; }
            return true;
        }
    };

    private void saveNow() {
        if (key == null || timeMs < 5_000 || errorShown) return;
        lastSaveMs = timeMs;
        store.save(key, title, timeMs, lengthMs);
    }

    @Override protected void onStop() {
        super.onStop();
        Log.i(TAG, "stop at=" + timeMs + " finishing=" + isFinishing());
        if (playback != null) { saveNow(); saveSettings(); playback.pause(); }
    }

    @Override protected void onDestroy() {
        Log.i(TAG, "destroy finishing=" + isFinishing());
        NowPlaying.detach(nowPlaying);
        handler.removeCallbacksAndMessages(null);
        if (audio != null && focusRequest != null) audio.abandonAudioFocusRequest(focusRequest);
        if (playback != null) { playback.release(); playback = null; }
        if (store != null) store.close();
        super.onDestroy();
    }

    // ---- views ---------------------------------------------------------------------------------------------

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private void build() {
        root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        setContentView(root);
        buildAudioScreen();   // first child, so it lies above the video (added at 0 later) and below the controls
        top = column(0xCC000000);
        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        titleView = text(title, 30);
        titleView.setSingleLine(true);
        titleView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        titleRow.addView(titleView, new LinearLayout.LayoutParams(0, -2, 1));
        badges = new LinearLayout(this);
        badges.setGravity(Gravity.CENTER_VERTICAL);
        titleRow.addView(badges);
        top.addView(titleRow);
        top.setPadding(dp(40), dp(24), dp(40), dp(40));
        root.addView(top, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP));
        bottom = column(0xCC000000);
        bottom.setPadding(dp(40), dp(40), dp(40), dp(32));
        LinearLayout times = new LinearLayout(this);
        times.setGravity(Gravity.BOTTOM);
        elapsed = text("0:00", 22);
        remaining = text("", 22);
        remaining.setGravity(Gravity.END);
        chapterView = text("", 16);
        chapterView.setTextColor(0xFFCFD9E3);
        chapterView.setSingleLine(true);
        chapterView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        chapterView.setPadding(dp(16), 0, dp(16), dp(2));
        times.addView(elapsed, new LinearLayout.LayoutParams(-2, -2));
        times.addView(chapterView, new LinearLayout.LayoutParams(0, -2, 1));
        times.addView(remaining, new LinearLayout.LayoutParams(-2, -2));
        bottom.addView(times);
        seek = new SeekView(this);
        bottom.addView(seek, new LinearLayout.LayoutParams(-1, dp(36)));
        buttons = new ButtonRow(this);
        buttons.setGravity(Gravity.CENTER);
        buttons.addView(iconButton(seekIcon("◀◀", true), R.string.hb_video_back10, () -> seekBy(-10_000)));
        playPause = iconButton("▶", R.string.hb_video_play, this::togglePlayback);
        buttons.addView(playPause);
        buttons.addView(iconButton(seekIcon("▶▶", false), R.string.hb_video_forward10, () -> seekBy(10_000)));
        // Audio and Subtitles were two buttons for one panel (Will, 2026-12-11: merge them).
        buttons.addCollapsible(button(getString(R.string.hb_video_tracks), this::openPanel), "🎧");
        buttons.addCollapsible(button(getString(R.string.hb_video_more), this::openMore), "⋯");
        bottom.addView(buttons);
        root.addView(bottom, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        top.setVisibility(View.GONE);
        bottom.setVisibility(View.GONE);

        opening = text(getString(R.string.hb_video_opening), 26);
        root.addView(opening, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));

        chip = new LinearLayout(this);
        chip.setGravity(Gravity.CENTER_VERTICAL);
        chip.setBackground(rounded(0xF0101A23, STROKE, 1));
        chip.setPadding(dp(20), dp(8), dp(12), dp(8));
        chip.addView(text("", 22));
        chip.addView(button(getString(R.string.hb_video_start_over), () -> { jumpTo(0); chip.setVisibility(View.GONE); chipUntil = 0; }));
        FrameLayout.LayoutParams chipParams = new FrameLayout.LayoutParams(-2, -2, Gravity.START | Gravity.BOTTOM);
        chipParams.setMargins(dp(40), 0, 0, dp(220));
        root.addView(chip, chipParams);
        chip.setVisibility(View.GONE);

        banner = new LinearLayout(this);
        banner.setGravity(Gravity.CENTER_VERTICAL);
        banner.setBackground(rounded(0xEE3A2F12, 0xFFE0A030, 1));
        banner.setPadding(dp(20), dp(12), dp(12), dp(12));
        bannerText = text("", 22);
        banner.addView(bannerText, new LinearLayout.LayoutParams(0, -2, 1));
        bannerAction = button("", this::openPanel);
        banner.addView(bannerAction);
        FrameLayout.LayoutParams bannerParams = new FrameLayout.LayoutParams(-1, -2, Gravity.TOP);
        bannerParams.setMargins(dp(40), dp(110), dp(40), 0);
        root.addView(banner, bannerParams);
        banner.setVisibility(View.GONE);

        panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackgroundColor(0xF2101A23);
        panel.setPadding(dp(28), dp(28), dp(28), dp(28));
        panelScroll = new ScrollView(this);
        panelScroll.addView(panel);
        root.addView(panelScroll, new FrameLayout.LayoutParams(dp(PANEL_DP), -1, Gravity.END));
        skipMark = new SkipMark(this);
        FrameLayout.LayoutParams markParams = new FrameLayout.LayoutParams(-1, dp(110), Gravity.BOTTOM);
        markParams.setMargins(dp(72), 0, dp(72), dp(80));
        root.addView(skipMark, markParams);
        pauseBadge = new android.widget.ImageView(this);
        pauseBadge.setImageResource(R.drawable.ic_vtr_pause); pauseBadge.setScaleType(android.widget.ImageView.ScaleType.CENTER_INSIDE);
        pauseBadge.setContentDescription(getString(R.string.hb_video_pause));
        GradientDrawable badgeShape = new GradientDrawable(); badgeShape.setCornerRadius(dp(10)); badgeShape.setColor(0x990A0F14);
        pauseBadge.setBackground(badgeShape); pauseBadge.setPadding(dp(14), dp(10), dp(14), dp(10)); pauseBadge.setVisibility(View.GONE);
        FrameLayout.LayoutParams badgeParams = new FrameLayout.LayoutParams(dp(52), dp(44), Gravity.TOP | Gravity.END);
        badgeParams.setMargins(0, dp(32), dp(32), 0);
        root.addView(pauseBadge, badgeParams);
        pauseTitle = text("", 26); pauseTitle.setTag("pause-title"); pauseTitle.setMaxLines(2);
        pauseTitle.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        pauseTitle.setBackground(rounded(0xE609151C, 0x00000000, 0)); pauseTitle.setPadding(dp(14),dp(8),dp(14),dp(8));
        pauseTitle.setMaxWidth(Math.max(dp(120),getResources().getDisplayMetrics().widthPixels-dp(200))); pauseTitle.setVisibility(View.GONE);
        FrameLayout.LayoutParams pauseTitleParams=new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.START);
        pauseTitleParams.setMargins(dp(32),dp(32),0,0);root.addView(pauseTitle,pauseTitleParams);

        focusLabel = text("", 18);
        focusLabel.setBackground(rounded(0xF0101A23, FOCUS, 1));
        focusLabel.setPadding(dp(12), dp(4), dp(12), dp(4));
        root.addView(focusLabel, new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.START));
        focusLabel.setVisibility(View.GONE);
        panelScroll.setVisibility(View.GONE);

        error = new LinearLayout(this);
        error.setOrientation(LinearLayout.VERTICAL);
        error.setGravity(Gravity.CENTER);
        error.setBackgroundColor(0xFF101A23);
        error.setPadding(dp(160), 0, dp(160), 0);
        errorTitle = text("", 38);
        errorTitle.setGravity(Gravity.CENTER);
        errorBody = text("", 22);
        errorBody.setGravity(Gravity.CENTER);
        error.addView(errorTitle);
        error.addView(errorBody);
        error.addView(button(getString(R.string.hb_video_back), () -> close("Back button on the nothing-playable screen")));
        root.addView(error, new FrameLayout.LayoutParams(-1, -1));
        error.setVisibility(View.GONE);
    }

    /** Cover art left, tags right, progress underneath; hidden until a file turns out to have no picture. */
    private void buildAudioScreen() {
        audioScreen = new FrameLayout(this);
        audioScreen.setBackgroundColor(0xFF1C150F);
        audioContent = new LinearLayout(this);
        audioContent.setOrientation(LinearLayout.VERTICAL);
        audioContent.setPadding(dp(100), dp(60), dp(100), dp(48));
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        FrameLayout artFrame = new FrameLayout(this);
        art = new android.widget.ImageView(this);
        art.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
        art.setClipToOutline(true);
        art.setBackground(rounded(0xFF26323D, 0x00000000, 0));
        artTile = text("♪", 72);
        artTile.setGravity(Gravity.CENTER);
        artFrame.addView(art, new FrameLayout.LayoutParams(-1, -1));
        artFrame.addView(artTile, new FrameLayout.LayoutParams(-1, -1));
        row.addView(artFrame, new LinearLayout.LayoutParams(dp(240), dp(240)));
        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        info.setPadding(dp(40), 0, 0, 0);
        audioTitle = singleLine(text("", 34));
        audioTitle.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        audioArtist = singleLine(text("", 24));
        audioArtist.setTextColor(0xFFF0D9B8);
        audioAlbum = singleLine(text("", 20));
        audioAlbum.setTextColor(0xFFCDB79A);
        audioLine = singleLine(text("", 16));
        audioLine.setTextColor(0xFFAA9A86);
        audioLine.setPadding(0, dp(16), 0, 0);
        info.addView(audioTitle);
        info.addView(audioArtist);
        info.addView(audioAlbum);
        info.addView(audioLine);
        row.addView(info, new LinearLayout.LayoutParams(0, -2, 1));
        audioContent.addView(row, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout times = new LinearLayout(this);
        audioElapsed = text("0:00", 22);
        audioRemaining = text("", 22);
        audioRemaining.setGravity(Gravity.END);
        times.addView(audioElapsed, new LinearLayout.LayoutParams(0, -2, 1));
        times.addView(audioRemaining, new LinearLayout.LayoutParams(0, -2, 1));
        audioContent.addView(times);
        audioSeek = new SeekView(this);
        audioSeek.setFocusable(false);
        audioSeek.setFocusableInTouchMode(false);
        audioContent.addView(audioSeek, new LinearLayout.LayoutParams(-1, dp(36)));
        audioScreen.addView(audioContent, new FrameLayout.LayoutParams(-1, -1));
        root.addView(audioScreen, new FrameLayout.LayoutParams(-1, -1));
        audioScreen.setVisibility(View.GONE);
    }

    private static TextView singleLine(TextView t) {
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        return t;
    }

    private LinearLayout column(int color) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackgroundColor(color);
        return c;
    }

    private TextView text(String s, int sp) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(Color.WHITE);
        return t;
    }

    private TextView heading(int res) {
        TextView t = text(getString(res), 22);
        t.setTextColor(0xFFAAB7C4);
        t.setPadding(0, dp(16), 0, dp(8));
        return t;
    }

    private GradientDrawable rounded(int fill, int stroke, int strokeDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        d.setCornerRadius(dp(8));
        d.setStroke(dp(strokeDp), stroke);
        return d;
    }

    /** A button that shows a clear focus ring, which is the only pointer a remote has. */
    private Button button(String label, Runnable action) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(20);
        b.setTextColor(Color.WHITE);
        b.setBackground(focusable());
        b.setFocusableInTouchMode(true);
        b.setPadding(dp(22), dp(10), dp(22), dp(10));
        b.setOnClickListener(v -> action.run());
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, dp(56));
        p.setMargins(dp(8), dp(8), dp(8), dp(8));
        b.setLayoutParams(p);
        return b;
    }

    /** A square transport button: an icon, with its name as the content description and the focus label. */
    private Button iconButton(CharSequence icon, int label, Runnable action) {
        Button b = button("", action);
        b.setText(icon);
        b.setContentDescription(getString(label));
        b.setTextSize(22);
        b.setPadding(0, 0, 0, 0);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        LinearLayout.LayoutParams square = new LinearLayout.LayoutParams(dp(56), dp(56));
        square.setMargins(dp(8), dp(8), dp(8), dp(8));
        b.setLayoutParams(square);
        b.setOnFocusChangeListener((v, gained) -> { if (gained) showFocusLabel(v); else focusLabel.setVisibility(View.GONE); });
        return b;
    }

    /** VTR triangles with a small 10 beside them. */
    private static CharSequence seekIcon(String arrow, boolean numberAfter) {
        String text = numberAfter ? arrow + "10" : "10" + arrow;
        android.text.SpannableString s = new android.text.SpannableString(text);
        int start = numberAfter ? arrow.length() : 0;
        s.setSpan(new android.text.style.RelativeSizeSpan(0.55f), start, start + 2, 0);
        return s;
    }

    /**
     * The overlay's button row. Text buttons collapse to an icon when the labelled row is wider than the screen (the Pixel
     * in landscape is about 855 dp; the labelled row needs about 840 dp plus the 80 dp of side padding). Decided by
     * measuring the row, not by device type.
     */
    static final class ButtonRow extends LinearLayout {
        /** A text button that can collapse: its label, its icon and its padding with the label. */
        private record Collapsible(String label, String icon, int padStart, int padEnd) { }
        private final java.util.Map<Button, Collapsible> collapsible = new java.util.LinkedHashMap<>();
        private boolean compact;
        ButtonRow(Context context) { super(context); }

        void addCollapsible(Button b, String icon) {
            collapsible.put(b, new Collapsible(b.getText().toString(), icon, b.getPaddingLeft(), b.getPaddingRight()));
            b.setContentDescription(b.getText());
            b.setMinWidth(0);
            b.setMinimumWidth(0);
            addView(b);
        }

        boolean compact() { return compact; }

        /** Width of the row with every button labelled, margins included. */
        private float labelledWidth() {
            float needed = 0;
            for (int i = 0; i < getChildCount(); i++) {
                View child = getChildAt(i);
                if (child.getVisibility() == GONE) continue;
                LayoutParams lp = (LayoutParams) child.getLayoutParams();
                needed += lp.leftMargin + lp.rightMargin;
                Collapsible c = collapsible.get(child);
                if (c != null) needed += ((Button) child).getPaint().measureText(c.label()) + c.padStart() + c.padEnd();
                else needed += Math.max(lp.width, 0);
            }
            return needed;
        }

        @Override protected void onMeasure(int widthSpec, int heightSpec) {
            if (MeasureSpec.getMode(widthSpec) != MeasureSpec.UNSPECIFIED) {
                boolean next = labelledWidth() > MeasureSpec.getSize(widthSpec) - getPaddingLeft() - getPaddingRight();
                if (next != compact) {
                    compact = next;
                    for (java.util.Map.Entry<Button, Collapsible> e : collapsible.entrySet()) {
                        Button b = e.getKey();
                        Collapsible c = e.getValue();
                        b.setText(compact ? c.icon() : c.label());
                        b.setPadding(compact ? 0 : c.padStart(), b.getPaddingTop(), compact ? 0 : c.padEnd(), b.getPaddingBottom());
                        LayoutParams lp = (LayoutParams) b.getLayoutParams();
                        lp.width = compact ? lp.height : LayoutParams.WRAP_CONTENT;
                    }
                }
            }
            super.onMeasure(widthSpec, heightSpec);
        }
    }

    private TextView option(String label, boolean selected, Runnable action) {
        TextView t = text((selected ? "✓ " : "   ") + label, 22);
        t.setFocusable(true);
        t.setFocusableInTouchMode(true);
        t.setClickable(true);
        t.setBackground(focusable());
        t.setPadding(dp(14), dp(12), dp(14), dp(12));
        t.setOnClickListener(v -> action.run());
        return t;
    }

    private StateListDrawable focusable() {
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[] {android.R.attr.state_focused}, rounded(BACKGROUND, FOCUS, 3));
        states.addState(new int[] {android.R.attr.state_pressed}, rounded(BACKGROUND, FOCUS, 3));
        states.addState(new int[] {}, rounded(BACKGROUND, STROKE, 1));
        return states;
    }

    /** The progress bar: a track, the played part and a thumb. Focusable, so the remote's ◀ ▶ can seek it. */
    private final class SeekView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float fraction;
        private float[] marks = new float[0];
        SeekView(Context context) {
            super(context);
            setFocusable(true);
            setFocusableInTouchMode(true);   // the first remote key arrives while the window may still be in touch mode
        }
        void set(float value) { fraction = Math.max(0f, Math.min(1f, value)); invalidate(); }
        /** Chapter starts, drawn as ticks; none until the length is known. */
        void setMarks(List<VideoPlayback.Chapter> chapters, long length) {
            marks = new float[length > 0 ? chapters.size() : 0];
            for (int i = 0; i < marks.length; i++) marks[i] = chapters.get(i).startMs() / (float) length;
            invalidate();
        }
        float[] marks() { return marks; }
        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), mid = getHeight() / 2f, track = dp(10);
            paint.setColor(0x40FFFFFF);
            c.drawRoundRect(0, mid - track / 2, w, mid + track / 2, track / 2, track / 2, paint);
            paint.setColor(ACCENT);
            c.drawRoundRect(0, mid - track / 2, w * fraction, mid + track / 2, track / 2, track / 2, paint);
            paint.setColor(0xB0FFFFFF);
            for (float m : marks) if (m > 0f && m < 1f) c.drawRect(w * m - dp(1), mid - dp(7), w * m + dp(1), mid + dp(7), paint);
            paint.setColor(isFocused() ? FOCUS : Color.WHITE);
            c.drawCircle(w * fraction, mid, isFocused() ? dp(14) : dp(10), paint);
        }
        @Override protected void onFocusChanged(boolean gained, int direction, android.graphics.Rect previous) {
            super.onFocusChanged(gained, direction, previous);
            invalidate();
        }
    }
}
