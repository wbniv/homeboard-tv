package com.gathin.tvhome;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Locale;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

/**
 * TV cleanup and its keypad are for an ordinary viewer (docs/plans/2026-12-19-tv-cleanup-on-the-tv.md, step 1): no
 * string names a computer, project, task command, companion or device coordinator, in English or Thai.
 * {@link TvCleanupScreensTest} opens the screen as the menu does and leaves it with Back.
 */
@RunWith(RobolectricTestRunner.class) @Config(sdk = 34)
public class TvCleanupWordingTest {
    private static final List<String> DEVELOPER_WORDS = List.of(
            "computer", "project", "task", "cleanup:serve", "companion", "coordinator", "enrol", "adb", "terminal",
            "คอมพิวเตอร์", "โครงการ", "โปรแกรมช่วยตั้งค่า", "ตัวประสานงาน", "ลงทะเบียน");

    private static void assertForAViewer(String title) throws Exception {
        android.content.Context c = RuntimeEnvironment.getApplication();
        assertEquals(title, c.getString(R.string.hb_cleanup_title));
        int seen = 0;
        for (Field f : R.string.class.getFields()) {
            if (!f.getName().startsWith("hb_cleanup_") && !f.getName().startsWith("hb_pair_")) continue;
            String s = c.getString(f.getInt(null)).toLowerCase(Locale.ROOT);
            assertFalse(f.getName() + " is empty", s.isBlank());
            for (String word : DEVELOPER_WORDS) assertFalse(f.getName() + ": \"" + s + "\" names " + word, s.contains(word));
            seen++;
        }
        assertTrue("only " + seen + " strings found", seen > 60);
    }

    @Test public void englishNamesNoDeveloperTool() throws Exception { assertForAViewer("TV cleanup"); }
    @Test @Config(qualifiers = "th") public void thaiNamesNoDeveloperTool() throws Exception { assertForAViewer("ปรับลดแอปทีวี"); }
}
