package com.gathin.tvhome;

import static org.junit.Assert.*;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class) @Config(sdk = 34)
public class CastBroadcastFailureTest {
    @Test public void recognizesReceiverLoadAndRequestErrors() throws Exception {
        for (String type : new String[]{"LOAD_FAILED", "LOAD_CANCELLED", "INVALID_PLAYER_STATE", "INVALID_REQUEST"})
            assertEquals(type, CastBroadcastReceiver.failureCode(new JSONObject().put("type", type)));
    }

    @Test public void readsErrorAndCancelledIdleReasonsButNotInitialIdle() throws Exception {
        assertEquals("IDLE_ERROR", CastBroadcastReceiver.failureCode(new JSONObject(
            "{\"type\":\"MEDIA_STATUS\",\"status\":[{\"playerState\":\"IDLE\",\"idleReason\":\"ERROR\"}]}")));
        assertEquals("IDLE_CANCELLED", CastBroadcastReceiver.failureCode(new JSONObject(
            "{\"type\":\"MEDIA_STATUS\",\"status\":[{\"playerState\":\"IDLE\",\"idleReason\":\"CANCELLED\"}]}")));
        assertNull(CastBroadcastReceiver.failureCode(new JSONObject(
            "{\"type\":\"MEDIA_STATUS\",\"status\":[{\"playerState\":\"IDLE\"}]}")));
    }

    @Test public void ignoresSuccessfulPlaybackStatuses() throws Exception {
        assertNull(CastBroadcastReceiver.failureCode(new JSONObject(
            "{\"type\":\"MEDIA_STATUS\",\"status\":[{\"playerState\":\"PLAYING\"}]}")));
        assertNull(CastBroadcastReceiver.failureCode(new JSONObject().put("type", "PING")));
    }

    @Test public void acceptsStatusWithoutOptionalMediaMetadata() throws Exception {
        assertEquals(0, CastBroadcastReceiver.durationMs(null));
        assertEquals(0, CastBroadcastReceiver.durationMs(new JSONObject()));
        assertEquals(12_500, CastBroadcastReceiver.durationMs(new JSONObject().put("duration", 12.5)));
    }

    @Test public void confirmsCastStreamVolumeFromObservedMediaState() {
        assertTrue(CastBroadcastReceiver.mediaVolumeConfirmed("set", 47, 48, false));
        assertFalse(CastBroadcastReceiver.mediaVolumeConfirmed("set", 47, 50, false));
        assertTrue(CastBroadcastReceiver.mediaVolumeConfirmed("mute", 47, 47, true));
        assertTrue(CastBroadcastReceiver.mediaVolumeConfirmed("unmute", 47, 47, false));
        assertFalse(CastBroadcastReceiver.mediaVolumeConfirmed("unmute", 47, 47, true));
    }
}
