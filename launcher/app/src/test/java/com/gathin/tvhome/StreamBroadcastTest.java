package com.gathin.tvhome;

import org.junit.Test;
import static org.junit.Assert.*;

public class StreamBroadcastTest {
    private static final class Screen implements StreamBroadcast.Receiver {
        StreamBroadcast.Observer observer;
        int starts, stops, controls;
        boolean failControl;
        public void start(StreamBroadcast.Observer observer) { this.observer = observer; starts++; }
        public void control(String action, long positionMs) { controls++; if (failControl) throw new IllegalStateException("disconnected"); }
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
}
