package com.gathin.tvhome;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import java.util.Set;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.util.ReflectionHelpers;
import org.robolectric.util.ReflectionHelpers.ClassParameter;
import static org.junit.Assert.*;

/** The link from the paired page carries a credential: it goes into memory and nowhere else. */
@RunWith(RobolectricTestRunner.class) @Config(sdk = 34)
public class StreamApprovalLinkTest {
    private static Intent link(String tv, String token, String id) { return new Intent(Intent.ACTION_VIEW, Uri.parse("homeboard://stream?tv=" + Uri.encode(tv) + "&token=" + token + "&name=Kitchen&tvId=" + id)); }
    private static boolean approved(String id) { return StreamActivity.approvals().screens().stream().anyMatch(s -> s.id.equals(id)); }
    private static Set<String> selected(StreamActivity page) { return ReflectionHelpers.getField(page, "selected"); }

    @Test public void theCredentialIsTakenFromTheIntentAndNeverSaved() {
        StreamActivity page = Robolectric.buildActivity(StreamActivity.class, link("http://192.168.1.2:8080", "secret-token", "tv-1")).create().get();
        assertNull(page.getIntent().getData()); assertTrue(approved("tv-1")); assertEquals(Set.of("homeboard:tv-1"), selected(page));
        Bundle saved = new Bundle(); ReflectionHelpers.callInstanceMethod(page, "onSaveInstanceState", ClassParameter.from(Bundle.class, saved));
        assertFalse(saved.toString().contains("secret-token"));
    }
    @Test public void aMalformedLinkIsNoApprovalAndChangesNothing() {
        StreamActivity page = Robolectric.buildActivity(StreamActivity.class, link("http://192.168.1.2:8080", "first", "tv-2")).create().get();
        for (Intent bad : new Intent[]{link("not-a-tv", "second", "tv-3"), link("http://8.8.8.8:80", "second", "tv-3"), link("http://192.168.1.9:80", "no spaces!", "tv-3")}) {
            ReflectionHelpers.callInstanceMethod(page, "onNewIntent", ClassParameter.from(Intent.class, bad));
            assertNull(page.getIntent().getData()); assertFalse(approved("tv-3")); assertEquals(Set.of("homeboard:tv-2"), selected(page));
        }
    }
    @Test public void rotationAndAPageMadeAnewKeepTheChosenScreenAndItsApproval() {
        ActivityController<StreamActivity> controller = Robolectric.buildActivity(StreamActivity.class, link("http://192.168.1.2:8080", "secret-token", "tv-4")).setup();
        try {
            StreamActivity before = controller.get();
            android.content.res.Configuration turned = new android.content.res.Configuration(before.getResources().getConfiguration());
            turned.orientation = turned.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE ? android.content.res.Configuration.ORIENTATION_PORTRAIT : android.content.res.Configuration.ORIENTATION_LANDSCAPE;
            controller.configurationChange(turned); assertSame("a turned phone keeps the page", before, controller.get());
            assertEquals(Set.of("homeboard:tv-4"), selected(before)); assertTrue(approved("tv-4"));
            android.content.res.Configuration larger = new android.content.res.Configuration(before.getResources().getConfiguration()); larger.fontScale = 1.3f;
            controller.configurationChange(larger); StreamActivity after = controller.get();   // another text size makes it anew
            assertNotSame(before, after); assertNull(after.getIntent().getData()); assertEquals(Set.of("homeboard:tv-4"), selected(after)); assertTrue(approved("tv-4"));
        } finally { controller.pause().stop().destroy(); }
    }
}
