package com.gathin.tvhome;

/**
 * When the phone's stream service gives up for want of a TV (docs/plans/2026-12-13-stream-from-phone.md). A TV that has the file open and is
 * paused asks for nothing once its buffer is full, which is a quiet server and not an absent TV, so the service only goes by the server's quiet when
 * the TV's own status does not show this file. Plain Java, clock passed in.
 */
final class StreamIdle {
    /** Quiet for this long, with nothing in flight, after the TV has asked: it has gone. */
    static final long IDLE_STOP_MS = 120_000;
    /** The TV never asked for the file within this long of the start. */
    static final long NEVER_ASKED_MS = 60_000;
    /** Polls of the TV in a row that fail before it no longer counts as showing the file (it was switched off or left the network). */
    static final int UNREACHABLE_POLLS = 120;

    private StreamIdle() { }

    static boolean shouldStop(int activeRequests, long lastRequestAtMs, long nowMs, boolean asked, boolean tvShowsThisFile) {
        if (tvShowsThisFile) return false;
        return activeRequests == 0 && nowMs - lastRequestAtMs > (asked ? IDLE_STOP_MS : NEVER_ASKED_MS);
    }
}
