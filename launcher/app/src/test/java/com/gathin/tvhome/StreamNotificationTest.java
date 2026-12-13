package com.gathin.tvhome;

import android.app.Notification;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.util.ReflectionHelpers;
import org.robolectric.util.ReflectionHelpers.ClassParameter;
import static org.junit.Assert.*;

/** The stream notification is a remote (Will: "can we add (some?) vtr controls there? instead of just Stop word"), private on the lock screen. */
@RunWith(RobolectricTestRunner.class) @Config(sdk = 34)
public class StreamNotificationTest {
    private Notification built(StreamService service, String name) {
        ReflectionHelpers.callInstanceMethod(service, "startSession");
        return ReflectionHelpers.callInstanceMethod(service, "notification", ClassParameter.from(String.class, name), ClassParameter.from(String.class, "Streaming to Bedroom TV"));
    }

    @Test public void itIsAMediaRemoteWithBackPlayForwardAndStop() {
        StreamService service = Robolectric.buildService(StreamService.class).create().get();
        Notification n = built(service, "Survivor.S51E12.mkv");
        assertEquals("android.app.Notification$MediaStyle", n.extras.getString(Notification.EXTRA_TEMPLATE));
        assertNotNull("tied to a media session, so the lock screen and the seek bar can use it", n.extras.get(Notification.EXTRA_MEDIA_SESSION));
        assertEquals(4, n.actions.length);
        assertEquals("Back 10 seconds", n.actions[0].title.toString());
        assertEquals("Play", n.actions[1].title.toString());
        assertEquals("Forward 30 seconds", n.actions[2].title.toString());
        assertEquals("Stop", n.actions[3].title.toString());
    }

    @Test public void theFileNameIsNotOnALockScreenThatHidesContent() {
        StreamService service = Robolectric.buildService(StreamService.class).create().get();
        Notification n = built(service, "Survivor.S51E12.mkv");
        assertEquals(Notification.VISIBILITY_PRIVATE, n.visibility);
        assertNotNull(n.publicVersion);
        String shown = String.valueOf(n.publicVersion.extras.getCharSequence(Notification.EXTRA_TITLE)) + n.publicVersion.extras.getCharSequence(Notification.EXTRA_TEXT);
        assertFalse("the public version names no file: " + shown, shown.contains("Survivor"));
        assertEquals("Survivor.S51E12.mkv", n.extras.getCharSequence(Notification.EXTRA_TITLE).toString());
    }
}
