package com.gathin.tvhome;

import static org.junit.Assert.*;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BooleanSupplier;
import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/**
 * What every kind of screen does, whichever kind it is: the feature table of docs/plans/2026-12-17-add-screen-while-streaming.md, "One set
 * of features". The same tests run against a Homeboard TV and a Cast screen; a difference between them fails here.
 */
@RunWith(RobolectricTestRunner.class) @Config(sdk = 34)
public abstract class ScreenContractTest {
    static final String VIDEO = "http://192.168.1.9:4000/token/film.mp4";

    /** A pretend screen with the real receiver in front of it. */
    interface Rig {
        StreamScreens.Receiver receiver(String video, boolean replaceApproved, String replaces, StreamSession.Joining joining, Runnable released);
        /** Lets time and threads move a little. */
        void turn() throws Exception;
        /** Lets this much time pass for the receiver's patience. */
        void pass(long ms) throws Exception;
        void silent(boolean silent);
        void somebodyElsePlays();
        void videoEnds();
        void position(long ms);
        /** The video the screen plays, or empty. */
        String playing();
        /** Commands that reached the screen: "load", "pause", "play", "seek:ms", "stop". */
        List<String> commands();
        int looks();
        int volume(); boolean muted();
        /** Whether the screen has played any of this video with its sound on. */
        boolean heard();
        /** From now on nothing can turn the screen's sound off. */
        void cannotMute();
    }
    static StreamSession.Joining joining(long at, boolean paused, boolean muted) {
        return new StreamSession.Joining() { public long positionMs() { return at; } public boolean paused() { return paused; } public boolean muted() { return muted; } };
    }
    abstract Rig rig();

    static final class Seen implements StreamScreens.Observer {
        final List<StreamScreens.State> states = new CopyOnWriteArrayList<>();
        volatile long position = -1; volatile int level = -1; volatile boolean available, muted; volatile long accepted = -1;
        public void update(StreamScreens.State state, String detail) { if (states.isEmpty() || now() != state) states.add(state); }
        public void position(long at, long length) { position = at; }
        public void seekAccepted(long at) { accepted = at; }
        public void volume(boolean a, int l, boolean m, long generation, boolean failed, boolean playback) { if (!failed) { available = a; level = l; muted = m; } }
        StreamScreens.State now() { return states.isEmpty() ? null : states.get(states.size() - 1); }
    }

    final Rig screen = rig();
    final Seen seen = new Seen();
    volatile boolean released;
    StreamScreens.Receiver receiver;

    void start(boolean replaceApproved, String replaces) { receiver = screen.receiver(VIDEO, replaceApproved, replaces, null, () -> released = true); receiver.start(seen); }
    void join(long at, boolean paused, boolean muted) { receiver = screen.receiver(VIDEO, false, "", joining(at, paused, muted), () -> released = true); receiver.start(seen); }
    void play() throws Exception { start(false, ""); until("playing", () -> seen.now() == StreamScreens.State.PLAYING); }
    void until(String what, BooleanSupplier met) throws Exception {
        long end = System.nanoTime() + 8_000_000_000L;
        while (!met.getAsBoolean()) { if (System.nanoTime() > end) fail("never: " + what + "; states " + seen.states + ", commands " + screen.commands()); screen.turn(); }
    }
    @After public void close() throws Exception { if (receiver != null && !released) { screen.silent(false); receiver.stop(); until("released", () -> released); } }

