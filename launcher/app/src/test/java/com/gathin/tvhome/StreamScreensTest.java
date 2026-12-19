package com.gathin.tvhome;

import org.junit.Test;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import static org.junit.Assert.*;

public class StreamScreensTest {
    private static final class Screen implements StreamScreens.Receiver {
        StreamScreens.Observer observer;
        int starts, stops, controls;
        boolean failControl;
        final List<String> commands = new ArrayList<>();
        final List<Long> volumeGenerations = new ArrayList<>();
        public void start(StreamScreens.Observer observer) { this.observer = observer; starts++; }
        public void control(String action, long positionMs) { controls++; commands.add(action + ":" + positionMs); if (failControl) throw new IllegalStateException("disconnected"); }
        public void stop() { stops++; }
        public void volume(String action, int level, long generation) { volumeGenerations.add(generation); }
        void report(StreamScreens.State state) { observer.update(state, ""); }
    }

    @Test public void partialFailureAndRemovalDoNotStopOtherScreens() {
        Screen a = new Screen(), b = new Screen(), c = new Screen();
        try (StreamScreens group = new StreamScreens()) {
            group.add("a", "TV", a); group.add("b", "Kitchen", b); group.add("c", "Tablet", c);
            a.report(StreamScreens.State.PLAYING); b.report(StreamScreens.State.PLAYING); c.report(StreamScreens.State.BUFFERING);
            b.failControl = true; group.control("pause", 0);
            assertEquals(1, a.controls); assertEquals(1, b.controls); assertEquals(0, c.controls);
            assertEquals(StreamScreens.State.PLAYING, group.statuses().get(0).state);
            assertEquals(StreamScreens.State.FAILED, group.statuses().get(1).state);
            group.remove("b");
            assertEquals(1, b.stops); assertEquals(0, a.stops); assertEquals(0, c.stops);
            b.report(StreamScreens.State.PLAYING); // late callback after removal is ignored
            assertEquals(2, group.statuses().size());
            group.control("seek", 1000); assertEquals(2, a.controls);
        }
        assertEquals(1, a.stops); assertEquals(1, b.stops); assertEquals(1, c.stops);
    }

    @Test public void oldCallbacksCannotChangeAReplacementWithTheSameId() {
        Screen old = new Screen(), replacement = new Screen();
        try (StreamScreens group = new StreamScreens()) {
            group.add("tv", "TV", old); group.remove("tv"); group.add("tv", "TV", replacement);
            old.report(StreamScreens.State.FAILED);
            assertEquals(StreamScreens.State.CONNECTING, group.statuses().get(0).state);
            replacement.report(StreamScreens.State.PLAYING);
            assertEquals(StreamScreens.State.PLAYING, group.statuses().get(0).state);
        }
    }

    @Test public void startFailureReleasesItsResourcesWithoutAffectingOthers() {
        Screen working = new Screen();
        final int[] stopped = {0};
        StreamScreens.Receiver failed = new StreamScreens.Receiver() {
            public void start(StreamScreens.Observer observer) { throw new IllegalStateException("connection failed"); }
            public void control(String action, long positionMs) { fail("failed receiver must not get controls"); }
            public void stop() { stopped[0]++; }
        };
        try (StreamScreens group = new StreamScreens()) {
            group.add("working", "TV", working); group.add("failed", "Kitchen", failed);
            assertEquals(StreamScreens.State.FAILED, group.statuses().get(1).state);
            assertEquals(1, stopped[0]); assertEquals(0, working.stops);
            group.remove("failed"); assertEquals(1, stopped[0]);
        }
        assertEquals(1, working.stops);
    }

    @Test public void startingScreenGetsOnlyNewestSeekAndPlaybackIntentWhenReady() {
        AtomicLong clock = new AtomicLong(100);
        Screen ready = new Screen(), waiting = new Screen();
        try (StreamScreens group = new StreamScreens(clock::get)) {
            group.add("ready", "Ready", ready); group.add("waiting", "Waiting", waiting);
            ready.report(StreamScreens.State.PLAYING);
            group.control("seek", 1_000); group.control("pause", 0);
            group.control("seek", 5_000); group.control("play", 0); group.control("pause", 0);
            StreamScreens.Status pending = group.statuses().get(1);
            assertEquals(StreamScreens.SeekState.QUEUED, pending.seekState);
            assertEquals(5_000, pending.seekTargetMs);
            assertEquals("pause", pending.queuedPlayback);
            assertTrue(waiting.commands.isEmpty());
            waiting.report(StreamScreens.State.BUFFERING);
            assertTrue(waiting.commands.isEmpty());
            waiting.report(StreamScreens.State.PLAYING);
            assertEquals(List.of("seek:5000", "pause:0"), waiting.commands);
            assertEquals(StreamScreens.SeekState.DISPATCHED, group.statuses().get(1).seekState);
            waiting.report(StreamScreens.State.PAUSED);
            assertEquals("no duplicate commands after another status", 2, waiting.commands.size());
            clock.addAndGet(SeekTarget.GIVE_UP_MS);
            assertEquals("dispatch alone never claims arrival", StreamScreens.SeekState.UNCONFIRMED, group.statuses().get(1).seekState);
            Screen added = new Screen(); group.add("added", "Added while paused", added);
            added.report(StreamScreens.State.PLAYING);
            assertEquals(List.of("pause:0"), added.commands);
        }
    }

