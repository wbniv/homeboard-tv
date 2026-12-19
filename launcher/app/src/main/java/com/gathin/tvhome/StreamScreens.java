package com.gathin.tvhome;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.LongSupplier;

/**
 * The screens one video plays on, one or several (docs/plans/2026-12-17-add-screen-while-streaming.md). Each screen is independent: its
 * callbacks describe what was observed there, not what was asked for, and its failure leaves the others alone. Plain Java with the clock
 * passed in, so every rule is a unit test.
 */
final class StreamScreens implements AutoCloseable {
    enum State {
        PREPARING, CONNECTING, BUFFERING, PLAYING, PAUSED, NOT_ANSWERING, FAILED, ENDED, BUSY, APPROVAL_EXPIRED, TAKEN_OVER, IDENTITY_CHANGED, CANNOT_MUTE;
        /** The screen shows this video and takes commands. */
        boolean ready() { return this == PLAYING || this == PAUSED; }
        /** This screen is done with the video, whether it ended or something went wrong. */
        boolean over() { return this == FAILED || this == ENDED || this == BUSY || this == APPROVAL_EXPIRED || this == TAKEN_OVER || this == IDENTITY_CHANGED || this == CANNOT_MUTE; }
    }
    enum SeekState { NONE, QUEUED, DISPATCHED, ARRIVED, UNCONFIRMED, EXPIRED, FAILED }
    static final int MAX_SCREENS = 8;
    static final long STARTUP_SEEK_TIMEOUT_MS = 30_000;
    static final long POSITION_FRESH_MS = 5_000;
    /** A joining screen loads this far ahead of the others, for the time loading takes; within {@link #JOIN_NEAR_MS} it is left alone. */
    static final long JOIN_LEAD_MS = 3_000, JOIN_NEAR_MS = 2_000;
    /** A correction lands a little later than it is sent. */
    private static final long JUMP_TAKES_MS = 1_000;
    interface Observer {
        void update(State state, String detail);
        default void position(long positionMs, long lengthMs) { }
        default void seekAccepted(long positionMs) { }
        default void volume(boolean available, int level, boolean muted, long generation, boolean failed) {
            volume(available, level, muted, generation, failed, false);
        }
        default void volume(boolean available, int level, boolean muted, long generation, boolean failed, boolean playbackVolume) { }
    }
    interface Receiver {
        /** Begin asynchronously; implementations report connection and playback through the observer. */
        void start(Observer observer);
        /** Enqueue work and return promptly; network I/O belongs to the receiver. */
        void control(String action, long positionMs);
        default void volume(String action, int level, long generation) { throw new UnsupportedOperationException("Volume unavailable"); }
        /** While a jump is on its way: look at the screen more often, so its arrival shows at once. Must not block. */
        default void watchClosely(boolean closely) { }
        /** Names this receiver's own playback, so that the next video on this screen may replace it without asking; empty when it has none. */
        default String playback() { return ""; }
        /** Release the resources but leave the screen as it is, because another video is about to replace this one. */
        default void leave() { stop(); }
        /** Stop only playback owned by this receiver and release its resources. */
        void stop();
    }
    static final class Status {
        final String id, name, detail;
        final State state;
        final SeekState seekState;
        final long seekTargetMs;
        final long positionMs, lengthMs, positionObservedAt;
        final boolean volumeAvailable, volumeMuted, volumePending, volumeFailed, playbackVolume;
        final int volumeLevel;
        final String volumeAction;
        final int volumeTarget;
        final String queuedPlayback;
        Status(String id, String name, State state, String detail, SeekState seekState, long seekTargetMs, String queuedPlayback,
               long positionMs, long lengthMs, long positionObservedAt, boolean volumeAvailable, int volumeLevel,
               boolean volumeMuted, boolean volumePending, boolean volumeFailed, boolean playbackVolume, String volumeAction, int volumeTarget) {
            this.id = id; this.name = name; this.state = state; this.detail = detail;
            this.seekState = seekState; this.seekTargetMs = seekTargetMs; this.queuedPlayback = queuedPlayback;
            this.positionMs = positionMs; this.lengthMs = lengthMs; this.positionObservedAt = positionObservedAt;
            this.volumeAvailable = volumeAvailable; this.volumeLevel = volumeLevel; this.volumeMuted = volumeMuted;
            this.volumePending = volumePending; this.volumeFailed = volumeFailed;
            this.playbackVolume = playbackVolume;
            this.volumeAction = volumeAction; this.volumeTarget = volumeTarget;
        }
    }
    static final class Reference {
        final String id, name;
        final long positionMs, lengthMs, observedAt;
        Reference(Entry entry) {
            id = entry.id; name = entry.name; positionMs = entry.positionMs; lengthMs = entry.lengthMs; observedAt = entry.positionObservedAt;
        }
    }
    private static final class Entry {
        final String id, name;
        final Receiver receiver;
        State state = State.CONNECTING;
        String detail = "";
        boolean stopped;
        SeekState seekState = SeekState.NONE;
        long seekTargetMs, seekDeadlineMs;
        long positionMs = -1, lengthMs, positionObservedAt;
        boolean seekAcknowledged;
        boolean volumeAvailable, volumeMuted, volumeFailed;
        boolean playbackVolume;
        int volumeLevel;
        String volumeAction = "";
        int volumeTarget;
        long volumeGeneration, volumePending;
        final SeekTarget seek = new SeekTarget();
        String queuedPlayback = "";
        /** Joined a running video and not yet compared with the others; and the first position it reported while playing. */
        boolean joining; long joinedAt = -1;
        /** The jump on its way is this screen's own correction, which the page does not show as a jump of the stream. */
        boolean correcting;
        /** The volume to give it once it has one, or -1. */
        int restoreLevel = -1;
        /** Seen muted while {@link #restoreLevel} waits: our own Unmute gives the level back, a change on the screen itself stands. */
        boolean restoreMuted;
        /** The video's own sound it was last heard with; kept after it ends, for the next video. */
        boolean soundKnown, soundMuted; int soundLevel;
        Entry(String id, String name, Receiver receiver) { this.id = id; this.name = name; this.receiver = receiver; }
    }
    private final Map<String, Entry> entries = new LinkedHashMap<>();
    private final LongSupplier clock;
    private boolean closed;
    private String playbackIntent = "";
    private String referenceId = "";
    /** Counts of jumps that got there and jumps given up, so a page can play the matching animation once per change. */
    private int arrivals, failures;
    private boolean someArrived;
    /** Where the video was when any screen last said, for a screen that comes back when it is the only one; -1 for nowhere yet. */
    private long lastPositionMs = -1;

