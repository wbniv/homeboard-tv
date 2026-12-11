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
