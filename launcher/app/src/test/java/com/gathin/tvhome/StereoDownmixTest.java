package com.gathin.tvhome;

import androidx.media3.common.C;
import androidx.media3.common.audio.AudioProcessor;
import androidx.media3.common.audio.ChannelMixingAudioProcessor;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

/** Plan step 2: 5.1 and 7.1 reach stereo without clipping and without the LFE (docs/plans/2026-12-19-mkv-dolby-audio.md). */
@RunWith(RobolectricTestRunner.class) @Config(sdk = 34)   // Media3's processor keeps its matrices in an android.util.SparseArray
public class StereoDownmixTest {
    private static final int FL = 0, FR = 1, FC = 2, LFE = 3, BL = 4, BR = 5, SL = 6, SR = 7;

    /** Mixes one frame of 16-bit PCM through the real Media3 processor; returns {left, right}. */
    private static short[] mix(short... frame) throws Exception {
        ChannelMixingAudioProcessor mixer = StereoDownmix.processor();
        AudioProcessor.AudioFormat out = mixer.configure(new AudioProcessor.AudioFormat(48_000, frame.length, C.ENCODING_PCM_16BIT));
        assertEquals(2, out.channelCount);
        mixer.flush();
        ByteBuffer in = ByteBuffer.allocateDirect(frame.length * 2).order(ByteOrder.nativeOrder());
        for (short s : frame) in.putShort(s);
        in.flip(); mixer.queueInput(in);
        ByteBuffer result = mixer.getOutput().order(ByteOrder.nativeOrder());
        return new short[] {result.getShort(), result.getShort()};
    }

    private static short[] only(int channels, int channel, short value) { short[] f = new short[channels]; f[channel] = value; return f; }

    @Test public void fullScaleOnEveryChannelDoesNotClip() throws Exception {
        for (int channels : new int[] {3, 4, 5, 6, 8}) {
            short[] loud = new short[channels]; java.util.Arrays.fill(loud, Short.MAX_VALUE);
            short[] out = mix(loud);
            for (short s : out) assertTrue(channels + " channels: " + s, s <= Short.MAX_VALUE && s >= Short.MAX_VALUE - 2);   // the sum of each output's coefficients is 1
            java.util.Arrays.fill(loud, Short.MIN_VALUE);
            for (short s : mix(loud)) assertTrue(channels + " channels, negative: " + s, s >= Short.MIN_VALUE && s <= Short.MIN_VALUE + 2);
        }
    }

    @Test public void theLfeIsDropped() throws Exception {
        assertArrayEquals(new short[] {0, 0}, mix(only(6, LFE, Short.MAX_VALUE)));
        assertArrayEquals(new short[] {0, 0}, mix(only(8, LFE, Short.MAX_VALUE)));
    }

    @Test public void leftStaysLeftAndTheCentreGoesToBothAtMinus3dB() throws Exception {
        for (int channels : new int[] {6, 8}) {
            for (int left : channels == 6 ? new int[] {FL, BL} : new int[] {FL, BL, SL}) assertEquals(0, mix(only(channels, left, (short) 10_000))[1]);
            for (int right : channels == 6 ? new int[] {FR, BR} : new int[] {FR, BR, SR}) assertEquals(0, mix(only(channels, right, (short) 10_000))[0]);
            short[] centre = mix(only(channels, FC, (short) 10_000)), front = mix(only(channels, FL, (short) 10_000));
            assertEquals(centre[0], centre[1]);
            assertEquals("centre is -3 dB against the front", StereoDownmix.MINUS_3DB, centre[0] / (float) front[0], 0.001f);
        }
        float[] six = StereoDownmix.coefficients(6);
        assertEquals("5.1: front left's share, 1 / (1 + 2 x 0.7071)", 1 / (1 + 2 * StereoDownmix.MINUS_3DB), six[2 * FL], 1e-6);
        float[] eight = StereoDownmix.coefficients(8);
        assertEquals("7.1: front left's share, 1 / (1 + 3 x 0.7071)", 1 / (1 + 3 * StereoDownmix.MINUS_3DB), eight[2 * FL], 1e-6);
    }

    @Test public void stereoPassesUnchangedAndMonoReachesBoth() throws Exception {
        assertArrayEquals(new float[] {1, 0, 0, 1}, StereoDownmix.coefficients(2), 0);
        short[] mono = mix((short) 10_000);
        assertEquals(mono[0], mono[1]); assertEquals(7071, mono[0], 2);
        assertNull("no common 7-channel layout", StereoDownmix.coefficients(7));
    }
}
