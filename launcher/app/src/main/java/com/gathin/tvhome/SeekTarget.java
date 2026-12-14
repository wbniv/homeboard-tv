package com.gathin.tvhome;

/**
 * Where a seek or skip asked the TV to go, and whether the TV has got there (docs/plans/2026-12-13-scrubber-pending-target.md). The
 * screen shows the target until this says it arrived, instead of snapping back to the position the TV still reports. Plain Java, with
 * the clock passed in, so every case is a unit test. The TV cannot push, so arrival is judged from its status polls.
 */
final class SeekTarget {
    enum Outcome { NONE, PENDING, ARRIVED, FAILED }

    /** Within this of the target counts as there. */
    static final long TOLERANCE_MS = 1_500;
    /** A failure guard, never the success path: a target the TV has not reached by now is given up. */
    static final long GIVE_UP_MS = 20_000;
    /** A skip must not land on the last second, where the player would end. */
    static final long END_MARGIN_MS = 1_000;

    private long target = -1, startedAt, nearAt;
    private boolean nearSeen;

    /** The pending target in milliseconds, or -1 for none. */
    synchronized long target() { return target; }

    synchronized boolean pending() { return target >= 0; }

    /** A buffering receiver cannot confirm arrival; it can only time out. */
    synchronized Outcome timeout(long now) {
        if (target < 0) return Outcome.NONE;
        if (now - startedAt <= GIVE_UP_MS) return Outcome.PENDING;
        target = -1; nearSeen = false; return Outcome.FAILED;
    }

    /** A seek to an absolute position. */
    synchronized void seek(long positionMs, long lengthMs, long now) { begin(clamp(positionMs, lengthMs), now); }

    /** A skip by {@code deltaMs}: from the pending target when there is one, so quick taps add up, else from where the TV is. */
    synchronized void skip(long deltaMs, long positionMs, long lengthMs, long now) { begin(clamp((target >= 0 ? target : positionMs) + deltaMs, lengthMs), now); }

    /** Takes one status of the TV's player. ARRIVED and FAILED clear the target. */
    synchronized Outcome status(long positionMs, boolean playing, long now) {
        if (target < 0) return Outcome.NONE;
        Outcome outcome = Outcome.PENDING;
        if (Math.abs(positionMs - target) <= TOLERANCE_MS) {
            // There: paused is enough. Playing must also have moved on since the first time it was seen there, so a position the TV
            // reports while it is still buffering the new spot does not count.
            if (!playing) outcome = Outcome.ARRIVED;
            else if (nearSeen && positionMs > nearAt) outcome = Outcome.ARRIVED;
            else { nearSeen = true; nearAt = positionMs; }
        } else nearSeen = false;
        if (outcome == Outcome.PENDING && now - startedAt > GIVE_UP_MS) outcome = Outcome.FAILED;
        if (outcome != Outcome.PENDING) { target = -1; nearSeen = false; }
        return outcome;
    }

    /** Forgets any target (the stream ended). */
    synchronized void clear() { target = -1; nearSeen = false; }

    private void begin(long to, long now) { target = to; startedAt = now; nearSeen = false; }

    private static long clamp(long ms, long lengthMs) {
        long top = lengthMs > 0 ? Math.max(0, lengthMs - END_MARGIN_MS) : Long.MAX_VALUE;
        return Math.max(0, Math.min(ms, top));
    }
}
