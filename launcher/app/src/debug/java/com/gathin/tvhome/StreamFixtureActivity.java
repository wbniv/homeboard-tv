package com.gathin.tvhome;

import android.content.ComponentName;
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
 *
 * <p>The alias's fixture is applied to a relaunch delivered to the running page and wins over a video restored from
 * saved state: on 2026-12-18 a coordinator relaunch reached the running page, which kept a video chosen by hand.
 */
public final class StreamFixtureActivity extends StreamActivity {
    static final String FIXTURE = "com.gathin.tvhome.fixture";

    @Override protected void onCreate(Bundle state) {
        String named = fixtureName(getIntent());
        if (named != null) setIntent(chosen(named));
        else if (state == null) setIntent(new Intent(Intent.ACTION_SEND).setData(Uri.parse("android.resource://" + getPackageName() + "/raw/stream_fixture")));
        super.onCreate(state);
        if (named == null && state == null) { videoName = "Stream fixture.mp4"; show(); }
    }

    @Override protected void onNewIntent(Intent intent) {
        String named = fixtureName(intent);
        super.onNewIntent(named == null ? intent : chosen(named));
    }

    /** The stream page's share intent for the named fixture, or an empty intent when the library lacks it. */
    private Intent chosen(String named) {
        Uri found = library(named);
        Log.i("HB_FIXTURES", "stream fixture " + named + (found == null ? " not found" : " found"));
        return found == null ? new Intent() : new Intent(Intent.ACTION_SEND).setData(found);
    }

    /** The launch names an alias; its meta-data names the fixture. The intent's component is the alias as launched. */
    private String fixtureName(Intent intent) {
        ComponentName component = intent == null || intent.getComponent() == null ? getComponentName() : intent.getComponent();
        try {
            ActivityInfo info = getPackageManager().getActivityInfo(component, PackageManager.GET_META_DATA);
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
