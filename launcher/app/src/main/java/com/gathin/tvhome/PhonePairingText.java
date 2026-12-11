package com.gathin.tvhome;

import android.graphics.Typeface;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.RelativeSizeSpan;
import android.text.style.StyleSpan;
import android.text.style.TypefaceSpan;

/**
 * The text of the "Allow this phone editor?" dialog: the TV's name, the pairing code, and the hint to compare the
 * code with the phone's. The code is the one thing the person must read from across the room and compare, so it is
 * drawn {@link #CODE_SCALE} times the size of the rest, in bold monospace. The text itself is unchanged (name, code and
 * hint on separate lines), so what a screen reader announces is the same.
 */
final class PhonePairingText {
    /** Will, 2026-12-11: "can we make the code bigger on the tv dialog box? (like 2-5 times current size)". */
    static final float CODE_SCALE = 3f;

    private PhonePairingText() { }

    static CharSequence message(String name, String code, String hint) {
        SpannableStringBuilder text = new SpannableStringBuilder();
        text.append(name).append('\n');
        int start = text.length();
        text.append(code);
        int end = text.length();
        text.setSpan(new RelativeSizeSpan(CODE_SCALE), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        text.setSpan(new StyleSpan(Typeface.BOLD), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        text.setSpan(new TypefaceSpan("monospace"), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        text.append('\n').append(hint);
        return text;
    }
}
