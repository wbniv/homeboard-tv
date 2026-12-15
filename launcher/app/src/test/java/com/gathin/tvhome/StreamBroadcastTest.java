package com.gathin.tvhome;

import org.junit.Test;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import static org.junit.Assert.*;

public class StreamBroadcastTest {
    private static final class Screen implements StreamBroadcast.Receiver {
        StreamBroadcast.Observer observer;
        int starts, stops, controls;
        boolean failControl;
        final List<String> commands = new ArrayList<>();
        final List<Long> volumeGenerations = new ArrayList<>();
        public void start(StreamBroadcast.Observer observer) { this.observer = observer; starts++; }
        public void control(String action, long positionMs) { controls++; commands.add(action + ":" + positionMs); if (failControl) throw new IllegalStateException("disconnected"); }
        public void stop() { stops++; }
        public void volume(String action, int level, long generation) { volumeGenerations.add(generation); }
        void report(StreamBroadcast.State state) { observer.update(state, ""); }
    }

    @Test public void partialFailureAndRemovalDoNotStopOtherScreens() {
        Screen a = new Screen(), b = new Screen(), c = new Screen();
        try (StreamBroadcast group = new StreamBroadcast()) {
            group.add("a", "TV", a); group.add("b", "Kitchen", b); group.add("c", "Tablet", c);
            a.report(StreamBroadcast.State.PLAYING); b.report(StreamBroadcast.State.PLAYING); c.report(StreamBroadcast.State.BUFFERING);
            b.failControl = true; group.control("pause", 0);
            assertEquals(1, a.controls); assertEquals(1, b.controls); assertEquals(0, c.controls);
            assertEquals(StreamBroadcast.State.PLAYING, group.statuses().get(0).state);
            assertEquals(StreamBroadcast.State.FAILED, group.statuses().get(1).state);
            group.remove("b");
            assertEquals(1, b.stops); assertEquals(0, a.stops); assertEquals(0, c.stops);
            b.report(StreamBroadcast.State.PLAYING); // late callback after removal is ignored
            assertEquals(2, group.statuses().size());
            group.control("seek", 1000); assertEquals(2, a.controls);
        }
        assertEquals(1, a.stops); assertEquals(1, b.stops); assertEquals(1, c.stops);
    }

    @Test public void oldCallbacksCannotChangeAReplacementWithTheSameId() {
        Screen old = new Screen(), replacement = new Screen();
        try (StreamBroadcast group = new StreamBroadcast()) {
            group.add("tv", "TV", old); group.remove("tv"); group.add("tv", "TV", replacement);
            old.report(StreamBroadcast.State.FAILED);
            assertEquals(StreamBroadcast.State.CONNECTING, group.statuses().get(0).state);
            replacement.report(StreamBroadcast.State.PLAYING);
            assertEquals(StreamBroadcast.State.PLAYING, group.statuses().get(0).state);
        }
    }

    @Test public void startFailureReleasesItsResourcesWithoutAffectingOthers() {
        Screen working = new Screen();
        final int[] stopped = {0};
        StreamBroadcast.Receiver failed = new StreamBroadcast.Receiver() {
            public void start(StreamBroadcast.Observer observer) { throw new IllegalStateException("connection failed"); }
            public void control(String action, long positionMs) { fail("failed receiver must not get controls"); }
            public void stop() { stopped[0]++; }
        };
        try (StreamBroadcast group = new StreamBroadcast()) {
            group.add("working", "TV", working); group.add("failed", "Kitchen", failed);
            assertEquals(StreamBroadcast.State.FAILED, group.statuses().get(1).state);
            assertEquals(1, stopped[0]); assertEquals(0, working.stops);
            group.remove("failed"); assertEquals(1, stopped[0]);
        }
        assertEquals(1, working.stops);
    }

    @Test public void startingScreenGetsOnlyNewestSeekAndPlaybackIntentWhenReady() {
        AtomicLong clock = new AtomicLong(100);
        Screen ready = new Screen(), waiting = new Screen();
        try (StreamBroadcast group = new StreamBroadcast(clock::get)) {
            group.add("ready", "Ready", ready); group.add("waiting", "Waiting", waiting);
            ready.report(StreamBroadcast.State.PLAYING);
            group.control("seek", 1_000); group.control("pause", 0);
            group.control("seek", 5_000); group.control("play", 0); group.control("pause", 0);
            StreamBroadcast.Status pending = group.statuses().get(1);
            assertEquals(StreamBroadcast.SeekState.QUEUED, pending.seekState);
            assertEquals(5_000, pending.seekTargetMs);
            assertEquals("pause", pending.queuedPlayback);
            assertTrue(waiting.commands.isEmpty());
            waiting.report(StreamBroadcast.State.BUFFERING);
            assertTrue(waiting.commands.isEmpty());
            waiting.report(StreamBroadcast.State.PLAYING);
            assertEquals(List.of("seek:5000", "pause:0"), waiting.commands);
            assertEquals(StreamBroadcast.SeekState.DISPATCHED, group.statuses().get(1).seekState);
            waiting.report(StreamBroadcast.State.PAUSED);
            assertEquals("no duplicate commands after another status", 2, waiting.commands.size());
            clock.addAndGet(SeekTarget.GIVE_UP_MS);
            assertEquals("dispatch alone never claims arrival", StreamBroadcast.SeekState.UNCONFIRMED, group.statuses().get(1).seekState);
            Screen added = new Screen(); group.add("added", "Added while paused", added);
            added.report(StreamBroadcast.State.PLAYING);
            assertEquals(List.of("pause:0"), added.commands);
        }
    }

