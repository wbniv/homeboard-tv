package com.gathin.tvhome;

import static org.junit.Assert.*;

import java.util.HashSet;
import org.junit.Test;

/** The parts of VideoEngine that do not need libvlc's native code. Figures come from the Cast1 coverage run
 *  (docs/testing/2026-12-10-video-player.md). */
public class VideoEngineTest {
    private static VideoEngine.Health health(int decoded, int lost) {
        return new VideoEngine.Health(0, 0, decoded, decoded - lost, lost, 0, 0, 0);
    }

    @Test public void startUpDropsOnASmallClipAreNotHeavy() { assertFalse(health(66, 14).heavy()); }          // FLV, 21 %
    @Test public void aSlightlyDroppyInterlacedClipIsNotHeavy() { assertFalse(health(137, 18).heavy()); }     // 13 %
    @Test public void sixtyFramesPerSecondAt1080pIsHeavy() { assertTrue(health(76, 34).heavy()); }            // 45 %
    @Test public void aFewPicturesNeverMakeAFileHeavy() { assertFalse(health(10, 9).heavy()); }
    @Test public void damagedNeedsCorruptOrJumpingData() {
        assertFalse(VideoEngine.Health.NONE.damaged());
        assertTrue(new VideoEngine.Health(1, 0, 0, 0, 0, 0, 0, 0).damaged());
        assertTrue(new VideoEngine.Health(0, 1, 0, 0, 0, 0, 0, 0).damaged());
    }
    @Test public void retryDemuxersStartWithTransportStreamAndNeverRepeat() {
        assertEquals("ts", VideoEngine.RETRY_DEMUXERS.get(0));
        assertEquals(VideoEngine.RETRY_DEMUXERS.size(), new HashSet<>(VideoEngine.RETRY_DEMUXERS).size());
    }
    @Test public void aMissingAviIndexIsRebuiltWithoutAsking() { assertTrue(VideoEngine.options().contains("--avi-index=3")); }
}
