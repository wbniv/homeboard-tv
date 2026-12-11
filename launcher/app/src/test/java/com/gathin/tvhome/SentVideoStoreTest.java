package com.gathin.tvhome;

import static org.junit.Assert.*;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

/** Sent-video storage: space rule, one file at a time, resumable slices, sweep ages and names (play-from-phone plan, layer 1). */
public class SentVideoStoreTest {
    @Rule public TemporaryFolder temp = new TemporaryFolder();
    private final AtomicLong now = new AtomicLong(1_000_000L);
    /** Bytes the volume holds beyond the reserve before anything is sent; files in the folder use it up, as on a device. */
    private final AtomicLong capacity = new AtomicLong(1000);
    private long allocated;
    private SentVideoStore store;
    private File root;

    @Before public void setUp() throws IOException {
        root = temp.newFolder("sent-videos");
        store = new SentVideoStore(root, now::get, new SentVideoStore.Space() {
            public long allocatable() { return SentVideoStore.RESERVE + capacity.get() - used(root); }
            public void allocate(long bytes) throws IOException { if (bytes > capacity.get() - used(root)) throw new IOException("full"); allocated += bytes; }
        });
    }

    private static long used(File dir) {
        long total = 0; File[] all = dir.listFiles();
        if (all != null) for (File f : all) total += f.isDirectory() ? used(f) : f.length();
        return total;
    }

    private static byte[] bytes(int n) { byte[] b = new byte[n]; for (int i = 0; i < n; i++) b[i] = (byte) (i * 7); return b; }

    private SentVideoStore.Upload put(String id, byte[] all, int from, int to) throws Exception {
        return store.write(id, from, to - 1, all.length, to - from, new ByteArrayInputStream(Arrays.copyOfRange(all, from, to)));
    }

    @Test public void slicesArriveInOrderAndTheFinishedFileMatches() throws Exception {
        byte[] video = bytes(60);
        SentVideoStore.Upload up = store.start("holiday.mp4", 60, 5);
        assertTrue(up.fits); assertFalse(up.complete); assertEquals(0, up.offset); assertEquals(60, allocated);
        assertEquals(25, put(up.id, video, 0, 25).offset);
        SentVideoStore.Upload done = put(up.id, video, 25, 60);
        assertTrue(done.complete);
        File file = store.finished(up.id);
        assertEquals("holiday.mp4", file.getName());
        assertArrayEquals(video, Files.readAllBytes(file.toPath()));
        assertFalse(new File(file.getParentFile(), "holiday.mp4.part").exists());
    }

    @Test public void aWrongStartAnswersTheOffsetTheTvHas() throws Exception {
        byte[] video = bytes(40);
        SentVideoStore.Upload up = store.start("a.mkv", 40, 1);
        put(up.id, video, 0, 10);
        SentVideoStore.Conflict conflict = assertThrows(SentVideoStore.Conflict.class, () -> put(up.id, video, 20, 30));
        assertEquals(10, conflict.offset);
        assertThrows(IllegalArgumentException.class, () -> store.write(up.id, 10, 19, 41, 10, new ByteArrayInputStream(new byte[10])));
        assertThrows(SentVideoStore.Unknown.class, () -> put("not-an-id", video, 10, 20));
    }

    @Test public void aDroppedSliceKeepsWhatArrivedAndTheNextStartResumes() throws Exception {
        byte[] video = bytes(50);
        SentVideoStore.Upload up = store.start("clip.mp4", 50, 9);
        // The connection drops after 7 of 20 bytes.
        assertThrows(IOException.class, () -> store.write(up.id, 0, 19, 50, 20, new ByteArrayInputStream(Arrays.copyOfRange(video, 0, 7))));
        SentVideoStore.Upload again = store.start("clip.mp4", 50, 9);
        assertEquals(up.id, again.id); assertEquals(7, again.offset);
        put(up.id, video, 7, 50);
        assertArrayEquals(video, Files.readAllBytes(store.finished(up.id).toPath()));
    }

    @Test public void tooBigIsRefusedBeforeAnyByteWithTheFigure() throws Exception {
        SentVideoStore.Upload up = store.start("film.mkv", 1001, 1);
        assertFalse(up.fits); assertEquals("", up.id); assertEquals(1000, up.maxBytes);
        assertEquals(0, root.listFiles().length);
    }

    /** Regression: on Cast1 (639 MB allocatable, 2026-12-11) the first 1 GiB reserve refused every upload. */
    @Test public void castOnesFreeSpaceLeavesRoomForAClip() throws Exception {
        SentVideoStore cast1 = new SentVideoStore(root, now::get, new SentVideoStore.Space() {
            public long allocatable() { return 638_783_488L; }
            public void allocate(long bytes) { }
        });
        assertEquals(638_783_488L - 128L * 1024 * 1024, cast1.maxBytes());
        assertTrue(cast1.start("clip.mp4", 300_000_000L, 1).fits);
    }

