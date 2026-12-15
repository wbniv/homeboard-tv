package com.gathin.tvhome;

import android.content.Intent;
import android.net.Uri;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk = 34)
public class StreamShareIntentTest {
    @Test public void acceptsVideoUriAsSendIntentData() {
        Uri video = Uri.parse("android.resource://net.biohack.homeboard.debug/raw/broadcast_fixture");
        Intent intent = new Intent(Intent.ACTION_SEND).setType("video/mp4").setData(video);

        assertEquals(video, StreamActivity.sharedVideo(intent));
    }

    @Test public void streamExtraTakesPrecedenceOverSendIntentData() {
        Uri data = Uri.parse("android.resource://net.biohack.homeboard.debug/raw/other");
        Uri stream = Uri.parse("content://media/external/video/media/17");
        Intent intent = new Intent(Intent.ACTION_SEND).setData(data).putExtra(Intent.EXTRA_STREAM, stream);

        assertEquals(stream, StreamActivity.sharedVideo(intent));
    }

    @Test public void ignoresDataOnOtherIntentActions() {
        Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse("android.resource://net.biohack.homeboard.debug/raw/broadcast_fixture"));

        assertNull(StreamActivity.sharedVideo(intent));
    }
}
