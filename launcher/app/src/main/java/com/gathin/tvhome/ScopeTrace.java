package com.gathin.tvhome;

import android.graphics.Canvas;
import android.graphics.Paint;

/** The oscilloscope trace itself, one lane of min and max columns. The dashboard widget and the Podcasts full screen both draw it here. */
final class ScopeTrace {
    private ScopeTrace() { }

    /**
     * Draws one lane in the paint's colour and stroke width. {@code channel} is a channel number, or
     * {@link AudioSignalHub#MONO} for the mix of both. {@code gain} multiplies the samples, {@code amp} is the half height in pixels
     * and {@code d} the screen density (a column shorter than one dp is drawn one dp tall so silence still shows a line).
     */
    static void lane(Canvas canvas, Paint paint, AudioSignalHub.Frame frame, int channel, int gain, float x0, float width, float mid, float amp, float d, float[] extrema) {
        if (frame.count <= 0 || channel >= frame.channels) return;
        int columns = Math.min(frame.count, Math.max(1, (int) width));
        for (int x = 0; x < columns; x++) {
            AudioSignalHub.envelope(frame, channel, x, columns, extrema);
            float xx = x0 + x * width / columns;
            float y1 = mid - Math.max(-1, Math.min(1, extrema[0] * gain)) * amp, y2 = mid - Math.max(-1, Math.min(1, extrema[1] * gain)) * amp;
            canvas.drawLine(xx, y1, xx, Math.abs(y2 - y1) < d ? y1 + d : y2, paint);
        }
    }
}
