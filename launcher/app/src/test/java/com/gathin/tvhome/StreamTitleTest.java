package com.gathin.tvhome;

import org.junit.Test;
import static org.junit.Assert.*;

/** Stop and the controls act on the TV's player only when it is showing the file this phone serves. */
public class StreamTitleTest {
    @Test public void theTvsTitleForOurLinkMatchesTheFileName() {
        assertTrue(StreamTitle.matches("The Traitors US S05E09.mkv", "The Traitors US S05E09.mkv"));
        assertTrue("the link writes spaces as plus signs", StreamTitle.matches("The+Traitors+US+S05E09.mkv", "The Traitors US S05E09.mkv"));
        assertTrue("path separators in a name become underscores", StreamTitle.matches("a_b.mp4", "a/b.mp4"));
        assertTrue(StreamTitle.matches("  clip.mp4 ", "clip.mp4"));
    }

    @Test public void anotherVideoOrNoTitleIsNotOurs() {
        assertFalse(StreamTitle.matches("another.mp4", "clip.mp4"));
        assertFalse(StreamTitle.matches("", "clip.mp4"));
        assertFalse(StreamTitle.matches(null, "clip.mp4"));
        assertFalse("an empty file name matches nothing", StreamTitle.matches("", ""));
        assertFalse(StreamTitle.matches("clip.mp4", null));
    }

    @Test public void theScreensClockReadsMinutesAndHours() {
        assertEquals("0:00", StreamActivity.clock(0));
        assertEquals("12:04", StreamActivity.clock(724_000));
        assertEquals("1:00:00", StreamActivity.clock(3_600_000));
        assertEquals("0:00", StreamActivity.clock(-5));
    }
}
