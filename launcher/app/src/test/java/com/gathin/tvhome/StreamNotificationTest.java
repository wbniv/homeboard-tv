package com.gathin.tvhome;

import android.app.Notification;
import android.media.session.PlaybackState;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.util.ReflectionHelpers;
import org.robolectric.util.ReflectionHelpers.ClassParameter;
import static org.junit.Assert.*;

/** The stream notification is a remote (Will: "can we add (some?) vtr controls there? instead of just Stop word"), private on the lock screen. */
@RunWith(RobolectricTestRunner.class) @Config(sdk = 34)
public class StreamNotificationTest {
    private Notification built(StreamService service, String name) {
        ReflectionHelpers.callInstanceMethod(service, "startSession");
        return ReflectionHelpers.callInstanceMethod(service, "notification", ClassParameter.from(String.class, name), ClassParameter.from(String.class, "Streaming to Bedroom TV"));
    }

    @Test public void itIsAMediaRemoteWithBackPlayForwardAndStop() throws Exception {
        StreamService service = Robolectric.buildService(StreamService.class).create().get();
        StreamFileServer.Source source = new StreamFileServer.Source() {
            public long size() { return 1; }
            public String mime() { return "video/mp4"; }
            public int read(long position, byte[] buffer, int offset, int length) { return -1; }
            public void close() { }
        };
        try (StreamFileServer server = new StreamFileServer(source, java.net.InetAddress.getLoopbackAddress(), null, "video.mp4", System::currentTimeMillis)) {
            ReflectionHelpers.setField(service, "server", server);
            StreamService.state = "serving";
            Notification n = built(service, "Survivor.S51E12.mkv");
            assertEquals("android.app.Notification$MediaStyle", n.extras.getString(Notification.EXTRA_TEMPLATE));
            assertNotNull("tied to a media session, so the lock screen and the seek bar can use it", n.extras.get(Notification.EXTRA_MEDIA_SESSION));
            assertEquals(4, n.actions.length);
            assertEquals("Back 10 seconds", n.actions[0].title.toString());
            assertEquals("Play", n.actions[1].title.toString());
            assertEquals("Forward 30 seconds", n.actions[2].title.toString());
            assertEquals("Stop", n.actions[3].title.toString());
        } finally { ReflectionHelpers.setField(service, "server", null); StreamService.state = "ended"; }
    }

    @Test public void theFileNameIsNotOnALockScreenThatHidesContent() {
        StreamService service = Robolectric.buildService(StreamService.class).create().get();
        Notification n = built(service, "Survivor.S51E12.mkv");
        assertEquals(Notification.VISIBILITY_PRIVATE, n.visibility);
        assertNotNull(n.publicVersion);
        String shown = String.valueOf(n.publicVersion.extras.getCharSequence(Notification.EXTRA_TITLE)) + n.publicVersion.extras.getCharSequence(Notification.EXTRA_TEXT);
        assertFalse("the public version names no file: " + shown, shown.contains("Survivor"));
        assertEquals("Survivor.S51E12.mkv", n.extras.getCharSequence(Notification.EXTRA_TITLE).toString());
    }

    private void resetTv() { StreamService.SEEK.clear(); StreamService.tvActive = false; StreamService.tvPlaying = false; StreamService.tvLengthMs = 0; StreamService.tvPositionMs = 0; }

    /** Will, 2026-12-13: the card's bar jumped back after a drag. The card was refreshed only on the next poll, up to a second later; a seek now refreshes it at once. */
    @Test public void aSeekRefreshesTheCardAtOnceNotOnTheNextPoll() {
        StreamService service = Robolectric.buildService(StreamService.class).create().get();
        ReflectionHelpers.callInstanceMethod(service, "startSession");
        try {
            assertNotNull("the static seek path can reach the service", ReflectionHelpers.getStaticField(StreamService.class, "transportHook"));
            final int[] refreshes = {0};
            ReflectionHelpers.setStaticField(StreamService.class, "transportHook", (Runnable) () -> refreshes[0]++);
            StreamService.tvActive = true; StreamService.tvPlaying = true; StreamService.tvLengthMs = 3_885_000; StreamService.tvPositionMs = 1_000_000;
            StreamService.seek(2_400_000);
            assertEquals("the card is refreshed by the seek itself", 1, refreshes[0]);
            StreamService.skip(30_000);
            assertEquals("and by a skip", 2, refreshes[0]);
        } finally { ReflectionHelpers.setStaticField(StreamService.class, "transportHook", null); resetTv(); }
    }

    @Test public void theCardShowsTheTargetAsBufferingUntilTheTvArrives() {
        StreamService service = Robolectric.buildService(StreamService.class).create().get();
        try {
            StreamService.tvActive = true; StreamService.tvPlaying = true; StreamService.tvLengthMs = 3_885_000; StreamService.tvPositionMs = 1_000_000;
            assertEquals(PlaybackState.STATE_PLAYING, service.playbackState().getState());
            assertEquals(1_000_000, service.playbackState().getPosition());
            StreamService.seek(2_400_000);
            PlaybackState card = service.playbackState();
            assertEquals("the bar stays at the target", 2_400_000, card.getPosition());
            assertEquals("and does not run on from the old position", PlaybackState.STATE_BUFFERING, card.getState());
            assertEquals(0f, card.getPlaybackSpeed(), 0);
        } finally { resetTv(); }
    }
}