    @Test public void expiredSeekIsReportedAndNeverDispatchedWhenScreenEventuallyConnects() {
        AtomicLong clock = new AtomicLong(0);
        Screen waiting = new Screen();
        try (StreamBroadcast group = new StreamBroadcast(clock::get)) {
            group.add("waiting", "Waiting", waiting);
            group.control("seek", 42_000); group.control("pause", 0);
            clock.set(StreamBroadcast.STARTUP_SEEK_TIMEOUT_MS);
            assertEquals(StreamBroadcast.SeekState.EXPIRED, group.statuses().get(0).seekState);
            waiting.report(StreamBroadcast.State.PLAYING);
            assertEquals(List.of("pause:0"), waiting.commands);
            assertEquals(StreamBroadcast.SeekState.EXPIRED, group.statuses().get(0).seekState);
        }
    }

    @Test public void failureIsTerminalAndScreenLimitIsExplicit() {
        Screen failed = new Screen();
        try (StreamBroadcast group = new StreamBroadcast()) {
            group.add("bad", "Bad", failed); failed.report(StreamBroadcast.State.PLAYING); failed.failControl = true;
            group.control("seek", 1_000);
            assertEquals(StreamBroadcast.State.FAILED, group.statuses().get(0).state);
            assertEquals(StreamBroadcast.SeekState.FAILED, group.statuses().get(0).seekState);
            assertEquals(1, failed.stops);
            failed.report(StreamBroadcast.State.PLAYING);
            assertEquals(StreamBroadcast.State.FAILED, group.statuses().get(0).state);
            for (int i = 1; i < StreamBroadcast.MAX_SCREENS; i++) group.add("screen" + i, "Screen", new Screen());
            assertThrows(IllegalStateException.class, () -> group.add("overflow", "Overflow", new Screen()));
            assertEquals(StreamBroadcast.MAX_SCREENS, group.statuses().size());
        }
    }

    @Test public void synchronousStatusCallbackDoesNotResendQueuedCommands() {
        List<String> commands = new ArrayList<>();
        AtomicReference<StreamBroadcast.Observer> callback = new AtomicReference<>();
        StreamBroadcast.Receiver receiver = new StreamBroadcast.Receiver() {
            public void start(StreamBroadcast.Observer value) { callback.set(value); }
            public void control(String action, long value) {
                commands.add(action + ":" + value);
                callback.get().update(StreamBroadcast.State.PLAYING, "");
            }
            public void stop() { }
        };
        try (StreamBroadcast group = new StreamBroadcast()) {
            group.add("tv", "TV", receiver);
            group.control("seek", 3_000); group.control("pause", 0);
            // The test receiver reports readiness through the captured callback.
            callback.get().update(StreamBroadcast.State.PLAYING, "");
            assertEquals(List.of("seek:3000", "pause:0"), commands);
            assertEquals(StreamBroadcast.SeekState.DISPATCHED, group.statuses().get(0).seekState);
        }
    }

    @Test public void joinUsesFreshNamedReferenceAndRetainsPausedIntent() {
        AtomicLong clock = new AtomicLong(100);
        Screen first = new Screen(), added = new Screen(), refused = new Screen();
        try (StreamBroadcast group = new StreamBroadcast(clock::get)) {
            group.add("first", "Kitchen", first); first.report(StreamBroadcast.State.PLAYING);
            assertNull(group.reference());
            first.observer.position(12_000, 90_000);
            assertEquals("Kitchen", group.reference().name);
            group.control("pause", 0); first.report(StreamBroadcast.State.PAUSED);
            group.addAtReference("added", "Bedroom", added);
            assertEquals(12_000, group.statuses().get(1).seekTargetMs);
            added.report(StreamBroadcast.State.PLAYING);
            assertEquals(List.of("seek:12000", "pause:0"), added.commands);
            clock.addAndGet(StreamBroadcast.POSITION_FRESH_MS + 1);
            assertNull(group.reference());
            assertThrows(IllegalStateException.class, () -> group.addAtReference("refused", "Unknown", refused));
            assertEquals(0, refused.starts); assertEquals(2, group.statuses().size());
            first.observer.position(12_200, 90_000);
            assertEquals("first", group.reference().id);
            group.remove("first");
            added.report(StreamBroadcast.State.PAUSED);
            added.observer.seekAccepted(12_000); added.observer.position(12_000, 90_000);
            assertEquals("added", group.reference().id);
        }
    }

