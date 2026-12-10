package com.gathin.tvhome;

import static org.junit.Assert.*;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class) @Config(sdk = 34)
public class VideoStoreTest {
    private VideoStore store;

    @Before public void open() {
        RuntimeEnvironment.getApplication().deleteDatabase("videos.db");
        store = new VideoStore(RuntimeEnvironment.getApplication());
    }
    @After public void close() { store.close(); }

    @Test public void justStartedPlaysFromTheBeginning() { assertEquals(0, VideoStore.resumePoint(29_999, 600_000)); }
    @Test public void thirtySecondsInResumes() { assertEquals(30_000, VideoStore.resumePoint(30_000, 600_000)); }
    @Test public void finishedPlaysFromTheBeginning() { assertEquals(0, VideoStore.resumePoint(570_000, 600_000)); }   // 95 %
    @Test public void justBeforeFinishedStillResumes() { assertEquals(569_000, VideoStore.resumePoint(569_000, 600_000)); }
    @Test public void anUnknownLengthStillResumes() { assertEquals(90_000, VideoStore.resumePoint(90_000, 0)); }

    @Test public void aSavedPositionIsFoundAgain() {
        store.save("http://example.org/a.mp4", "a.mp4", 120_000, 600_000);
        assertEquals(120_000, store.start("http://example.org/a.mp4", 0));
        assertEquals(120_000, store.start("http://example.org/a.mp4", 601_000));
    }
    @Test public void aFileOfAnotherLengthIsNotTheSameFile() {
        store.save("file:///m/a.mp4", "a.mp4", 120_000, 600_000);
        assertEquals(0, store.start("file:///m/a.mp4", 900_000));
    }
    @Test public void anUnknownFileStartsAtTheBeginning() { assertEquals(0, store.start("file:///nothing.mp4", 0)); }
    @Test public void savingAgainReplacesThePosition() {
        store.save("k", "t", 100_000, 600_000);
        store.save("k", "t", 200_000, 600_000);
        assertEquals(200_000, store.start("k", 0));
    }
    @Test public void forgettingStartsOver() {
        store.save("k", "t", 100_000, 600_000);
        store.forget("k");
        assertEquals(0, store.start("k", 0));
    }
    @Test public void recentsListOnlyResumableVideosNewestFirst() throws InterruptedException {
        store.save("old", "Old", 100_000, 600_000);
        Thread.sleep(5);
        store.save("done", "Done", 590_000, 600_000);   // finished: not offered
        Thread.sleep(5);
        store.save("new", "New", 50_000, 600_000);
        var recents = store.recents(10);
        assertEquals(2, recents.size());
        assertEquals("new", recents.get(0).key());
        assertEquals("old", recents.get(1).key());
    }
}
