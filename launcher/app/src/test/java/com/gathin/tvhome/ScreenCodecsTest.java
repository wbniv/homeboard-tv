package com.gathin.tvhome;

import org.junit.Test;
import static org.junit.Assert.*;

/**
 * The Cast table, from Google's Supported Media for Google Cast (read 2026-12-18), and the receiver's failure reasons
 * (docs/plans/2026-12-18-screens-that-cannot-play.md, verification step 3).
 */
public class ScreenCodecsTest {
    private static final VideoCodecs HEVC = new VideoCodecs("video/hevc", "audio/mp4a-latm"), H264 = new VideoCodecs("video/avc", "audio/eac3");

    @Test public void aNestHubMaxCannotPlayH265() {
        assertEquals(ScreenCodecs.Verdict.CANNOT, ScreenCodecs.castVideo("Google Nest Hub Max", "video/hevc"));
        ScreenCodecs.Cannot no = ScreenCodecs.cast("Google Nest Hub Max", HEVC);
        assertNotNull(no); assertTrue(no.video); assertEquals("H.265", no.codec);
        assertEquals(R.string.hb_stream_cannot_play_codec_video, no.words());
        assertNotNull("a Nest Hub too", ScreenCodecs.cast("Google Nest Hub", HEVC));
        assertNull("but H.264 it can", ScreenCodecs.cast("Google Nest Hub Max", H264));
    }

    @Test public void aChromecastWithGoogleTvCanPlayH265() {
        assertEquals(ScreenCodecs.Verdict.CAN, ScreenCodecs.castVideo("Chromecast HD", "video/hevc"));
        assertNull(ScreenCodecs.cast("Chromecast HD", HEVC));
        assertNull(ScreenCodecs.cast("Chromecast Ultra", HEVC));
        assertNull(ScreenCodecs.cast("Google TV Streamer", HEVC));
    }

    @Test public void anUnknownModelIsOffered() {
        for (String model : new String[]{"Chromecast", "BRAVIA 4K", "", null}) {
            assertEquals(String.valueOf(model), ScreenCodecs.Verdict.UNKNOWN, ScreenCodecs.castVideo(model, "video/hevc"));
            assertNull(String.valueOf(model), ScreenCodecs.cast(model, HEVC));
        }
        assertNull("unread codecs are unknown", ScreenCodecs.cast("Google Nest Hub Max", VideoCodecs.UNKNOWN));
        assertNull("a codec the page does not discuss is unknown", ScreenCodecs.cast("Google Nest Hub Max", new VideoCodecs("video/mp4v-es", null)));
        assertNull("the page names no audio codecs for these screens", ScreenCodecs.cast("Google Nest Hub Max", H264));
    }

    @Test public void theReceiversReasonIsNamed() {
        assertEquals(R.string.hb_stream_failed_decode, ScreenCodecs.failure(com.google.android.gms.cast.MediaError.DetailedErrorCode.MEDIA_DECODE));
        assertEquals(R.string.hb_stream_failed_format, ScreenCodecs.failure(com.google.android.gms.cast.MediaError.DetailedErrorCode.MEDIA_SRC_NOT_SUPPORTED));
        assertEquals(R.string.hb_stream_failed_network, ScreenCodecs.failure(com.google.android.gms.cast.MediaError.DetailedErrorCode.MEDIA_NETWORK));
        assertEquals("no reason given", R.string.hb_stream_cannot_play_video, ScreenCodecs.failure(0));
    }
}
