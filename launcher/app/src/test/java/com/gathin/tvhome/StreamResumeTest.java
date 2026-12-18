package com.gathin.tvhome;

import android.content.Context;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

/** Where each video stopped is kept on the phone while it plays (Will, 2026-12-18: "i want to resume playback when i reconnect/return and play the same video"). */
@RunWith(RobolectricTestRunner.class) @Config(sdk = 34)
public class StreamResumeTest {
    private static final long HOUR = 3_600_000, LENGTH = 2 * HOUR;
    private static final String SHOW = StreamResume.key("Survivor.S51E13.mkv", 1_400_000_000L);
    private final Context phone = RuntimeEnvironment.getApplication();
    private long wall = 1_000_000;
    private StreamResume resume;
    @Before public void open() { resume = new StreamResume(phone, () -> wall); }
    /** What the app finds after it was closed with no warning: only what is on the phone. */
    private long afterRestart(String key) { return new StreamResume(phone, () -> wall).at(key); }

    @Test public void aVideoNeverStreamedStartsAtTheBeginning() {
        assertEquals(0, resume.at(SHOW)); assertEquals(0, resume.at(""));
    }
    @Test public void thePlaceIsOnThePhoneWhileTheVideoPlaysAndNotOnlyAtAStop() {
        resume.note(SHOW, HOUR, LENGTH, false);
        assertEquals("the app was closed with no warning", HOUR, afterRestart(SHOW));
        wall += 1_000; resume.note(SHOW, HOUR + 1_000, LENGTH, false);
        assertEquals("not written every second", HOUR, afterRestart(SHOW));
        wall += StreamResume.EVERY_MS; resume.note(SHOW, HOUR + 6_000, LENGTH, false);
        assertEquals(HOUR + 6_000, afterRestart(SHOW));
    }
    @Test public void aStopWritesThePlaceAtOnce() {
        resume.note(SHOW, HOUR, LENGTH, false); wall += 1_000;
        resume.note(SHOW, HOUR + 1_000, LENGTH, true);
        assertEquals(HOUR + 1_000, afterRestart(SHOW));
    }
    @Test public void aPausedVideoKeepsThePlaceItPausedAt() {
        resume.note(SHOW, HOUR, LENGTH, false); wall += 2_000;
        resume.note(SHOW, HOUR + 2_000, LENGTH, false);   // paused here, two seconds after the last write
        wall += StreamResume.EVERY_MS; resume.note(SHOW, HOUR + 2_000, LENGTH, false);
        assertEquals(HOUR + 2_000, afterRestart(SHOW));
    }
    @Test public void aVideoWatchedToTheEndOrBarelyBegunStartsOver() {
        resume.note(SHOW, HOUR, LENGTH, true); wall += 10_000;
        resume.note(SHOW, LENGTH - StreamResume.END_MS + 1, LENGTH, false);
        assertEquals("the last minute: it was watched", 0, afterRestart(SHOW));
        resume.note(SHOW, HOUR, LENGTH, true); wall += 10_000;
        resume.note(SHOW, StreamResume.START_MS - 1, LENGTH, false);
        assertEquals("gone back to the first half minute", 0, afterRestart(SHOW));
        resume.note(SHOW, HOUR, 0, true); resume.note(SHOW, -1, LENGTH, true);
        assertEquals("no length or no position: nothing is known", 0, afterRestart(SHOW));
    }
    @Test public void startingOverForgetsThePlace() {
        resume.note(SHOW, HOUR, LENGTH, true); resume.forget(SHOW);
        assertEquals(0, afterRestart(SHOW));
        resume.note(SHOW, HOUR, LENGTH, true);
        assertEquals("the same place again is written again", HOUR, afterRestart(SHOW));
    }
    @Test public void aVideoIsKnownByItsNameAndSize() {
        resume.note(SHOW, HOUR, LENGTH, true);
        assertEquals("another file with that name", 0, resume.at(StreamResume.key("Survivor.S51E13.mkv", 900_000_000L)));
        assertEquals("another video of that size", 0, resume.at(StreamResume.key("Survivor.S51E12.mkv", 1_400_000_000L)));
        assertEquals("a video with no name is not remembered", "", StreamResume.key("", 5));
    }
    @Test public void onlyTheVideosStoppedMostRecentlyAreKept() {
        for (int i = 0; i <= StreamResume.MAX_VIDEOS; i++) { wall += 60_000; resume.note(StreamResume.key("video " + i, 1), HOUR, LENGTH, true); }
        assertEquals("the oldest gave way", 0, resume.at(StreamResume.key("video 0", 1)));
        assertEquals(HOUR, resume.at(StreamResume.key("video 1", 1)));
        assertEquals(HOUR, resume.at(StreamResume.key("video " + StreamResume.MAX_VIDEOS, 1)));
        assertEquals(StreamResume.MAX_VIDEOS, phone.getSharedPreferences("stream_resume", Context.MODE_PRIVATE).getAll().size());
    }
}
