package com.gathin.tvhome;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;

/**
 * The stream screen's scrubber (docs/plans/2026-12-13-scrubber-pending-target.md). The dot is where the TV is. A seek or skip puts a ring at its
 * target, and the ring stays, with a dashed line flowing from the dot toward it, until the TV has got there: then the ring folds into the dot. If
 * the TV never gets there the ring shakes, turns amber and fades. Dragging sets the target under the finger, with a bubble showing its time, and
 * sends one seek on release. With animations off, the line and ring are still. It draws what it is told and decides nothing about arrival.
 */
final class ScrubberView extends View {
    interface Listener {
        /** The finger is on the scrubber at {@code ms}. */ void onScrub(long ms);
        /** The finger lifted at {@code ms}, or an accessibility action asked for it. */ void onSeek(long ms);
        /** The touch was cancelled. */ void onCancel();
    }

    static final long FOLD_MS = 350, FAIL_MS = 550;
    private static final int ACCENT = 0xFF8FE3C7, TRACK = 0xFF2B3A47, DISC = 0xFF101A23, AMBER = 0xFFFF9D8F;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box = new RectF();
    private final float d;
    private long position, length, pending = -1, lastPending = -1;
    private boolean live, dragging;
    private float dragFraction;
    private long foldStart = -1, failStart = -1;
    Listener listener;

    ScrubberView(Context context) {
        super(context);
        d = context.getResources().getDisplayMetrics().density;
        setMinimumHeight((int) (64 * d)); setFocusable(true);
    }

    /** Where the TV is, how long the video is, and whether the TV is playing this stream (otherwise the scrubber does nothing). */
    void setPlayback(long positionMs, long lengthMs, boolean playing) {
        position = Math.max(0, positionMs); length = Math.max(0, lengthMs); live = playing && lengthMs > 0;
        setEnabled(live); invalidate();
    }

    /** The target of a seek on its way, in milliseconds, or -1 for none. */
    void setPending(long targetMs) { pending = targetMs; if (targetMs >= 0) { lastPending = targetMs; foldStart = failStart = -1; } invalidate(); }

    /** The TV got there: the ring folds into the dot. */
    void arrived() { if (lastPending >= 0) { foldStart = SystemClock.uptimeMillis(); failStart = -1; invalidate(); } }

    /** The TV did not get there: the ring shakes and fades. */
    void failed() { if (lastPending >= 0) { failStart = SystemClock.uptimeMillis(); foldStart = -1; invalidate(); } }

