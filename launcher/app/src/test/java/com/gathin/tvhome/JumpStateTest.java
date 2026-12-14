package com.gathin.tvhome;

import org.junit.Test;
import static org.junit.Assert.*;

public class JumpStateTest {
    @Test public void repeatedRequestsKeepOriginAndClampTarget() {
        JumpState state = new JumpState();
        state.request(120_000, 180_000, 600_000, 0);
        state.request(120_000, state.relativeTarget(120_000, -100_000), 600_000, 100);
        assertEquals(120_000, state.origin());
        assertEquals(80_000, state.target());
        assertEquals(-40_000, state.distance());
        state.request(120_000, 999_000, 600_000, 200);
        assertEquals(599_000, state.target());
    }
    @Test public void reportsConfirmArrivalAndHoldBeforeHiding() {
        JumpState state = new JumpState();
        state.request(120_000, 80_000, 600_000, 0);
        state.tick(100);
        assertEquals(JumpState.Phase.PENDING, state.phase());
        state.report(80_000, true, 200);
        assertEquals(JumpState.Phase.PENDING, state.phase());
        assertEquals("the dashed route starts at the original position until arrival is confirmed", 120_000, state.visualPosition());
        state.report(80_200, true, 300);
        assertEquals(JumpState.Phase.ARRIVED, state.phase());
        assertEquals(80_200, state.visualPosition());
        state.tick(3299);
        assertEquals(JumpState.Phase.ARRIVED, state.phase());
        state.tick(3300);
        assertEquals(JumpState.Phase.HIDDEN, state.phase());
    }
    @Test public void timeoutDoesNotPretendThePlayerArrived() {
        JumpState state = new JumpState();
        state.request(120_000, 80_000, 600_000, 0);
        state.tick(SeekTarget.GIVE_UP_MS + 1);
        assertEquals(JumpState.Phase.FAILED, state.phase());
        assertEquals(120_000, state.confirmed());
    }
}