    /** What each screen's own video volume was last changed to, across streams. */
    private final ScreenSound sound;

    StreamScreens() { this(() -> System.nanoTime() / 1_000_000); }
    StreamScreens(LongSupplier clock) { this(clock, ScreenSound.inMemory()); }
    StreamScreens(LongSupplier clock, ScreenSound sound) {
        if (clock == null || sound == null) throw new IllegalArgumentException("Missing clock");
        this.clock = clock; this.sound = sound;
    }

    synchronized void add(String id, String name, Receiver receiver) {
        add(id, name, receiver, (java.util.function.Consumer<Entry>) null);
    }
    /** As above, and gives the screen {@code level} once it plays, unless it is that already; -1 for its own. */
    synchronized void add(String id, String name, Receiver receiver, int level) {
        add(id, name, receiver, entry -> entry.restoreLevel = level);
    }

    /**
     * A screen that joins a running video. Its receiver asks {@link #joinPosition} when it loads; once it plays it is compared with the
     * others and moved, alone, if it is off. The others are sent nothing.
     */
    synchronized void join(String id, String name, Receiver receiver, int level) {
        add(id, name, receiver, entry -> { entry.joining = true; entry.restoreLevel = level; entry.queuedPlayback = othersPaused(id) ? "pause" : ""; });
    }

    /** A screen that is tried again keeps its place in the list, and joins like a new one. */
    synchronized void rejoin(String id, String name, Receiver receiver, int level) {
        replace(id, name, receiver, entry -> { entry.joining = true; entry.restoreLevel = level; entry.queuedPlayback = othersPaused(id) ? "pause" : ""; });
    }

