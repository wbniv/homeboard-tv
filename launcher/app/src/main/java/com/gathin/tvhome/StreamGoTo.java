package com.gathin.tvhome;

/**
 * What has been typed into Go to a time (docs/plans/2026-12-17-add-screen-while-streaming.md, items 8 to 10). Digits fill in from the right, as
 * on a microwave: 3, 1, 0, 7 is 31:07, and a fifth digit makes the hours, so the keypad reaches 9:59:59. As on a microwave, a pair above 59
 * still counts: 9, 9 is 99 seconds, 1:39.
 */
final class StreamGoTo {
    /** h:mm:ss, one digit of hours: the mockup shows 0:31:07 for 3, 1, 0, 7. */
    static final int DIGITS = 5;
    private final StringBuilder typed = new StringBuilder();

    /** Adds a digit on the right. Once all five are in, more are ignored, as on a microwave. A lone 0 is the beginning. */
    void type(int digit) {
        if (digit < 0 || digit > 9 || typed.length() >= DIGITS) return;
        typed.append((char) ('0' + digit));
    }
    void delete() { if (typed.length() > 0) typed.setLength(typed.length() - 1); }
    boolean empty() { return typed.length() == 0; }
    String typed() { return typed.toString(); }

    /** The five places h:mm:ss, the untyped ones as zeros. */
    private String places() { return "0".repeat(DIGITS - typed.length()) + typed; }

    /** The position the typed digits stand for, in milliseconds. */
    long positionMs() {
        String s = places();
        long h = s.charAt(0) - '0', m = Integer.parseInt(s.substring(1, 3)), sec = Integer.parseInt(s.substring(3, 5));
        return (h * 3600 + m * 60 + sec) * 1000;
    }

    /** As shown: always h:mm:ss. */
    String shown() { String s = places(); return s.charAt(0) + ":" + s.substring(1, 3) + ":" + s.substring(3, 5); }
    /** How many characters at the start of {@link #shown()} were not typed, so they are drawn dimmed: the "0:" of 0:31:07. */
    int untypedChars() { return UNTYPED_CHARS[DIGITS - typed.length()]; }
    /** Where each digit starts in h:mm:ss, and its whole length when nothing is typed. */
    private static final int[] UNTYPED_CHARS = {0, 2, 3, 5, 6, 7};

    /** Past the end of a video of this length. An unknown length (0 or less) refuses nothing: the screens decide. */
    boolean pastTheEnd(long lengthMs) { return lengthMs > 0 && positionMs() > lengthMs; }
    /** Go is on once something is typed and the time is inside the video. */
    boolean canGo(long lengthMs) { return !empty() && !pastTheEnd(lengthMs); }
}
