package com.gathin.tvhome;

import android.os.Looper;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import java.util.List;
import java.util.Locale;
import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.util.ReflectionHelpers;
import static org.junit.Assert.*;

/**
 * Step 1 of docs/plans/2026-12-19-tv-cleanup-on-the-tv.md: the interim TV cleanup screen is for an ordinary viewer.
 * It names no computer, project, task command, companion or device coordinator, in English or Thai, and it still
 * opens from Home settings and returns there with Back.
 */
@RunWith(RobolectricTestRunner.class) @Config(sdk = 34, qualifiers = "w960dp-h540dp")
public class TvCleanupInterimTest {
    public static class Home extends MainActivity { @Override protected boolean automaticNativeDashboard() { return false; } }

    private static final List<String> DEVELOPER_WORDS = List.of(
            "computer", "project", "task", "cleanup:serve", "companion", "coordinator", "enrol", "adb", "terminal",
            "คอมพิวเตอร์", "โครงการ", "โปรแกรมช่วยตั้งค่า", "ตัวประสานงาน", "ลงทะเบียน");
    private ActivityController<Home> controller;

    /** The interim screen is what release builds show until the plan's step 8; debug builds open the real screens. */
    @org.junit.Before public void interim() { TvCleanupScreens.forced = false; }

    @After public void close() { if (controller != null) controller.pause().stop().destroy(); TvCleanupScreens.forced = null; }

    private static void idle() { Shadows.shadowOf(Looper.getMainLooper()).idle(); }

    private static String text(View view) {
        StringBuilder b = new StringBuilder();
        if (view instanceof TextView) b.append(((TextView) view).getText()).append('\n');
        if (view instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) view).getChildCount(); i++) b.append(text(((ViewGroup) view).getChildAt(i)));
        return b.toString();
    }

    private static void assertForAViewer(String language) {
        android.content.Context c = RuntimeEnvironment.getApplication();
        for (int id : new int[]{R.string.hb_cleanup_title, R.string.hb_cleanup_intro, R.string.hb_cleanup_setup}) {
            String s = c.getString(id).toLowerCase(Locale.ROOT);
            assertFalse(language + " string is empty", s.isBlank());
            for (String word : DEVELOPER_WORDS) assertFalse(language + ": \"" + s + "\" names " + word, s.contains(word));
        }
    }

    @Test public void englishNamesNoDeveloperTool() {
        assertForAViewer("en");
        assertEquals("TV cleanup", RuntimeEnvironment.getApplication().getString(R.string.hb_cleanup_title));
    }

    @Test @Config(qualifiers = "th-w960dp-h540dp") public void thaiNamesNoDeveloperTool() {
        assertForAViewer("th");
        assertEquals("ปรับลดแอปทีวี", RuntimeEnvironment.getApplication().getString(R.string.hb_cleanup_title));
    }

    @Test public void screenOpensFromHomeSettingsAndBackReturns() {
        var prefs = RuntimeEnvironment.getApplication().getSharedPreferences("widget-home", 0);
        prefs.edit().clear().putBoolean("single-screen-default-v1", true).commit();
        controller = Robolectric.buildActivity(Home.class).setup(); Home activity = controller.get(); idle();
        // The entry itself is HomeSettingsMenu.Entry.CLEANUP (HomeSettingsMenuTest) and its touch button (TouchNavigationTest).
        ReflectionHelpers.callInstanceMethod(activity, "homeSettings"); idle();
        String settingsTitle = ReflectionHelpers.getField(ReflectionHelpers.getField(activity, "activeMenu"), "title");
        // As choosing the entry does: a menu action opened from a menu returns to it with Back.
        ReflectionHelpers.setField(activity, "invokingMenuAction", true);
        try { ReflectionHelpers.callInstanceMethod(activity, "cleanupInstructions"); }
        finally { ReflectionHelpers.setField(activity, "invokingMenuAction", false); }
        idle();
        assertEquals(activity.getString(R.string.hb_cleanup_title), ReflectionHelpers.getField(ReflectionHelpers.getField(activity, "activeMenu"), "title"));
        String shown = text((View) ReflectionHelpers.getField(activity, "overlay"));
        assertTrue(shown, shown.contains(activity.getString(R.string.hb_cleanup_intro)));
        assertTrue(shown, shown.contains(activity.getString(R.string.hb_cleanup_setup)));
        activity.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK));
        activity.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BACK)); idle();
        assertEquals("Back returns to the menu it came from", settingsTitle, ReflectionHelpers.getField(ReflectionHelpers.getField(activity, "activeMenu"), "title"));
    }
}
