package com.gathin.tvhome;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import java.io.File;

/**
 * Cover art for the audio-only screen (docs/plans/2026-12-11-video-vlc-parity-extras.md, "Audio-only files"). libvlc
 * reports embedded art only as an attachment:// URL that Java cannot open, so the picture comes from Android's
 * MediaMetadataRetriever (plan assumption A6), else a cover.jpg or folder.jpg beside a file: path. Network sources get no
 * art: fetching artwork from the internet is out of scope. Runs off the main thread; may return null.
 */
final class VideoArt {
    private VideoArt() { }

    /** Longest side of the decoded picture: the screen shows it at 240 dp, 360 px on Cast1. */
    static final int MAX_PX = 512;
    private static final String[] SIDECARS = {"cover.jpg", "folder.jpg", "cover.png", "folder.png", "Cover.jpg", "Folder.jpg"};

    static Bitmap load(Context context, Uri uri) {
        String scheme = uri.getScheme();
        if (!"content".equals(scheme) && !"file".equals(scheme)) return null;
        Bitmap embedded = embedded(context, uri);
        if (embedded != null) return embedded;
        if ("file".equals(scheme) && uri.getPath() != null) {
            File folder = new File(uri.getPath()).getParentFile();
            if (folder != null) for (String name : SIDECARS) {
                File cover = new File(folder, name);
                if (cover.isFile()) {
                    Bitmap b = decode(cover.getAbsolutePath());
                    if (b != null) return b;
                }
            }
        }
        return null;
    }

    private static Bitmap embedded(Context context, Uri uri) {
        MediaMetadataRetriever retriever = new MediaMetadataRetriever();
        try {
            if ("file".equals(uri.getScheme())) retriever.setDataSource(uri.getPath());
            else retriever.setDataSource(context, uri);
            byte[] picture = retriever.getEmbeddedPicture();
            return picture == null ? null : decode(picture);
        } catch (RuntimeException unreadable) {
            return null;
        } finally {
            try { retriever.release(); } catch (Exception ignored) { /* nothing more to do */ }
        }
    }

    private static Bitmap decode(byte[] data) {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(data, 0, data.length, bounds);
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight);
        return BitmapFactory.decodeByteArray(data, 0, data.length, options);
    }

    private static Bitmap decode(String path) {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(path, bounds);
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight);
        return BitmapFactory.decodeFile(path, options);
    }

    /** The power of two that brings the longer side to {@link #MAX_PX} or less. */
    static int sampleSize(int width, int height) {
        int size = 1;
        while (Math.max(width, height) / size > MAX_PX) size *= 2;
        return size;
    }
}
