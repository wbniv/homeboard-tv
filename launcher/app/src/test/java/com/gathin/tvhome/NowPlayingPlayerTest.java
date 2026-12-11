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

    @Test public void aClosedPlayerIsNoLongerReported() throws Exception {
        ActivityController<VideoPlayerActivity> controller = Robolectric.buildActivity(VideoPlayerActivity.class,
            new Intent(Intent.ACTION_VIEW, Uri.parse("https://example.org/films/clip.mp4")));
        controller.create().start().resume().visible();
        assertTrue(NowPlaying.apply(null).getBoolean("active"));
        controller.pause().stop().destroy();
        assertFalse(NowPlaying.apply(null).getBoolean("active"));
    }
}
