package com.gathin.tvhome;

import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import java.util.Locale;

/** Display text for the video player: times and file names. */
final class VideoText {
    private VideoText() { }

    /** 12:34, or 1:42:10 from an hour up. Negative or unknown is 0:00. */
    static String time(long ms) {
        long seconds = Math.max(0, ms) / 1000;
        long h = seconds / 3600, m = seconds % 3600 / 60, s = seconds % 60;
        return h > 0 ? String.format(Locale.ROOT, "%d:%02d:%02d", h, m, s) : String.format(Locale.ROOT, "%d:%02d", m, s);
    }

    /**
     * The title for the audio-only screen: the file's own tag, unless it is missing or only echoes a location (libvlc falls
     * back to the item's name, which for a content: file is "fd://N").
     */
    static String audioTitle(String tag, String fallback) {
        if (tag == null || tag.isBlank() || tag.contains("://") || tag.startsWith("fd:") || tag.startsWith("/")) return fallback;
        return tag.trim();
    }

    /**
     * A short codec name from libvlc's codec description, as logged on Cast1: "MPEG AAC Audio", "A52 Audio (aka AC3)",
     * "FLAC (Free Lossless Audio Codec)", "MPEG Audio layer 1/2". Null when there is none.
     */
    static String codecName(String description) {
        if (description == null || description.isBlank()) return null;
        String d = description.trim(), lower = d.toLowerCase(Locale.ROOT);
        if (lower.startsWith("mpeg aac")) return "AAC";
        if (lower.startsWith("mpeg audio")) return lower.contains("layer 3") ? "MP3" : lower.contains("layer 1/2") ? "MP2" : "MPEG audio";
        if (lower.contains("e-ac3") || lower.contains("eac3")) return "E-AC-3";
        if (lower.startsWith("a52") || lower.contains("ac3")) return "AC-3";
        if (lower.startsWith("flac")) return "FLAC";
        if (lower.startsWith("dts")) return "DTS";
        if (lower.startsWith("opus")) return "Opus";
        if (lower.startsWith("vorbis")) return "Vorbis";
        if (lower.startsWith("windows media audio")) return "WMA";
        if (lower.startsWith("pcm")) return "PCM";
        if (lower.contains("alac") || lower.contains("apple lossless")) return "ALAC";
        return d.replaceAll("\\s*\\(.*\\)$", "").replaceAll("(?i)\\s+audio$", "");
    }

    /** 44.1 kHz, 48 kHz; empty when unknown. */
    static String sampleRate(int hz) {
        if (hz <= 0) return "";
        String khz = hz % 1000 == 0 ? String.valueOf(hz / 1000) : String.format(Locale.ROOT, "%.1f", hz / 1000.0);
        return khz + "\u00a0kHz";
    }

    /** "Track 3 of 12 · FLAC · 44.1 kHz · stereo", leaving out whatever is unknown. */
    static String audioLine(Context context, VideoPlayback.Meta meta) {
        java.util.List<String> parts = new java.util.ArrayList<>();
        if (meta.trackNumber() != null && !meta.trackNumber().isBlank()) {
            parts.add(meta.trackTotal() != null && !meta.trackTotal().isBlank()
                    ? context.getString(R.string.hb_video_track_of, meta.trackNumber().trim(), meta.trackTotal().trim())
                    : context.getString(R.string.hb_video_track, meta.trackNumber().trim()));
        }
        String codec = codecName(meta.audioCodec());
        if (codec != null) parts.add(codec);
        if (meta.sampleRate() > 0) parts.add(sampleRate(meta.sampleRate()));
        int ch = meta.channels();
        if (ch == 1) parts.add(context.getString(R.string.hb_video_mono));
        else if (ch == 2) parts.add(context.getString(R.string.hb_video_stereo));
        else if (ch == 6) parts.add("5.1");
        else if (ch == 8) parts.add("7.1");
        else if (ch > 0) parts.add(ch + "\u00a0ch");
        return String.join(" · ", parts);
    }

    /** The index of the chapter playing at {@code ms}: the last one starting at or before it (0 before the first). */
    static int chapterAt(java.util.List<VideoPlayback.Chapter> chapters, long ms) {
        int index = 0;
        for (int i = 0; i < chapters.size(); i++) if (chapters.get(i).startMs() <= ms) index = i;
        return index;
    }

    /** The name a person would recognise: a content provider's display name, else the last path segment, else the URL. */
    static String displayName(Context context, Uri uri) {
        if ("content".equals(uri.getScheme())) {
            try (Cursor c = context.getContentResolver().query(uri, new String[] {OpenableColumns.DISPLAY_NAME}, null, null, null)) {
                if (c != null && c.moveToFirst() && c.getString(0) != null && !c.getString(0).isEmpty()) return c.getString(0);
            } catch (RuntimeException unavailable) {
                // fall through to the path
            }
        }
        String last = uri.getLastPathSegment();
        return last == null || last.isEmpty() ? uri.toString() : last;
    }
}