    private void add(String id, String name, Receiver receiver, java.util.function.Consumer<Entry> how) {
        if (closed) throw new IllegalStateException("The stream is over");
        if (id == null || id.isEmpty() || name == null || receiver == null) throw new IllegalArgumentException("Missing screen");
        if (entries.containsKey(id)) throw new IllegalArgumentException("Screen already exists");
        if (entries.size() >= MAX_SCREENS) throw new IllegalStateException("Too many screens");
        Entry entry = new Entry(id, name, receiver); entry.queuedPlayback = playbackIntent;
        if (how != null) how.accept(entry);
        entries.put(id, entry);
        begin(entry);
    }

    /** Where the screens other than {@code id} are at this moment, or -1 when none of them can say. A jump on its way counts as made. */
    private long othersAt(String id) {
        Entry latest = null;
        for (Entry entry : entries.values()) {
            if (entry.id.equals(id) || entry.stopped || entry.positionMs < 0 || entry.joining || entry.correcting) continue;
            if (pending(entry)) return entry.seekTargetMs;
            if (latest == null || entry.positionObservedAt > latest.positionObservedAt) latest = entry;
        }
        return latest == null ? -1 : latest.positionMs + (latest.state == State.PLAYING ? clock.getAsLong() - latest.positionObservedAt : 0);
    }
    /** Whether the others are paused, so that a screen joining them opens paused too. */
    synchronized boolean othersPaused(String id) {
        boolean paused = false;
        for (Entry entry : entries.values()) if (!entry.id.equals(id) && !entry.stopped) { if (entry.state == State.PLAYING) return false; paused |= entry.state == State.PAUSED; }
        return paused;
    }
    /** Where a screen that loads now should start: with the others, a little ahead because loading takes a moment; alone, where the video last was. */
    synchronized long joinPosition(String id) {
        long others = othersAt(id), length = 0;
        for (Entry entry : entries.values()) length = Math.max(length, entry.lengthMs);
        if (others < 0) return Math.max(0, lastPositionMs);
        return SeekTarget.clamp(others + (othersPaused(id) ? 0 : JOIN_LEAD_MS), length);
    }

    /** Compares a screen that has just joined with the others, once, and moves it if it is off. A playing one must be seen to move first. */
    private void align(Entry entry) {
        if (!entry.state.ready()) return;
        boolean alone = true;
        for (Entry other : entries.values()) if (other != entry && !other.stopped) alone = false;
        if (alone) { entry.joining = false; return; }
        if (entry.state == State.PLAYING) {
            if (entry.joinedAt < 0) { entry.joinedAt = entry.positionMs; return; }
            if (entry.positionMs <= entry.joinedAt) return;
        }
        long others = othersAt(entry.id);
        if (others < 0) return;
        entry.joining = false;
        if (Math.abs(others - entry.positionMs) <= JOIN_NEAR_MS) return;
        entry.correcting = true; entry.seekAcknowledged = false; entry.seek.clear();
        entry.seekTargetMs = SeekTarget.clamp(others + (entry.state == State.PLAYING ? JUMP_TAKES_MS : 0), entry.lengthMs);
        entry.seekState = SeekState.QUEUED; entry.seekDeadlineMs = clock.getAsLong() + STARTUP_SEEK_TIMEOUT_MS;
        flush(entry);
    }

    private void begin(Entry entry) {
        try { entry.receiver.start(new Observer() {
            public void update(State state, String detail) { StreamScreens.this.update(entry, state, detail); }
            public void position(long position, long length) { StreamScreens.this.position(entry, position, length); }
            public void seekAccepted(long position) { StreamScreens.this.seekAccepted(entry, position); }
            public void volume(boolean available, int level, boolean muted, long generation, boolean failed, boolean playbackVolume) {
                StreamScreens.this.volumeObserved(entry, available, level, muted, generation, failed, playbackVolume);
            }
        }); }
        catch (RuntimeException failure) { update(entry, State.FAILED, failure.getMessage()); stop(entry); }
    }

