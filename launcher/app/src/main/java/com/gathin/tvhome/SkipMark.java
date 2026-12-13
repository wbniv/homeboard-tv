package com.gathin.tvhome;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;

/**
 * The big VTR mark over the video when it skips (docs/plans/2026-12-13-scrubber-pending-target.md): two chevrons, ▶▶ on the right for forward and
 * ◀◀ on the left for back, with the amount under them. The chevrons light in turn like a tape counter (still, when animations are off), taps in a
 * row add up ({@link SkipTotal}), and the mark fades a moment after the last one. Draws only; it takes no input.
 */
final class SkipMark extends View {
    static final long HOLD_MS = 700, FADE_MS = 300, BEAT_MS = 350;
    private final SkipTotal sum = new SkipTotal();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path chevron = new Path();
    private long shown;
    private final Runnable hide = () -> animate().alpha(0f).setDuration(FADE_MS).withEndAction(() -> { setVisibility(GONE); shown = 0; }).start();

    SkipMark(Context context) {
        super(context);
        setVisibility(GONE); setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    /** A skip of {@code deltaMs} (negative is back): shows the mark at once, with the running total. */
    void add(long deltaMs) {
        if (deltaMs == 0) return;
        shown = sum.add(deltaMs, SystemClock.uptimeMillis());
        if (getLayoutParams() instanceof FrameLayout.LayoutParams lp) {
            int gravity = (shown > 0 ? Gravity.END : Gravity.START) | Gravity.CENTER_VERTICAL;
            if (lp.gravity != gravity) { lp.gravity = gravity; setLayoutParams(lp); }
        }
        animate().cancel(); removeCallbacks(hide);
        setAlpha(1f); setVisibility(VISIBLE);
        postDelayed(hide, HOLD_MS);
        invalidate();
    }

    /** The signed amount on show, in milliseconds, or 0 when nothing is. */
    long shownMs() { return getVisibility() == VISIBLE ? shown : 0; }

    @Override protected void onDraw(Canvas canvas) {
        if (shown == 0) return;
        float w = getWidth(), h = getHeight();
        paint.setStyle(Paint.Style.FILL); paint.setColor(0x990A0F14);
        canvas.drawRoundRect(0, 0, w, h, h * 0.28f, h * 0.28f, paint);
        boolean forward = shown > 0, moving = ValueAnimator.areAnimatorsEnabled();
        boolean first = !moving || (SystemClock.uptimeMillis() / BEAT_MS) % 2 == 0;   // which chevron is lit this beat
        float cw = w * 0.20f, ch = h * 0.40f, top = h * 0.12f, gap = w * 0.04f, left = (w - (2 * cw + gap)) / 2f;
        for (int i = 0; i < 2; i++) {
            boolean lit = i == 0 ? first : (!moving || !first);
            float x = left + i * (cw + gap);
            chevron.rewind();
            if (forward) { chevron.moveTo(x, top); chevron.lineTo(x + cw, top + ch / 2); chevron.lineTo(x, top + ch); }
            else { chevron.moveTo(x + cw, top); chevron.lineTo(x, top + ch / 2); chevron.lineTo(x + cw, top + ch); }
            chevron.close();
            paint.setColor(lit ? 0xFFFFFFFF : 0x55FFFFFF);
            canvas.drawPath(chevron, paint);
        }
        paint.setColor(0xFFFFFFFF); paint.setTextAlign(Paint.Align.CENTER); paint.setTypeface(Typeface.DEFAULT_BOLD); paint.setTextSize(h * 0.26f);
        canvas.drawText(SkipTotal.label(shown), w / 2f, h * 0.86f, paint);
        if (moving) postInvalidateOnAnimation();
    }
}
