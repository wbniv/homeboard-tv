package com.gathin.tvhome;

import static org.junit.Assert.*;

import android.content.Intent;
import android.net.Uri;
import android.view.KeyEvent;
import android.view.View;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class) @Config(sdk = 34, qualifiers = "w1280dp-h720dp")
public class VideoPlayerActivityTest {
    private static final Uri CLIP = Uri.parse("https://example.org/films/clip.mp4");
    private FakePlayback fake;
    private ActivityController<VideoPlayerActivity> controller;

    @Before public void setUp() {
        RuntimeEnvironment.getApplication().deleteDatabase("videos.db");
        fake = new FakePlayback();
        VideoPlayerActivity.engineFactory = context -> fake;
        VideoPlayerActivity.artLoader = (context, uri) -> null;
        VideoPlayerActivity.artExecutor = Runnable::run;
    }
    @After public void tearDown() {
        VideoPlayerActivity.engineFactory = VideoEngine::new;
        VideoPlayerActivity.artLoader = VideoArt::load;
        VideoPlayerActivity.artExecutor = java.util.concurrent.Executors.newSingleThreadExecutor();
    }

    private VideoPlayerActivity launch() { return launch(new Intent(Intent.ACTION_VIEW, CLIP)); }

    private VideoPlayerActivity launch(Intent intent) {
        controller = Robolectric.buildActivity(VideoPlayerActivity.class, intent);
        VideoPlayerActivity activity = controller.create().start().resume().visible().get();
        controller.windowFocusChanged(true);   // a real window has focus; without it the seek bar cannot take it
        fake.listener.onPlaying();
        return activity;
    }

