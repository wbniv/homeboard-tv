package com.gathin.tvhome;

import org.junit.Test;
import static org.junit.Assert.*;

/** A paused video is not an absent TV (Will: "phone and tv stopped responding after being paused for many minutes"). */
public class StreamIdleTest {
    private static final long MIN = 60_000;

    @Test public void aPausedVideoThatTheTvStillShowsIsNeverIdleHoweverLongItIsQuiet() {
        for (long quiet : new long[]{3 * MIN, 6 * MIN, 30 * MIN, 600 * MIN})
            assertFalse("quiet for " + quiet / MIN + " min", StreamIdle.shouldStop(0, 0, quiet, true, true));
    }

    @Test public void aQuietServerWithNoTvShowingTheFileEndsAfterTwoMinutes() {
        assertFalse(StreamIdle.shouldStop(0, 0, StreamIdle.IDLE_STOP_MS, true, false));
        assertTrue(StreamIdle.shouldStop(0, 0, StreamIdle.IDLE_STOP_MS + 1, true, false));
    }

    @Test public void aTvThatNeverAskedEndsAfterAMinute() {
        assertFalse(StreamIdle.shouldStop(0, 0, StreamIdle.NEVER_ASKED_MS, false, false));
        assertTrue(StreamIdle.shouldStop(0, 0, StreamIdle.NEVER_ASKED_MS + 1, false, false));
    }

    @Test public void aRequestStillInFlightKeepsTheStreamEvenWhenQuiet() {
        assertFalse(StreamIdle.shouldStop(1, 0, 30 * MIN, true, false));
    }
}
