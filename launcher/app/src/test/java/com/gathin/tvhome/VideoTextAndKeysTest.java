package com.gathin.tvhome;

import static org.junit.Assert.*;

import android.net.Uri;
import android.view.KeyEvent;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class) @Config(sdk = 34)
public class VideoTextAndKeysTest {
    @Test public void timesUnderAnHourShowMinutesAndSeconds() { assertEquals("12:34", VideoText.time(754_000)); }
    @Test public void timesFromAnHourShowHours() { assertEquals("1:42:10", VideoText.time(6_130_000)); }
    @Test public void zeroAndNegativeTimesAreZero() { assertEquals("0:00", VideoText.time(0)); assertEquals("0:00", VideoText.time(-5)); }
    @Test public void aFilePathIsShownByItsName() {
        assertEquals("Harbour.mkv", VideoText.displayName(RuntimeEnvironment.getApplication(), Uri.parse("file:///sdcard/Movies/Harbour.mkv")));
    }
    @Test public void aUrlIsShownByItsLastSegment() {
        assertEquals("clip.mp4", VideoText.displayName(RuntimeEnvironment.getApplication(), Uri.parse("https://example.org/films/clip.mp4")));
    }
    @Test public void aBareHostIsShownWhole() {
        assertEquals("https://example.org", VideoText.displayName(RuntimeEnvironment.getApplication(), Uri.parse("https://example.org")));
    }

    @Test public void aHeldKeySeeksFartherAndFarther() {
        assertEquals(10_000, VideoKeys.seekStepMs(0));
        assertEquals(10_000, VideoKeys.seekStepMs(4));
        assertEquals(30_000, VideoKeys.seekStepMs(5));
        assertEquals(60_000, VideoKeys.seekStepMs(15));
    }
    @Test public void directionKeysSeekAndOthersDoNot() {
        assertEquals(1, VideoKeys.seekDirection(KeyEvent.KEYCODE_DPAD_RIGHT));
        assertEquals(1, VideoKeys.seekDirection(KeyEvent.KEYCODE_MEDIA_FAST_FORWARD));
        assertEquals(-1, VideoKeys.seekDirection(KeyEvent.KEYCODE_DPAD_LEFT));
        assertEquals(-1, VideoKeys.seekDirection(KeyEvent.KEYCODE_MEDIA_REWIND));
        assertEquals(0, VideoKeys.seekDirection(KeyEvent.KEYCODE_DPAD_UP));
    }
    @Test public void okAndPlayPauseToggle() {
        assertTrue(VideoKeys.toggles(KeyEvent.KEYCODE_DPAD_CENTER));
        assertTrue(VideoKeys.toggles(KeyEvent.KEYCODE_ENTER));
        assertTrue(VideoKeys.toggles(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE));
        assertFalse(VideoKeys.toggles(KeyEvent.KEYCODE_DPAD_LEFT));
    }

    @Test public void theChapterPlayingIsTheLastToStartAtOrBeforeNow() {
        var chapters = java.util.List.of(new VideoPlayback.Chapter(5_000, 0, "a"), new VideoPlayback.Chapter(60_000, 0, "b"), new VideoPlayback.Chapter(120_000, 0, "c"));
        assertEquals(0, VideoText.chapterAt(chapters, 0));        // before the first chapter starts
        assertEquals(0, VideoText.chapterAt(chapters, 59_999));
        assertEquals(1, VideoText.chapterAt(chapters, 60_000));
        assertEquals(2, VideoText.chapterAt(chapters, 9_000_000));
    }
}