    private static boolean key(VideoPlayerActivity a, int code) {
        boolean down = a.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, code));
        a.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, code));
        layOut(a);
        return down;
    }

    /** A real screen lays out on the next frame, which is when a view that asked for focus gets it. */
    private static void layOut(VideoPlayerActivity a) {
        View decor = a.getWindow().getDecorView();
        decor.measure(View.MeasureSpec.makeMeasureSpec(1280, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(720, View.MeasureSpec.EXACTLY));
        decor.layout(0, 0, 1280, 720);
    }

    private static List<View> views(View root) {
        List<View> all = new ArrayList<>();
        all.add(root);
        if (root instanceof android.view.ViewGroup g) for (int i = 0; i < g.getChildCount(); i++) all.addAll(views(g.getChildAt(i)));
        return all;
    }

    private static boolean showing(VideoPlayerActivity a, String text) {
        for (View v : views(a.findViewById(android.R.id.content)))
            if (v instanceof TextView t && v.getVisibility() == View.VISIBLE && isShown(v) && t.getText().toString().contains(text)) return true;
        return false;
    }

    /** The visible view whose content description is {@code text}, or null. */
    static View described(VideoPlayerActivity a, String text) {
        for (View v : views(a.findViewById(android.R.id.content)))
            if (v.getContentDescription() != null && text.contentEquals(v.getContentDescription()) && isShown(v)) return v;
        return null;
    }

    private static boolean isShown(View v) {
        for (View p = v; p != null; p = p.getParent() instanceof View parent ? parent : null) if (p.getVisibility() != View.VISIBLE) return false;
        return true;
    }

    @Test public void opensTheLinkFromTheIntent() {
        launch();
        assertEquals(CLIP, fake.opened);
        assertEquals("0@null", fake.opens.get(0));
    }

    @Test public void resumesWhereThePersonLeftOff() {
        VideoStore store = new VideoStore(RuntimeEnvironment.getApplication());
        store.save(CLIP.toString(), "clip.mp4", 125_000, 600_000);
        store.close();
        launch();
        assertEquals("125000@null", fake.opens.get(0));
        assertTrue(showing(controller.get(), "Resumed at 2:05"));
    }

    // Cast1, 2026-12-11 (docs/plans/2026-12-11-player-closes-early.md): a scripted check "lost" the player 25 s into a 65 s
    // clip. It had resumed at 33 s, where an earlier run left it, and closed at the end of the clip as designed.
    @Test public void aResumedClipClosesWhenItReachesItsEnd() {
        VideoStore store = new VideoStore(RuntimeEnvironment.getApplication());
        store.save(CLIP.toString(), "clip.mp4", 33_000, 65_000);
        VideoPlayerActivity a = launch();
        assertEquals("33000@null", fake.opens.get(0));
        fake.listener.onLength(65_000);
        fake.listener.onTime(65_000);
        fake.health = new VideoEngine.Health(0, 0, 960, 960, 0, 1400, 1400, 0);
        fake.listener.onEnded();
        assertTrue(a.isFinishing());
        assertEquals(0, store.start(CLIP.toString(), 0));   // forgotten, so the next opening starts at the beginning
        store.close();
    }

    @Test public void fromStartIgnoresTheSavedPlace() {
        VideoStore store = new VideoStore(RuntimeEnvironment.getApplication());
        store.save(CLIP.toString(), "clip.mp4", 33_000, 65_000);
        VideoPlayerActivity a = launch(new Intent(Intent.ACTION_VIEW, CLIP).putExtra(VideoPlayerActivity.EXTRA_FROM_START, true));
        assertEquals("0@null", fake.opens.get(0));
        assertFalse(showing(a, "Resumed at"));
        store.close();
    }

    @Test public void fromStartOnASecondVideoIgnoresItsSavedPlace() {
        Uri other = Uri.parse("https://example.org/films/other.mp4");
        VideoStore store = new VideoStore(RuntimeEnvironment.getApplication());
        store.save(other.toString(), "other.mp4", 125_000, 600_000);
        launch();
        controller.newIntent(new Intent(Intent.ACTION_VIEW, other).putExtra(VideoPlayerActivity.EXTRA_FROM_START, true));
        assertEquals(other, fake.opened);
        assertEquals("0@null", fake.opens.get(1));
        controller.newIntent(new Intent(Intent.ACTION_VIEW, other));   // without the extra the place is still used
        assertEquals("125000@null", fake.opens.get(2));
        store.close();
    }

    @Test public void okPausesAndShowsTheControls() {
        VideoPlayerActivity a = launch();
        assertFalse(showing(a, "0:00"));   // controls hidden
        assertTrue(key(a, KeyEvent.KEYCODE_DPAD_CENTER));
        assertFalse(fake.playing);
        assertNotNull(described(a, "Play"));   // the play button is an icon now; its name is its description
    }

    @Test public void rightSeeksTenSecondsAndLeftSeeksBack() {
        VideoPlayerActivity a = launch();
        fake.time = 60_000;
        fake.listener.onTime(60_000);
        key(a, KeyEvent.KEYCODE_DPAD_RIGHT);
        assertEquals(70_000, fake.time);
        fake.listener.onTime(70_000);
        key(a, KeyEvent.KEYCODE_DPAD_LEFT);
        assertEquals(60_000, fake.time);
    }

    @Test public void seekingNeverGoesBelowZero() {
        VideoPlayerActivity a = launch();
        fake.listener.onTime(4_000);
        key(a, KeyEvent.KEYCODE_DPAD_LEFT);
        assertEquals(0, fake.time);
    }

    @Test public void backHidesTheControlsThenClosesThePlayer() {
        VideoPlayerActivity a = launch();
        key(a, KeyEvent.KEYCODE_DPAD_UP);          // show controls
        assertTrue(showing(a, "0:00"));
        key(a, KeyEvent.KEYCODE_BACK);
        assertFalse(showing(a, "0:00"));
        assertFalse(a.isFinishing());
        key(a, KeyEvent.KEYCODE_BACK);
        assertTrue(a.isFinishing());
    }

    @Test public void backStillWorksWhilePaused() {
        VideoPlayerActivity a = launch();
        key(a, KeyEvent.KEYCODE_DPAD_CENTER);       // pause: the controls stay up
        key(a, KeyEvent.KEYCODE_BACK);              // hides them
        key(a, KeyEvent.KEYCODE_BACK);              // closes
        assertTrue(a.isFinishing());
    }

    @Test public void aFileThatEndsAtOnceIsRetriedWithEachDemuxerThenRefused() {
        VideoPlayerActivity a = launch();
        for (int i = 0; i < VideoEngine.RETRY_DEMUXERS.size(); i++) fake.listener.onEnded();
        assertEquals(1 + VideoEngine.RETRY_DEMUXERS.size(), fake.opens.size());
        assertEquals("0@ts", fake.opens.get(1));
        assertFalse(a.isFinishing());
        fake.listener.onEnded();                    // all demuxers tried
        assertTrue(showing(a, "Nothing playable in this file"));
        assertTrue(showing(a, "clip.mp4"));
    }

    // Cast1, 2026-12-11: mangled_ts_junk_prefix.ts ended at once, forced "ts" ended at once, forced "ps" ran the clock to 1.8 s
    // decoding nothing, and the screen closed as if the file had played instead of saying nothing was playable.
    @Test public void aForcedDemuxerThatOnlyMovesTheClockIsNotPlayback() {
        VideoPlayerActivity a = launch();
        fake.listener.onEnded();                     // own demuxer: nothing
        fake.listener.onEnded();                     // forced ts: nothing
        assertEquals("0@ps", fake.opens.get(2));
        fake.listener.onLength(2_960);
        fake.listener.onTime(1_801);                 // forced ps: the clock moves, no picture or sound decoded
        fake.listener.onEnded();
        assertFalse(a.isFinishing());
        assertEquals("0@avi", fake.opens.get(3));    // so the next demuxer is tried
        for (int i = 3; i < VideoEngine.RETRY_DEMUXERS.size(); i++) fake.listener.onEnded();
        fake.listener.onEnded();
        assertFalse(a.isFinishing());
        assertTrue(showing(a, "Nothing playable in this file"));
    }

    @Test public void aForcedDemuxerThatDecodesCountsAsPlayback() {
        VideoPlayerActivity a = launch();
        fake.listener.onEnded();
        fake.listener.onTime(1_801);
        fake.health = new VideoEngine.Health(0, 0, 40, 40, 0, 0, 0, 0);
        fake.listener.onEnded();
        assertTrue(a.isFinishing());
    }

    @Test public void backClosesTheNothingPlayableScreen() {
        VideoPlayerActivity a = launch();
        fake.listener.onError();
        assertTrue(showing(a, "Nothing playable in this file"));
        key(a, KeyEvent.KEYCODE_BACK);
        assertTrue(a.isFinishing());
    }

    @Test public void aFileThatPlayedThenEndedClosesAndIsForgotten() {
        VideoPlayerActivity a = launch();
        VideoStore store = new VideoStore(RuntimeEnvironment.getApplication());
        store.save(CLIP.toString(), "clip.mp4", 200_000, 600_000);
        fake.health = new VideoEngine.Health(0, 0, 90, 90, 0, 0, 0, 0);
        fake.listener.onEnded();
        assertTrue(a.isFinishing());
        assertEquals(0, store.start(CLIP.toString(), 0));
        store.close();
    }

    @Test public void thePositionIsSavedEveryTenSecondsAndOnStop() {
        VideoPlayerActivity a = launch();
        fake.listener.onLength(600_000);
        fake.listener.onTime(12_000);
        VideoStore store = new VideoStore(RuntimeEnvironment.getApplication());
        assertEquals(0, store.start(CLIP.toString(), 0));   // 12 s is "just started"
        fake.listener.onTime(95_000);
        controller.stop();
        assertEquals(95_000, store.start(CLIP.toString(), 0));
        store.close();
    }

    @Test public void aHeavyFileGetsAOneTimeNotice() {
        VideoPlayerActivity a = launch();
        fake.health = new VideoEngine.Health(0, 0, 76, 42, 34, 0, 10, 0);   // 1080p60 on Cast1
        org.robolectric.shadows.ShadowLooper.idleMainLooper(2_100, java.util.concurrent.TimeUnit.MILLISECONDS);
        assertTrue(showing(a, "heavy for this device"));
    }

    @Test public void aSilentAudioTrackIsAnnounced() {
        VideoPlayerActivity a = launch();
        fake.listener.onTime(4_000);
        fake.health = new VideoEngine.Health(0, 0, 90, 90, 0, 0, 0, 0);   // pictures, no audio buffers
        org.robolectric.shadows.ShadowLooper.idleMainLooper(2_100, java.util.concurrent.TimeUnit.MILLISECONDS);
        assertTrue(showing(a, "No sound"));
    }

    @Test public void aSecondVideoOpenedWhileThePlayerIsUpReplacesTheFirst() {
        launch();
        Uri other = Uri.parse("https://example.org/films/other.mp4");
        controller.newIntent(new Intent(Intent.ACTION_VIEW, other));
        assertEquals(other, fake.opened);   // switched in place
        assertEquals(2, fake.opens.size());
        key(controller.get(), KeyEvent.KEYCODE_DPAD_UP);   // the title is on the controls
        assertTrue(showing(controller.get(), "other.mp4"));
    }

    @Test public void theSubtitleSurfaceIsOffByDefault() { assertFalse(VideoEngine.subtitleSurface); }

    @Test public void thePanelListsSubtitleTracksWhenTheEngineCanDrawThem() {
        VideoPlayerActivity a = launch();
        org.robolectric.util.ReflectionHelpers.callInstanceMethod(a, "openPanel");
        assertTrue(showing(a, "English"));
        assertTrue(showing(a, "Add a subtitle file"));
        assertFalse(showing(a, "not available"));
    }

    @Test public void thePanelSaysSubtitlesAreUnavailableWhenTheEngineCannotDrawThem() {
        fake.subtitlesAvailable = false;
        VideoPlayerActivity a = launch();
        org.robolectric.util.ReflectionHelpers.callInstanceMethod(a, "openPanel");
        assertTrue(showing(a, "Subtitles are not available on this device yet."));
        assertFalse(showing(a, "Add a subtitle file"));
        assertTrue(showing(a, "Audio"));   // audio choices are unaffected
    }

    @Test public void theEngineIsReleasedWhenTheScreenCloses() {
        launch();
        controller.pause().stop().destroy();
        assertTrue(fake.released);
    }

    // ---- the button row (docs/plans/2026-12-11-video-vlc-parity-extras.md, "The overlay and its button row") ----

    @Test public void theRowHasIconTransportAndOneButtonForAudioAndSubtitles() {
        VideoPlayerActivity a = launch();
        key(a, KeyEvent.KEYCODE_DPAD_UP);
        assertNotNull(described(a, "Back 10\u00a0s"));
        assertNotNull(described(a, "Pause"));
        assertNotNull(described(a, "Forward 10\u00a0s"));
        assertTrue(showing(a, "Audio and subtitles"));
        assertFalse(showing(a, "Subtitles"));   // no separate Subtitles button any more
    }

    @Test public void theFocusedIconButtonShowsItsNameAboveIt() {
        VideoPlayerActivity a = launch();
        key(a, KeyEvent.KEYCODE_DPAD_UP);
        key(a, KeyEvent.KEYCODE_DPAD_DOWN);    // seek bar to the button row: Play/Pause
        assertTrue(described(a, "Pause").isFocused());
        assertTrue(showing(a, "Pause"));
        key(a, KeyEvent.KEYCODE_DPAD_RIGHT);
        assertTrue(showing(a, "Forward 10\u00a0s"));
        assertFalse(showing(a, "Pause"));
    }

    @Test public void closingThePanelFocusesTheButtonThatOpenedIt() {
        VideoPlayerActivity a = launch();
        key(a, KeyEvent.KEYCODE_DPAD_UP);
        key(a, KeyEvent.KEYCODE_DPAD_DOWN);
        key(a, KeyEvent.KEYCODE_DPAD_RIGHT);
        key(a, KeyEvent.KEYCODE_DPAD_RIGHT);   // Audio and subtitles
        View tracks = described(a, "Audio and subtitles");
        assertTrue(tracks.isFocused());
        tracks.performClick();
        layOut(a);
        assertTrue(showing(a, "Commentary"));  // the panel lists the audio tracks
        key(a, KeyEvent.KEYCODE_BACK);
        assertFalse(showing(a, "Commentary"));
        assertTrue(tracks.isFocused());
    }

    @Test public void thePanelIs440DpWide() {
        VideoPlayerActivity a = launch();
        org.robolectric.util.ReflectionHelpers.callInstanceMethod(a, "openPanel");
        layOut(a);
        View panel = (View) org.robolectric.util.ReflectionHelpers.getField(a, "panelScroll");
        assertEquals(440, panel.getWidth());   // the test screen's density is 1
    }

    // ---- More panel (docs/plans/2026-12-11-video-vlc-parity-extras.md, "The More panel") ----

    private VideoPlayerActivity openMore() {
        VideoPlayerActivity a = launch();
        key(a, KeyEvent.KEYCODE_DPAD_UP);
        described(a, "More").performClick();
        layOut(a);
        return a;
    }

    private static void held(VideoPlayerActivity a, int code, int repeats) {
        for (int r = 0; r <= repeats; r++) a.dispatchKeyEvent(new KeyEvent(0, 0, KeyEvent.ACTION_DOWN, code, r));
        a.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, code));
        layOut(a);
    }

    @Test public void moreOpensOnSpeedWithPictureSizeAndAudioDelay() {
        VideoPlayerActivity a = openMore();
        assertTrue(showing(a, "Speed"));
        assertTrue(showing(a, "Normal"));
        assertTrue(showing(a, "Picture size"));
        assertTrue(showing(a, "Audio delay"));
        assertFalse(showing(a, "Reset this video to normal"));   // nothing to reset yet
        assertTrue(a.getWindow().getDecorView().findFocus() instanceof VideoPlayerActivity.ValueRow);
        assertFalse(showing(a, "Audio and subtitles"));          // the bottom controls step aside for the picture
    }

    @Test public void rightStepsTheSpeedLiveAndStopsAtTwo() {
        VideoPlayerActivity a = openMore();
        key(a, KeyEvent.KEYCODE_DPAD_RIGHT);
        assertEquals(1.25f, fake.rate, 0f);
        assertTrue(showing(a, "1.25×"));                         // the row and the badge
        for (int i = 0; i < 8; i++) key(a, KeyEvent.KEYCODE_DPAD_RIGHT);
        assertEquals(2f, fake.rate, 0f);
        assertTrue(showing(a, "Reset this video to normal"));
    }

    @Test public void holdingASpeedKeyMovesOnlyOneStep() {
        VideoPlayerActivity a = openMore();
        held(a, KeyEvent.KEYCODE_DPAD_RIGHT, 12);
        assertEquals(1.25f, fake.rate, 0f);
    }

    @Test public void theSpeedLastsForTheNextVideoButNotTheNextPlayer() {
        VideoPlayerActivity a = openMore();
        key(a, KeyEvent.KEYCODE_DPAD_RIGHT);
        key(a, KeyEvent.KEYCODE_DPAD_RIGHT);                     // 1.5×
        controller.newIntent(new Intent(Intent.ACTION_VIEW, Uri.parse("https://example.org/films/other.mp4")));
        fake.listener.onPlaying();
        assertEquals(1.5f, fake.rate, 0f);                       // set again for the second video
        controller.pause().stop().destroy();
        fake = new FakePlayback();
        launch();
        assertEquals(1f, fake.rate, 0f);                         // a new player starts at normal speed
    }

    @Test public void pictureSizeAndDelayAreSavedForThisVideo() {
        VideoPlayerActivity a = openMore();
        key(a, KeyEvent.KEYCODE_DPAD_DOWN);                      // Picture size
        key(a, KeyEvent.KEYCODE_DPAD_RIGHT);
        assertEquals(VideoPicture.FILL, fake.picture);
        key(a, KeyEvent.KEYCODE_DPAD_DOWN);                      // Audio delay
        for (int i = 0; i < 3; i++) key(a, KeyEvent.KEYCODE_DPAD_RIGHT);
        assertEquals(150, fake.audioDelayMs);
        assertTrue(showing(a, "sound later"));
        assertTrue(showing(a, "Audio +150\u00a0ms"));             // badge
        key(a, KeyEvent.KEYCODE_BACK);                           // closing the panel saves
        VideoStore store = new VideoStore(RuntimeEnvironment.getApplication());
        assertEquals(new VideoStore.Settings(VideoPicture.FILL, 150), store.settings(CLIP.toString()));
        store.close();
        controller.pause().stop().destroy();
        fake = new FakePlayback();
        VideoPlayerActivity again = launch();
        assertEquals(VideoPicture.FILL, fake.picture);           // applied as the video starts
        assertEquals(150, fake.audioDelayMs);
        key(again, KeyEvent.KEYCODE_DPAD_UP);
        assertTrue(showing(again, "Fill screen"));
    }

    @Test public void aHeldDelayKeySpeedsUpAfterTenRepeats() {
        VideoPlayerActivity a = openMore();
        key(a, KeyEvent.KEYCODE_DPAD_DOWN);
        key(a, KeyEvent.KEYCODE_DPAD_DOWN);                      // Audio delay
        held(a, KeyEvent.KEYCODE_DPAD_LEFT, 11);                 // 10 × 50 ms, then 2 × 250 ms
        assertEquals(-1_000, fake.audioDelayMs);
        assertTrue(showing(a, "sound earlier"));
    }

    @Test public void resetPutsEverythingBackToNormal() {
        VideoPlayerActivity a = openMore();
        key(a, KeyEvent.KEYCODE_DPAD_RIGHT);                     // speed 1.25×
        key(a, KeyEvent.KEYCODE_DPAD_DOWN);
        key(a, KeyEvent.KEYCODE_DPAD_RIGHT);                     // Fill screen
        View reset = null;
        for (View v : views(a.findViewById(android.R.id.content)))
            if (v instanceof TextView t && t.getText().toString().contains("Reset this video to normal")) reset = v;
        reset.performClick();
        layOut(a);
        assertEquals(1f, fake.rate, 0f);
        assertEquals(VideoPicture.FIT, fake.picture);
        assertFalse(showing(a, "Reset this video to normal"));
        assertFalse(showing(a, "1.25×"));
        key(a, KeyEvent.KEYCODE_BACK);
        VideoStore store = new VideoStore(RuntimeEnvironment.getApplication());
        assertEquals(VideoStore.Settings.NORMAL, store.settings(CLIP.toString()));
        store.close();
    }

    @Test public void backFromMoreFocusesMore() {
        VideoPlayerActivity a = launch();
        key(a, KeyEvent.KEYCODE_DPAD_UP);
        key(a, KeyEvent.KEYCODE_DPAD_DOWN);                      // Play/Pause
        for (int i = 0; i < 3; i++) key(a, KeyEvent.KEYCODE_DPAD_RIGHT);   // Forward, Audio and subtitles, More
        assertTrue(described(a, "More").isFocused());
        key(a, KeyEvent.KEYCODE_DPAD_CENTER);                    // OK presses More
        assertTrue(showing(a, "Picture size"));
        key(a, KeyEvent.KEYCODE_BACK);
        assertTrue(described(a, "More").isFocused());
        assertTrue(showing(a, "Audio and subtitles"));
    }

    @Test public void aFileWithoutPictureHasNoPictureSizeRow() {
        fake.hasVideo = false;
        VideoPlayerActivity a = openMore();
        assertFalse(showing(a, "Picture size"));
        assertTrue(showing(a, "Audio delay"));
    }

    // ---- chapters (docs/plans/2026-12-11-video-vlc-parity-extras.md, "Chapters") ----

    private static final List<VideoPlayback.Chapter> FOUR = List.of(new VideoPlayback.Chapter(0, 60_000, "Opening"),
            new VideoPlayback.Chapter(60_000, 120_000, "Arrival"), new VideoPlayback.Chapter(180_000, 220_000, ""),
            new VideoPlayback.Chapter(400_000, 200_000, "Credits"));

    private VideoPlayerActivity withChapters() {
        fake.chapters = FOUR;
        VideoPlayerActivity a = launch();
        fake.listener.onLength(600_000);
        fake.listener.onTime(200_000);
        return a;
    }

    @Test public void chaptersShowAsTicksAndTheCurrentOneIsNamedUnderTheTime() {
        VideoPlayerActivity a = withChapters();
        key(a, KeyEvent.KEYCODE_DPAD_UP);
        assertTrue(showing(a, "Chapter 3"));                     // unnamed: numbered
        Object seek = org.robolectric.util.ReflectionHelpers.getField(a, "seek");
        float[] marks = org.robolectric.util.ReflectionHelpers.callInstanceMethod(seek, "marks");
        assertArrayEquals(new float[] {0f, 0.1f, 0.3f, 400_000 / 600_000f}, marks, 1e-6f);
        fake.listener.onTime(70_000);
        assertTrue(showing(a, "Chapter 2 · Arrival"));
    }

    @Test public void moreListsTheChaptersAndOkJumpsToOne() {
        VideoPlayerActivity a = withChapters();
        key(a, KeyEvent.KEYCODE_DPAD_UP);
        described(a, "More").performClick();
        layOut(a);
        assertTrue(showing(a, "3 of 4"));
        key(a, KeyEvent.KEYCODE_DPAD_UP);                        // from Speed up to Chapters
        a.getWindow().getDecorView().findFocus().performClick();
        layOut(a);
        assertTrue(showing(a, "Arrival"));
        assertTrue(showing(a, "Credits"));
        assertTrue(((TextView) a.getWindow().getDecorView().findFocus()).getText().toString().startsWith("✓"));   // focus starts on the playing one
        key(a, KeyEvent.KEYCODE_DPAD_DOWN);
        a.getWindow().getDecorView().findFocus().performClick();
        assertEquals(3, fake.chapterSet);
        assertFalse(showing(a, "Credits"));                      // the panel closed
    }

    @Test public void backFromTheChapterListReturnsToMoreOnTheChaptersRow() {
        VideoPlayerActivity a = withChapters();
        key(a, KeyEvent.KEYCODE_DPAD_UP);
        described(a, "More").performClick();
        layOut(a);
        key(a, KeyEvent.KEYCODE_DPAD_UP);
        a.getWindow().getDecorView().findFocus().performClick();
        layOut(a);
        key(a, KeyEvent.KEYCODE_BACK);
        assertTrue(showing(a, "Speed"));
        assertTrue(showing(a, "3 of 4"));
        View focus = a.getWindow().getDecorView().findFocus();
        assertTrue(views(focus).stream().anyMatch(v -> v instanceof TextView t && t.getText().toString().contains("3 of 4")));
        key(a, KeyEvent.KEYCODE_BACK);
        assertFalse(showing(a, "Speed"));
    }

    @Test public void aFileWithOneChapterHasNoChapters() {
        fake.chapters = List.of(new VideoPlayback.Chapter(0, 600_000, "All"));
        VideoPlayerActivity a = launch();
        fake.listener.onLength(600_000);
        key(a, KeyEvent.KEYCODE_DPAD_UP);
        described(a, "More").performClick();
        layOut(a);
        assertFalse(showing(a, "Chapters"));
        assertFalse(showing(a, "Chapter 1"));
    }

    // ---- audio-only screen (docs/plans/2026-12-11-video-vlc-parity-extras.md, "Audio-only files") ----

    private static final VideoPlayback.Meta TAGGED = new VideoPlayback.Meta("Sunday Morning Market", "Bangkok Brass Collective",
            "Field Recordings, Vol. 2", "3", "12", "FLAC (Free Lossless Audio Codec)", 44_100, 2);

    private static void idle(long ms) { org.robolectric.shadows.ShadowLooper.idleMainLooper(ms, java.util.concurrent.TimeUnit.MILLISECONDS); }

    private static View audioContent(VideoPlayerActivity a) { return (View) org.robolectric.util.ReflectionHelpers.getField(a, "audioContent"); }

    @Test public void aFileWithSoundAndNoPictureGetsTheAudioScreen() {
        fake.hasVideo = false;
        fake.meta = TAGGED;
        VideoPlayerActivity a = launch();
        fake.listener.onTracksChanged();
        layOut(a);
        assertTrue(showing(a, "Sunday Morning Market"));
        assertTrue(showing(a, "Bangkok Brass Collective"));
        assertTrue(showing(a, "Field Recordings, Vol. 2"));
        assertTrue(showing(a, "Track 3 of 12 · FLAC · 44.1\u00a0kHz · stereo"));
        assertTrue(showing(a, "♪"));                             // no cover art: the generated tile
    }

    @Test public void theCheckAlsoRunsASecondAfterPlayingStarts() {
        fake.hasVideo = false;
        VideoPlayerActivity a = launch();
        assertFalse(showing(a, "Unknown artist"));
        idle(1_100);
        layOut(a);
        assertTrue(showing(a, "clip.mp4"));                      // no tags: the file name
        assertTrue(showing(a, "Unknown artist"));
    }

    @Test public void aVideoNeverShowsTheAudioScreen() {
        VideoPlayerActivity a = launch();
        fake.listener.onTracksChanged();
        idle(1_100);
        layOut(a);
        assertFalse(showing(a, "Unknown artist"));
    }

    @Test public void aPictureArrivingLaterHidesTheAudioScreen() {
        fake.hasVideo = false;
        VideoPlayerActivity a = launch();
        fake.listener.onTracksChanged();
        fake.hasVideo = true;
        fake.listener.onTracksChanged();
        layOut(a);
        assertFalse(showing(a, "Unknown artist"));
    }

    @Test public void coverArtReplacesTheTile() {
        android.graphics.Bitmap cover = android.graphics.Bitmap.createBitmap(8, 8, android.graphics.Bitmap.Config.ARGB_8888);
        VideoPlayerActivity.artLoader = (context, uri) -> cover;
        fake.hasVideo = false;
        VideoPlayerActivity a = launch();
        fake.listener.onTracksChanged();
        idle(10);
        layOut(a);
        View art = (View) org.robolectric.util.ReflectionHelpers.getField(a, "art");
        assertEquals(View.VISIBLE, art.getVisibility());
        assertFalse(showing(a, "♪"));
    }

    @Test public void theAudioScreenDriftsEachMinuteAndDimsAfterTwoIdleMinutes() {
        fake.hasVideo = false;
        VideoPlayerActivity a = launch();
        fake.listener.onTracksChanged();
        idle(61_000);
        assertNotEquals(0f, audioContent(a).getTranslationX(), 0f);
        assertEquals(1f, audioContent(a).getAlpha(), 0f);
        idle(60_000);                                             // two minutes without a key
        assertEquals(0.35f, audioContent(a).getAlpha(), 0.001f);
        key(a, KeyEvent.KEYCODE_DPAD_UP);
        assertEquals(1f, audioContent(a).getAlpha(), 0f);
    }

    @Test public void theAudioScreenProgressFollowsTheTime() {
        fake.hasVideo = false;
        VideoPlayerActivity a = launch();
        fake.listener.onTracksChanged();
        fake.listener.onLength(350_000);
        fake.listener.onTime(161_000);
        layOut(a);
        assertTrue(showing(a, "2:41"));
        assertTrue(showing(a, "−3:09"));
    }

    // ---- notices under an open panel (Cast1, build 0.1.269: with the "No sound" banner showing, Down from Speed in More
    // went to the banner's Choose audio button behind the panel, and Right then changed nothing) ----

    private VideoPlayerActivity withSilentBanner() {
        VideoPlayerActivity a = launch();
        fake.listener.onTime(4_000);
        fake.health = new VideoEngine.Health(0, 0, 90, 90, 0, 0, 0, 0);   // pictures, no audio buffers
        idle(2_100);
        layOut(a);
        assertTrue(showing(a, "No sound"));
        return a;
    }

    private static View focus(VideoPlayerActivity a) { return a.getWindow().getDecorView().findFocus(); }

    private static boolean focusShows(VideoPlayerActivity a, String text) {
        View f = focus(a);
        return f != null && views(f).stream().anyMatch(v -> v instanceof TextView t && t.getText().toString().contains(text));
    }

    @Test public void theNoSoundBannerDoesNotTakeFocusFromTheMorePanel() {
        VideoPlayerActivity a = withSilentBanner();
        described(a, "More").performClick();
        layOut(a);
        key(a, KeyEvent.KEYCODE_DPAD_DOWN);                      // from Speed
        assertTrue("Down from Speed must reach Picture size, not the banner's button", focusShows(a, "Picture size"));
        key(a, KeyEvent.KEYCODE_DPAD_RIGHT);
        assertEquals(VideoPicture.FILL, fake.picture);
        assertFalse(showing(a, "No sound"));                     // the notice steps aside while the panel is open
        key(a, KeyEvent.KEYCODE_BACK);
        assertTrue(showing(a, "No sound"));                      // and comes back when it closes
    }

    @Test public void chooseAudioOpensTracksThatTheBannerCannotInterrupt() {
        VideoPlayerActivity a = withSilentBanner();
        View choose = null;
        for (View v : views(a.findViewById(android.R.id.content)))
            if (v instanceof android.widget.Button b && "Choose audio".contentEquals(b.getText()) && isShown(v)) choose = v;
        choose.requestFocus();
        choose.performClick();
        layOut(a);
        assertFalse(showing(a, "No sound"));
        assertTrue(focusShows(a, "English"));                    // the selected audio track
        key(a, KeyEvent.KEYCODE_DPAD_DOWN);
        assertTrue(focusShows(a, "Commentary"));                 // stays in the list
        key(a, KeyEvent.KEYCODE_BACK);
        assertTrue(showing(a, "No sound"));
        assertTrue(choose.isFocused());                          // back on the button that opened it
    }

    @Test public void theChapterListKeepsFocusWithTheBannerShowing() {
        fake.chapters = FOUR;
        VideoPlayerActivity a = withSilentBanner();
        fake.listener.onLength(600_000);
        described(a, "More").performClick();
        layOut(a);
        key(a, KeyEvent.KEYCODE_DPAD_UP);                        // Chapters
        focus(a).performClick();
        layOut(a);
        key(a, KeyEvent.KEYCODE_DPAD_DOWN);
        assertTrue(focusShows(a, "Arrival"));
        key(a, KeyEvent.KEYCODE_BACK);                           // back to More: still no banner
        assertFalse(showing(a, "No sound"));
        key(a, KeyEvent.KEYCODE_BACK);
        assertTrue(showing(a, "No sound"));
    }

    @Test public void aNoticeRaisedWhileAPanelIsOpenWaitsForItToClose() {
        VideoPlayerActivity a = launch();
        key(a, KeyEvent.KEYCODE_DPAD_UP);
        described(a, "More").performClick();
        layOut(a);
        fake.health = new VideoEngine.Health(0, 0, 76, 42, 34, 0, 10, 0);   // heavy
        idle(2_100);
        fake.listener.onPaused();                                // e.g. audio focus lost while the panel is open
        layOut(a);
        assertFalse(showing(a, "heavy for this device"));
        assertFalse(showing(a, "Audio and subtitles"));          // the bottom controls stay out of the way
        assertTrue(focusShows(a, "Speed"));
        key(a, KeyEvent.KEYCODE_BACK);
        assertTrue(showing(a, "heavy for this device"));
    }

    @Test public void theStartOverChipStepsAsideForAPanelAndReturnsWithinItsTime() {
        VideoStore store = new VideoStore(RuntimeEnvironment.getApplication());
        store.save(CLIP.toString(), "clip.mp4", 125_000, 600_000);
        store.close();
        VideoPlayerActivity a = launch();
        key(a, KeyEvent.KEYCODE_DPAD_UP);
        described(a, "More").performClick();
        layOut(a);
        assertFalse(showing(a, "Start over"));
        key(a, KeyEvent.KEYCODE_BACK);
        assertTrue(showing(a, "Start over"));                    // still inside its five seconds
    }
}
