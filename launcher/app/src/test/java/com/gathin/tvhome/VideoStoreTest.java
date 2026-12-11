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

    // ---- per-video settings, schema 2 (docs/plans/2026-12-11-video-vlc-parity-extras.md) ----

    @Test public void aVideosPictureAndDelayAreFoundAgainForThatVideoOnly() {
        store.saveSettings("a", new VideoStore.Settings(VideoPicture.RATIO_4_3, 150));
        assertEquals(new VideoStore.Settings(VideoPicture.RATIO_4_3, 150), store.settings("a"));
        assertEquals(VideoStore.Settings.NORMAL, store.settings("b"));
    }
    @Test public void settingsOutliveForgettingThePosition() {
        store.save("a", "A", 200_000, 600_000);
        store.saveSettings("a", new VideoStore.Settings(VideoPicture.FILL, 0));
        store.forget("a");                                    // the video finished
        assertEquals(VideoPicture.FILL, store.settings("a").picture());
    }
    @Test public void normalSettingsRemoveTheRow() {
        store.saveSettings("a", new VideoStore.Settings(VideoPicture.FILL, -50));
        store.saveSettings("a", VideoStore.Settings.NORMAL);
        try (var c = store.getReadableDatabase().rawQuery("SELECT COUNT(*) FROM video_settings", null)) {
            c.moveToFirst();
            assertEquals(0, c.getInt(0));
        }
    }
    @Test public void onlyTheMostRecentSettingsAreKept() {
        for (int i = 0; i < VideoStore.SETTINGS_CAP + 2; i++) store.saveSettings("v" + i, new VideoStore.Settings(VideoPicture.STRETCH, i));
        store.saveSettings("v2", new VideoStore.Settings(VideoPicture.STRETCH, 7));   // touching v2 makes it recent again
        store.saveSettings("new", new VideoStore.Settings(VideoPicture.FILL, 0));      // a new video pushes the oldest out
        assertEquals(VideoStore.Settings.NORMAL, store.settings("v0"));
        assertEquals(VideoStore.Settings.NORMAL, store.settings("v1"));
        assertEquals(VideoStore.Settings.NORMAL, store.settings("v3"));     // the oldest left once v2 moved up
        assertEquals(7, store.settings("v2").audioDelayMs());
        assertEquals(VideoStore.SETTINGS_CAP + 1L, store.settings("v" + (VideoStore.SETTINGS_CAP + 1)).audioDelayMs());
    }
    @Test public void upgradingFromVersionOneKeepsPositionsAndAddsSettings() {
        store.close();
        var app = RuntimeEnvironment.getApplication();
        app.deleteDatabase("videos.db");
        try (var v1 = android.database.sqlite.SQLiteDatabase.openOrCreateDatabase(app.getDatabasePath("videos.db"), null)) {
            v1.execSQL("CREATE TABLE positions(key TEXT PRIMARY KEY, title TEXT NOT NULL, position_ms INTEGER NOT NULL, "
                    + "length_ms INTEGER NOT NULL, updated_at INTEGER NOT NULL)");
            v1.execSQL("INSERT INTO positions VALUES('k', 'K', 125000, 600000, 1)");
            v1.setVersion(1);
        }
        store = new VideoStore(app);
        assertEquals(125_000, store.start("k", 0));
        store.saveSettings("k", new VideoStore.Settings(VideoPicture.ORIGINAL, 0));
        assertEquals(VideoPicture.ORIGINAL, store.settings("k").picture());
    }
}
