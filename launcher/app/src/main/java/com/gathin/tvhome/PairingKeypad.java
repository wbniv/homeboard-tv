package com.gathin.tvhome;

import android.view.KeyEvent;

/**
 * The keypad Homeboard draws over Android's pairing screen, as a model with no views: the 6‑digit Wi‑Fi pairing code, or
 * a port when mDNS shows nothing (docs/plans/2026-12-19-tv-cleanup-on-the-tv.md, step 4).
 *
 * <p>Left and Right choose a key, OK presses it, a number button types its digit, Back closes the keypad. Up and Down
 * are swallowed so the Settings screen below never moves: if it lost the front, Android would cancel the code.
 * Every other key (Home, volume, power) passes through. The typed digits never leave this object except through
 * {@link #complete()} and are never logged.
 */
final class PairingKeypad {
    enum Field {
        CODE(6, 6), PORT(1, 5);
        final int min, max;
        Field(int min, int max) { this.min = min; this.max = max; }
    }

    /** What a key did. */
    enum Result { PASS, CHANGED, COMPLETE, CANCEL }

    /** The keys on screen, left to right: 1 … 9, 0, delete, and for a port, done. */
    static final char DELETE = '⌫', DONE = '✓';

    final Field field;
    private final char[] keys;
    private final StringBuilder typed = new StringBuilder();
    private int focus;
    /** The last DOWN this keypad took, so its UP is taken too and never reaches the screen below. */
    private int takenDown = -1;

    PairingKeypad(Field field) {
        this.field = field;
        keys = field == Field.CODE ? "1234567890⌫".toCharArray() : "1234567890⌫✓".toCharArray();
    }

    char[] keys() { return keys.clone(); }
    int focus() { return focus; }
    String typed() { return typed.toString(); }
    /** For the slots on screen: how many digits are typed, never which. */
    int length() { return typed.length(); }
    boolean full() { return typed.length() >= field.max; }

    /** The finished entry, or null while it is not one. */
    String complete() {
        return typed.length() >= field.min && typed.length() <= field.max ? typed.toString() : null;
    }

    /** Starts again after a wrong code: Android shows a new one. */
    void clear() { typed.setLength(0); focus = 0; }

    Result key(int keyCode, int action) {
        if (action == KeyEvent.ACTION_UP) {
            if (keyCode == takenDown) { takenDown = -1; return Result.CHANGED; }
            return taken(keyCode) ? Result.CHANGED : Result.PASS;
        }
        if (action != KeyEvent.ACTION_DOWN) return taken(keyCode) ? Result.CHANGED : Result.PASS;
        Result r = down(keyCode);
        if (r != Result.PASS) takenDown = keyCode;
        return r;
    }

    private static boolean taken(int keyCode) {
        return keyCode == KeyEvent.KEYCODE_DPAD_LEFT || keyCode == KeyEvent.KEYCODE_DPAD_RIGHT
                || keyCode == KeyEvent.KEYCODE_DPAD_UP || keyCode == KeyEvent.KEYCODE_DPAD_DOWN
                || keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER
                || keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER || keyCode == KeyEvent.KEYCODE_BACK
                || keyCode == KeyEvent.KEYCODE_DEL || digit(keyCode) >= 0;
    }

    private Result down(int keyCode) {
        int d = digit(keyCode);
        if (d >= 0) return type((char) ('0' + d));
        switch (keyCode) {
            case KeyEvent.KEYCODE_DPAD_LEFT: focus = Math.max(0, focus - 1); return Result.CHANGED;
            case KeyEvent.KEYCODE_DPAD_RIGHT: focus = Math.min(keys.length - 1, focus + 1); return Result.CHANGED;
            case KeyEvent.KEYCODE_DPAD_UP: case KeyEvent.KEYCODE_DPAD_DOWN: return Result.CHANGED;
            case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER: case KeyEvent.KEYCODE_NUMPAD_ENTER:
                return press(keys[focus]);
            case KeyEvent.KEYCODE_DEL: return press(DELETE);
            case KeyEvent.KEYCODE_BACK: return Result.CANCEL;
            default: return Result.PASS;
        }
    }

    private Result press(char key) {
        if (key == DELETE) { if (typed.length() > 0) typed.setLength(typed.length() - 1); return Result.CHANGED; }
        if (key == DONE) return complete() != null ? Result.COMPLETE : Result.CHANGED;
        return type(key);
    }

    private Result type(char digit) {
        if (full()) return field == Field.CODE ? Result.COMPLETE : Result.CHANGED;
        typed.append(digit);
        if (field == Field.CODE && full()) return Result.COMPLETE;
        if (field == Field.PORT && Integer.parseInt(typed.toString()) > 65535) { typed.setLength(typed.length() - 1); }
        return Result.CHANGED;
    }

    static int digit(int keyCode) {
        if (keyCode >= KeyEvent.KEYCODE_0 && keyCode <= KeyEvent.KEYCODE_9) return keyCode - KeyEvent.KEYCODE_0;
        if (keyCode >= KeyEvent.KEYCODE_NUMPAD_0 && keyCode <= KeyEvent.KEYCODE_NUMPAD_9) return keyCode - KeyEvent.KEYCODE_NUMPAD_0;
        return -1;
    }
}
