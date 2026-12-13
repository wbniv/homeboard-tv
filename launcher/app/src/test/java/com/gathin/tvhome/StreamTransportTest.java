package com.gathin.tvhome;

import android.media.session.PlaybackState;
import org.junit.Test;
import static org.junit.Assert.*;

/** What the stream notification, the lock screen and a headset button are told about the TV's player. */
public class StreamTransportTest {
    @Test public void bufferingUntilTheTvShowsTheFileAndWhileASeekIsOnItsWay() {
        assertEquals(PlaybackState.STATE_BUFFERING, StreamTransport.state(false, false, false));
        assertEquals(PlaybackState.STATE_BUFFERING, StreamTransport.state(false, true, false));
        assertEquals("a seek on its way", PlaybackState.STATE_BUFFERING, StreamTransport.state(true, true, true));
    }

    @Test public void playingAndPausedFollowTheTv() {
        assertEquals(PlaybackState.STATE_PLAYING, StreamTransport.state(true, true, false));
        assertEquals(PlaybackState.STATE_PAUSED, StreamTransport.state(true, false, false));
    }

    @Test public void positionAdvancesOnlyWhilePlaying() {
        assertEquals(1f, StreamTransport.speed(PlaybackState.STATE_PLAYING), 0);
        assertEquals(0f, StreamTransport.speed(PlaybackState.STATE_PAUSED), 0);
        assertEquals(0f, StreamTransport.speed(PlaybackState.STATE_BUFFERING), 0);
    }

    @Test public void theBarStaysAtTheTargetWhileASeekIsOnItsWayAndFollowsTheTvAfter() {
        assertEquals("pending: the target, not the TV's old position", 2_400_000, StreamTransport.position(true, 2_400_000, 1_000_000));
        assertEquals("arrived: the TV's position", 2_401_000, StreamTransport.position(false, -1, 2_401_000));
        assertEquals("a stale target is ignored once nothing is pending", 1_000_000, StreamTransport.position(false, 2_400_000, 1_000_000));
        assertEquals("pending without a target falls back to the TV", 1_000_000, StreamTransport.position(true, -1, 1_000_000));
    }

    @Test public void backAndForwardAreCustomKeysOnlyOnceASeekIsPossible() {
        assertTrue(StreamTransport.skipKeys(true, 3_885_000));
        assertFalse("no TV yet", StreamTransport.skipKeys(false, 3_885_000));
        assertFalse("no length yet", StreamTransport.skipKeys(true, 0));
    }

    @Test public void everyKeyOnceTheTvHasTheFileAndItsLengthAndOnlyStopBefore() {
        long all = StreamTransport.keys(true, 3_885_000);
        for (long key : new long[]{PlaybackState.ACTION_PLAY, PlaybackState.ACTION_PAUSE, PlaybackState.ACTION_STOP, PlaybackState.ACTION_REWIND, PlaybackState.ACTION_FAST_FORWARD, PlaybackState.ACTION_SEEK_TO})
            assertTrue("key " + key, (all & key) != 0);
        assertEquals("no TV yet", PlaybackState.ACTION_STOP, StreamTransport.keys(false, 3_885_000));
        assertEquals("no length yet, so nothing to seek in", PlaybackState.ACTION_STOP, StreamTransport.keys(true, 0));
    }
}
