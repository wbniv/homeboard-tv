package com.gathin.tvhome;

import org.junit.Test;
import static org.junit.Assert.*;
import static com.gathin.tvhome.SeekTarget.Outcome.*;

/** The scrubber's target stays until the TV has really got there; a stale position never makes it snap back. */
public class SeekTargetTest {
    private static final long LENGTH = 2_700_000;

    @Test public void noTargetMeansNothingToJudge() {
        assertEquals(NONE, new SeekTarget().status(1_000, true, 0));
        assertEquals(-1, new SeekTarget().target());
    }

    @Test public void aStalePositionKeepsTheTargetPending() {
        SeekTarget t = new SeekTarget(); t.seek(1_900_000, LENGTH, 0);
        assertEquals(PENDING, t.status(724_000, true, 300));   // the TV still reports where it was
        assertEquals(PENDING, t.status(725_000, true, 600));
        assertEquals("the target stays", 1_900_000, t.target());
    }

    @Test public void arrivalNeedsTheTvToBePlayingAtTheTargetAndMovingOn() {
        SeekTarget t = new SeekTarget(); t.seek(1_900_000, LENGTH, 0);
        assertEquals("first sight at the new spot: maybe still buffering", PENDING, t.status(1_900_100, true, 300));
        assertEquals("the same position again is not moving", PENDING, t.status(1_900_100, true, 600));
        assertEquals("now it has moved on", ARRIVED, t.status(1_901_400, true, 900));
        assertEquals("arrival clears the target", -1, t.target());
    }

    @Test public void pausedAtTheTargetIsThereAtOnce() {
        SeekTarget t = new SeekTarget(); t.seek(60_000, LENGTH, 0);
        assertEquals(ARRIVED, t.status(60_300, false, 300));
    }

    @Test public void leavingTheSpotBeforeItMovedOnStartsTheCheckAgain() {
        SeekTarget t = new SeekTarget(); t.seek(1_000_000, LENGTH, 0);
        assertEquals(PENDING, t.status(1_000_000, true, 300));
        assertEquals("pulled away again", PENDING, t.status(500_000, true, 600));
        assertEquals("seen there once more, not yet moved", PENDING, t.status(1_000_200, true, 900));
        assertEquals(ARRIVED, t.status(1_001_200, true, 1_200));
    }

    @Test public void quickSkipsAddUpFromThePreviousTarget() {
        SeekTarget t = new SeekTarget();
        t.skip(30_000, 724_000, LENGTH, 0);
        t.skip(30_000, 724_000, LENGTH, 100);   // the TV has not moved yet
        t.skip(30_000, 724_000, LENGTH, 200);
        assertEquals("one target, 90 s on", 814_000, t.target());
    }

    @Test public void aSkipWithNothingPendingStartsFromThePosition() {
        SeekTarget t = new SeekTarget(); t.skip(-10_000, 724_000, LENGTH, 0);
        assertEquals(714_000, t.target());
    }

    @Test public void theTargetStaysInsideTheVideo() {
        SeekTarget t = new SeekTarget();
        t.skip(-10_000, 3_000, LENGTH, 0); assertEquals("not before the start", 0, t.target());
        t.seek(9_999_999, LENGTH, 0); assertEquals("a second short of the end", LENGTH - 1_000, t.target());
        SeekTarget unknown = new SeekTarget(); unknown.skip(30_000, 0, 0, 0); assertEquals("an unknown length has no top", 30_000, unknown.target());
    }

    @Test public void aTargetTheTvNeverReachesIsGivenUpAfterTheGuard() {
        SeekTarget t = new SeekTarget(); t.seek(1_900_000, LENGTH, 0);
        assertEquals(PENDING, t.status(724_000, true, SeekTarget.GIVE_UP_MS));
        assertEquals(FAILED, t.status(724_000, true, SeekTarget.GIVE_UP_MS + 1));
        assertEquals(-1, t.target());
    }

    @Test public void eachNewSkipRestartsTheGuard() {
        SeekTarget t = new SeekTarget(); t.seek(1_000_000, LENGTH, 0);
        t.skip(30_000, 0, LENGTH, 15_000);
        assertEquals(PENDING, t.status(0, true, 30_000));
        assertEquals(FAILED, t.status(0, true, 15_000 + SeekTarget.GIVE_UP_MS + 1));
    }

    @Test public void clearForgetsTheTarget() {
        SeekTarget t = new SeekTarget(); t.seek(10_000, LENGTH, 0); t.clear();
        assertFalse(t.pending());
    }
}
