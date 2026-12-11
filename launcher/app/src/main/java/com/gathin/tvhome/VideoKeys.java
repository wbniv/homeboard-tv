package com.gathin.tvhome;

import android.view.KeyEvent;

/** The remote's keys, as the video player reads them. */
final class VideoKeys {
    private VideoKeys() { }

    /** Seek step for a held key: 10 s, then 30 s after 5 repeats, then 60 s after 15. */
    static long seekStepMs(int repeatCount) { return repeatCount < 5 ? 10_000 : repeatCount < 15 ? 30_000 : 60_000; }

    /** Audio delay step for a held key in the More panel: 50 ms, then 250 ms after 10 repeats. */
    static long delayStepMs(int repeatCount) { return repeatCount < 10 ? 50 : 250; }

    /** +1 to seek forward, -1 back, 0 for any other key. */
    static int seekDirection(int keyCode) {
        return switch (keyCode) {
            case KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_MEDIA_FAST_FORWARD, KeyEvent.KEYCODE_MEDIA_STEP_FORWARD -> 1;
            case KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_MEDIA_REWIND, KeyEvent.KEYCODE_MEDIA_STEP_BACKWARD -> -1;
            default -> 0;
        };
    }

    /** Keys that flip between playing and paused. */
    static boolean toggles(int keyCode) {
        return keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER
                || keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER || keyCode == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
                || keyCode == KeyEvent.KEYCODE_SPACE || keyCode == KeyEvent.KEYCODE_HEADSETHOOK;
    }
}
