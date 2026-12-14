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
        public void start(StreamBroadcast.Observer observer) { this.observer = observer; starts++; }
        public void control(String action, long positionMs) { controls++; commands.add(action + ":" + positionMs); if (failControl) throw new IllegalStateException("disconnected"); }
        public void stop() { stops++; }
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
}
