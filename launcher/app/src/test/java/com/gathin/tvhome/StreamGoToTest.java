package com.gathin.tvhome;

import org.junit.Test;
import static org.junit.Assert.*;

/** Go to a time's keypad (plan item 9 and 10, verification step 4): digits fill in from the right, as on a microwave. */
public class StreamGoToTest {
    private static StreamGoTo typed(int... digits) { StreamGoTo t = new StreamGoTo(); for (int d : digits) t.type(d); return t; }
    private static final long FORTY_FIVE_25 = (45 * 60 + 25) * 1000L;

    @Test public void threeOneZeroSevenIsThirtyOneMinutesSevenSeconds() {
        StreamGoTo t = typed(3, 1, 0, 7);
        assertEquals((31 * 60 + 7) * 1000L, t.positionMs()); assertEquals("0:31:07", t.shown()); assertEquals("the 0: is dimmed", 2, t.untypedChars());
        assertTrue(t.canGo(FORTY_FIVE_25));
    }
    @Test public void eachDigitPushesTheOthersLeft() {
        StreamGoTo t = new StreamGoTo();
        assertEquals("0:00:00", t.shown()); assertEquals(7, t.untypedChars()); assertTrue(t.empty()); assertFalse("nothing typed, no Go", t.canGo(FORTY_FIVE_25));
        t.type(3); assertEquals("0:00:03", t.shown()); assertEquals(3_000, t.positionMs()); assertEquals(6, t.untypedChars());
        t.type(1); assertEquals("0:00:31", t.shown()); assertEquals(5, t.untypedChars());
        t.type(0); assertEquals("0:03:10", t.shown()); assertEquals(3, t.untypedChars());
        t.type(7); t.type(2); assertEquals("3:10:72", t.shown()); assertEquals(0, t.untypedChars());
    }
    @Test public void aFifthDigitIsTheHourAndASixthIsIgnored() {
        StreamGoTo t = typed(1, 3, 1, 0, 7);
        assertEquals("1:31:07", t.shown()); assertEquals((3600 + 31 * 60 + 7) * 1000L, t.positionMs());
        t.type(9); assertEquals("1:31:07", t.shown());
    }
    @Test public void deleteTakesTheLastDigitBack() {
        StreamGoTo t = typed(3, 1, 0, 7); t.delete(); assertEquals("0:03:10", t.shown());
        t.delete(); t.delete(); t.delete(); t.delete(); assertTrue(t.empty()); assertEquals(0, t.positionMs());
    }
    @Test public void aTimePastTheEndIsRefused() {
        StreamGoTo t = typed(1, 3, 1, 0, 7);
        assertTrue(t.pastTheEnd(FORTY_FIVE_25)); assertFalse(t.canGo(FORTY_FIVE_25));
        assertTrue("the very end is inside", typed(4, 5, 2, 5).canGo(FORTY_FIVE_25)); assertFalse(typed(4, 5, 2, 6).canGo(FORTY_FIVE_25));
        assertTrue("an unknown length refuses nothing", t.canGo(0));
    }
    @Test public void aLoneZeroIsTheBeginningAndAPairAbove59StillCounts() {
        assertTrue(typed(0).canGo(FORTY_FIVE_25)); assertEquals(0, typed(0).positionMs());
        assertEquals("as on a microwave, 99 is 1:39", 99_000, typed(9, 9).positionMs());
    }
}
