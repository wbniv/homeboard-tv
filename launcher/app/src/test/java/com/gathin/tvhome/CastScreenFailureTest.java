package com.gathin.tvhome;

import static org.junit.Assert.*;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class) @Config(sdk = 34)
public class CastScreenFailureTest {
    @Test public void recognizesReceiverLoadAndRequestErrors() throws Exception {
        for (String type : new String[]{"LOAD_FAILED", "LOAD_CANCELLED", "INVALID_PLAYER_STATE", "INVALID_REQUEST"})
            assertEquals(type, CastScreen.failureCode(new JSONObject().put("type", type)));
    }

    @Test public void readsErrorAndCancelledIdleReasonsButNotInitialIdle() throws Exception {
        assertEquals("IDLE_ERROR", CastScreen.failureCode(new JSONObject(
            "{\"type\":\"MEDIA_STATUS\",\"status\":[{\"playerState\":\"IDLE\",\"idleReason\":\"ERROR\"}]}")));
        assertEquals("IDLE_CANCELLED", CastScreen.failureCode(new JSONObject(
            "{\"type\":\"MEDIA_STATUS\",\"status\":[{\"playerState\":\"IDLE\",\"idleReason\":\"CANCELLED\"}]}")));
        assertNull(CastScreen.failureCode(new JSONObject(
            "{\"type\":\"MEDIA_STATUS\",\"status\":[{\"playerState\":\"IDLE\"}]}")));
    }

    @Test public void ignoresSuccessfulPlaybackStatuses() throws Exception {
        assertNull(CastScreen.failureCode(new JSONObject(
            "{\"type\":\"MEDIA_STATUS\",\"status\":[{\"playerState\":\"PLAYING\"}]}")));
        assertNull(CastScreen.failureCode(new JSONObject().put("type", "PING")));
    }

    @Test public void acceptsStatusWithoutOptionalMediaMetadata() throws Exception {
        assertEquals(0, CastScreen.durationMs(null));
        assertEquals(0, CastScreen.durationMs(new JSONObject()));
        assertEquals(12_500, CastScreen.durationMs(new JSONObject().put("duration", 12.5)));
    }

    @Test public void confirmsCastStreamVolumeFromObservedMediaState() {
        assertTrue(CastScreen.mediaVolumeConfirmed("set", 47, 48, false));
        assertFalse(CastScreen.mediaVolumeConfirmed("set", 47, 50, false));
        assertTrue(CastScreen.mediaVolumeConfirmed("mute", 47, 47, true));
        assertTrue(CastScreen.mediaVolumeConfirmed("unmute", 47, 47, false));
        assertFalse(CastScreen.mediaVolumeConfirmed("unmute", 47, 47, true));
    }
}
