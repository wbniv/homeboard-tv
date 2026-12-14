package com.gathin.tvhome;

import org.junit.Test;
import static org.junit.Assert.*;

public class CastPlaybackRulesTest {
    @Test public void supportedFilesAreExplicitAndCaseInsensitive() {
        assertTrue(CastPlaybackRules.supported("clip.MP4"));
        assertTrue(CastPlaybackRules.supported("clip.webm"));
        assertEquals("video/mp4", CastPlaybackRules.mime("clip.MP4"));
        assertEquals("video/webm", CastPlaybackRules.mime("clip.webm"));
        assertFalse(CastPlaybackRules.supported("clip.mkv"));
        assertFalse(CastPlaybackRules.supported(null));
    }
    @Test public void receiverMustReportOurMediaBeforeItIsReadyOrCanBeStopped() {
        assertFalse(CastPlaybackRules.owns("", ""));
        assertFalse(CastPlaybackRules.owns("private-one", "private-two"));
        assertTrue(CastPlaybackRules.owns("private-one", "private-one"));
        assertFalse(CastPlaybackRules.ready(false, true, false));
        assertFalse(CastPlaybackRules.ready(true, false, false));
        assertTrue(CastPlaybackRules.ready(true, true, false));
        assertTrue(CastPlaybackRules.ready(true, false, true));
    }
    @Test public void bufferingDoesNotClaimSeekArrival() {
        SeekTarget target = new SeekTarget(); target.seek(300_000, 600_000, 0);
        assertEquals(SeekTarget.Outcome.PENDING, target.timeout(10_000));
        assertEquals(SeekTarget.Outcome.FAILED, target.timeout(20_001));
        assertFalse(target.pending());
    }
    @Test public void streamVolumeRequiresOurMediaAndBothAdvertisedControls() {
        assertTrue(CastPlaybackRules.canControlStreamVolume("our-stream", "our-stream", true, true));
        assertFalse(CastPlaybackRules.canControlStreamVolume("our-stream", "replacement", true, true));
        assertFalse(CastPlaybackRules.canControlStreamVolume("our-stream", "our-stream", false, true));
        assertFalse(CastPlaybackRules.canControlStreamVolume("our-stream", "our-stream", true, false));
        assertFalse(CastPlaybackRules.canControlStreamVolume("", "", true, true));
    }
}
