package com.gathin.tvhome;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.View;

/** Non-interactive, temporary TV timeline for requested and confirmed jumps. */
final class SkipMark extends View {
    private final JumpState state = new JumpState();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float density;
    private long position;
    private boolean playing;
    private final Runnable update = new Runnable() { @Override public void run() {
        JumpState.Phase before = state.phase();
        state.tick(SystemClock.uptimeMillis());
        if (state.phase() != before && state.phase() != JumpState.Phase.HIDDEN) setContentDescription(description(true));
        if (state.phase() == JumpState.Phase.HIDDEN) { setVisibility(GONE); return; }
        invalidate(); postDelayed(this, 200);
    } };

    SkipMark(Context context) {
        super(context);
        density = getResources().getDisplayMetrics().density;
        setVisibility(GONE);
        setFocusable(false);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
    }

    void jump(long current, long target, long duration, boolean isPlaying) {
        position = current; playing = isPlaying;
        state.request(current, target, duration, SystemClock.uptimeMillis());
        setVisibility(VISIBLE);
        setContentDescription(description(true));
        removeCallbacks(update); post(update); invalidate();
    }
    long relativeTarget(long current, long delta) { return state.relativeTarget(current, delta); }
    void position(long current, boolean isPlaying) {
        position = current; playing = isPlaying;
        JumpState.Phase before = state.phase();
        state.report(current, isPlaying, SystemClock.uptimeMillis());
        if (state.phase() != before) setContentDescription(description(true));
        invalidate();
    }
    long shownMs() { return state.phase() == JumpState.Phase.HIDDEN ? 0 : state.distance(); }
    JumpState.Phase phase() { return state.phase(); }

    String description(boolean spoken) {
        if (state.phase() == JumpState.Phase.FAILED) return getContext().getString(R.string.hb_jump_failed)
                + (spoken ? " · " + VideoText.time(state.confirmed()) : "");
        String distance = VideoText.time(Math.abs(state.distance()));
        String direction = spoken ? getContext().getString(state.distance() < 0 ? R.string.hb_jump_back : R.string.hb_jump_forward, distance)
                : (state.distance() < 0 ? "◀◀ " : "▶▶ ") + distance;
        if (state.phase() == JumpState.Phase.ARRIVED)
            return spoken ? VideoText.time(state.confirmed()) + " · " + direction : direction;
        if (!spoken) return direction;
        return getContext().getString(R.string.hb_jump_pending, VideoText.time(state.origin()), VideoText.time(state.target()), direction);
    }

    @Override protected void onDraw(Canvas c) {
        if (state.phase() == JumpState.Phase.HIDDEN) return;
        float w = getWidth(), h = getHeight(), d = density;
        paint.setStyle(Paint.Style.FILL); paint.setColor(0xE609151C);
        c.drawRoundRect(0, 0, w, h, 14*d, 14*d, paint);
        paint.setTypeface(Typeface.DEFAULT_BOLD); paint.setTextSize(20*d); paint.setTextAlign(Paint.Align.LEFT); paint.setColor(0xFFFFFFFF);
        float left = 28*d, right = w - 28*d, y = h - 42*d;
        boolean forward = state.distance() >= 0 && state.phase() != JumpState.Phase.FAILED;
        paint.setTextAlign(forward ? Paint.Align.RIGHT : Paint.Align.LEFT);
        c.drawText(description(false), forward ? right : left, y + 29*d, paint);
        float current = state.length() <= 0 ? w/2 : left + (right-left) * Math.min(1f, state.visualPosition() / (float) state.length());
        float target = state.length() <= 0 ? w/2 : left + (right-left) * Math.min(1f, state.target() / (float) state.length());
        boolean moving = ValueAnimator.areAnimatorsEnabled();
        long elapsed = SystemClock.uptimeMillis() - state.finished();
        boolean settling = moving && state.phase() == JumpState.Phase.ARRIVED && elapsed < SeekVisuals.PULL_MS + SeekVisuals.FOLD_MS;
        if (settling && state.length() > 0) {
            float origin = left + (right-left) * Math.min(1f, state.origin() / (float) state.length());
            float progress = SeekVisuals.pullProgress(elapsed);
            current = origin + (current - origin) * progress;
        }
        boolean requested = state.phase() == JumpState.Phase.PENDING;
        String time = VideoText.time(requested ? state.target() : state.confirmed());
        paint.setTextSize(30*d); paint.setTextAlign(Paint.Align.CENTER); paint.setColor(0xFFFFFFFF);
        float available = Math.max(1, w - 24*d), textWidth = paint.measureText(time);
        if (textWidth > available) { paint.setTextSize(30*d * available / textWidth); textWidth = paint.measureText(time); }
        float timeX = labelX(w, textWidth, 12*d, requested || settling ? target : current);
        c.drawText(time, timeX, y - 22*d, paint);
        if (state.length() <= 0) return;
        float ringScale = settling && elapsed > SeekVisuals.PULL_MS ? Math.max(0f, 1f - (elapsed - SeekVisuals.PULL_MS) / (float) SeekVisuals.FOLD_MS) : 1f;
        SeekVisuals.draw(c, paint, left, right, y, d, current, target, state.phase() != JumpState.Phase.ARRIVED || settling,
                state.phase() == JumpState.Phase.FAILED, ringScale, SystemClock.uptimeMillis(), moving, true);
        if (moving && (state.phase() == JumpState.Phase.PENDING || settling)) postInvalidateOnAnimation();
    }
    static float labelX(float width, float textWidth, float inset, float marker) {
        return Math.max(textWidth/2 + inset, Math.min(width - textWidth/2 - inset, marker));
    }
    @Override protected void onDetachedFromWindow() { removeCallbacks(update); super.onDetachedFromWindow(); }
}
