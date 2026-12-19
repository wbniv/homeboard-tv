package com.gathin.tvhome;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import org.junit.Test;

/**
 * Release builds must not count or log widget updates. The real WidgetUpdateStats lives only in the
 * debug source set; release gets a no-op of the same name. Unit tests run against the debug variant,
 * so this pins the release sources directly (the release unit-test variant does not compile here).
 */
public class WidgetUpdateStatsReleaseTest {
    private static final String CLASS = "java/com/gathin/tvhome/WidgetUpdateStats.java";

    private static String read(String sourceSet) throws Exception {
        Path p = Paths.get("src", sourceSet, CLASS);
        assertTrue(p + " should exist (tests run in the module directory)", Files.isRegularFile(p));
        return new String(Files.readAllBytes(p), "UTF-8");
    }

    @Test public void releaseSourceSetHasOnlyANoOp() throws Exception {
        String release = read("release");
        assertTrue(release, release.contains("static void report(int id) { }"));
        assertFalse(release, release.contains("Log."));
        assertFalse(release, release.contains("HB_WIDGET_STATS"));
        assertFalse(release, release.contains("SystemClock"));
    }

    @Test public void theRealCounterIsNotInTheMainSourceSet() {
        assertFalse(Files.exists(Paths.get("src", "main", CLASS)));
        assertTrue(Files.exists(Paths.get("src", "debug", CLASS)));
    }
}