    private synchronized void volumeObserved(Entry entry, boolean available, int level, boolean muted, long generation, boolean failed, boolean playbackVolume) {
        if (entries.get(entry.id) != entry || entry.stopped) return;
        if (generation == 0 && entry.volumePending != 0) return;
        if (generation != 0) {
            if (generation != entry.volumePending) return;
            entry.volumePending = 0; entry.volumeFailed = failed;
            if (failed) return;
        }
        if (available && (level < 0 || level > 100)) available = false;
        entry.volumeAvailable = available;
        if (available) { entry.volumeLevel = level; entry.volumeMuted = muted; entry.playbackVolume = playbackVolume; }
        if (available && entry.restoreLevel >= 0 && entry.state.ready()) {
            if (muted) entry.restoreMuted = true;
            else {
                int wanted = entry.restoreLevel; entry.restoreLevel = -1;
                if (!(entry.restoreMuted && generation == 0) && wanted > 0 && Math.abs(wanted - level) > 2) volume(entry.id, "set", wanted);
            }
        }
        if (available && playbackVolume && entry.state.ready() && entry.volumePending == 0) hear(entry, entry.volumeLevel, entry.volumeMuted);
    }

    /**
     * Only a change after the screen started is remembered: the sound it started with was ours (an added screen joins muted). A device's own
     * volume is not: it keeps itself, and may be changed there between two videos.
     */
    private void hear(Entry entry, int level, boolean muted) {
        if (muted && level == 0) {   // a Homeboard TV reports mute as level 0; the level Unmute gives back is the one before it
            ScreenSound.Level before = entry.soundKnown ? new ScreenSound.Level(entry.soundLevel, false) : sound.get(entry.id);
            if (before != null) level = before.level;
        }
        if (entry.soundKnown && (level != entry.soundLevel || muted != entry.soundMuted)) sound.put(entry.id, new ScreenSound.Level(level, muted));
        entry.soundKnown = true; entry.soundLevel = level; entry.soundMuted = muted;
    }

    /** The video's own sound a screen was last heard with in this stream, even after its video ended; null when it never said. */
    synchronized ScreenSound.Level lastSound(String id) {
        Entry entry = entries.get(id);
        return entry == null || !entry.soundKnown ? null : new ScreenSound.Level(entry.soundLevel, entry.soundMuted);
    }

    synchronized void volume(String id, String action, int level) {
        if (closed) throw new IllegalStateException("The stream is over");
        if (!"set".equals(action) && !"mute".equals(action) && !"unmute".equals(action)) throw new IllegalArgumentException("Unknown volume action");
        if ("set".equals(action) && (level < 0 || level > 100)) throw new IllegalArgumentException("Invalid volume");
        Entry entry = entries.get(id);
        if (entry == null || entry.stopped || !entry.volumeAvailable || !entry.state.ready())
            throw new IllegalStateException("Screen volume unavailable");
        long generation = ++entry.volumeGeneration;
        entry.volumePending = generation; entry.volumeFailed = false;
        entry.volumeAction = action; entry.volumeTarget = level;
        if ("set".equals(action)) entry.restoreLevel = -1;   // the user's own choice stands
        try { entry.receiver.volume(action, level, generation); }
        catch (RuntimeException failure) { entry.volumePending = 0; entry.volumeFailed = true; }
    }

    private synchronized void seekAccepted(Entry entry, long position) {
        if (entries.get(entry.id) != entry || entry.stopped || entry.seekState != SeekState.DISPATCHED || entry.seekTargetMs != position) return;
        entry.seekAcknowledged = true;
        entry.seek.seek(position, 0, clock.getAsLong());
    }

    private synchronized void position(Entry entry, long position, long length) {
        if (entries.get(entry.id) != entry || entry.stopped || position < 0 || length <= 0 || position > length) return;
        entry.positionMs = position; entry.lengthMs = length; entry.positionObservedAt = clock.getAsLong();
        if (!entry.joining && !entry.correcting) lastPositionMs = position;
        expireSeek(entry);
        if (entry.seekState == SeekState.DISPATCHED && entry.seekAcknowledged && entry.state.ready()
                && entry.seek.status(position, entry.state == State.PLAYING, clock.getAsLong()) == SeekTarget.Outcome.ARRIVED) {
            entry.seekAcknowledged = false; settle(entry, SeekState.ARRIVED);
        }
        if (entry.joining) align(entry);
    }

