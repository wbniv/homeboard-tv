package com.gathin.tvhome;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.util.ReflectionHelpers;
import org.robolectric.util.ReflectionHelpers.ClassParameter;
import org.robolectric.android.controller.ActivityController;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk = 34)
public class StreamApprovalLinkTest {
    @Test public void consumesCredentialFromIntentAndRetainsItOnlyAcrossConfigurationChange() {
        Intent link = new Intent(Intent.ACTION_VIEW, Uri.parse("homeboard://stream?tv=http%3A%2F%2F127.0.0.1%3A8080&token=secret-token&name=Kitchen&tvId=tv-1"));
        StreamActivity activity = Robolectric.buildActivity(StreamActivity.class, link).create().get();
        assertNull(activity.getIntent().getData());
        assertEquals("secret-token", ReflectionHelpers.getField(activity, "token"));
        assertEquals("tv-1", ReflectionHelpers.getField(activity, "tvId"));
        Object retained = activity.onRetainNonConfigurationInstance();
        assertEquals("secret-token", ReflectionHelpers.getField(retained, "token"));
        Bundle saved = new Bundle();
        ReflectionHelpers.callInstanceMethod(activity, "onSaveInstanceState", ClassParameter.from(Bundle.class, saved));
        assertFalse(saved.toString().contains("secret-token"));
    }

    @Test public void malformedLinkCannotMixANewTokenWithAnOldAddress() {
        Intent link = new Intent(Intent.ACTION_VIEW, Uri.parse("homeboard://stream?tv=http%3A%2F%2F127.0.0.1%3A8080&token=first&name=Kitchen"));
        StreamActivity activity = Robolectric.buildActivity(StreamActivity.class, link).create().get();
        Intent invalid = new Intent(Intent.ACTION_VIEW, Uri.parse("homeboard://stream?tv=not-a-tv&token=second&name=Other"));
        ReflectionHelpers.callInstanceMethod(activity, "onNewIntent", ClassParameter.from(Intent.class, invalid));
        assertNull(activity.getIntent().getData());
        assertEquals("", ReflectionHelpers.getField(activity, "tv"));
        assertEquals("", ReflectionHelpers.getField(activity, "token"));
    }

    @Test public void rotationRestoresTheInMemoryApprovalWithoutRestoringTheLink() {
        Intent link = new Intent(Intent.ACTION_VIEW, Uri.parse("homeboard://stream?tv=http%3A%2F%2F127.0.0.1%3A8080&token=secret-token&name=Kitchen&tvId=tv-1"));
        ActivityController<StreamActivity> controller = Robolectric.buildActivity(StreamActivity.class, link).setup();
        try {
            StreamActivity before = controller.get();
            android.content.res.Configuration changed = new android.content.res.Configuration(before.getResources().getConfiguration());
            changed.orientation = changed.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
                ? android.content.res.Configuration.ORIENTATION_PORTRAIT : android.content.res.Configuration.ORIENTATION_LANDSCAPE;
            controller.configurationChange(changed);
            StreamActivity after = controller.get();
            assertNotSame(before, after);
            assertNull(after.getIntent().getData());
            assertEquals("secret-token", ReflectionHelpers.getField(after, "token"));
            assertEquals("tv-1", ReflectionHelpers.getField(after, "tvId"));
        } finally { controller.pause().stop().destroy(); }
    }
}
