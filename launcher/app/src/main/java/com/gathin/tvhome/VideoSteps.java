package com.gathin.tvhome;

import java.util.Locale;

/**
 * How the More panel's values step with ◀ ▶ (docs/plans/2026-12-11-video-vlc-parity-extras.md, "Stepping values").
 * Presets move one step per press and stop at the ends; the audio delay moves by {@link VideoKeys#delayStepMs} and is
 * clamped to ±{@link #DELAY_LIMIT_MS}.
 */
final class VideoSteps {
    private VideoSteps() { }

    static final float[] SPEEDS = {0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f};
    static final long DELAY_LIMIT_MS = 5_000;
    private static final String NBSP = " ";

    /** The speed one step from {@code current} in {@code direction} (-1 or +1), held at the ends. */
    static float stepSpeed(float current, int direction) {
        int index = speedIndex(current) + Integer.signum(direction);
        return SPEEDS[Math.max(0, Math.min(SPEEDS.length - 1, index))];
    }

    /** The index of the preset nearest {@code speed}. */
    static int speedIndex(float speed) {
        int best = 0;
        for (int i = 1; i < SPEEDS.length; i++) if (Math.abs(SPEEDS[i] - speed) < Math.abs(SPEEDS[best] - speed)) best = i;
        return best;
    }

    static boolean speedAtEnd(float speed, int direction) {
        int index = speedIndex(speed);
        return direction < 0 ? index == 0 : index == SPEEDS.length - 1;
    }

    static VideoPicture stepPicture(VideoPicture current, int direction) {
        VideoPicture[] all = VideoPicture.values();
        int index = Math.max(0, Math.min(all.length - 1, current.ordinal() + Integer.signum(direction)));
        return all[index];
    }

    static boolean pictureAtEnd(VideoPicture picture, int direction) {
        return direction < 0 ? picture.ordinal() == 0 : picture.ordinal() == VideoPicture.values().length - 1;
    }

    /** The audio delay after one press or repeat, clamped to ±5 s. Positive means the sound comes later. */
    static long stepDelay(long currentMs, int direction, int repeatCount) {
        long next = currentMs + Integer.signum(direction) * VideoKeys.delayStepMs(repeatCount);
        return Math.max(-DELAY_LIMIT_MS, Math.min(DELAY_LIMIT_MS, next));
    }

    static boolean delayAtEnd(long ms, int direction) { return direction < 0 ? ms <= -DELAY_LIMIT_MS : ms >= DELAY_LIMIT_MS; }

    /** 0.5×, 0.75×, 1×, 1.25×, 2×: no trailing zeros, the same in every language. */
    static String speedText(float speed) {
        String number = String.format(Locale.ROOT, "%.2f", speed).replaceAll("0+$", "").replaceAll("\\.$", "");
        return number + "×";
    }

    /** +150 ms, −150 ms (a real minus sign) or 0 ms, with a non-breaking space before the unit. */
    static String delayText(long ms) {
        String sign = ms > 0 ? "+" : ms < 0 ? "−" : "";
        return sign + Math.abs(ms) + NBSP + "ms";
    }
}