    synchronized Reference reference() {
        Entry selected = entries.get(referenceId);
        if (!hasFreshPosition(selected)) {
            selected = null;
            for (Entry candidate : entries.values()) if (hasFreshPosition(candidate)) { selected = candidate; break; }
            referenceId = selected == null ? "" : selected.id;
        }
        return selected == null ? null : new Reference(selected);
    }

    private boolean hasFreshPosition(Entry entry) {
        if (entry == null || entry.stopped || !entry.state.ready() || entry.positionMs < 0) return false;
        if (entry.seekState == SeekState.QUEUED || entry.seekState == SeekState.DISPATCHED || entry.seekState == SeekState.UNCONFIRMED) return false;
        long age = clock.getAsLong() - entry.positionObservedAt;
        return age >= 0 && age <= POSITION_FRESH_MS;
    }

    private synchronized void update(Entry entry, State state, String detail) {
        if (entries.get(entry.id) != entry || entry.stopped || state == null) return;
        if (!entry.state.ready() || !state.ready()) entry.positionMs = -1;
        entry.state = state; entry.detail = detail == null ? "" : detail;
        expireSeek(entry);
        if (state.ready()) flush(entry);
        else if (state.over()) {
            entry.queuedPlayback = "";
            entry.volumeAvailable = false; entry.volumePending = 0;
            if (pending(entry)) settle(entry, SeekState.FAILED);
            stop(entry);
        }
    }

    private static boolean pending(Entry entry) { return entry.seekState == SeekState.QUEUED || entry.seekState == SeekState.DISPATCHED; }

    /** A jump on this screen is over. The jump as a whole counts once, when the last screen is through, as arrived if any screen got there. */
    private void settle(Entry entry, SeekState outcome) {
        boolean wasPending = pending(entry);
        entry.seekState = outcome;
        if (!wasPending) return;
        entry.receiver.watchClosely(false);
        if (entry.correcting) { entry.correcting = false; return; }
        someArrived |= outcome == SeekState.ARRIVED;
        if (pendingSeek() != null) return;
        if (someArrived) arrivals++; else failures++;
        someArrived = false;
    }

    /** The screen whose jump is still on its way: the reference first, so the target shown does not change owner. */
    private Entry pendingSeek() {
        Entry reference = entries.get(referenceId);
        if (reference != null && !reference.stopped && !reference.correcting && pending(reference)) return reference;
        for (Entry entry : entries.values()) if (!entry.stopped && !entry.correcting && pending(entry)) return entry;
        return null;
    }

    /** Where a jump asked the screens to go, until they are there; -1 when none is on its way. */
    synchronized long target() { for (Entry entry : entries.values()) expireSeek(entry); Entry entry = pendingSeek(); return entry == null ? -1 : entry.seekTargetMs; }
    synchronized int seekArrivals() { return arrivals; }
    synchronized int seekFailures() { return failures; }

    /** True once there were screens and every one of them is done with the video. */
    synchronized boolean allOver() {
        for (Entry entry : entries.values()) if (!entry.state.over()) return false;
        return !entries.isEmpty();
    }

    /**
     * Skips every screen by a step. Quick taps add up, because each starts from the target still on its way; otherwise it starts from where
     * the reference screen is. False when no position is known, so nothing was sent.
     */
    synchronized boolean skip(long deltaMs) {
        long from = target(), length = 0;
        Reference reference = reference();
        if (reference != null) length = reference.lengthMs;
        else for (Entry entry : entries.values()) if (!entry.stopped) length = Math.max(length, entry.lengthMs);
        if (from < 0) { if (reference == null) return false; from = reference.positionMs; }
        control("seek", SeekTarget.clamp(from + deltaMs, length));
        return true;
    }

