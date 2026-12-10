package com.gathin.tvhome;

import android.app.Activity;
import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.util.Log;
import android.widget.TextView;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * Debug only: seeds the device's media library with every fixture in assets/manifest.tsv, so the Videos widget lists them
 * like a person's own files (docs/plans/2026-12-10-video-widget-with-visualizers.md, "Seeding the library"). Video files go
 * to Movies/Homeboard-fixtures and audio files to Music/Homeboard-fixtures, through MediaStore. Idempotent: a file already
 * there with the same name and size is skipped. Extra "remove" = true deletes exactly what this installs. Logs HB_FIXTURES.
 */
public class FixtureInstallActivity extends Activity {
    private static final String TAG = "HB_FIXTURES";
    static final String VIDEO_DIR = "Movies/Homeboard-fixtures/", AUDIO_DIR = "Music/Homeboard-fixtures/";

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        TextView status = new TextView(this);
        status.setTextSize(22);
        status.setTextColor(0xFFFFFFFF);
        status.setBackgroundColor(0xFF000000);
        status.setPadding(40, 40, 40, 40);
        setContentView(status);
        String result;
        try {
            result = getIntent().getBooleanExtra("remove", false) ? remove() : install();
        } catch (Exception e) {
            result = "failed: " + e;
        }
        Log.i(TAG, result);
        status.setText(result);
    }

    private static boolean isAudio(String name) { return name.endsWith(".flac") || name.endsWith(".mp3") || name.endsWith(".ogg") || name.endsWith(".aac") || name.endsWith(".ac3"); }

    private static String mime(String name) {
        String n = name.toLowerCase(java.util.Locale.ROOT);
        if (n.endsWith(".mp4") || n.endsWith(".3gp")) return n.endsWith(".3gp") ? "video/3gpp" : "video/mp4";
        if (n.endsWith(".mkv")) return "video/x-matroska";
        if (n.endsWith(".webm")) return "video/webm";
        if (n.endsWith(".avi")) return "video/x-msvideo";
        if (n.endsWith(".mov")) return "video/quicktime";
        if (n.endsWith(".ts")) return "video/mp2t";
        if (n.endsWith(".mpg")) return "video/mpeg";
        if (n.endsWith(".flv")) return "video/x-flv";
        if (n.endsWith(".wmv")) return "video/x-ms-wmv";
        if (n.endsWith(".ogv")) return "video/ogg";
        if (n.endsWith(".flac")) return "audio/flac";
        if (n.endsWith(".mp3")) return "audio/mpeg";
        if (n.endsWith(".ogg")) return "audio/ogg";
        // MediaStore only takes video/* in the video collection and audio/* in the audio one, so raw streams get a nominal type
        if (n.endsWith(".h264")) return "video/avc";
        if (n.endsWith(".aac")) return "audio/aac";
        if (n.endsWith(".ac3")) return "audio/ac3";
        return isAudio(n) ? "audio/mpeg" : "video/mp4";
    }

    private String install() throws Exception {
        List<String> names = new ArrayList<>();
        try (BufferedReader in = new BufferedReader(new InputStreamReader(getAssets().open("manifest.tsv")))) {
            in.readLine();
            for (String line; (line = in.readLine()) != null; ) names.add(line.split("\t")[0]);
        }
        ContentResolver resolver = getContentResolver();
        int added = 0, skipped = 0, failed = 0;
        List<String> failedNames = new ArrayList<>();
        for (String name : names) {
            boolean audio = isAudio(name);
            Uri collection = audio ? MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                    : MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
            long size;
            try (android.content.res.AssetFileDescriptor afd = getAssets().openFd(name)) { size = afd.getLength(); }
            catch (java.io.FileNotFoundException compressed) { size = -1; }   // a compressed asset has no length up front
            if (exists(resolver, collection, name, audio ? AUDIO_DIR : VIDEO_DIR, size)) { skipped++; continue; }
            ContentValues values = new ContentValues();
            values.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
            values.put(MediaStore.MediaColumns.MIME_TYPE, mime(name));
            values.put(MediaStore.MediaColumns.RELATIVE_PATH, audio ? AUDIO_DIR : VIDEO_DIR);
            values.put(MediaStore.MediaColumns.IS_PENDING, 1);
            Uri row;
            try {
                row = resolver.insert(collection, values);
            } catch (RuntimeException refused) {
                failed++; failedNames.add(name); Log.w(TAG, "insert refused: " + name + " " + refused); continue;
            }
            if (row == null) { failed++; failedNames.add(name); Log.w(TAG, "insert refused: " + name); continue; }
            try (InputStream in = getAssets().open(name); OutputStream out = resolver.openOutputStream(row)) {
                byte[] buffer = new byte[65536];
                for (int n; (n = in.read(buffer)) > 0; ) out.write(buffer, 0, n);
            } catch (Exception e) {
                resolver.delete(row, null, null); failed++; failedNames.add(name); Log.w(TAG, "copy failed: " + name + " " + e); continue;
            }
            ContentValues done = new ContentValues();
            done.put(MediaStore.MediaColumns.IS_PENDING, 0);
            resolver.update(row, done, null, null);
            added++;
        }
        return "installed: added " + added + ", already there " + skipped + ", failed " + failed + " of " + names.size()
                + "; library now holds " + count(resolver, false) + " videos and " + count(resolver, true) + " audio files"
                + (failedNames.isEmpty() ? "" : "\nfailed: " + String.join(", ", failedNames));
    }

    private boolean exists(ContentResolver resolver, Uri collection, String name, String dir, long size) {
        try (Cursor c = resolver.query(collection, new String[] {MediaStore.MediaColumns._ID, MediaStore.MediaColumns.SIZE},
                MediaStore.MediaColumns.DISPLAY_NAME + "=? AND " + MediaStore.MediaColumns.RELATIVE_PATH + "=?", new String[] {name, dir}, null)) {
            return c != null && c.moveToFirst() && (size < 0 || c.getLong(1) == size);
        }
    }

    private int count(ContentResolver resolver, boolean audio) {
        Uri collection = audio ? MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY) : MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
        try (Cursor c = resolver.query(collection, new String[] {MediaStore.MediaColumns._ID}, MediaStore.MediaColumns.RELATIVE_PATH + " LIKE ?",
                new String[] {(audio ? AUDIO_DIR : VIDEO_DIR) + "%"}, null)) {
            return c == null ? 0 : c.getCount();
        }
    }

    private String remove() {
        ContentResolver resolver = getContentResolver();
        int removed = 0;
        for (boolean audio : new boolean[] {false, true}) {
            Uri collection = audio ? MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY) : MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
            removed += resolver.delete(collection, MediaStore.MediaColumns.RELATIVE_PATH + " LIKE ?", new String[] {(audio ? AUDIO_DIR : VIDEO_DIR) + "%"});
        }
        return "removed " + removed + " fixtures";
    }
}
