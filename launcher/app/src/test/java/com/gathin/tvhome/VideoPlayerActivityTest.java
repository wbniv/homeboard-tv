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
    }
    @After public void tearDown() { VideoPlayerActivity.engineFactory = VideoEngine::new; }

    private VideoPlayerActivity launch() {
        controller = Robolectric.buildActivity(VideoPlayerActivity.class, new Intent(Intent.ACTION_VIEW, CLIP));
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

    @Test public void okPausesAndShowsTheControls() {
        VideoPlayerActivity a = launch();
        assertFalse(showing(a, "0:00"));   // controls hidden
        assertTrue(key(a, KeyEvent.KEYCODE_DPAD_CENTER));
        assertFalse(fake.playing);
        assertTrue(showing(a, "Play"));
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
}