    /** The next video on a screen that is already in the list: the old receiver lets go without stopping, and the row keeps its place. */
    synchronized void replace(String id, String name, Receiver receiver, int level) { replace(id, name, receiver, entry -> entry.restoreLevel = level); }
    private void replace(String id, String name, Receiver receiver, java.util.function.Consumer<Entry> how) {
        Entry old = entries.get(id);
        if (closed || old == null || receiver == null) throw new IllegalArgumentException("Unknown screen");
        if (!old.stopped) { old.stopped = true; try { old.receiver.leave(); } catch (RuntimeException ignored) { } }
        Entry next = new Entry(id, name, receiver); how.accept(next);
        entries.put(id, next);   // same key, so the same place in the list
        begin(next);
    }
    /** A new video starts playing from its beginning, whatever the last one was told. */
    synchronized void forgetIntent() { playbackIntent = ""; someArrived = false; lastPositionMs = -1; }
    synchronized String playback(String id) { Entry entry = entries.get(id); return entry == null || entry.stopped ? "" : entry.receiver.playback(); }

    synchronized List<Status> statuses() {
        List<Status> result = new ArrayList<>();
        for (Entry entry : entries.values()) {
            expireSeek(entry);
            result.add(new Status(entry.id, entry.name, entry.state, entry.detail, entry.seekState, entry.seekTargetMs, entry.queuedPlayback,
                entry.positionMs, entry.lengthMs, entry.positionObservedAt,
                entry.volumeAvailable && entry.state.ready(), entry.volumeLevel,
                entry.volumeMuted, entry.volumePending != 0, entry.volumeFailed, entry.playbackVolume, entry.volumeAction, entry.volumeTarget));
        }
        return result;
    }

    /** A command failure belongs to that screen; the remaining screens still receive the command. */
    synchronized void control(String action, long positionMs) {
        if (closed) throw new IllegalStateException("The stream is over");
        if (!"seek".equals(action) && !"pause".equals(action) && !"play".equals(action)) throw new IllegalArgumentException("Unknown group action");
        if ("seek".equals(action) && positionMs < 0) throw new IllegalArgumentException("Negative seek position");
        if ("seek".equals(action)) someArrived = false; else playbackIntent = action;
        for (Entry entry : entries.values()) {
            if (entry.stopped || entry.state.over()) continue;
            if ("seek".equals(action)) {
                entry.seekTargetMs = positionMs; entry.seekState = SeekState.QUEUED; entry.seekAcknowledged = false; entry.seek.clear();
                entry.joining = false; entry.correcting = false;   // everybody goes to the same place now
                entry.seekDeadlineMs = clock.getAsLong() + STARTUP_SEEK_TIMEOUT_MS;
            } else entry.queuedPlayback = action;
            if (entry.state.ready()) flush(entry);
        }
    }

    private void expireSeek(Entry entry) {
        if (entry.seekState == SeekState.QUEUED && clock.getAsLong() >= entry.seekDeadlineMs) settle(entry, SeekState.EXPIRED);
        else if (entry.seekState == SeekState.DISPATCHED && clock.getAsLong() >= entry.seekDeadlineMs) settle(entry, SeekState.UNCONFIRMED);
    }

    private void flush(Entry entry) {
        expireSeek(entry);
        try {
            if (entry.seekState == SeekState.QUEUED) {
                entry.seekState = SeekState.DISPATCHED; // dispatch is not evidence of arrival
                entry.seekDeadlineMs = clock.getAsLong() + SeekTarget.GIVE_UP_MS;
                entry.receiver.watchClosely(true);
                entry.receiver.control("seek", entry.seekTargetMs);
            }
            if (!entry.stopped && !entry.queuedPlayback.isEmpty()) {
                String action = entry.queuedPlayback; entry.queuedPlayback = "";
                entry.receiver.control(action, 0);
            }
        } catch (RuntimeException failure) {
            entry.queuedPlayback = ""; entry.state = State.FAILED;
            if (pending(entry)) settle(entry, SeekState.FAILED);
            entry.detail = failure.getMessage() == null ? "" : failure.getMessage();
            stop(entry);
        }
    }

    synchronized void remove(String id) {
        Entry entry = entries.remove(id);
        if (entry != null) stop(entry);
    }

    private void stop(Entry entry) {
        if (entry.stopped) return;
        entry.stopped = true;
        try { entry.receiver.stop(); } catch (RuntimeException ignored) { }
    }

    @Override public synchronized void close() {
        if (closed) return;
        closed = true;
        for (String id : new ArrayList<>(entries.keySet())) remove(id);
    }
}