    @Test public void seekRequiresAcknowledgementAndLaterObservedArrival() {
        AtomicLong clock = new AtomicLong(0);
        Screen screen = new Screen();
        try (StreamBroadcast group = new StreamBroadcast(clock::get)) {
            group.add("tv", "TV", screen); screen.report(StreamBroadcast.State.PLAYING);
            screen.observer.position(1_000, 90_000);
            group.control("seek", 10_000);
            screen.observer.position(10_000, 90_000);
            assertEquals(StreamBroadcast.SeekState.DISPATCHED, group.statuses().get(0).seekState);
            assertNull("do not use a timeline while a seek is pending", group.reference());
            screen.observer.seekAccepted(9_000); screen.observer.position(10_500, 90_000);
            assertEquals(StreamBroadcast.SeekState.DISPATCHED, group.statuses().get(0).seekState);
            screen.observer.seekAccepted(10_000); screen.observer.position(10_000, 90_000);
            assertEquals(StreamBroadcast.SeekState.DISPATCHED, group.statuses().get(0).seekState);
            screen.observer.position(11_000, 90_000);
            assertEquals(StreamBroadcast.SeekState.ARRIVED, group.statuses().get(0).seekState);
            assertEquals(11_000, group.reference().positionMs);
            screen.report(StreamBroadcast.State.BUFFERING);
            assertNull(group.reference());
            screen.report(StreamBroadcast.State.PLAYING);
            assertNull("a new ready state needs a new observation", group.reference());
        }
    }

    @Test public void screenVolumeIsIndependentAndIgnoresStaleReplies() {
        AtomicLong clock = new AtomicLong(0);
        Screen a = new Screen(), b = new Screen();
        try (StreamBroadcast group = new StreamBroadcast(clock::get)) {
            group.add("a", "Kitchen", a); group.add("b", "Bedroom", b);
            a.report(StreamBroadcast.State.PLAYING); b.report(StreamBroadcast.State.PLAYING);
            a.observer.volume(true, 50, false, 0, false); b.observer.volume(true, 80, false, 0, false);
            group.volume("a", "set", 70);
            assertTrue(group.statuses().get(0).volumePending);
            a.observer.volume(true, 50, false, 0, false);
            assertEquals(50, group.statuses().get(0).volumeLevel);
            a.observer.volume(true, 70, false, a.volumeGenerations.get(0), false);
            assertEquals(70, group.statuses().get(0).volumeLevel);
            assertEquals(80, group.statuses().get(1).volumeLevel);
            group.volume("a", "set", 40); group.volume("a", "mute", 0);
            a.observer.volume(true, 40, false, a.volumeGenerations.get(1), false);
            assertTrue(group.statuses().get(0).volumePending);
            a.observer.volume(true, 0, true, a.volumeGenerations.get(2), false);
            assertTrue(group.statuses().get(0).volumeMuted);
            assertFalse(group.statuses().get(0).volumePending);
            group.volume("a", "unmute", 0);
            clock.addAndGet(60_000);
            assertTrue("elapsed time does not prove a volume command failed", group.statuses().get(0).volumePending);
            assertFalse(group.statuses().get(0).volumeFailed);
            a.observer.volume(true, 70, false, a.volumeGenerations.get(3), false);
            assertFalse("a receiver confirmation resolves the pending command", group.statuses().get(0).volumePending);
            group.volume("a", "set", 60);
            a.observer.volume(false, -1, false, a.volumeGenerations.get(4), true);
            assertTrue(group.statuses().get(0).volumeFailed);
            assertTrue("a command failure keeps the last observed capability for retry", group.statuses().get(0).volumeAvailable);
            b.observer.volume(false, -1, false, 0, false);
            assertFalse(group.statuses().get(1).volumeAvailable);
            assertThrows(IllegalStateException.class, () -> group.volume("b", "mute", 0));
        }
    }

    @Test public void retryKeepsFailedRowWhenReferenceDisappears() {
        AtomicLong clock = new AtomicLong(); Screen playing = new Screen(), failed = new Screen(), retry = new Screen();
        try (StreamBroadcast group = new StreamBroadcast(clock::get)) {
            group.add("playing", "Kitchen", playing); group.add("failed", "Bedroom", failed);
            playing.report(StreamBroadcast.State.PLAYING); playing.observer.position(10_000, 90_000);
            failed.report(StreamBroadcast.State.BUSY);
            assertNotNull(group.reference());
            clock.addAndGet(StreamBroadcast.POSITION_FRESH_MS + 1);
            assertThrows(IllegalStateException.class, () -> group.retry("failed", "Bedroom", retry, true));
            assertEquals(StreamBroadcast.State.BUSY, group.statuses().get(1).state);
            assertEquals(0, retry.starts);
        }
    }

    @Test public void joiningAnExternallyPausedReferenceAlsoPausesTheNewScreen() {
        Screen first = new Screen(), joined = new Screen();
        try (StreamBroadcast group = new StreamBroadcast()) {
            group.add("first", "Kitchen", first); first.report(StreamBroadcast.State.PAUSED);
            first.observer.position(12_000, 90_000);
            group.addAtReference("joined", "Bedroom", joined);
            joined.report(StreamBroadcast.State.PLAYING);
            assertEquals(List.of("seek:12000", "pause:0"), joined.commands);
        }
    }
}
