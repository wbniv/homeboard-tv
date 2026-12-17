package com.gathin.tvhome;

import java.util.function.LongSupplier;

/**
 * How long to wait for a screen that stops answering, the same for every kind of screen. One missed reply means nothing. After a few
 * seconds the page says the screen isn't answering, and after two minutes the screen is given up; until then it picks up where it was.
 */
final class Patience {
    enum Verdict { FINE, QUIET, GONE }
    static final long QUIET_MS = 5_000, GONE_MS = 120_000;
    private final LongSupplier clock;
    private long lastAnswer;

    Patience(LongSupplier clock) { this.clock = clock; lastAnswer = clock.getAsLong(); }

    synchronized void answered() { lastAnswer = clock.getAsLong(); }
    /** What to make of a missed reply now. */
    synchronized Verdict missed() {
        long silent = clock.getAsLong() - lastAnswer;
        return silent >= GONE_MS ? Verdict.GONE : silent >= QUIET_MS ? Verdict.QUIET : Verdict.FINE;
    }
}
