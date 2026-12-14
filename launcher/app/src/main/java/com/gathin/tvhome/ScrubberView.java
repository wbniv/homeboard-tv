package com.gathin.tvhome;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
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
 * the TV never gets there the target turns amber before clearing. Dragging sets the target under the finger, with a bubble showing its time, and
 * sends one seek on release. With animations off, the line and ring are still. It draws what it is told and decides nothing about arrival.
 */
final class ScrubberView extends View {
    interface Listener {
        /** The finger is on the scrubber at {@code ms}. */ void onScrub(long ms);
        /** The finger lifted at {@code ms}, or an accessibility action asked for it. */ void onSeek(long ms);
        /** The touch was cancelled. */ void onCancel();
    }

    private static final int ACCENT = SeekVisuals.ACCENT;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box = new RectF();
    private final float d;
    private long position, length, pending = -1, lastPending = -1, origin;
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
    void setPending(long targetMs) { if (targetMs >= 0 && pending < 0) origin = position; pending = targetMs; if (targetMs >= 0) { lastPending = targetMs; foldStart = failStart = -1; } invalidate(); }

    /** The TV got there: the ring folds into the dot. */
    void arrived() { if (lastPending >= 0) { foldStart = SystemClock.uptimeMillis(); failStart = -1; invalidate(); } }

    /** The TV did not get there: retain the amber target until the failure clears. */
    void failed() { if (lastPending >= 0) { failStart = SystemClock.uptimeMillis(); foldStart = -1; invalidate(); } }

    /** Whether a ring is on show for any reason (the screen refreshes faster while it is). */
    boolean busy() { return pending >= 0 || dragging || folding() || failing(); }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        setMeasuredDimension(resolveSize(getSuggestedMinimumWidth(), widthSpec), resolveSize((int) (90 * d), heightSpec));
    }

    private boolean folding() { return foldStart >= 0 && SystemClock.uptimeMillis() - foldStart < SeekVisuals.PULL_MS + SeekVisuals.FOLD_MS; }
    private boolean failing() { return failStart >= 0 && SystemClock.uptimeMillis() - failStart < SeekVisuals.FAIL_MS; }
    private float x(float fraction, float width) { float pad = 14 * d; return pad + Math.max(0, Math.min(1, fraction)) * (width - 2 * pad); }
    private float fraction(long ms) { return length > 0 ? Math.max(0f, Math.min(1f, ms / (float) length)) : 0f; }

    long visualPosition(long now, boolean moving) {
        if (pending >= 0) return origin;
        if (moving && folding()) return origin + Math.round((position - origin) * SeekVisuals.pullProgress(now - foldStart));
        return position;
    }

    @Override protected void onDraw(Canvas canvas) {
        float w = getWidth(), cy = getHeight() * 0.62f;
        long now = SystemClock.uptimeMillis();
        boolean moving = ValueAnimator.areAnimatorsEnabled();
        float playX = x(fraction(visualPosition(now, moving)), w);
        boolean settling = moving && folding();
        boolean failed = failing();
        boolean showTarget = dragging || pending >= 0 || settling || failed;
        float ringFraction = dragging ? dragFraction : fraction(pending >= 0 ? pending : lastPending);
        float ringX = x(ringFraction, w);
        long elapsed = now - foldStart;
        float scale = settling && elapsed > SeekVisuals.PULL_MS
                ? Math.max(0f, 1f - (elapsed - SeekVisuals.PULL_MS) / (float) SeekVisuals.FOLD_MS) : 1f;
        SeekVisuals.draw(canvas, paint, x(0, w), x(1, w), cy, d, playX, ringX, showTarget, failed, scale, now, moving, live);
        if (dragging) drawBubble(canvas, ringX, cy - 30 * d, StreamActivity.clock((long) (dragFraction * length)));
        if (moving && busy()) postInvalidateOnAnimation();
    }

    /**
     * The dash offset. The line is drawn from the playhead to the target, so a negative, growing offset carries the dashes toward the target
     * whichever side it is on. It must not depend on the direction: multiplying by the sign made a backward seek's dashes run toward the playhead
     * (Will, 2026-12-13: "even when going back in time, i want the animated line going to the circle").
     */
    static float dashPhase(long now, float period, boolean moving) { return SeekVisuals.dashPhase(now, period, moving); }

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