    @Test public void expiredSeekIsReportedAndNeverDispatchedWhenScreenEventuallyConnects() {
        AtomicLong clock = new AtomicLong(0);
        Screen waiting = new Screen();
        try (StreamScreens group = new StreamScreens(clock::get)) {
            group.add("waiting", "Waiting", waiting);
            group.control("seek", 42_000); group.control("pause", 0);
            clock.set(StreamScreens.STARTUP_SEEK_TIMEOUT_MS);
            assertEquals(StreamScreens.SeekState.EXPIRED, group.statuses().get(0).seekState);
            waiting.report(StreamScreens.State.PLAYING);
            assertEquals(List.of("pause:0"), waiting.commands);
            assertEquals(StreamScreens.SeekState.EXPIRED, group.statuses().get(0).seekState);
        }
    }

    @Test public void failureIsTerminalAndScreenLimitIsExplicit() {
        Screen failed = new Screen();
        try (StreamScreens group = new StreamScreens()) {
            group.add("bad", "Bad", failed); failed.report(StreamScreens.State.PLAYING); failed.failControl = true;
            group.control("seek", 1_000);
            assertEquals(StreamScreens.State.FAILED, group.statuses().get(0).state);
            assertEquals(StreamScreens.SeekState.FAILED, group.statuses().get(0).seekState);
            assertEquals(1, failed.stops);
            failed.report(StreamScreens.State.PLAYING);
            assertEquals(StreamScreens.State.FAILED, group.statuses().get(0).state);
            for (int i = 1; i < StreamScreens.MAX_SCREENS; i++) group.add("screen" + i, "Screen", new Screen());
            assertThrows(IllegalStateException.class, () -> group.add("overflow", "Overflow", new Screen()));
            assertEquals(StreamScreens.MAX_SCREENS, group.statuses().size());
        }
    }

    @Test public void synchronousStatusCallbackDoesNotResendQueuedCommands() {
        List<String> commands = new ArrayList<>();
        AtomicReference<StreamScreens.Observer> callback = new AtomicReference<>();
        StreamScreens.Receiver receiver = new StreamScreens.Receiver() {
            public void start(StreamScreens.Observer value) { callback.set(value); }
            public void control(String action, long value) {
                commands.add(action + ":" + value);
                callback.get().update(StreamScreens.State.PLAYING, "");
            }
            public void stop() { }
        };
        try (StreamScreens group = new StreamScreens()) {
            group.add("tv", "TV", receiver);
            group.control("seek", 3_000); group.control("pause", 0);
            // The test receiver reports readiness through the captured callback.
            callback.get().update(StreamScreens.State.PLAYING, "");
            assertEquals(List.of("seek:3000", "pause:0"), commands);
            assertEquals(StreamScreens.SeekState.DISPATCHED, group.statuses().get(0).seekState);
        }
    }

    @Test public void seekRequiresAcknowledgementAndLaterObservedArrival() {
        AtomicLong clock = new AtomicLong(0);
        Screen screen = new Screen();
        try (StreamScreens group = new StreamScreens(clock::get)) {
            group.add("tv", "TV", screen); screen.report(StreamScreens.State.PLAYING);
            screen.observer.position(1_000, 90_000);
            group.control("seek", 10_000);
            screen.observer.position(10_000, 90_000);
            assertEquals(StreamScreens.SeekState.DISPATCHED, group.statuses().get(0).seekState);
            assertNull("do not use a timeline while a seek is pending", group.reference());
            screen.observer.seekAccepted(9_000); screen.observer.position(10_500, 90_000);
            assertEquals(StreamScreens.SeekState.DISPATCHED, group.statuses().get(0).seekState);
            screen.observer.seekAccepted(10_000); screen.observer.position(10_000, 90_000);
            assertEquals(StreamScreens.SeekState.DISPATCHED, group.statuses().get(0).seekState);
            screen.observer.position(11_000, 90_000);
            assertEquals(StreamScreens.SeekState.ARRIVED, group.statuses().get(0).seekState);
            assertEquals(11_000, group.reference().positionMs);
            screen.report(StreamScreens.State.BUFFERING);
            assertNull(group.reference());
            screen.report(StreamScreens.State.PLAYING);
            assertNull("a new ready state needs a new observation", group.reference());
        }
    }

