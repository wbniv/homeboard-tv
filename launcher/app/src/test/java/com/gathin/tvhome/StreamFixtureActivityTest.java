package com.gathin.tvhome;

import android.content.ComponentName;
import android.content.ContentUris;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.fakes.RoboCursor;
import org.robolectric.util.ReflectionHelpers;
import static org.junit.Assert.*;

/**
 * The debug fixture aliases choose their fixture on every launch. On 2026-12-18 a coordinator relaunch of an alias was
 * delivered to the running stream page, which kept a video chosen by hand (docs/testing/2026-12-18-nest-mkv-conversion.md).
 */
@RunWith(RobolectricTestRunner.class) @Config(sdk = 34)
public class StreamFixtureActivityTest {
    private static final Uri VIDEOS = MediaStore.Video.Media.EXTERNAL_CONTENT_URI;
    private static final Uri FIXTURE = ContentUris.withAppendedId(VIDEOS, 42), HAND_CHOSEN = Uri.parse("content://media/external/video/media/7");

    @After public void reset() { ReflectionHelpers.setStaticField(StreamService.class, "state", StreamState.NONE); }

    private static Intent alias(String name) {
        return new Intent().setComponent(new ComponentName(RuntimeEnvironment.getApplication(), "com.gathin.tvhome." + name));
    }

    private static ActivityController<StreamFixtureActivity> controller(Intent launch) {
        ActivityController<StreamFixtureActivity> controller = Robolectric.buildActivity(StreamFixtureActivity.class, launch);
        RoboCursor library = new RoboCursor();
        library.setColumnNames(java.util.List.of(MediaStore.MediaColumns._ID));
        library.setResults(new Object[][]{{42L}});
        Shadows.shadowOf(controller.get().getContentResolver()).setCursor(VIDEOS, library);
        return controller;
    }

    private static Uri video(StreamFixtureActivity page) { return ReflectionHelpers.getField(page, "video"); }

    @Test public void aliasChoosesItsFixtureOnAFreshLaunch() {
        assertEquals(FIXTURE, video(controller(alias("StreamFixture_H264Aac")).create().get()));
    }

    @Test public void aliasFixtureWinsOverAVideoRestoredFromSavedState() {
        Bundle saved = new Bundle();
        saved.putParcelable("selectedVideo", HAND_CHOSEN);
        assertEquals(FIXTURE, video(controller(alias("StreamFixture_H264Aac")).create(saved).get()));
    }

    @Test public void aliasRelaunchDeliveredToTheRunningPageChoosesTheFixture() {
        ActivityController<StreamFixtureActivity> controller = controller(alias("StreamFixture_H264Aac")).create();
        ReflectionHelpers.setField(controller.get(), "video", HAND_CHOSEN);
        controller.newIntent(alias("StreamFixture_H264Aac"));
        assertEquals(FIXTURE, video(controller.get()));
    }

    /** Every way to the page stays as it is when the phone is turned: the page itself, and the fixture a device test opens. */
    @Test public void theFixtureTurnsLikeTheStreamPage() throws Exception {
        android.content.pm.PackageManager packages = RuntimeEnvironment.getApplication().getPackageManager();
        int page = packages.getActivityInfo(new ComponentName(RuntimeEnvironment.getApplication(), StreamActivity.class), 0).configChanges;
        int turned = android.content.pm.ActivityInfo.CONFIG_ORIENTATION | android.content.pm.ActivityInfo.CONFIG_SCREEN_SIZE;
        assertEquals(turned, page & turned);
        assertEquals(page, packages.getActivityInfo(new ComponentName(RuntimeEnvironment.getApplication(), StreamFixtureActivity.class), 0).configChanges);
    }
}
