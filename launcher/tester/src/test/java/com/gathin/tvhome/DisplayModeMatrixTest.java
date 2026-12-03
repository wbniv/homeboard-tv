package com.gathin.tvhome;

import static org.junit.Assert.*;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.Test;

public class DisplayModeMatrixTest {
    @Test public void conventionalFloatNoiseDoesNotMergeFractionalAndIntegerRates() {
        assertEquals(6, DisplayModeMatrix.column(59.94006f));
        assertEquals(7, DisplayModeMatrix.column(60.000004f));
        assertEquals(0, DisplayModeMatrix.column(23.976025f));
        assertEquals(1, DisplayModeMatrix.column(24f));
        assertEquals(-1, DisplayModeMatrix.column(59.95f));
    }
    @Test public void differentTvsKeepIdenticalAxesIncludingUnreportedRows() {
        List<DisplayModeMatrix.Row> empty = DisplayModeMatrix.rows(Collections.emptyList());
        List<DisplayModeMatrix.Row> hd = DisplayModeMatrix.rows(Collections.singletonList(
                new DisplayModeMatrix.Mode(1, 1920, 1080, 60)));
        assertEquals(6, empty.size());
        for (int i = 0; i < empty.size(); i++) {
            assertEquals(empty.get(i).width, hd.get(i).width);
            assertEquals(empty.get(i).height, hd.get(i).height);
        }
        assertTrue(hd.get(2).cell(7).isEmpty());
        assertEquals(1, hd.get(4).cell(7).size());
    }
    @Test public void duplicateModesAndUnusualRatesAreRetainedWithoutFalseCurrentMarker() {
        List<DisplayModeMatrix.Row> rows = DisplayModeMatrix.rows(Arrays.asList(
                new DisplayModeMatrix.Mode(7, 1344, 2992, 75f),
                new DisplayModeMatrix.Mode(8, 1344, 2992, 75f),
                new DisplayModeMatrix.Mode(9, 1024, 768, 77.5f)));
        assertEquals(8, rows.size());
        assertEquals(1344, rows.get(6).width);
        assertEquals(2, rows.get(6).cell(-1).size());
        assertEquals("● 75.0", rows.get(6).otherRates(8));
        assertEquals("75.0", rows.get(6).otherRates(99));
        assertEquals("77.5", rows.get(7).otherRates(8));
    }
    @Test public void claimedAndDocumentedHighRatesHaveExplicitSeparateColumns() {
        assertEquals(8, DisplayModeMatrix.column(90f));
        assertEquals(10, DisplayModeMatrix.column(119.88012f));
        assertEquals(11, DisplayModeMatrix.column(120f));
        assertEquals(12, DisplayModeMatrix.column(144f));
        assertEquals(13, DisplayModeMatrix.column(165f));
        assertEquals(14, DisplayModeMatrix.column(240f));
    }
    @Test public void sourceContextOnlyAppliesToKnownGoogleChromecastModels() {
        assertTrue(DisplayModeMatrix.dimColumn("Google", "Chromecast HD", 90f, false));
        assertTrue(DisplayModeMatrix.dimColumn("google", "Chromecast", 144f, false));
        assertFalse(DisplayModeMatrix.dimColumn("Google", "Chromecast", 60f, false));
        assertFalse(DisplayModeMatrix.dimColumn("Google", "Pixel 8 Pro", 90f, false));
        assertFalse(DisplayModeMatrix.dimColumn("Lenovo", "TB-J706F", 90f, false));
        assertFalse(DisplayModeMatrix.dimColumn("Another vendor", "Chromecast", 90f, false));
        assertFalse(DisplayModeMatrix.dimColumn(null, null, 90f, false));
    }
    @Test public void reportedHighModeOverridesThePublishedVideoSpecContext() {
        assertFalse(DisplayModeMatrix.dimColumn("Google", "Chromecast", 90f, true));
        assertFalse(DisplayModeMatrix.dimColumn("Google", "Chromecast HD", 120f, true));
    }
}
