package com.gathin.tvhome;

import android.content.ContentUris;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.util.Log;

/**
 * Opens the real stream page with a video already chosen, for coordinator tests: the system file picker takes the
 * foreground from Homeboard, which a coordinator-owned session refuses.
 *
 * <p>Launched as itself, it chooses the packaged MP4. Launched through one of the debug manifest's activity aliases, it
 * chooses the file named by the alias's {@code com.gathin.tvhome.fixture} meta-data from
 * {@code Movies/Homeboard-fixtures/}, the folder {@link FixtureInstallActivity} fills through MediaStore, so the video
 * arrives as a {@code content://} URI like a person's own file (docs/testing/2026-12-18-nest-mkv-conversion.md).
 */
public final class StreamFixtureActivity extends StreamActivity {
    static final String FIXTURE = "com.gathin.tvhome.fixture";

    @Override protected void onCreate(Bundle state) {
        String named = fixtureName();
        Uri chosen = named == null ? null : library(named);
        if (named != null) Log.i("HB_FIXTURES", "stream fixture " + named + (chosen == null ? " not found" : " found"));
        if (state == null) {
            Uri data = named == null ? Uri.parse("android.resource://" + getPackageName() + "/raw/stream_fixture") : chosen;
            setIntent(data == null ? new Intent() : new Intent(Intent.ACTION_SEND).setData(data));
        }
        super.onCreate(state);
        if (named == null) { videoName = "Stream fixture.mp4"; show(); }
    }

    private String fixtureName() {
        try {
            ActivityInfo info = getPackageManager().getActivityInfo(getComponentName(), PackageManager.GET_META_DATA);
            return info.metaData == null ? null : info.metaData.getString(FIXTURE);
        } catch (PackageManager.NameNotFoundException unknown) { return null; }
    }

    private Uri library(String name) {
        Uri videos = MediaStore.Video.Media.EXTERNAL_CONTENT_URI;
        try (Cursor c = getContentResolver().query(videos, new String[]{MediaStore.MediaColumns._ID},
                MediaStore.MediaColumns.RELATIVE_PATH + "=? AND " + MediaStore.MediaColumns.DISPLAY_NAME + "=?",
                new String[]{FixtureInstallActivity.VIDEO_DIR, name}, null)) {
            return c != null && c.moveToFirst() ? ContentUris.withAppendedId(videos, c.getLong(0)) : null;
        }
    }
}
