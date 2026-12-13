package com.gathin.tvhome;

import org.junit.Test;
import static org.junit.Assert.*;

/** The TV's big skip mark adds up taps that follow each other and starts again after a pause or a turn. */
public class SkipTotalTest {
    @Test public void skipsInARowAddUp() {
        SkipTotal t = new SkipTotal();
        assertEquals(30_000, t.add(30_000, 0));
        assertEquals(60_000, t.add(30_000, 400));
        assertEquals(90_000, t.add(30_000, 800));
    }

    @Test public void aPauseStartsAgain() {
        SkipTotal t = new SkipTotal();
        t.add(30_000, 0);
        assertEquals(30_000, t.add(30_000, SkipTotal.WINDOW_MS + 1));
        assertEquals("exactly at the window still adds", 60_000, t.add(30_000, SkipTotal.WINDOW_MS + 1 + SkipTotal.WINDOW_MS));
    }

    @Test public void aTurnStartsAgainAndBackIsNegative() {
        SkipTotal t = new SkipTotal();
        t.add(30_000, 0);
        assertEquals(-10_000, t.add(-10_000, 100));
        assertEquals(-20_000, t.add(-10_000, 200));
    }

    @Test public void theLabelReadsSecondsThenMinutes() {
        assertEquals("30 s", SkipTotal.label(30_000));
        assertEquals("90 s", SkipTotal.label(-90_000));
        assertEquals("2:10", SkipTotal.label(130_000));
        assertEquals("1:40", SkipTotal.label(100_000));
    }
}
