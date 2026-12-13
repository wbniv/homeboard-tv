package com.gathin.tvhome;

/** The amount the TV's big skip mark shows: skips that follow each other add up, a pause or a change of direction starts again. Plain Java, clock passed in. */
final class SkipTotal {
    /** Skips closer together than this add up. */
    static final long WINDOW_MS = 1_200;
    private long total, last = -1;
    private boolean forward;

    /** Adds a skip (negative is back) at {@code nowMs} and returns the signed total to show: positive is forward. */
    synchronized long add(long deltaMs, long nowMs) {
        boolean ahead = deltaMs > 0;
        if (last < 0 || nowMs - last > WINDOW_MS || ahead != forward) total = 0;
        forward = ahead; last = nowMs;
        total += Math.abs(deltaMs);
        return ahead ? total : -total;
    }

    /** "30 s" up to 99 s, then minutes and seconds ("2:10"). */
    static String label(long signedMs) {
        long seconds = Math.abs(signedMs) / 1000;
        return seconds < 100 ? seconds + " s" : String.format(java.util.Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60);
    }
}