    @Test public void screenVolumeIsIndependentAndIgnoresStaleReplies() {
        AtomicLong clock = new AtomicLong(0);
        Screen a = new Screen(), b = new Screen();
        try (StreamScreens group = new StreamScreens(clock::get)) {
            group.add("a", "Kitchen", a); group.add("b", "Bedroom", b);
            a.report(StreamScreens.State.PLAYING); b.report(StreamScreens.State.PLAYING);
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

    @Test public void quickSkipsAddUpWhileAJumpIsOnItsWay() {
        AtomicLong clock = new AtomicLong(); Screen a = new Screen(), b = new Screen();
        try (StreamScreens group = new StreamScreens(clock::get)) {
            group.add("a", "A", a); group.add("b", "B", b);
            assertFalse("no position yet, so nothing is sent", group.skip(30_000));
            for (Screen s : List.of(a, b)) { s.report(StreamScreens.State.PLAYING); s.observer.position(100_000, 900_000); }
            assertTrue(group.skip(30_000)); assertTrue(group.skip(30_000)); assertTrue(group.skip(-10_000));
            assertEquals(150_000, group.target());
            assertEquals(List.of("seek:130000", "seek:160000", "seek:150000"), a.commands); assertEquals(a.commands, b.commands);
        }
    }
    @Test public void aJumpCountsOnceWhenEveryScreenIsThrough() {
        AtomicLong clock = new AtomicLong(); Screen a = new Screen(), b = new Screen();
        try (StreamScreens group = new StreamScreens(clock::get)) {
            group.add("a", "A", a); group.add("b", "B", b);
            for (Screen s : List.of(a, b)) { s.report(StreamScreens.State.PAUSED); s.observer.position(1_000, 900_000); }
            group.control("seek", 50_000);
            a.observer.seekAccepted(50_000); a.observer.position(50_000, 900_000);
            assertEquals("the other is still on its way", 0, group.seekArrivals()); assertEquals(50_000, group.target());
            clock.addAndGet(SeekTarget.GIVE_UP_MS);
            assertEquals(-1, group.target()); assertEquals("one got there", 1, group.seekArrivals()); assertEquals(0, group.seekFailures());
            group.control("seek", 70_000); clock.addAndGet(SeekTarget.GIVE_UP_MS);
            assertEquals(-1, group.target()); assertEquals(1, group.seekFailures());
        }
    }
    @Test public void aScreenThatIsNotAnsweringStaysInTheListAndTheRestGoOn() {
        Screen a = new Screen(), b = new Screen();
        try (StreamScreens group = new StreamScreens()) {
            group.add("a", "A", a); group.add("b", "B", b); a.report(StreamScreens.State.PLAYING); b.report(StreamScreens.State.PLAYING);
            a.report(StreamScreens.State.NOT_ANSWERING);
            assertFalse(group.allOver()); assertEquals(0, a.stops);
            group.control("pause", 0); assertEquals(List.of("pause:0"), b.commands); assertTrue(a.commands.isEmpty());
            a.report(StreamScreens.State.PLAYING); assertEquals("told when it is back", List.of("pause:0"), a.commands);
            a.report(StreamScreens.State.ENDED); assertFalse(group.allOver());
            b.report(StreamScreens.State.FAILED); assertTrue(group.allOver());
        }
    }

    private static void at(Screen s, long ms) { s.observer.position(ms, 3_600_000); }

    @Test public void aJoiningScreenStartsALittleAheadAndTheFirstIsSentNothing() {
        AtomicLong clock = new AtomicLong(); Screen first = new Screen(), joined = new Screen();
        try (StreamScreens group = new StreamScreens(clock::get)) {
            group.add("first", "Project Room", first); first.report(StreamScreens.State.PLAYING); at(first, 729_000);
            clock.addAndGet(1_000);
            group.join("new", "Bedroom", joined, -1);
            assertEquals("where the first is now, and the time loading takes", 730_000 + StreamScreens.JOIN_LEAD_MS, group.joinPosition("new"));
            clock.addAndGet(60_000); assertEquals("asked later, it answers for later", 790_000 + StreamScreens.JOIN_LEAD_MS, group.joinPosition("new"));
            at(first, 790_000); joined.report(StreamScreens.State.PLAYING); at(joined, 790_500); at(joined, 791_500);
            assertEquals("close enough is left alone", List.of(), joined.commands); assertEquals(List.of(), first.commands); assertEquals(-1, group.target());
        }
    }
    @Test public void aScreenThatJoinedFarOffIsMovedOnceAndAlone() {
        AtomicLong clock = new AtomicLong(); Screen first = new Screen(), joined = new Screen();
        try (StreamScreens group = new StreamScreens(clock::get)) {
            group.add("first", "Project Room", first); first.report(StreamScreens.State.PLAYING); at(first, 100_000);
            group.join("new", "Bedroom", joined, -1); joined.report(StreamScreens.State.PLAYING);
            at(joined, 90_000); assertEquals("not before it is seen to move", List.of(), joined.commands);
            clock.addAndGet(1_000); at(joined, 91_000);
            assertEquals(List.of("seek:102000"), joined.commands); assertEquals(List.of(), first.commands);
            assertEquals("the page shows no jump of the stream", -1, group.target()); assertEquals("first", group.reference().id);
            joined.observer.seekAccepted(102_000); at(joined, 102_000); clock.addAndGet(500); at(joined, 102_500);
            clock.addAndGet(30_000); at(first, 131_500); at(joined, 125_000);
            assertEquals("never again", 1, joined.commands.size()); assertEquals(0, group.seekArrivals());
        }
    }
    @Test public void joiningAPausedVideoPausesTheNewScreenAtTheSamePlace() {
        Screen first = new Screen(), joined = new Screen();
        try (StreamScreens group = new StreamScreens()) {
            group.add("first", "Kitchen", first); first.report(StreamScreens.State.PAUSED); at(first, 12_000);   // paused with the TV's own remote
            group.join("new", "Bedroom", joined, -1);
            assertTrue(group.othersPaused("new")); assertEquals(12_000, group.joinPosition("new"));
            joined.report(StreamScreens.State.PLAYING); assertEquals(List.of("pause:0"), joined.commands);
        }
    }
    @Test public void aScreenTriedAgainKeepsItsPlaceAndAloneItGoesOnWhereTheVideoWas() {
        AtomicLong clock = new AtomicLong(); Screen a = new Screen(), b = new Screen(), again = new Screen(), alone = new Screen();
        try (StreamScreens group = new StreamScreens(clock::get)) {
            group.add("a", "A", a); group.add("b", "B", b); a.report(StreamScreens.State.FAILED); b.report(StreamScreens.State.PLAYING); at(b, 50_000);
            group.rejoin("a", "A", again, -1);
            assertEquals("a", group.statuses().get(0).id); assertEquals(53_000, group.joinPosition("a"));
            group.remove("a"); b.report(StreamScreens.State.FAILED); clock.addAndGet(60_000);
            group.rejoin("b", "B", alone, -1); assertEquals(50_000, group.joinPosition("b"));
            alone.report(StreamScreens.State.PLAYING); at(alone, 50_100); at(alone, 51_000); assertEquals(List.of(), alone.commands);
        }
    }
    @Test public void aJumpWhileAScreenIsJoiningTakesItAlong() {
        AtomicLong clock = new AtomicLong(); Screen first = new Screen(), joined = new Screen();
        try (StreamScreens group = new StreamScreens(clock::get)) {
            group.add("first", "A", first); first.report(StreamScreens.State.PLAYING); at(first, 10_000);
            group.join("new", "B", joined, -1); group.control("seek", 300_000);
            assertEquals("it loads where the others are going", 303_000, group.joinPosition("new"));
            joined.report(StreamScreens.State.PLAYING); assertEquals(List.of("seek:300000"), joined.commands);
        }
    }
    @Test public void aScreenGetsItsOldVolumeBackOnce() {
        Screen s = new Screen(); final List<Integer> set = new ArrayList<>();
        StreamScreens.Receiver r = new StreamScreens.Receiver() {
            public void start(StreamScreens.Observer o) { s.start(o); } public void control(String a, long p) { } public void stop() { } public void volume(String a, int level, long g) { set.add(level); s.observer.volume(true, level, false, g, false); }
        };
        try (StreamScreens group = new StreamScreens()) {
            group.join("a", "A", r, 25); s.report(StreamScreens.State.PLAYING); s.observer.volume(true, 100, false, 0, false);
            assertEquals(List.of(25), set); assertEquals(25, group.statuses().get(0).volumeLevel);
            s.observer.volume(true, 60, false, 0, false); assertEquals("a change on the TV stands", List.of(25), set);
        }
    }
    /** docs/plans/2026-12-19-stream-volume-checks.md: what a screen starts with is not remembered; a user's change, or another remote's, is. */
    @Test public void aScreenRemembersOnlyChangesAfterItStarted() {
        ScreenSound sound = ScreenSound.inMemory(); Screen a = new Screen();
        try (StreamScreens group = new StreamScreens(() -> 0, sound)) {
            group.add("a", "Kitchen", a);
            a.observer.volume(true, 100, false, 0, false, true); assertNull("not while it starts", sound.get("a"));
            a.report(StreamScreens.State.PLAYING); a.observer.volume(true, 100, true, 0, false, true); assertNull("the sound it started with", sound.get("a"));
            group.volume("a", "unmute", 0); a.observer.volume(true, 100, false, a.volumeGenerations.get(0), false, true);
            assertFalse(sound.get("a").muted); assertEquals(100, sound.get("a").level);
            a.observer.volume(true, 35, false, 0, false, true); assertEquals("another remote", 35, sound.get("a").level);
            a.observer.volume(true, 50, false, 0, false, false); assertEquals("a device's own volume keeps itself", 35, sound.get("a").level);
            a.report(StreamScreens.State.ENDED); assertEquals("kept after the end", 35, group.lastSound("a").level);
        }
    }
    @Test public void aUsersChangeCancelsAVolumeNotYetGivenBack() {
        Screen s = new Screen();
        try (StreamScreens group = new StreamScreens()) {
            group.add("a", "TV", s, 25); s.observer.volume(true, 100, false, 0, false, true); s.report(StreamScreens.State.PLAYING);
            group.volume("a", "set", 60); s.observer.volume(true, 60, false, s.volumeGenerations.get(0), false, true);
            s.observer.volume(true, 60, false, 0, false, true);
            assertEquals("only the user's command was sent", 1, s.volumeGenerations.size());
        }
    }
    /** A Homeboard TV reports mute as level 0 (NowPlaying.volume), which must not become the level Unmute gives back. */
    @Test public void muteReportedAsLevelZeroKeepsTheLevelForUnmute() {
        ScreenSound sound = ScreenSound.inMemory(); Screen a = new Screen();
        try (StreamScreens group = new StreamScreens(() -> 0, sound)) {
            group.add("a", "TV", a); a.report(StreamScreens.State.PLAYING);
            a.observer.volume(true, 100, false, 0, false, true); a.observer.volume(true, 30, false, 0, false, true); a.observer.volume(true, 0, true, 0, false, true);
            assertEquals(30, sound.get("a").level); assertTrue(sound.get("a").muted);
        }
    }
    @Test public void ourUnmuteGivesTheLevelBackAndAnUnmuteOnTheScreenStands() {
        for (boolean ours : new boolean[]{true, false}) {
            List<String> sent = new ArrayList<>(); Screen s = new Screen();
            StreamScreens.Receiver r = new StreamScreens.Receiver() {
                public void start(StreamScreens.Observer o) { s.start(o); } public void control(String a, long p) { } public void stop() { }
                public void volume(String a, int level, long g) { sent.add(a + level); s.observer.volume(true, a.equals("set") ? level : 100, false, g, false, true); }
            };
            try (StreamScreens group = new StreamScreens()) {
                group.add("a", "TV", r, 30); s.report(StreamScreens.State.PLAYING); s.observer.volume(true, 0, true, 0, false, true);
                if (ours) group.volume("a", "unmute", 0); else s.observer.volume(true, 60, false, 0, false, true);
                assertEquals(ours ? List.of("unmute0", "set30") : List.of(), sent);
                assertEquals(ours ? 30 : 60, group.statuses().get(0).volumeLevel);
            }
        }
    }
    /** Somebody may turn a Nest down between two videos: the phone must not put its device volume back up. */
    @Test public void aDevicesOwnVolumeIsNeverGivenBack() {
        Screen a = new Screen();
        try (StreamScreens group = new StreamScreens()) {
            group.add("a", "Nest", a); a.report(StreamScreens.State.PLAYING); a.observer.volume(true, 76, false, 0, false, false);
            a.report(StreamScreens.State.ENDED); assertNull(group.lastSound("a"));
        }
    }
}
