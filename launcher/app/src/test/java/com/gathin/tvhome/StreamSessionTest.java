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

public class StreamSessionTest {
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
    private static StreamSession.Target target(String id) throws Exception {
        return new StreamSession.Target(id, id, id, InetAddress.getByName("127.0.0.1"), 1234, "approval", false);
    }
    private static StreamSource video(String name, StreamSource.Opener file) { return new StreamSource(name, file, null, ""); }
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
        StreamSource.Opener sources = () -> {
            if (calls.incrementAndGet() == 1) {
                opening.countDown();
                try { if (!proceed.await(5, TimeUnit.SECONDS)) throw new IOException("timed out"); }
                catch (InterruptedException e) { throw new IOException(e); }
            }
            return new Source(closes);
        };
        try (StreamSession runtime = new StreamSession(video("video.mp4", sources), InetAddress.getByName("127.0.0.1"), System::currentTimeMillis,
            (screen, url, release) -> new StreamScreens.Receiver() {
                public void start(StreamScreens.Observer observer) { urls.put(screen.id, url); observer.update(StreamScreens.State.PLAYING, ""); ready.countDown(); }
                public void control(String action, long position) { }
                public void stop() { release.run(); }
            })) {
            runtime.add(target("slow")); await(opening);
            runtime.add(target("fast")); await(ready);
            assertEquals("abcdef", read(urls.get("fast")));
            runtime.remove("slow"); proceed.countDown();
            awaitCloses(closes, 1);
            assertEquals(StreamScreens.State.PLAYING, runtime.statuses().get(0).state);
            assertEquals("abcdef", read(urls.get("fast")));
        } finally { proceed.countDown(); }
        awaitCloses(closes, 2);
    }

    @Test public void removeDuringReceiverStartDefersStopUntilStartReturns() throws Exception {
        AtomicInteger closes = new AtomicInteger(), stops = new AtomicInteger();
        CountDownLatch starting = new CountDownLatch(1), proceed = new CountDownLatch(1), stopped = new CountDownLatch(1);
        try (StreamSession runtime = new StreamSession(video("video", () -> new Source(closes)), InetAddress.getByName("127.0.0.1"), System::currentTimeMillis,
            (screen, url, release) -> new StreamScreens.Receiver() {
                public void start(StreamScreens.Observer observer) {
                    starting.countDown();
                    try { if (!proceed.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("timed out"); }
                    catch (InterruptedException e) { throw new IllegalStateException(e); }
                    observer.update(StreamScreens.State.PLAYING, "");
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
        StreamScreens.Observer[] old = new StreamScreens.Observer[1];
        try (StreamSession runtime = new StreamSession(video("video", () -> new Source(closes)), InetAddress.getByName("127.0.0.1"), System::currentTimeMillis,
            (screen, url, release) -> {
                int generation = created.incrementAndGet();
                return new StreamScreens.Receiver() {
                    public void start(StreamScreens.Observer observer) {
                        if (generation == 1) { old[0] = observer; observer.update(StreamScreens.State.PLAYING, ""); firstReady.countDown(); }
                        else { observer.update(StreamScreens.State.PLAYING, ""); secondReady.countDown(); }
                    }
                    public void control(String action, long position) { }
                    public void stop() { release.run(); }
                };
            })) {
            runtime.add(target("same")); await(firstReady);
            runtime.remove("same");
            runtime.add(target("same")); await(secondReady);
            old[0].update(StreamScreens.State.FAILED, "old session");
            assertEquals(StreamScreens.State.PLAYING, runtime.statuses().get(0).state);
            awaitCloses(closes, 1);
        }
        awaitCloses(closes, 2);
    }

    @Test public void shutdownWaitsForCancelledPreparationAndAsynchronousReceiverCleanup() throws Exception {
        AtomicInteger opens = new AtomicInteger(), closes = new AtomicInteger();
        CountDownLatch opening = new CountDownLatch(1), finishOpen = new CountDownLatch(1);
        CountDownLatch receiverReady = new CountDownLatch(1), stopCalled = new CountDownLatch(1), drained = new CountDownLatch(1);
        Runnable[] finishStop = new Runnable[1];
        StreamSession runtime = new StreamSession(video("video", () -> {
            if (opens.incrementAndGet() == 1) {
                opening.countDown();
                try { if (!finishOpen.await(5, TimeUnit.SECONDS)) throw new IOException("timed out"); }
                catch (InterruptedException e) { throw new IOException(e); }
            }
            return new Source(closes);
        }), InetAddress.getByName("127.0.0.1"), System::currentTimeMillis,
            (screen, url, release) -> new StreamScreens.Receiver() {
                public void start(StreamScreens.Observer observer) { receiverReady.countDown(); }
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

    private static class Playing implements StreamScreens.Receiver {
        final StreamSession.Target target; final String url; final Runnable release; final java.util.List<String> did = new java.util.concurrent.CopyOnWriteArrayList<>(); volatile StreamScreens.Observer observer;
        Playing(StreamSession.Target target, String url, Runnable release) { this.target = target; this.url = url; this.release = release; }
        public void start(StreamScreens.Observer o) { observer = o; o.update(StreamScreens.State.PLAYING, ""); o.position(5_000, 60_000); }
        public void control(String action, long position) { did.add(action); }
        public String playback() { return "playing-" + target.id; }
        public void leave() { did.add("leave"); release.run(); }
        public void stop() { did.add("stop"); release.run(); }
    }
    private static void until(java.util.function.BooleanSupplier met) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (!met.getAsBoolean()) { assertTrue("in time", System.nanoTime() < deadline); Thread.sleep(5); }
    }
    @Test public void theNextVideoPlaysOnEveryScreenInTheSamePlaceWithoutStoppingThem() throws Exception {
        AtomicInteger closes = new AtomicInteger(); Map<String, Playing> first = new ConcurrentHashMap<>(), second = new ConcurrentHashMap<>();
        try (StreamSession session = new StreamSession(video("one.mp4", () -> new Source(closes)), InetAddress.getByName("127.0.0.1"), System::currentTimeMillis, (t, url, release) -> {
            Playing p = new Playing(t, url, release); (url.endsWith("one.mp4") ? first : second).put(t.id, p); return p;
        })) {
            session.add(target("a")); session.add(target("b")); until(() -> first.size() == 2 && session.reference() != null);
            session.control("pause", 0);
            session.play(video("two.mp4", () -> new Source(closes))); until(() -> second.size() == 2 && session.statuses().stream().allMatch(s -> s.state == StreamScreens.State.PLAYING));
            assertEquals("a,b", session.statuses().stream().map(s -> s.id).collect(java.util.stream.Collectors.joining(",")));
            for (String id : new String[]{"a", "b"}) {
                assertEquals(java.util.List.of("pause", "leave"), first.get(id).did);
                assertEquals("it may replace what we were playing there", "playing-" + id, second.get(id).target.replaces);
                assertEquals("the old pause is not carried over", java.util.List.of(), second.get(id).did);
            }
            assertEquals("abcdef", read(second.get("a").url)); until(() -> session.bytesSent() == 6);
            assertEquals("two.mp4", session.name());
            awaitCloses(closes, 2);
        }
        awaitCloses(closes, 4);
    }
    @Test public void retryUsesTheScreenAsItWasAddedAndReplaceSaysSo() throws Exception {
        java.util.List<StreamSession.Target> tried = new java.util.concurrent.CopyOnWriteArrayList<>(); Map<Integer, Playing> made = new ConcurrentHashMap<>();
        try (StreamSession session = new StreamSession(video("one.mp4", () -> new Source(new AtomicInteger())), InetAddress.getByName("127.0.0.1"), System::currentTimeMillis, (t, url, release) -> {
            Playing p = new Playing(t, url, release); made.put(tried.size(), p); tried.add(t); return p;
        })) {
            session.add(target("a")); until(() -> made.size() == 1 && made.get(0).observer != null);
            made.get(0).observer.update(StreamScreens.State.BUSY, ""); assertTrue(session.allOver());
            session.retry("a", true, false); until(() -> tried.size() == 2);
            assertFalse(tried.get(0).replaceApproved); assertTrue(tried.get(1).replaceApproved); assertEquals(1, session.statuses().size());
        }
    }

    /** A session of pretend screens, each remembered by the order it was made in. */
    private static final class Made { final java.util.List<Playing> all = new java.util.concurrent.CopyOnWriteArrayList<>(); volatile boolean hold;
        StreamSession session() throws Exception { return session(ScreenSound.inMemory()); }
        StreamSession session(ScreenSound sound) throws Exception {
            return new StreamSession(video("one.mp4", () -> new Source(new AtomicInteger())), InetAddress.getByName("127.0.0.1"), System::currentTimeMillis, (t, url, release) -> {
                Playing p = new Playing(t, url, release) { @Override public void start(StreamScreens.Observer o) { if (hold) observer = o; else super.start(o); } }; all.add(p); return p;
            }, sound);
        }
        Playing last() { return all.get(all.size() - 1); }
        void count(int n) throws Exception { until(() -> all.size() == n && last().observer != null); }
    }
    private static String ids(StreamSession session) { return session.statuses().stream().map(s -> s.id).collect(java.util.stream.Collectors.joining(",")); }

    @Test public void theFirstScreenStartsWithSoundAndAnAddedOneJoinsWithout() throws Exception {
        Made made = new Made();
        try (StreamSession session = made.session()) {
            session.add(target("a")); made.count(1); assertNull(made.last().target.joining); until(() -> session.reference() != null);
            session.join(target("b"), true); made.count(2);
            StreamSession.Joining how = made.last().target.joining; assertTrue(how.muted()); assertTrue(how.positionMs() >= 5_000 + StreamScreens.JOIN_LEAD_MS);
            assertEquals(java.util.List.of(), made.all.get(0).did);
            made.last().observer.update(StreamScreens.State.FAILED, ""); session.retry("b", false, false); made.count(3); assertTrue("tried again, still muted", made.last().target.joining.muted());
            made.last().observer.update(StreamScreens.State.CANNOT_MUTE, ""); session.retry("b", false, true); made.count(4); assertFalse("Play with sound", made.last().target.joining.muted());
        }
    }
    @Test public void aChangeLetsTheOldScreenGoOnlyWhenTheNewOnePlays() throws Exception {
        Made made = new Made();
        try (StreamSession session = made.session()) {
            session.add(target("a")); made.count(1); until(() -> session.reference() != null);
            made.hold = true; session.change("a", target("b")); made.count(2);
            assertFalse("with sound", made.last().target.joining.muted()); session.settleChange();
            assertEquals("the old one plays on", "a,b", ids(session)); assertEquals(java.util.List.of(), made.all.get(0).did); assertTrue(session.changing());
            made.last().observer.update(StreamScreens.State.PLAYING, ""); session.settleChange();
            assertEquals("b", ids(session)); assertEquals(java.util.List.of("stop"), made.all.get(0).did); assertFalse(session.changing());
            assertFalse("a change is not a removal", session.putBack());
        }
    }
    @Test public void aChangeThatFailsLosesNothing() throws Exception {
        Made made = new Made();
        try (StreamSession session = made.session()) {
            session.add(target("a")); made.count(1); made.hold = true; session.change("a", target("b")); made.count(2);
            made.last().observer.update(StreamScreens.State.FAILED, ""); session.settleChange(); assertEquals("a,b", ids(session)); assertEquals(java.util.List.of(), made.all.get(0).did);
            session.retry("b", false, false); made.count(3); made.last().observer.update(StreamScreens.State.PLAYING, ""); session.settleChange(); assertEquals("a retry completes it", "b", ids(session));
        }
    }
    @Test public void aRemovedScreenComesBackWithTheSoundItHad() throws Exception {
        for (boolean silent : new boolean[]{false, true}) {
            Made made = new Made();
            try (StreamSession session = made.session()) {
                session.add(target("a")); session.add(target("b")); made.count(2); Playing b = made.all.get(0).target.id.equals("b") ? made.all.get(0) : made.all.get(1);
                b.observer.volume(true, 40, silent, 0, false); session.remove("b"); assertEquals("a", ids(session));
                assertTrue(session.putBack()); made.count(3); assertEquals(silent, made.last().target.joining.muted()); assertEquals("a,b", ids(session)); assertFalse("once", session.putBack());
            }
        }
    }
    @Test public void aVideoThatStoppedPartWayStartsThereWithSoundAndSoDoesTheNextOne() throws Exception {
        Made made = new Made();
        try (StreamSession session = made.session()) {
            session.startAt(5_147_000); session.add(target("a")); made.count(1);
            StreamSession.Joining first = made.last().target.joining;
            assertEquals(5_147_000, first.positionMs()); assertFalse("with sound", first.muted()); assertFalse("and playing", first.paused());
            until(() -> session.reference() != null); session.join(target("b"), true); made.count(2); made.last().observer.volume(true, 0, true, 0, false);
            session.play(video("two.mp4", () -> new Source(new AtomicInteger())), 600_000); made.count(4);
            for (Playing p : made.all.subList(2, 4)) {
                assertEquals("the next video where it stopped, on " + p.target.id, 600_000, p.target.joining.positionMs());
                assertEquals("the muted screen stays silent", p.target.id.equals("b"), p.target.joining.muted());
            }
            session.play(video("three.mp4", () -> new Source(new AtomicInteger()))); made.count(6);
            for (Playing p : made.all.subList(4, 6)) if (p.target.id.equals("a")) assertNull("a video never streamed starts plainly", p.target.joining); else assertEquals(0, p.target.joining.positionMs());
        }
    }
    @Test public void theNextVideoStaysSilentOnAScreenThatIsMuted() throws Exception {
        Made made = new Made();
        try (StreamSession session = made.session()) {
            session.add(target("a")); made.count(1); until(() -> session.reference() != null); session.join(target("b"), true); made.count(2); made.last().observer.volume(true, 0, true, 0, false);
            session.play(video("two.mp4", () -> new Source(new AtomicInteger()))); made.count(4);
            for (Playing p : made.all.subList(2, 4)) if (p.target.id.equals("a")) assertNull(p.target.joining); else { assertTrue(p.target.joining.muted()); assertEquals(0, p.target.joining.positionMs()); }
        }
    }

    // ---- docs/plans/2026-12-19-stream-volume-checks.md: the kitchen turned down to 7 % played the next video at 100 % ----

    @Test public void theNextStreamStartsAScreenAtTheVolumeItWasLeftAt() throws Exception {
        ScreenSound sound = ScreenSound.inMemory();
        Made first = new Made();
        try (StreamSession session = first.session(sound)) {
            session.add(target("kitchen")); first.count(1); assertNull("never changed: a plain start", first.last().target.joining);
            first.last().observer.volume(true, 100, false, 0, false, true); first.last().observer.volume(true, 7, false, 0, false, true);
        }
        Made next = new Made();
        try (StreamSession session = next.session(sound)) {
            session.add(target("kitchen")); next.count(1);
            StreamSession.Joining how = next.last().target.joining;
            assertEquals(7, how.level()); assertFalse(how.muted()); assertEquals("still from the beginning", 0, how.positionMs());
        }
    }
    @Test public void theNextVideoKeepsTheVolumeOfAScreenWhoseVideoEnded() throws Exception {
        Made made = new Made();
        try (StreamSession session = made.session()) {
            session.add(target("a")); made.count(1); Playing a = made.last();
            a.observer.volume(true, 100, false, 0, false, true); a.observer.volume(true, 40, true, 0, false, true);
            a.observer.update(StreamScreens.State.ENDED, "");
            session.play(video("two.mp4", () -> new Source(new AtomicInteger()))); made.count(2);
            assertEquals(40, made.last().target.joining.level()); assertTrue("and still muted", made.last().target.joining.muted());
        }
    }
    @Test public void aScreenThatJoinedMutedIsNotRememberedMuted() throws Exception {
        ScreenSound sound = ScreenSound.inMemory(); sound.put("b", new ScreenSound.Level(30, false));
        Made made = new Made();
        try (StreamSession session = made.session(sound)) {
            session.add(target("a")); made.count(1); until(() -> session.reference() != null);
            session.join(target("b"), true); made.count(2); Playing b = made.last();
            assertTrue(b.target.joining.muted()); assertEquals("Unmute gives the level it was left at", 30, b.target.joining.level());
            b.observer.volume(true, 30, true, 0, false, true); b.observer.volume(true, 30, true, 0, false, true);
            assertFalse("our mute is not the user's", sound.get("b").muted);
            b.observer.volume(true, 45, false, 0, false, true);
            assertEquals(45, sound.get("b").level); assertFalse(sound.get("b").muted);
        }
    }
    /** Pairing lets one TV play through Cast one day and in Homeboard the next (docs/plans/2026-12-19-prefer-homeboard-pairing.md). */
    @Test public void aTvTurnedDownThroughCastStaysDownInHomeboardAndTheOtherWayRound() throws Exception {
        ScreenSound sound = ScreenSound.inMemory();
        Made first = new Made();
        try (StreamSession session = first.session(sound)) {
            session.add(target("cast:pr")); first.count(1);
            first.last().observer.volume(true, 100, false, 0, false, true); first.last().observer.volume(true, 30, false, 0, false, true);
        }
        sound.same("cast:pr", "homeboard:c2");   // the TV was paired, and is connected at the same address
        Made next = new Made();
        try (StreamSession session = next.session(sound)) {
            session.add(target("homeboard:c2")); next.count(1);
            assertNotNull("not its own level", next.last().target.joining); assertEquals(30, next.last().target.joining.level());
            next.last().observer.volume(true, 30, false, 0, false, true); next.last().observer.volume(true, 15, false, 0, false, true);
        }
        Made back = new Made();
        try (StreamSession session = back.session(sound)) {   // Homeboard is not open there now: through Cast again
            session.add(target("cast:pr")); back.count(1); assertEquals(15, back.last().target.joining.level());
        }
    }
}