    @Test public void playsTheVideoAndTellsWhereItIs() throws Exception {
        screen.position(12_000); play();
        until("a position", () -> seen.position == 12_000);
        assertEquals(VIDEO, screen.playing());
        assertEquals(List.of("load"), screen.commands());
    }
    @Test public void pausePlayAndAJumpReachTheScreen() throws Exception {
        play();
        receiver.control("pause", 0); until("paused", () -> seen.now() == StreamScreens.State.PAUSED);
        receiver.control("play", 0); until("playing", () -> seen.now() == StreamScreens.State.PLAYING);
        receiver.control("seek", 60_000); until("the jump was taken", () -> seen.accepted == 60_000);
        assertEquals(List.of("load", "pause", "play", "seek:60000"), screen.commands());
    }
    @Test public void aScreenPlayingSomethingElseIsLeftAloneUntilReplaceIsChosen() throws Exception {
        screen.somebodyElsePlays(); start(false, "");
        until("busy", () -> seen.now() == StreamScreens.State.BUSY); until("released", () -> released);
        assertEquals(List.of(), screen.commands());
        released = false; seen.states.clear(); start(true, "");
        until("playing", () -> seen.now() == StreamScreens.State.PLAYING);
        assertEquals(VIDEO, screen.playing());
    }
    @Test public void theNextVideoReplacesOurOwnWithoutAsking() throws Exception {
        play(); String ours = receiver.playback(); assertFalse(ours.isEmpty());
        receiver.leave(); until("let go", () -> released);
        assertEquals("the screen was not stopped", List.of("load"), screen.commands());
        released = false; seen.states.clear(); start(false, ours);
        until("playing", () -> seen.now() == StreamScreens.State.PLAYING);
        assertFalse(seen.states.contains(StreamScreens.State.BUSY));
    }
    @Test public void missedRepliesAreWaitedOutAndPlaybackPicksUpWhereItWas() throws Exception {
        play(); screen.silent(true);
        screen.turn(); screen.turn();
        assertEquals("one missed reply means nothing", StreamScreens.State.PLAYING, seen.now());
        screen.pass(Patience.QUIET_MS); until("not answering", () -> seen.now() == StreamScreens.State.NOT_ANSWERING);
        screen.pass(60_000); screen.turn(); assertEquals(StreamScreens.State.NOT_ANSWERING, seen.now()); assertFalse(released);
        screen.silent(false); until("playing again", () -> seen.now() == StreamScreens.State.PLAYING);
        assertEquals("it was not loaded again", List.of("load"), screen.commands());
    }
    @Test public void aScreenThatStaysSilentIsGivenUp() throws Exception {
        play(); screen.silent(true); screen.pass(Patience.GONE_MS);
        until("given up", () -> seen.now() == StreamScreens.State.FAILED); until("released", () -> released);
    }
    @Test public void aVideoThatEndsIsOverAndNotStoppedAgain() throws Exception {
        play(); screen.videoEnds();
        until("ended", () -> seen.now() == StreamScreens.State.ENDED); until("released", () -> released);
        assertEquals(List.of("load"), screen.commands());
    }
    @Test public void whenSomebodyTakesTheScreenTheirVideoIsNotStopped() throws Exception {
        play(); screen.somebodyElsePlays();
        until("taken over", () -> seen.now() == StreamScreens.State.TAKEN_OVER); until("released", () -> released);
        assertFalse(screen.commands().contains("stop"));
    }
    @Test public void stopEndsOurVideoOnce() throws Exception {
        play(); receiver.stop(); until("released", () -> released);
        assertEquals(List.of("load", "stop"), screen.commands()); assertEquals("", screen.playing());
    }
    @Test public void aJoiningScreenStartsAtThePlaceAndMakesNoSoundUntilItIsUnmuted() throws Exception {
        join(754_000, false, true); until("playing", () -> seen.now() == StreamScreens.State.PLAYING && seen.position >= 754_000);
        until("shown as muted", () -> seen.available && seen.muted);
        assertFalse("not a moment of sound", screen.heard()); assertFalse("it never showed the beginning", screen.commands().stream().anyMatch(c -> c.startsWith("seek")));
        receiver.volume("unmute", 0, 1); until("sound", () -> !seen.muted && !screen.muted());
    }
    @Test public void aChangedToScreenStartsAtThePlaceWithSound() throws Exception {
        join(754_000, false, false); until("playing", () -> seen.now() == StreamScreens.State.PLAYING && seen.position >= 754_000);
        until("a volume", () -> seen.available); assertFalse(seen.muted); assertTrue(screen.heard());
    }
    @Test public void aScreenThatCannotBeMutedIsNotLeftPlaying() throws Exception {
        screen.cannotMute(); join(754_000, false, true);
        until("said so", () -> seen.now() == StreamScreens.State.CANNOT_MUTE); until("released", () -> released);
        assertEquals("", screen.playing());
    }
    @Test public void aJumpOnItsWayIsWatchedMoreClosely() throws Exception {
        play(); receiver.watchClosely(true);
        int before = screen.looks(); long from = clock();
        until("four more looks", () -> screen.looks() >= before + 4);
        long each = (clock() - from) / 4;
        assertTrue("a look every " + each + " ms", each < 600);
    }
    /** The time the receiver's looks are spaced by. */
    long clock() { return System.nanoTime() / 1_000_000; }
    @Test public void volumeAndMute() throws Exception {
        play(); until("a volume", () -> seen.available);
        receiver.volume("set", 30, 1); until("30%", () -> seen.level == 30 && screen.volume() == 30);
        receiver.volume("mute", 0, 2); until("muted", () -> seen.muted && screen.muted());
        receiver.volume("unmute", 0, 3); until("sound again", () -> !seen.muted && seen.level == 30 && !screen.muted());
        receiver.volume("mute", 0, 4); until("muted again", () -> seen.muted && screen.muted());
        receiver.volume("set", 45, 5); until("moving the slider turns the sound on", () -> !seen.muted && seen.level == 45 && !screen.muted());
    }
}
