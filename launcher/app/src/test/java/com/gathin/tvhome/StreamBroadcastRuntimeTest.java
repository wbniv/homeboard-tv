package com.gathin.tvhome;

import org.junit.Test;
import static org.junit.Assert.*;
import java.io.IOException;
import java.net.InetAddress;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

public class StreamBroadcastRuntimeTest {
    private static final byte[] DATA = "abcdef".getBytes(StandardCharsets.US_ASCII);
    private static final class Source implements StreamFileServer.Source {
        final AtomicInteger closes;
        Source(AtomicInteger closes) { this.closes = closes; }
        public long size() { return DATA.length; }
        public String mime() { return "video/mp4"; }
        public int read(long position, byte[] buffer, int offset, int length) {
            int count = (int) Math.min(length, DATA.length - position);
            if (count <= 0) return -1;
            System.arraycopy(DATA, (int) position, buffer, offset, count); return count;
        }
        public void close() { closes.incrementAndGet(); }
    }
    private static StreamBroadcastRuntime.Target target(String id) throws Exception {
        return new StreamBroadcastRuntime.Target(id, id, id, InetAddress.getByName("127.0.0.1"), 1234, "approval", false);
    }
    private static void await(CountDownLatch latch) throws Exception { assertTrue(latch.await(5, TimeUnit.SECONDS)); }
    private static String read(String url) throws Exception {
        try (java.io.InputStream input = new URL(url).openStream()) {
            return new String(input.readAllBytes(), StandardCharsets.US_ASCII);
        }
    }
    private static void awaitCloses(AtomicInteger closes, int count) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (closes.get() < count && System.nanoTime() < deadline) Thread.sleep(5);
        assertEquals(count, closes.get());
    }

    @Test public void oneSlowSourceDoesNotBlockAnotherAndCancellationClosesOnce() throws Exception {
        AtomicInteger calls = new AtomicInteger(), closes = new AtomicInteger();
        CountDownLatch opening = new CountDownLatch(1), proceed = new CountDownLatch(1), ready = new CountDownLatch(1);
        Map<String, String> urls = new ConcurrentHashMap<>();
        StreamBroadcastRuntime.Sources sources = () -> {
            if (calls.incrementAndGet() == 1) {
                opening.countDown();
                try { if (!proceed.await(5, TimeUnit.SECONDS)) throw new IOException("timed out"); }
                catch (InterruptedException e) { throw new IOException(e); }
            }
            return new Source(closes);
        };
        try (StreamBroadcastRuntime runtime = new StreamBroadcastRuntime(sources, InetAddress.getByName("127.0.0.1"), "video.mp4", System::currentTimeMillis,
            (screen, url, release) -> new StreamBroadcast.Receiver() {
                public void start(StreamBroadcast.Observer observer) { urls.put(screen.id, url); observer.update(StreamBroadcast.State.PLAYING, ""); ready.countDown(); }
                public void control(String action, long position) { }
                public void stop() { release.run(); }
            })) {
            runtime.add(target("slow")); await(opening);
            runtime.add(target("fast")); await(ready);
            assertEquals("abcdef", read(urls.get("fast")));
            runtime.remove("slow"); proceed.countDown();
            awaitCloses(closes, 1);
            assertEquals(StreamBroadcast.State.PLAYING, runtime.statuses().get(0).state);
            assertEquals("abcdef", read(urls.get("fast")));
        } finally { proceed.countDown(); }
        awaitCloses(closes, 2);
    }

    @Test public void removeDuringReceiverStartDefersStopUntilStartReturns() throws Exception {
        AtomicInteger closes = new AtomicInteger(), stops = new AtomicInteger();
        CountDownLatch starting = new CountDownLatch(1), proceed = new CountDownLatch(1), stopped = new CountDownLatch(1);
        try (StreamBroadcastRuntime runtime = new StreamBroadcastRuntime(() -> new Source(closes), InetAddress.getByName("127.0.0.1"), "video", System::currentTimeMillis,
            (screen, url, release) -> new StreamBroadcast.Receiver() {
                public void start(StreamBroadcast.Observer observer) {
                    starting.countDown();
                    try { if (!proceed.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("timed out"); }
                    catch (InterruptedException e) { throw new IllegalStateException(e); }
                    observer.update(StreamBroadcast.State.PLAYING, "");
                }
                public void control(String action, long position) { }
                public void stop() { stops.incrementAndGet(); release.run(); stopped.countDown(); }
            })) {
            runtime.add(target("one")); await(starting);
            runtime.remove("one");
            assertEquals(0, stops.get()); assertEquals(0, closes.get());
            proceed.countDown(); await(stopped);
            assertEquals(1, stops.get()); assertEquals(1, closes.get());
            assertTrue(runtime.statuses().isEmpty());
        } finally { proceed.countDown(); }
        assertEquals(1, closes.get());
    }

    @Test public void receiverFailureAndStaleCallbackDoNotAffectReplacement() throws Exception {
        AtomicInteger closes = new AtomicInteger(), created = new AtomicInteger();
        CountDownLatch firstReady = new CountDownLatch(1), secondReady = new CountDownLatch(1);
        StreamBroadcast.Observer[] old = new StreamBroadcast.Observer[1];
        try (StreamBroadcastRuntime runtime = new StreamBroadcastRuntime(() -> new Source(closes), InetAddress.getByName("127.0.0.1"), "video", System::currentTimeMillis,
            (screen, url, release) -> {
                int generation = created.incrementAndGet();
                return new StreamBroadcast.Receiver() {
                    public void start(StreamBroadcast.Observer observer) {
                        if (generation == 1) { old[0] = observer; observer.update(StreamBroadcast.State.PLAYING, ""); firstReady.countDown(); }
                        else { observer.update(StreamBroadcast.State.PLAYING, ""); secondReady.countDown(); }
                    }
                    public void control(String action, long position) { }
                    public void stop() { release.run(); }
                };
            })) {
            runtime.add(target("same")); await(firstReady);
            runtime.remove("same");
            runtime.add(target("same")); await(secondReady);
            old[0].update(StreamBroadcast.State.FAILED, "old session");
            assertEquals(StreamBroadcast.State.PLAYING, runtime.statuses().get(0).state);
            awaitCloses(closes, 1);
        }
        awaitCloses(closes, 2);
    }

    @Test public void shutdownWaitsForCancelledPreparationAndAsynchronousReceiverCleanup() throws Exception {
        AtomicInteger opens = new AtomicInteger(), closes = new AtomicInteger();
        CountDownLatch opening = new CountDownLatch(1), finishOpen = new CountDownLatch(1);
        CountDownLatch receiverReady = new CountDownLatch(1), stopCalled = new CountDownLatch(1), drained = new CountDownLatch(1);
        Runnable[] finishStop = new Runnable[1];
        StreamBroadcastRuntime runtime = new StreamBroadcastRuntime(() -> {
            if (opens.incrementAndGet() == 1) {
                opening.countDown();
                try { if (!finishOpen.await(5, TimeUnit.SECONDS)) throw new IOException("timed out"); }
                catch (InterruptedException e) { throw new IOException(e); }
            }
            return new Source(closes);
        }, InetAddress.getByName("127.0.0.1"), "video", System::currentTimeMillis,
            (screen, url, release) -> new StreamBroadcast.Receiver() {
                public void start(StreamBroadcast.Observer observer) { receiverReady.countDown(); }
                public void control(String action, long position) { }
                public void stop() { finishStop[0] = release; stopCalled.countDown(); }
            });
        try {
            runtime.add(target("slow")); await(opening);
            runtime.add(target("ready")); await(receiverReady);
            runtime.close(drained::countDown); await(stopCalled);
            assertEquals(1, drained.getCount());
            finishOpen.countDown(); awaitCloses(closes, 1);
            assertEquals(1, drained.getCount());
            finishStop[0].run(); await(drained);
            assertEquals(2, closes.get());
        } finally { finishOpen.countDown(); if (finishStop[0] != null) finishStop[0].run(); runtime.close(); }
    }
}
