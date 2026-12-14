package com.gathin.tvhome;

import java.util.Locale;

/** Small decisions shared by the Cast chooser and playback ownership checks. */
final class CastPlaybackRules {
    private CastPlaybackRules() { }
    static boolean mkv(String name) { return name != null && name.toLowerCase(Locale.ROOT).endsWith(".mkv"); }
    static boolean supported(String name) {
        return mime(name) != null;
    }
    static String mime(String name) {
        if (name == null) return null;
        String lower = name.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".mp4")) return "video/mp4";
        if (lower.endsWith(".webm")) return "video/webm";
        return null;
    }
    static boolean owns(String requested, String reported) {
        return requested != null && !requested.isEmpty() && requested.equals(reported);
    }
    static boolean ready(boolean ours, boolean playing, boolean paused) { return ours && (playing || paused); }
    static boolean canControlStreamVolume(String ours, String reported, boolean volumeSupported, boolean muteSupported) {
        return owns(ours, reported) && volumeSupported && muteSupported;
    }
}
