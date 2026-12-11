package com.gathin.tvhome;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.graphics.Typeface;
import android.text.Spanned;
import android.text.style.RelativeSizeSpan;
import android.text.style.StyleSpan;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

/** The pairing code on the "Allow this phone editor?" dialog is drawn large so it can be compared from across the room. */
@RunWith(RobolectricTestRunner.class)
public class PhonePairingTextTest {
    @Test public void theCodeIsBiggerAndBoldWhileTheRestKeepsItsSize() {
        CharSequence text = PhonePairingText.message("Bedroom TV · 8c39", "823662", "Check this code matches your phone.");
        Spanned spanned = (Spanned) text;
        int start = text.toString().indexOf("823662");
        int end = start + "823662".length();

        RelativeSizeSpan[] sizes = spanned.getSpans(0, text.length(), RelativeSizeSpan.class);
        assertEquals("only the code is resized", 1, sizes.length);
        assertEquals(start, spanned.getSpanStart(sizes[0]));
        assertEquals(end, spanned.getSpanEnd(sizes[0]));
        float scale = sizes[0].getSizeChange();
        assertTrue("Will asked for 2 to 5 times the size, got " + scale, scale >= 2f && scale <= 5f);

        StyleSpan[] styles = spanned.getSpans(start, end, StyleSpan.class);
        assertEquals(Typeface.BOLD, styles[0].getStyle());
    }

    @Test public void theWordsAreTheSameAsBefore() {
        CharSequence text = PhonePairingText.message("Bedroom TV · 8c39", "471207", "Check this code matches your phone.");
        assertEquals("Bedroom TV · 8c39\n471207\nCheck this code matches your phone.", text.toString());
    }
}
