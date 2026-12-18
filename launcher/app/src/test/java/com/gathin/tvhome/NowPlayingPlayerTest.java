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

    @Test public void theNextVideoIsNotPausedByThePlayersOwnRequestForTheSound() {
        ActivityController<VideoPlayerActivity> controller = Robolectric.buildActivity(VideoPlayerActivity.class, new Intent(Intent.ACTION_VIEW, Uri.parse("https://example.org/films/one.mp4")));
        controller.create().start().resume().visible(); fake.listener.onPlaying();
        org.robolectric.shadows.ShadowAudioManager audio = org.robolectric.Shadows.shadowOf(RuntimeEnvironment.getApplication().getSystemService(android.media.AudioManager.class));
        android.media.AudioFocusRequest first = audio.getLastAudioFocusRequest().audioFocusRequest; assertNotNull(first);
        controller.newIntent(new Intent(Intent.ACTION_VIEW, Uri.parse("https://example.org/films/two.mp4"))); fake.listener.onPlaying();
        assertSame("a new request would tell the first that it lost the sound, and that pauses the video", first, audio.getLastAudioFocusRequest().audioFocusRequest);
        controller.pause().stop().destroy();
    }

    @Test public void aVideoJoinedFromThePhoneOpensAtItsPlaceWithoutASoundUntilUnmuted() throws Exception {
        Intent join = new Intent(Intent.ACTION_VIEW, Uri.parse("http://192.168.1.5:4000/t/film.mp4")).putExtra(VideoPlayerActivity.EXTRA_START_MS, 754_000L).putExtra(VideoPlayerActivity.EXTRA_MUTED, true);
        ActivityController<VideoPlayerActivity> controller = Robolectric.buildActivity(VideoPlayerActivity.class, join); controller.create().start().resume().visible();
        assertEquals("754000@null", fake.opens.get(0)); assertEquals("silent before the first sample", 0, fake.openedAtVolume);
        fake.volume = 100;   // a device whose sound output forgets a volume set before it existed
        fake.listener.onPlaying(); assertEquals(0, fake.volume); assertTrue(NowPlaying.volume("get", -1).getBoolean("muted"));
        assertEquals("back to where it was", 100, NowPlaying.volume("unmute", -1).getInt("level"));
        fake.listener.onPaused(); fake.listener.onPlaying(); assertEquals("and it stays on", 100, fake.volume);
        NowPlaying.volume("set", 40); NowPlaying.volume("mute", -1);
        controller.newIntent(new Intent(Intent.ACTION_VIEW, Uri.parse("https://example.org/films/other.mp4")));
        assertEquals("the next video here has its sound", 40, fake.openedAtVolume); assertEquals("0@null", fake.opens.get(fake.opens.size() - 1));
        controller.pause().stop().destroy();
    }

    @Test public void replacementIntentChangesThePlaybackInstanceEvenForTheSameVideo() throws Exception {
        Uri uri = Uri.parse("https://example.org/films/clip.mp4");
        ActivityController<VideoPlayerActivity> controller = Robolectric.buildActivity(VideoPlayerActivity.class,
            new Intent(Intent.ACTION_VIEW, uri).putExtra(VideoPlayerActivity.EXTRA_PLAYBACK_INSTANCE, "first"));
        VideoPlayerActivity activity = controller.create().start().resume().visible().get();
        assertEquals("first", NowPlaying.apply(null).getString("instanceId"));
        activity.onNewIntent(new Intent(Intent.ACTION_VIEW, uri).putExtra(VideoPlayerActivity.EXTRA_PLAYBACK_INSTANCE, "second"));
        assertEquals("second", NowPlaying.apply(null).getString("instanceId"));
        assertTrue(NowPlaying.apply("stop", 0, 0, "first").getBoolean("ownershipLost"));
        assertFalse(activity.isFinishing());
        NowPlaying.apply("stop", 0, 0, "second");
        assertTrue(activity.isFinishing());
        controller.pause().stop().destroy();
    }

    @Test public void reservedLoadCannotReplaceAUserTakeoverOrSurviveStop() throws Exception {
        Uri uri = Uri.parse("https://example.org/films/clip.mp4");
        ActivityController<VideoPlayerActivity> controller = Robolectric.buildActivity(VideoPlayerActivity.class,
            new Intent(Intent.ACTION_VIEW, uri).putExtra(VideoPlayerActivity.EXTRA_PLAYBACK_INSTANCE, "old"));
        VideoPlayerActivity activity = controller.create().start().resume().visible().get();
        assertTrue(NowPlaying.reserve("old", "reserved", () -> true));
        assertFalse("only one conditional load can reserve the same player", NowPlaying.reserve("old", "competitor", () -> true));
        activity.onNewIntent(new Intent(Intent.ACTION_VIEW, uri).putExtra(VideoPlayerActivity.EXTRA_PLAYBACK_INSTANCE, "user"));
        activity.onNewIntent(new Intent(Intent.ACTION_VIEW, uri).putExtra(VideoPlayerActivity.EXTRA_PLAYBACK_INSTANCE, "reserved")
            .putExtra(VideoPlayerActivity.EXTRA_RESERVED_PLAYBACK, true));
        assertEquals("user", NowPlaying.apply(null).getString("instanceId"));
        assertTrue(NowPlaying.reserve("user", "next", () -> true));
        assertTrue(NowPlaying.apply("stop", 0, 0, "next").getBoolean("reservationCancelled"));
        activity.onNewIntent(new Intent(Intent.ACTION_VIEW, uri).putExtra(VideoPlayerActivity.EXTRA_PLAYBACK_INSTANCE, "next")
            .putExtra(VideoPlayerActivity.EXTRA_RESERVED_PLAYBACK, true));
        assertEquals("user", NowPlaying.apply(null).getString("instanceId"));
        assertFalse(activity.isFinishing());
        java.util.concurrent.atomic.AtomicBoolean approved = new java.util.concurrent.atomic.AtomicBoolean(true);
        assertTrue(NowPlaying.reserve("user", "revoked", approved::get));
        approved.set(false);
        activity.onNewIntent(new Intent(Intent.ACTION_VIEW, uri).putExtra(VideoPlayerActivity.EXTRA_PLAYBACK_INSTANCE, "revoked")
            .putExtra(VideoPlayerActivity.EXTRA_RESERVED_PLAYBACK, true));
        assertEquals("user", NowPlaying.apply(null).getString("instanceId"));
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
        assertEquals("an absolute scrub shows its net distance", -20_000, activity.skipMark().shownMs());
        NowPlaying.apply("skip", -10_000);
        assertEquals("a repeated backwards skip updates the requested target", -30_000, activity.skipMark().shownMs());
        controller.pause().stop().destroy();
    }

    @Test public void aPauseFromThePhoneLeavesThePictureAloneAndAPauseFromTheRemoteOpensTheOverlay() throws Exception {
        ActivityController<VideoPlayerActivity> controller = Robolectric.buildActivity(VideoPlayerActivity.class,
            new Intent(Intent.ACTION_VIEW, Uri.parse("https://example.org/films/clip.mp4")));
        VideoPlayerActivity activity = controller.create().start().resume().visible().get();
        fake.listener.onPlaying();
        org.robolectric.util.ReflectionHelpers.callInstanceMethod(activity, "hideOverlay");
        assertFalse(activity.overlayShown());
        NowPlaying.apply("pause");   // the phone's pause: the fake engine reports it at once
        assertFalse("no overlay and menu over the picture", activity.overlayShown());
        assertTrue("a small mark in the corner instead", activity.pauseBadgeShown());
        NowPlaying.apply("play");
        assertFalse("playing again clears the mark", activity.pauseBadgeShown());
        fake.playing = true;
        fake.listener.onPaused();   // a pause that did not come from the phone, as the TV remote's
        assertTrue("the remote's pause opens the overlay as before", activity.overlayShown());
        assertFalse(activity.pauseBadgeShown());
        controller.pause().stop().destroy();
    }

    @Test public void aPhonePauseOfAnAlreadyPausedVideoDoesNotSilenceTheNextRemotePause() throws Exception {
        ActivityController<VideoPlayerActivity> controller = Robolectric.buildActivity(VideoPlayerActivity.class,
            new Intent(Intent.ACTION_VIEW, Uri.parse("https://example.org/films/clip.mp4")));
        VideoPlayerActivity activity = controller.create().start().resume().visible().get();
        fake.listener.onPlaying();
        NowPlaying.apply("pause");   // pauses it
        fake.listener.onPlaying();
        fake.playing = false;
        NowPlaying.apply("pause");   // already paused: no event follows, so nothing may be left waiting
        fake.playing = true;
        org.robolectric.util.ReflectionHelpers.callInstanceMethod(activity, "hideOverlay");
        fake.listener.onPaused();
        assertTrue("the remote's pause still opens the overlay", activity.overlayShown());
        controller.pause().stop().destroy();
    }

    @Test public void openingEachVideoShowsItsNameBriefly() {
        ActivityController<VideoPlayerActivity> controller = Robolectric.buildActivity(VideoPlayerActivity.class,
            new Intent(Intent.ACTION_VIEW, Uri.parse("https://example.org/My%20video.mp4")));
        VideoPlayerActivity activity = controller.create().start().resume().visible().get();
        fake.listener.onPlaying();
        android.widget.TextView name = activity.findViewById(android.R.id.content).findViewWithTag("pause-title");
        assertEquals("My video.mp4", name.getText().toString());
        assertEquals(android.view.View.VISIBLE, name.getVisibility());
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(5500));
        assertEquals(android.view.View.GONE, name.getVisibility());
        activity.onNewIntent(new Intent(Intent.ACTION_VIEW, Uri.parse("https://example.org/Next.mp4")));
        fake.listener.onPlaying();
        assertEquals("Next.mp4", name.getText().toString());
        assertEquals(android.view.View.VISIBLE, name.getVisibility());
        controller.pause().stop().destroy();
    }

    @Test public void pauseShowsTheFileNameBrieflyAndControlsCanShowItAgain() throws Exception {
        ActivityController<VideoPlayerActivity> controller = Robolectric.buildActivity(VideoPlayerActivity.class,
            new Intent(Intent.ACTION_VIEW, Uri.parse("http://192.168.1.2/token/My%20video.mp4")));
        VideoPlayerActivity activity = controller.create().start().resume().visible().get();
        fake.listener.onPlaying();
        org.robolectric.util.ReflectionHelpers.callInstanceMethod(activity, "hideOverlay");
        NowPlaying.apply("pause");
        android.widget.TextView name = activity.findViewById(android.R.id.content).findViewWithTag("pause-title");
        assertEquals("My video.mp4", name.getText().toString());
        assertEquals(android.view.View.VISIBLE, name.getVisibility());
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(5500));
        assertEquals(android.view.View.GONE, name.getVisibility());
        org.robolectric.util.ReflectionHelpers.callInstanceMethod(activity,"showOverlay",org.robolectric.util.ReflectionHelpers.ClassParameter.from(boolean.class,false));
        assertTrue(activity.overlayShown());
        android.widget.TextView title = org.robolectric.util.ReflectionHelpers.getField(activity,"titleView");
        assertEquals("My video.mp4",title.getText().toString());
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(6));
        assertTrue("controls opened while paused remain available",activity.overlayShown());
        NowPlaying.apply("play");
        org.robolectric.util.ReflectionHelpers.callInstanceMethod(activity, "hideOverlay");
        activity.dispatchKeyEvent(new android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN,android.view.KeyEvent.KEYCODE_DPAD_CENTER));
        assertTrue(activity.overlayShown());
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(5500));
        assertFalse("untouched controls fade after remote pause",activity.overlayShown());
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
