package com.gathin.tvhome;

import androidx.media3.common.audio.ChannelMixingAudioProcessor;
import androidx.media3.common.audio.ChannelMixingMatrix;

/**
 * Dolby audio of up to 7.1 channels to stereo, for Cast screens (docs/plans/2026-12-19-mkv-dolby-audio.md, finding 4). Media3 1.4.1's
 * {@code ChannelMixingMatrix.create} has defaults only for 1 and 2 channels, so the others are given here. They follow the ITU-R BS.775
 * downmix: the centre and the surrounds at -3 dB, the LFE dropped, each output scaled by the sum of its coefficients so that it cannot clip.
 *
 * <p>Channels are in Android's PCM order, the order of the channel mask's bits: FL FR FC LFE BL BR (5.1), then SL SR (7.1). 3, 4 and 5
 * channels are taken as FL FR FC, FL FR BL BR and FL FR FC BL BR. Seven channels have no common Android layout and are not mixed: such a file
 * fails to prepare with the general message.
 */
@androidx.annotation.OptIn(markerClass = androidx.media3.common.util.UnstableApi.class)
final class StereoDownmix {
    private StereoDownmix() { }

    /** -3 dB. */
    static final float MINUS_3DB = (float) Math.sqrt(0.5);
    /** The input channel counts a matrix is given for. */
    static final int[] CHANNELS = {1, 2, 3, 4, 5, 6, 8};

    /**
     * The coefficients for {@code channels} inputs to stereo, row-major as {@link ChannelMixingMatrix} takes them: input channel {@code i}
     * goes to left with {@code [2i]} and to right with {@code [2i + 1]}. Null for a count with no matrix.
     */
    static float[] coefficients(int channels) {
        float c = MINUS_3DB, s = MINUS_3DB;
        float[][] rows;   // {to left, to right} per input channel
        switch (channels) {
            case 1: return new float[] {MINUS_3DB, MINUS_3DB};   // mono at -3 dB in each speaker: the same loudness as one
            case 2: return new float[] {1, 0, 0, 1};
            case 3: rows = new float[][] {{1, 0}, {0, 1}, {c, c}}; break;
            case 4: rows = new float[][] {{1, 0}, {0, 1}, {s, 0}, {0, s}}; break;
            case 5: rows = new float[][] {{1, 0}, {0, 1}, {c, c}, {s, 0}, {0, s}}; break;
            case 6: rows = new float[][] {{1, 0}, {0, 1}, {c, c}, {0, 0}, {s, 0}, {0, s}}; break;
            case 8: rows = new float[][] {{1, 0}, {0, 1}, {c, c}, {0, 0}, {s, 0}, {0, s}, {s, 0}, {0, s}}; break;
            default: return null;
        }
        float left = 0, right = 0;
        for (float[] row : rows) { left += row[0]; right += row[1]; }
        float[] out = new float[channels * 2];
        for (int i = 0; i < channels; i++) { out[2 * i] = rows[i][0] / left; out[2 * i + 1] = rows[i][1] / right; }
        return out;
    }

    /** The audio processor that mixes every count in {@link #CHANNELS} to stereo. */
    static ChannelMixingAudioProcessor processor() {
        ChannelMixingAudioProcessor mixer = new ChannelMixingAudioProcessor();
        for (int channels : CHANNELS) mixer.putChannelMixingMatrix(new ChannelMixingMatrix(channels, 2, coefficients(channels)));
        return mixer;
    }
}
