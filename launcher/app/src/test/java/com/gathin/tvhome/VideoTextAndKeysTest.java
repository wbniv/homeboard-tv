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

    @Test public void anAudioTitleTagIsUsedUnlessItOnlyEchoesALocation() {
        assertEquals("Cold Wind", VideoText.audioTitle(" Cold Wind ", "track.mp3"));
        assertEquals("track.mp3", VideoText.audioTitle("fd://57", "track.mp3"));
        assertEquals("track.mp3", VideoText.audioTitle("https://example.org/track.mp3", "track.mp3"));
        assertEquals("track.mp3", VideoText.audioTitle("", "track.mp3"));
        assertEquals("track.mp3", VideoText.audioTitle(null, "track.mp3"));
    }

    @Test public void libvlcCodecDescriptionsBecomeShortNames() {   // descriptions as logged on Cast1
        assertEquals("AAC", VideoText.codecName("MPEG AAC Audio"));
        assertEquals("AC-3", VideoText.codecName("A52 Audio (aka AC3)"));
        assertEquals("FLAC", VideoText.codecName("FLAC (Free Lossless Audio Codec)"));
        assertEquals("MP2", VideoText.codecName("MPEG Audio layer 1/2"));
        assertEquals("MP3", VideoText.codecName("MPEG Audio layer 3"));
        assertEquals("Opus", VideoText.codecName("Opus Audio"));
        assertEquals("DTS", VideoText.codecName("DTS Audio"));
        assertEquals("TrueHD", VideoText.codecName("TrueHD Audio"));
        assertNull(VideoText.codecName(" "));
    }

    @Test public void sampleRatesReadInKilohertz() {
        assertEquals("44.1\u00a0kHz", VideoText.sampleRate(44_100));
        assertEquals("48\u00a0kHz", VideoText.sampleRate(48_000));
        assertEquals("", VideoText.sampleRate(0));
    }

    @Test public void theAudioLineLeavesOutWhatIsUnknown() {
        var context = RuntimeEnvironment.getApplication();
        assertEquals("Track 3 of 12 · AAC · 48\u00a0kHz · 5.1", VideoText.audioLine(context, new VideoPlayback.Meta(null, null, null, "3", "12", "MPEG AAC Audio", 48_000, 6)));
        assertEquals("Track 7 · mono", VideoText.audioLine(context, new VideoPlayback.Meta(null, null, null, "7", null, null, 0, 1)));
        assertEquals("", VideoText.audioLine(context, VideoPlayback.Meta.NONE));
    }

    @Test public void largeCoverArtIsDecodedAtMost512PixelsAcross() {
        assertEquals(1, VideoArt.sampleSize(500, 500));
        assertEquals(2, VideoArt.sampleSize(1000, 800));
        assertEquals(8, VideoArt.sampleSize(3000, 3000));   // 375 px
    }
}
