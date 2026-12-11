package com.gathin.tvhome;

import static org.junit.Assert.*;

import org.junit.Test;
import org.videolan.libvlc.MediaPlayer;

/** The More panel's stepping rules (docs/plans/2026-12-11-video-vlc-parity-extras.md, "Stepping values"). */
public class VideoStepsTest {
    @Test public void speedStepsThroughThePresetsAndStopsAtTheEnds() {
        assertEquals(1.25f, VideoSteps.stepSpeed(1f, 1), 0f);
        assertEquals(0.75f, VideoSteps.stepSpeed(1f, -1), 0f);
        assertEquals(2f, VideoSteps.stepSpeed(2f, 1), 0f);
        assertEquals(0.5f, VideoSteps.stepSpeed(0.5f, -1), 0f);
        assertTrue(VideoSteps.speedAtEnd(2f, 1));
        assertFalse(VideoSteps.speedAtEnd(2f, -1));
    }

    @Test public void anOddSpeedSnapsToTheNearestPresetBeforeStepping() {
        assertEquals(1.5f, VideoSteps.stepSpeed(1.3f, 1), 0f);
    }

    @Test public void speedReadsWithoutTrailingZeros() {
        assertEquals("0.5×", VideoSteps.speedText(0.5f));
        assertEquals("0.75×", VideoSteps.speedText(0.75f));
        assertEquals("1×", VideoSteps.speedText(1f));
        assertEquals("2×", VideoSteps.speedText(2f));
    }

    @Test public void pictureStepsInPanelOrderAndStopsAtTheEnds() {
        assertEquals(VideoPicture.FILL, VideoSteps.stepPicture(VideoPicture.FIT, 1));
        assertEquals(VideoPicture.FIT, VideoSteps.stepPicture(VideoPicture.FIT, -1));
        assertEquals(VideoPicture.ORIGINAL, VideoSteps.stepPicture(VideoPicture.ORIGINAL, 1));
        assertTrue(VideoSteps.pictureAtEnd(VideoPicture.FIT, -1));
    }

    @Test public void anUnknownStoredPictureIsFit() {
        assertEquals(VideoPicture.FIT, VideoPicture.parse("ZOOM_3X"));
        assertEquals(VideoPicture.FIT, VideoPicture.parse(null));
        assertEquals(VideoPicture.RATIO_4_3, VideoPicture.parse("RATIO_4_3"));
    }

    @Test public void aHeldKeyStepsTheDelayFiftyThenTwoHundredFiftyMilliseconds() {
        assertEquals(50, VideoKeys.delayStepMs(0));
        assertEquals(50, VideoKeys.delayStepMs(9));
        assertEquals(250, VideoKeys.delayStepMs(10));
        assertEquals(150, VideoSteps.stepDelay(100, 1, 0));
        assertEquals(-250, VideoSteps.stepDelay(0, -1, 12));
    }

    @Test public void theDelayIsClampedToFiveSecondsEachWay() {
        assertEquals(5_000, VideoSteps.stepDelay(4_900, 1, 20));
        assertEquals(-5_000, VideoSteps.stepDelay(-4_990, -1, 0));
        assertTrue(VideoSteps.delayAtEnd(5_000, 1));
        assertFalse(VideoSteps.delayAtEnd(5_000, -1));
    }

    @Test public void delayReadsWithSignAndUnit() {
        assertEquals("+150 ms", VideoSteps.delayText(150));
        assertEquals("−50 ms", VideoSteps.delayText(-50));
        assertEquals("0 ms", VideoSteps.delayText(0));
    }

    @Test public void eachPictureMapsToLibvlcsScaleType() {
        assertEquals(MediaPlayer.ScaleType.SURFACE_BEST_FIT, VideoEngine.scaleType(VideoPicture.FIT));
        assertEquals(MediaPlayer.ScaleType.SURFACE_FIT_SCREEN, VideoEngine.scaleType(VideoPicture.FILL));
        assertEquals(MediaPlayer.ScaleType.SURFACE_FILL, VideoEngine.scaleType(VideoPicture.STRETCH));
        assertEquals(MediaPlayer.ScaleType.SURFACE_235_1, VideoEngine.scaleType(VideoPicture.RATIO_235_1));
        assertEquals(MediaPlayer.ScaleType.SURFACE_ORIGINAL, VideoEngine.scaleType(VideoPicture.ORIGINAL));
    }
}
