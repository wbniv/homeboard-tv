package com.gathin.tvhome;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.Map;
import java.util.function.LongSupplier;

/**
 * Where each video stopped, so that streaming it again picks up there (docs/plans/2026-12-17-add-screen-while-streaming.md, "Resume where it
 * stopped"). Kept on the phone while the video plays, not only when it is stopped: the app may be closed, or the phone may leave the Wi-Fi, with
 * no warning. A video is known by its name and size, so the point survives a file that was moved. Main thread.
 */
final class StreamResume {
    /** A video stopped this close to its start begins again; one stopped this close to its end was watched. */
    static final long START_MS = 30_000, END_MS = 60_000;
    /** While it plays, the point is written at most this often. */
    static final long EVERY_MS = 5_000;
    static final int MAX_VIDEOS = 40;
    private static final String FILE = "stream_resume";

    private final SharedPreferences saved;
    private final LongSupplier wallClock;
    private String lastKey = ""; private long lastPosition = -1, lastWrite;

    StreamResume(Context context) { this(context, System::currentTimeMillis); }
    StreamResume(Context context, LongSupplier wallClock) { saved = context.getSharedPreferences(FILE, Context.MODE_PRIVATE); this.wallClock = wallClock; }

    /** What a video is known by. Empty for a video with no name, which is never remembered. */
    static String key(String name, long size) { return name == null || name.isEmpty() ? "" : name + "|" + Math.max(0, size); }

    /** Where the video picks up, in milliseconds, or 0 for the beginning. */
    long at(String key) {
        long[] entry = read(key.isEmpty() ? null : saved.getString(key, null));
        return entry == null ? 0 : entry[0];
    }

    /**
     * The video is at this position now. Written when it has moved and the last write is {@link #EVERY_MS} old, or at once when {@code now}
     * is set: the stream is about to end. Near the start or the end the point is forgotten.
     */
    void note(String key, long positionMs, long lengthMs, boolean now) {
        if (key.isEmpty() || positionMs < 0 || lengthMs <= 0) return;
        long time = wallClock.getAsLong();
        if (key.equals(lastKey) && (positionMs == lastPosition || !now && time - lastWrite < EVERY_MS)) return;
        lastKey = key; lastPosition = positionMs; lastWrite = time;
        if (positionMs < START_MS || lengthMs - positionMs < END_MS) { saved.edit().remove(key).apply(); return; }
        SharedPreferences.Editor edit = saved.edit().putString(key, positionMs + "," + lengthMs + "," + time);
        if (!saved.contains(key)) makeRoom(edit);
        edit.apply();
    }

    /** The video starts from the beginning next time. */
    void forget(String key) { if (!key.isEmpty()) saved.edit().remove(key).apply(); if (key.equals(lastKey)) lastPosition = -1; }

    /** Drops the videos that were stopped longest ago, to leave room for one more. */
    private void makeRoom(SharedPreferences.Editor edit) {
        Map<String, ?> all = saved.getAll();
        for (int over = all.size() + 1 - MAX_VIDEOS; over > 0; over--) {
            String oldest = null; long when = Long.MAX_VALUE;
            for (Map.Entry<String, ?> entry : all.entrySet()) {
                long[] values = read(entry.getValue() instanceof String ? (String) entry.getValue() : null);
                long at = values == null ? Long.MIN_VALUE : values[2];
                if (at < when) { when = at; oldest = entry.getKey(); }
            }
            if (oldest == null) return;
            all.remove(oldest); edit.remove(oldest);
        }
    }

    /** Position, length and when it was written; null for what is not one. */
    private static long[] read(String value) {
        if (value == null) return null;
        String[] parts = value.split(",");
        if (parts.length != 3) return null;
        try {
            long[] entry = {Long.parseLong(parts[0]), Long.parseLong(parts[1]), Long.parseLong(parts[2])};
            return entry[0] < START_MS || entry[1] - entry[0] < END_MS ? null : entry;
        } catch (NumberFormatException damaged) { return null; }
    }
}
