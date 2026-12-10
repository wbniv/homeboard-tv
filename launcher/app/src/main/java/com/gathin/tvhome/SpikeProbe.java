package com.gathin.tvhome;

import android.util.Log;
import java.nio.ByteBuffer;

/**
 * Diagnostic: when enabled, reports what the audio hub is being offered, once a second: level and the energy at 440 and
 * 880 Hz per channel (a Goertzel filter, so no FFT is needed). Off by default and free when off. Used by the audio-tap spike
 * in docs/plans/2026-12-10-video-widget-with-visualizers.md to see which route carries the video's sound.
 */
final class SpikeProbe {
    static volatile boolean enabled;
    /** Also receives each report line, so a screen can show it (a remote session carries no log). */
    static volatile java.util.function.Consumer<String> sink;
    private static long windowStart;
    private static int frames, rate, channels;
    private static final double[] SUM2 = new double[2];
    private static final double[][] S1 = new double[2][2], S2 = new double[2][2];
    private static final double[] TARGETS = {440, 880};

    private SpikeProbe() { }

    /** Looks at 16-bit PCM without moving the buffer's position. */
    static synchronized void observe(String source, ByteBuffer data, int sampleRate, int channelCount, int encoding, long now) {
        if (!enabled || encoding != 2 || channelCount < 1 || channelCount > 2) return;
        if (windowStart == 0 || rate != sampleRate || channels != channelCount) reset(sampleRate, channelCount, now);
        ByteBuffer b = data.duplicate();
        int stride = channelCount * 2;
        for (int p = b.position(); p + stride <= b.limit(); p += stride) {
            for (int ch = 0; ch < channelCount; ch++) {
                double v = ((short) ((b.get(p + ch * 2) & 255) | (b.get(p + ch * 2 + 1) & 255) << 8)) / 32768.0;
                SUM2[ch] += v * v;
                for (int t = 0; t < 2; t++) {
                    double s0 = v + 2 * Math.cos(2 * Math.PI * TARGETS[t] / sampleRate) * S1[ch][t] - S2[ch][t];
                    S2[ch][t] = S1[ch][t];
                    S1[ch][t] = s0;
                }
            }
            frames++;
        }
        if (now - windowStart >= 1_000_000_000L && frames > 0) {
            StringBuilder out = new StringBuilder("source=" + source + " rate=" + rate + " ch=" + channels + " frames=" + frames);
            for (int ch = 0; ch < channels; ch++) {
                out.append(String.format(java.util.Locale.ROOT, " %s: rms=%.4f", ch == 0 ? "L" : "R", Math.sqrt(SUM2[ch] / frames)));
                for (int t = 0; t < 2; t++) {
                    double w = 2 * Math.PI * TARGETS[t] / rate, c = 2 * Math.cos(w);
                    double power = S1[ch][t] * S1[ch][t] + S2[ch][t] * S2[ch][t] - c * S1[ch][t] * S2[ch][t];
                    out.append(String.format(java.util.Locale.ROOT, " g%d=%.4f", (int) TARGETS[t], Math.sqrt(Math.max(0, power)) * 2 / frames));
                }
            }
            Log.i("HB_SPIKE", out.toString());
            java.util.function.Consumer<String> screen = sink;
            if (screen != null) screen.accept(out.toString());
            reset(rate, channels, now);
        }
    }

    private static void reset(int sampleRate, int channelCount, long now) {
        rate = sampleRate; channels = channelCount; frames = 0; windowStart = now;
        for (int ch = 0; ch < 2; ch++) { SUM2[ch] = 0; for (int t = 0; t < 2; t++) { S1[ch][t] = 0; S2[ch][t] = 0; } }
    }
}