    /** Whether a ring is on show for any reason (the screen refreshes faster while it is). */
    boolean busy() { return pending >= 0 || dragging || folding() || failing(); }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        setMeasuredDimension(resolveSize(getSuggestedMinimumWidth(), widthSpec), resolveSize((int) (90 * d), heightSpec));
    }

    private boolean folding() { return foldStart >= 0 && SystemClock.uptimeMillis() - foldStart < FOLD_MS; }
    private boolean failing() { return failStart >= 0 && SystemClock.uptimeMillis() - failStart < FAIL_MS; }
    private float x(float fraction, float width) { float pad = 14 * d; return pad + Math.max(0, Math.min(1, fraction)) * (width - 2 * pad); }
    private float fraction(long ms) { return length > 0 ? Math.max(0f, Math.min(1f, ms / (float) length)) : 0f; }

    @Override protected void onDraw(Canvas canvas) {
        float w = getWidth(), cy = getHeight() * 0.62f, track = 6 * d;
        long now = SystemClock.uptimeMillis();
        boolean moving = ValueAnimator.areAnimatorsEnabled();
        float playX = x(fraction(position), w);
        paint.setStyle(Paint.Style.FILL); paint.setPathEffect(null);
        paint.setColor(TRACK); box.set(x(0, w), cy - track / 2, x(1, w), cy + track / 2); canvas.drawRoundRect(box, track / 2, track / 2, paint);
        paint.setColor(live ? ACCENT : TRACK); box.set(x(0, w), cy - track / 2, playX, cy + track / 2); canvas.drawRoundRect(box, track / 2, track / 2, paint);

        // The target ring and the line to it: under the finger while dragging, else the pending target, else whatever is folding or failing away.
        float ringFraction = -1, fade = 1, shake = 0; int ink = ACCENT; float scale = 1;
        if (dragging) ringFraction = dragFraction;
        else if (pending >= 0) ringFraction = fraction(pending);
        else if (folding()) { float p = (now - foldStart) / (float) FOLD_MS; ringFraction = fraction(lastPending); fade = 1 - p; scale = 1 - p; }
        else if (failing()) { float p = (now - failStart) / (float) FAIL_MS; ringFraction = fraction(lastPending); fade = 1 - p; ink = AMBER; shake = (float) Math.sin(p * 6 * Math.PI) * 5 * d * (1 - p); }
        if (ringFraction >= 0) {
            float ringX = x(ringFraction, w) + shake;
            if (Math.abs(ringX - playX) > 2 * d) {
                // The played part of the track is mint too. Clear it under the line so
                // the gaps stay visible when the target is behind the playhead.
                paint.setStyle(Paint.Style.STROKE); paint.setStrokeCap(Paint.Cap.ROUND);
                paint.setStrokeWidth(track); paint.setColor(TRACK); paint.setPathEffect(null);
                canvas.drawLine(playX, cy, ringX, cy, paint);
                paint.setStyle(Paint.Style.STROKE); paint.setStrokeCap(Paint.Cap.ROUND); paint.setStrokeWidth(3 * d); paint.setColor(ink); paint.setAlpha((int) (255 * fade));
                float period = 18 * d, phase = dashPhase(now, period, moving);
                paint.setPathEffect(new DashPathEffect(new float[]{10 * d, 8 * d}, phase));
                canvas.drawLine(playX, cy, ringX, cy, paint);
                paint.setPathEffect(null);
            }
            float radius = 13 * d * scale * (moving && !dragging && pending >= 0 ? 1f + 0.08f * (float) Math.sin(now / 180.0) : 1f);
            paint.setStyle(Paint.Style.FILL); paint.setColor(DISC); paint.setAlpha((int) (255 * fade)); canvas.drawCircle(ringX, cy, radius, paint);
            paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(3 * d); paint.setColor(ink); paint.setAlpha((int) (255 * fade)); canvas.drawCircle(ringX, cy, radius, paint);
            paint.setAlpha(255);
            if (dragging) drawBubble(canvas, ringX, cy - 30 * d, StreamActivity.clock((long) (dragFraction * length)));
        }
        paint.setStyle(Paint.Style.FILL); paint.setColor(live ? ACCENT : TRACK); canvas.drawCircle(playX, cy, 11 * d, paint);
        paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(3 * d); paint.setColor(DISC); canvas.drawCircle(playX, cy, 11 * d, paint);
        paint.setStyle(Paint.Style.FILL);
        if (moving && busy()) postInvalidateOnAnimation();
    }

    /**
     * The dash offset. The line is drawn from the playhead to the target, so a negative, growing offset carries the dashes toward the target
     * whichever side it is on. It must not depend on the direction: multiplying by the sign made a backward seek's dashes run toward the playhead
     * (Will, 2026-12-13: "even when going back in time, i want the animated line going to the circle").
     */
    static float dashPhase(long now, float period, boolean moving) { return moving ? -((now / 28f) % period) : 0f; }

    private void drawBubble(Canvas canvas, float cx, float baseline, String text) {
        paint.setTextSize(14 * d); paint.setTypeface(android.graphics.Typeface.DEFAULT_BOLD); paint.setTextAlign(Paint.Align.CENTER);
        float half = paint.measureText(text) / 2 + 9 * d, left = Math.max(2 * d, Math.min(getWidth() - 2 * d - 2 * half, cx - half));
        box.set(left, baseline - 17 * d, left + 2 * half, baseline + 7 * d);
        paint.setColor(ACCENT); canvas.drawRoundRect(box, 8 * d, 8 * d, paint);
        paint.setColor(0xFF06241A); canvas.drawText(text, left + half, baseline + 1 * d, paint);
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        if (!live) return false;
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: case MotionEvent.ACTION_MOVE:
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);   // inside a ScrollView: the drag is the scrubber's
                dragging = true;
                dragFraction = Math.max(0f, Math.min(1f, (event.getX() - 14 * d) / Math.max(1f, getWidth() - 28 * d)));
                if (listener != null) listener.onScrub((long) (dragFraction * length));
                invalidate(); return true;
            case MotionEvent.ACTION_UP: {
                long ms = (long) (dragFraction * length);
                dragging = false;
                setPending(ms);   // the ring and line must not drop out between the release and the screen's next refresh
                if (listener != null) listener.onSeek(ms);
                return true;
            }
            case MotionEvent.ACTION_CANCEL:
                dragging = false; invalidate();
                if (listener != null) listener.onCancel();
                return true;
            default: return super.onTouchEvent(event);
        }
    }

    @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setClassName(android.widget.SeekBar.class.getName());
        info.setRangeInfo(AccessibilityNodeInfo.RangeInfo.obtain(AccessibilityNodeInfo.RangeInfo.RANGE_TYPE_INT, 0, 1000, length > 0 ? 1000f * position / length : 0));
        if (live) {
            info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD);
            info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD);
            info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS);
        }
    }

    @Override public boolean performAccessibilityAction(int action, Bundle arguments) {
        if (live && listener != null) {
            if (action == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD) { listener.onSeek(Math.min(length, position + 30_000)); return true; }
            if (action == AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD) { listener.onSeek(Math.max(0, position - 10_000)); return true; }
            if (action == android.R.id.accessibilityActionSetProgress && arguments != null) {
                listener.onSeek((long) (arguments.getFloat(AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE, 0) / 1000f * length)); return true;
            }
        }
        return super.performAccessibilityAction(action, arguments);
    }
}
