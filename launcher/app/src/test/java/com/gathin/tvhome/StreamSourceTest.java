package com.gathin.tvhome;

import static org.junit.Assert.*;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Test;

/** One video for every screen: an MKV is prepared once for all the Cast screens, and a Homeboard TV never waits for it. */
public class StreamSourceTest {
    private static StreamFileServer.Source original() {
        return new StreamFileServer.Source() {
            public long size() { return 9; } public String mime() { return "video/x-matroska"; }
            public int read(long p, byte[] b, int o, int l) { return -1; } public void close() { }
        };
    }
    private static File prepared() throws IOException { File f = File.createTempFile("prepared", ".mp4"); Files.write(f.toPath(), new byte[]{1, 2, 3}); return f; }
    private static byte[] read(StreamFileServer.Source s) throws IOException { byte[] all = new byte[(int) s.size()]; assertEquals(all.length, s.read(0, all, 0, all.length)); return all; }

    @Test public void castScreensShareOnePreparationAndAHomeboardTvDoesNotWait() throws Exception {
        AtomicInteger preparations = new AtomicInteger(); CountDownLatch begun = new CountDownLatch(1), go = new CountDownLatch(1); File[] made = new File[1];
        StreamSource video = new StreamSource("Film.MKV", StreamSourceTest::original, cancelled -> {
            preparations.incrementAndGet(); begun.countDown();
            try { assertTrue(go.await(5, TimeUnit.SECONDS)); } catch (InterruptedException e) { throw new IOException(e); }
            return made[0] = prepared();
        }, "unsupported");
        ExecutorService screens = Executors.newFixedThreadPool(2);
        try {
            Future<StreamFileServer.Source> one = screens.submit(() -> video.open(true, () -> false));
            assertTrue(begun.await(5, TimeUnit.SECONDS));
            Future<StreamFileServer.Source> two = screens.submit(() -> video.open(true, () -> false));
            assertEquals("the TV plays the file as it is", 9, video.open(false, () -> false).size());
            go.countDown();
            StreamFileServer.Source a = one.get(5, TimeUnit.SECONDS), b = two.get(5, TimeUnit.SECONDS);
            assertEquals(1, preparations.get()); assertEquals("Film.mp4", video.servedName(true)); assertEquals("Film.MKV", video.servedName(false));
            a.close(); video.close();
            assertFalse("the prepared file is deleted", made[0].exists());
            assertArrayEquals("a screen still reading keeps its own handle", new byte[]{1, 2, 3}, read(b)); b.close();
        } finally { go.countDown(); screens.shutdownNow(); }
    }
    @Test public void preparationStopsOnlyWhenNoScreenWantsItAnyMore() throws Exception {
        AtomicBoolean firstGone = new AtomicBoolean(), secondGone = new AtomicBoolean(); CountDownLatch begun = new CountDownLatch(1), stopped = new CountDownLatch(1);
        StreamSource video = new StreamSource("film.mkv", StreamSourceTest::original, cancelled -> {
            begun.countDown();
            while (!cancelled.getAsBoolean()) Thread.onSpinWait();
            stopped.countDown(); throw new CancellationException();
        }, "");
        ExecutorService screens = Executors.newFixedThreadPool(2);
        try {
            Future<?> one = screens.submit(() -> video.open(true, firstGone::get)); assertTrue(begun.await(5, TimeUnit.SECONDS));
            screens.submit(() -> video.open(true, secondGone::get));
            java.util.List<?> waiting = org.robolectric.util.ReflectionHelpers.getField(video, "waiting");
            for (long end = System.nanoTime() + 5_000_000_000L; ; Thread.onSpinWait()) { synchronized (waiting) { if (waiting.size() == 2) break; } assertTrue(System.nanoTime() < end); }
            firstGone.set(true); assertFalse("the second still waits for it", stopped.await(100, TimeUnit.MILLISECONDS));
            secondGone.set(true); assertTrue(stopped.await(5, TimeUnit.SECONDS));
            assertThrows(java.util.concurrent.ExecutionException.class, () -> one.get(5, TimeUnit.SECONDS));
        } finally { firstGone.set(true); secondGone.set(true); screens.shutdownNow(); }
    }
    @Test public void aVideoInsideALargerFileIsReadExactly() throws Exception {
        File whole = File.createTempFile("whole", ".apk"); Files.write(whole.toPath(), "HEADvideoTAIL".getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        try (java.nio.channels.FileChannel file = java.nio.channels.FileChannel.open(whole.toPath())) {
            byte[] three = new byte[3]; StringBuilder out = new StringBuilder();
            for (int n; (n = StreamSource.readPart(file, 4, 5, out.length(), three, 0, 3)) > 0; ) out.append(new String(three, 0, n, java.nio.charset.StandardCharsets.US_ASCII));
            assertEquals("video", out.toString());
        } finally { whole.delete(); }
    }
    @Test public void aCastScreenSaysWhatItCannotPlayBeforeAnythingIsSent() throws Exception {
        StreamSource video = new StreamSource("film.avi", StreamSourceTest::original, null, "Choose an MP4");
        assertEquals("Choose an MP4", assertThrows(StreamSource.Unplayable.class, () -> video.open(true, () -> false)).getMessage());
        assertEquals(9, video.open(false, () -> false).size());
        StreamSource mp4 = new StreamSource("film.mp4", StreamSourceTest::original, null, "");
        assertEquals(9, mp4.open(true, () -> false).size()); assertFalse(mp4.needsPreparing(true));
    }
}
