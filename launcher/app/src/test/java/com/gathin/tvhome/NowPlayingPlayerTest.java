package com.gathin.tvhome;

import static org.junit.Assert.*;

import android.content.Intent;
import android.net.Uri;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;

/** The player tells the paired phone what plays and obeys its pause, play and stop (play-from-phone, Decision 2 reversed). */
@RunWith(RobolectricTestRunner.class) @Config(sdk = 34)
public class NowPlayingPlayerTest {
    private FakePlayback fake;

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

    @Test public void theOpenPlayerAnswersThePhoneAndClosesOnItsStop() throws Exception {
        assertFalse(NowPlaying.apply(null).getBoolean("active"));
        ActivityController<VideoPlayerActivity> controller = Robolectric.buildActivity(VideoPlayerActivity.class,
            new Intent(Intent.ACTION_VIEW, Uri.parse("https://example.org/films/clip.mp4")));
        VideoPlayerActivity activity = controller.create().start().resume().visible().get();
        fake.listener.onPlaying();
        JSONObject status = NowPlaying.apply(null);
        assertTrue(status.getBoolean("active"));
        assertEquals("clip.mp4", status.getString("title"));
        assertTrue(status.getBoolean("playing"));
        assertFalse(NowPlaying.apply("pause").getBoolean("playing"));
        assertFalse(fake.playing);
        assertTrue(NowPlaying.apply("play").getBoolean("playing"));
        assertFalse(NowPlaying.apply("stop").getBoolean("active"));
        assertTrue("stop closes the player screen", activity.isFinishing());
        controller.pause().stop().destroy();
        assertFalse(NowPlaying.apply(null).getBoolean("active"));
    }

    @Test public void thePhoneCanSeekAndSkipTheOpenPlayer() throws Exception {
        ActivityController<VideoPlayerActivity> controller = Robolectric.buildActivity(VideoPlayerActivity.class,
            new Intent(Intent.ACTION_VIEW, Uri.parse("https://example.org/films/clip.mp4")));
        controller.create().start().resume().visible();
        fake.listener.onPlaying(); fake.listener.onLength(600_000); fake.listener.onTime(120_000);
        assertEquals(600_000, NowPlaying.apply(null).getLong("lengthMs"));
        NowPlaying.apply("seek", 300_000);
        assertEquals("seek goes to the position", 300_000, fake.time);
        fake.listener.onTime(300_000);
        NowPlaying.apply("skip", -10_000);
        assertEquals("skip steps back from where it is", 290_000, fake.time);
        fake.listener.onTime(290_000);
        NowPlaying.apply("skip", 30_000);
        assertEquals(320_000, fake.time);
        NowPlaying.apply("seek", 9_999_999);
        assertEquals("a position past the end stops one second short", 599_000, fake.time);
        NowPlaying.apply("seek", -50);
        assertEquals("a negative position is the start", 0, fake.time);
        fake.seekable = false; fake.time = 77;
        NowPlaying.apply("seek", 5_000);
        assertEquals("a stream that cannot seek is left alone", 77, fake.time);
        controller.pause().stop().destroy();
    }

    @Test public void aSkipFromThePhoneOrTheRemoteShowsTheBigMarkAndTapsAddUp() throws Exception {
        ActivityController<VideoPlayerActivity> controller = Robolectric.buildActivity(VideoPlayerActivity.class,
            new Intent(Intent.ACTION_VIEW, Uri.parse("https://example.org/films/clip.mp4")));
        VideoPlayerActivity activity = controller.create().start().resume().visible().get();
        fake.listener.onPlaying(); fake.listener.onLength(600_000); fake.listener.onTime(120_000);
        assertEquals("nothing shows before a skip", 0, activity.skipMark().shownMs());
        NowPlaying.apply("skip", 30_000);
        assertEquals("a relative skip shows its step", 30_000, activity.skipMark().shownMs());
        NowPlaying.apply("seek", 180_000, 30_000);   // the phone sends an absolute target and the step as a hint
        assertEquals("taps in a row add up", 60_000, activity.skipMark().shownMs());
        NowPlaying.apply("seek", 100_000, 0);
        assertEquals("a plain scrub adds nothing", 60_000, activity.skipMark().shownMs());
        NowPlaying.apply("skip", -10_000);
        assertEquals("the other direction starts again, as back", -10_000, activity.skipMark().shownMs());
        controller.pause().stop().destroy();
    }

    @Test public void aClosedPlayerIsNoLongerReported() throws Exception {
        ActivityController<VideoPlayerActivity> controller = Robolectric.buildActivity(VideoPlayerActivity.class,
            new Intent(Intent.ACTION_VIEW, Uri.parse("https://example.org/films/clip.mp4")));
        controller.create().start().resume().visible();
        assertTrue(NowPlaying.apply(null).getBoolean("active"));
        controller.pause().stop().destroy();
        assertFalse(NowPlaying.apply(null).getBoolean("active"));
    }
}
