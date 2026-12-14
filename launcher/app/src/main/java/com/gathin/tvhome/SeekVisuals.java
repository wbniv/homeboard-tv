package com.gathin.tvhome;

import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;

/** Shared phone and TV seek-track appearance and confirmation animation. */
final class SeekVisuals {
    static final long PULL_MS = 700, FOLD_MS = 250, FAIL_MS = 3000;
    static final int ACCENT = 0xFF9DE9D3, TRACK = 0xFF45606B, DISC = 0xFF09151C, FAILURE = 0xFFFFD183;
    private SeekVisuals() { }

    static float pullProgress(long elapsed) {
        float p = Math.max(0f, Math.min(1f, elapsed / (float) PULL_MS));
        return p * p * p;
    }
    static float dashPhase(long now, float period, boolean moving) { return moving ? -((now / 28f) % period) : 0f; }

    static void draw(Canvas c, Paint p, float left, float right, float y, float d, float current,
                     float target, boolean showTarget, boolean failed, float ringScale, long now, boolean moving, boolean live) {
        p.setPathEffect(null); p.setStrokeCap(Paint.Cap.ROUND); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(6*d);
        p.setColor(TRACK); c.drawLine(left, y, right, y, p);
        p.setColor(live ? ACCENT : TRACK); c.drawLine(left, y, current, y, p);
        if (showTarget) {
            p.setColor(0xFF14232A); p.setStrokeWidth(8*d); c.drawLine(current, y, target, y, p);
            p.setColor(failed ? FAILURE : ACCENT); p.setStrokeWidth(3*d);
            p.setPathEffect(new DashPathEffect(new float[]{10*d, 8*d}, dashPhase(now, 18*d, moving)));
            c.drawLine(current, y, target, y, p); p.setPathEffect(null);
            p.setStyle(Paint.Style.FILL); p.setColor(DISC); c.drawCircle(target, y, 9*d*ringScale, p);
            p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(3*d); p.setColor(failed ? FAILURE : ACCENT);
            c.drawCircle(target, y, 9*d*ringScale, p);
        }
        p.setStyle(Paint.Style.FILL); p.setColor(live ? ACCENT : TRACK); c.drawCircle(current, y, 7*d, p);
    }
}