    @Test public void aSmallerReserveLetsMoreFit() throws Exception {
        SentVideoStore lean = new SentVideoStore(root, now::get, new SentVideoStore.Space() {
            public long allocatable() { return 500; }
            public void allocate(long bytes) { }
        }, 100);
        assertEquals(400, lean.maxBytes());
        assertTrue(lean.start("clip.mp4", 400, 1).fits);
    }

    @Test public void anotherActiveUploadIsBusyButAStaleOneIsReplaced() throws Exception {
        SentVideoStore.Upload first = store.start("one.mp4", 10, 1);
        assertThrows(SentVideoStore.Busy.class, () -> store.start("two.mp4", 10, 1));
        now.addAndGet(SentVideoStore.BUSY);
        SentVideoStore.Upload second = store.start("two.mp4", 10, 1);
        assertTrue(second.fits);
        assertThrows(SentVideoStore.Unknown.class, () -> store.status(first.id));
    }

    @Test public void aNewUploadDeletesThePreviousFinishedFileAndCountsItAsFree() throws Exception {
        SentVideoStore.Upload first = store.start("one.mp4", 600, 1);
        put(first.id, bytes(600), 0, 600);
        SentVideoStore.Upload second = store.start("two.mp4", 700, 1);
        assertTrue("the finished file's 600 bytes count as freeable", second.fits);
        assertThrows(SentVideoStore.Unknown.class, () -> store.finished(first.id));
    }

    @Test public void sendingTheSameFileAgainPlaysTheKeptCopyAtTheSamePath() throws Exception {
        SentVideoStore.Upload first = store.start("same.mp4", 30, 4);
        put(first.id, bytes(30), 0, 30);
        File done = store.finished(first.id);
        SentVideoStore.Upload again = store.start("same.mp4", 30, 4);
        assertTrue(again.complete); assertEquals(first.id, again.id);
        assertEquals(done, store.finished(again.id));
        // A different file with the same name and size (another lastModified) starts over.
        SentVideoStore.Upload other = store.start("same.mp4", 30, 5);
        assertFalse(other.complete); assertEquals(0, other.offset); assertNotEquals(first.id, other.id);
    }

    @Test public void sweepKeepsFinishedFor24HoursAndPartialsFor1HourAndRemovesStrays() throws Exception {
        SentVideoStore.Upload finished = store.start("done.mp4", 10, 1);
        put(finished.id, bytes(10), 0, 10);
        assertTrue(new File(root, "stray.bin").createNewFile());
        assertTrue(new File(root, "no-meta").mkdir());
        assertEquals(2, store.sweep());
        now.addAndGet(SentVideoStore.KEEP_FINISHED - 1);
        assertEquals(0, store.sweep());
        now.addAndGet(1);
        assertEquals(1, store.sweep());
        assertEquals(0, root.listFiles().length);

        SentVideoStore.Upload partial = store.start("part.mp4", 10, 1);
        put(partial.id, bytes(10), 0, 4);
        now.addAndGet(SentVideoStore.KEEP_PARTIAL - 1);
        assertEquals(0, store.sweep());
        now.addAndGet(1);
        assertEquals(1, store.sweep());
    }

    @Test public void cancelDeletesThePartial() throws Exception {
        SentVideoStore.Upload up = store.start("c.mp4", 10, 1);
        put(up.id, bytes(10), 0, 3);
        store.cancel(up.id);
        assertEquals(0, root.listFiles().length);
    }

    @Test public void namesAreSafeAndKeysStable() {
        assertEquals("holiday.mp4", SentVideoStore.safeName("../../holiday.mp4"));
        assertEquals("evil.mp4", SentVideoStore.safeName("C:\\x\\evil.mp4"));
        assertEquals("ab.mp4", SentVideoStore.safeName("a\u0000b.mp4"));
        assertEquals("hidden", SentVideoStore.safeName("..hidden"));
        assertEquals("video", SentVideoStore.safeName(""));
        assertEquals("video-meta.json", SentVideoStore.safeName("meta.json"));
        String longName = "x".repeat(200) + ".mkv";
        String safe = SentVideoStore.safeName(longName);
        assertEquals(SentVideoStore.NAME_LIMIT, safe.length()); assertTrue(safe.endsWith(".mkv"));
        assertEquals(SentVideoStore.key("a.mp4", 5), SentVideoStore.key("a.mp4", 5));
        assertNotEquals(SentVideoStore.key("a.mp4", 5), SentVideoStore.key("a.mp4", 6));
        assertEquals(16, SentVideoStore.key("a.mp4", 5).length());
    }
}
