package com.gathin.tvhome;

/** Whether the TV's player is showing the file this phone is serving, so a Stop or a seek never lands on some other video. */
final class StreamTitle {
    private StreamTitle() { }

    /**
     * The TV names a link's video from the last part of its address, which holds the file name with spaces written as {@code +} and path
     * separators replaced ({@link StreamFileServer#url}). Both sides are brought to the same form before they are compared.
     */
    static boolean matches(String tvTitle, String fileName) {
        return tvTitle != null && fileName != null && !fileName.isEmpty() && normal(tvTitle).equals(normal(fileName));
    }

    private static String normal(String name) { return name.replace('+', ' ').replaceAll("[\\\\/]", "_").trim(); }
}
