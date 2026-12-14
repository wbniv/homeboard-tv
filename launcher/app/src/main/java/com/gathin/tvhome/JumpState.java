package com.gathin.tvhome;

/** TV jump feedback, keeping the requested target distinct from player reports. */
final class JumpState {
    enum Phase { HIDDEN, PENDING, ARRIVED, FAILED }
    static final long HOLD_MS = 3000;
    private final SeekTarget seek = new SeekTarget();
    private Phase phase = Phase.HIDDEN;
    private long origin, target, confirmed, length, finished, started;

    void request(long position, long requested, long duration, long now) {
        if (phase != Phase.PENDING) origin = Math.max(0, position);
        confirmed = Math.max(0, position);
        length = Math.max(0, duration);
        seek.seek(requested, duration, now);
        target = seek.target();
        started = now;
        phase = Phase.PENDING;
    }
    long relativeTarget(long position, long delta) {
        return Math.max(0, (phase == Phase.PENDING ? target : position) + delta);
    }
    void report(long position, boolean playing, long now) {
        confirmed = Math.max(0, position);
        if (phase == Phase.PENDING) {
            SeekTarget.Outcome outcome = seek.status(confirmed, playing, now);
            if (outcome == SeekTarget.Outcome.ARRIVED) { phase = Phase.ARRIVED; finished = now; }
            else if (outcome == SeekTarget.Outcome.FAILED) { phase = Phase.FAILED; finished = now; }
        }
        tick(now);
    }
    void tick(long now) {
        if (phase == Phase.PENDING && now - started > SeekTarget.GIVE_UP_MS) { seek.clear(); phase = Phase.FAILED; finished = now; }
        if ((phase == Phase.ARRIVED || phase == Phase.FAILED) && now - finished >= HOLD_MS) phase = Phase.HIDDEN;
    }
    Phase phase() { return phase; }
    long origin() { return origin; }
    long target() { return target; }
    long confirmed() { return confirmed; }
    /** Keep the route visible until the seek has actually been confirmed. */
    long visualPosition() { return phase == Phase.PENDING ? origin : confirmed; }
    long length() { return length; }
    long finished() { return finished; }
    long distance() { return target - origin; }
}
