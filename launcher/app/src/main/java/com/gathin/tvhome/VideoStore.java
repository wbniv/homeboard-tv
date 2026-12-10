package com.gathin.tvhome;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import java.util.ArrayList;
import java.util.List;

/** Where the person was in each video, so the next opening resumes there. Same pattern as {@link PodcastStore}. */
final class VideoStore extends SQLiteOpenHelper {
    /** Under 30 s in is "just started": play from the beginning. */
    static final long RESUME_MIN_MS = 30_000;
    /** Past 95 % is "finished": play from the beginning. */
    static final double DONE_FRACTION = 0.95;
    /** A saved length this far from the file's real length means a different file under the same name. */
    static final long LENGTH_TOLERANCE_MS = 2_000;

    record Entry(String key, String title, long positionMs, long lengthMs) { }

    VideoStore(Context context) { super(context.getApplicationContext(), "videos.db", null, 1); }

    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE positions(key TEXT PRIMARY KEY, title TEXT NOT NULL, position_ms INTEGER NOT NULL, "
                + "length_ms INTEGER NOT NULL, updated_at INTEGER NOT NULL)");
    }

    @Override public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) { }

    /** Where to start given the saved position and length: 0 for just started, finished or unknown. */
    static long resumePoint(long position, long length) {
        if (position < RESUME_MIN_MS) return 0;
        if (length > 0 && position >= length * DONE_FRACTION) return 0;
        return position;
    }

    void save(String key, String title, long positionMs, long lengthMs) {
        ContentValues values = new ContentValues();
        values.put("key", key);
        values.put("title", title);
        values.put("position_ms", Math.max(0, positionMs));
        values.put("length_ms", Math.max(0, lengthMs));
        values.put("updated_at", System.currentTimeMillis());
        getWritableDatabase().insertWithOnConflict("positions", null, values, SQLiteDatabase.CONFLICT_REPLACE);
    }

    /** Start position for {@code key}. {@code knownLength} is the file's real length when the player knows it (0 if not yet). */
    long start(String key, long knownLength) {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT position_ms, length_ms FROM positions WHERE key=?", new String[] {key})) {
            if (!c.moveToFirst()) return 0;
            long saved = c.getLong(1);
            if (knownLength > 0 && saved > 0 && Math.abs(knownLength - saved) > LENGTH_TOLERANCE_MS) return 0;
            return resumePoint(c.getLong(0), saved);
        }
    }

    /** Resumable videos, most recent first. */
    List<Entry> recents(int limit) {
        List<Entry> out = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery("SELECT key, title, position_ms, length_ms FROM positions ORDER BY updated_at DESC", null)) {
            while (c.moveToNext() && out.size() < limit) {
                if (resumePoint(c.getLong(2), c.getLong(3)) > 0) out.add(new Entry(c.getString(0), c.getString(1), c.getLong(2), c.getLong(3)));
            }
        }
        return out;
    }

    void forget(String key) { getWritableDatabase().delete("positions", "key=?", new String[] {key}); }
}
