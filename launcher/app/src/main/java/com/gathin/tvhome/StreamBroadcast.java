package com.gathin.tvhome;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.LongSupplier;

/** Owns independent receiver operations; receiver callbacks describe observed, not requested, state. */
final class StreamBroadcast implements AutoCloseable {
    enum State { CONNECTING, BUFFERING, PLAYING, PAUSED, FAILED, ENDED, BUSY, APPROVAL_EXPIRED, TAKEN_OVER, IDENTITY_CHANGED }
    enum SeekState { NONE, QUEUED, DISPATCHED, ARRIVED, UNCONFIRMED, EXPIRED, FAILED }
    static final int MAX_SCREENS = 8;
    static final long STARTUP_SEEK_TIMEOUT_MS = 30_000;
    static final long POSITION_FRESH_MS = 5_000;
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
        Entry(String id, String name, Receiver receiver) { this.id = id; this.name = name; this.receiver = receiver; }
    }
    private final Map<String, Entry> entries = new LinkedHashMap<>();
    private final LongSupplier clock;
    private boolean closed;
    private String playbackIntent = "";
    private String referenceId = "";

    StreamBroadcast() { this(() -> System.nanoTime() / 1_000_000); }
    StreamBroadcast(LongSupplier clock) { if (clock == null) throw new IllegalArgumentException("Missing clock"); this.clock = clock; }

    synchronized void add(String id, String name, Receiver receiver) {
        add(id, name, receiver, null);
    }

    /** Join at a freshly observed reference position, or leave the group untouched. */
    synchronized void addAtReference(String id, String name, Receiver receiver) {
        Reference reference = reference();
        if (reference == null) throw new IllegalStateException("Reference position unavailable");
        add(id, name, receiver, reference.positionMs);
    }

    /** Keep the failed row if a reference is no longer available. */
    synchronized void retry(String id, String name, Receiver receiver, boolean atReference) {
        if (!entries.containsKey(id)) throw new IllegalArgumentException("Unknown screen");
        Reference reference = atReference ? reference() : null;
        if (atReference && reference == null) throw new IllegalStateException("Reference position unavailable");
        remove(id);
        add(id, name, receiver, reference == null ? null : reference.positionMs);
    }

    private void add(String id, String name, Receiver receiver, Long initialPosition) {
        if (closed) throw new IllegalStateException("Broadcast is closed");
        if (id == null || id.isEmpty() || name == null || receiver == null) throw new IllegalArgumentException("Missing screen");
        if (entries.containsKey(id)) throw new IllegalArgumentException("Screen already exists");
        if (entries.size() >= MAX_SCREENS) throw new IllegalStateException("Too many screens");
        Entry entry = new Entry(id, name, receiver); entry.queuedPlayback = playbackIntent;
        if (initialPosition != null) {
            Entry reference = entries.get(referenceId);
            if (entry.queuedPlayback.isEmpty() && reference != null && reference.state == State.PAUSED) entry.queuedPlayback = "pause";
            entry.seekState = SeekState.QUEUED; entry.seekTargetMs = initialPosition;
            entry.seekDeadlineMs = clock.getAsLong() + STARTUP_SEEK_TIMEOUT_MS;
        }
        entries.put(id, entry);
        try { receiver.start(new Observer() {
            public void update(State state, String detail) { StreamBroadcast.this.update(entry, state, detail); }
            public void position(long position, long length) { StreamBroadcast.this.position(entry, position, length); }
            public void seekAccepted(long position) { StreamBroadcast.this.seekAccepted(entry, position); }
            public void volume(boolean available, int level, boolean muted, long generation, boolean failed, boolean playbackVolume) {
                StreamBroadcast.this.volumeObserved(entry, available, level, muted, generation, failed, playbackVolume);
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
    }

    synchronized void volume(String id, String action, int level) {
        if (closed) throw new IllegalStateException("Broadcast is closed");
        if (!"set".equals(action) && !"mute".equals(action) && !"unmute".equals(action)) throw new IllegalArgumentException("Unknown volume action");
        if ("set".equals(action) && (level < 0 || level > 100)) throw new IllegalArgumentException("Invalid volume");
        Entry entry = entries.get(id);
        if (entry == null || entry.stopped || !entry.volumeAvailable || (entry.state != State.PLAYING && entry.state != State.PAUSED))
            throw new IllegalStateException("Screen volume unavailable");
        long generation = ++entry.volumeGeneration;
        entry.volumePending = generation; entry.volumeFailed = false;
        entry.volumeAction = action; entry.volumeTarget = level;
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
        expireSeek(entry);
        if (entry.seekState == SeekState.DISPATCHED && entry.seekAcknowledged && (entry.state == State.PLAYING || entry.state == State.PAUSED)
                && entry.seek.status(position, entry.state == State.PLAYING, clock.getAsLong()) == SeekTarget.Outcome.ARRIVED) {
            entry.seekState = SeekState.ARRIVED; entry.seekAcknowledged = false;
        }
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
        if (entry == null || entry.stopped || (entry.state != State.PLAYING && entry.state != State.PAUSED) || entry.positionMs < 0) return false;
        if (entry.seekState == SeekState.QUEUED || entry.seekState == SeekState.DISPATCHED || entry.seekState == SeekState.UNCONFIRMED) return false;
        long age = clock.getAsLong() - entry.positionObservedAt;
        return age >= 0 && age <= POSITION_FRESH_MS;
    }

    private synchronized void update(Entry entry, State state, String detail) {
        if (entries.get(entry.id) != entry || entry.stopped || state == null) return;
        boolean wasReady = entry.state == State.PLAYING || entry.state == State.PAUSED;
        if (!wasReady || (state != State.PLAYING && state != State.PAUSED)) entry.positionMs = -1;
        entry.state = state; entry.detail = detail == null ? "" : detail;
        expireSeek(entry);
        if (state == State.PLAYING || state == State.PAUSED) flush(entry);
        else if (state == State.FAILED || state == State.ENDED || state == State.BUSY || state == State.APPROVAL_EXPIRED
                || state == State.TAKEN_OVER || state == State.IDENTITY_CHANGED) {
            entry.queuedPlayback = "";
            entry.volumeAvailable = false; entry.volumePending = 0;
            if (entry.seekState == SeekState.QUEUED || entry.seekState == SeekState.DISPATCHED) entry.seekState = SeekState.FAILED;
            stop(entry);
        }
    }

    synchronized List<Status> statuses() {
        List<Status> result = new ArrayList<>();
        for (Entry entry : entries.values()) {
            expireSeek(entry);
            result.add(new Status(entry.id, entry.name, entry.state, entry.detail, entry.seekState, entry.seekTargetMs, entry.queuedPlayback,
                entry.positionMs, entry.lengthMs, entry.positionObservedAt,
                entry.volumeAvailable && (entry.state == State.PLAYING || entry.state == State.PAUSED), entry.volumeLevel,
                entry.volumeMuted, entry.volumePending != 0, entry.volumeFailed, entry.playbackVolume, entry.volumeAction, entry.volumeTarget));
        }
        return result;
    }

    /** A command failure belongs to that screen; the remaining screens still receive the command. */
    synchronized void control(String action, long positionMs) {
        if (closed) throw new IllegalStateException("Broadcast is closed");
        if (!"seek".equals(action) && !"pause".equals(action) && !"play".equals(action)) throw new IllegalArgumentException("Unknown group action");
        if ("seek".equals(action) && positionMs < 0) throw new IllegalArgumentException("Negative seek position");
        if (!"seek".equals(action)) playbackIntent = action;
        for (Entry entry : entries.values()) {
            if (entry.stopped || entry.state == State.FAILED || entry.state == State.ENDED) continue;
            if ("seek".equals(action)) {
                entry.seekTargetMs = positionMs; entry.seekState = SeekState.QUEUED; entry.seekAcknowledged = false; entry.seek.clear();
                entry.seekDeadlineMs = clock.getAsLong() + STARTUP_SEEK_TIMEOUT_MS;
            } else entry.queuedPlayback = action;
            if (entry.state == State.PLAYING || entry.state == State.PAUSED) flush(entry);
        }
    }

    private void expireSeek(Entry entry) {
        if (entry.seekState == SeekState.QUEUED && clock.getAsLong() >= entry.seekDeadlineMs) entry.seekState = SeekState.EXPIRED;
        else if (entry.seekState == SeekState.DISPATCHED && clock.getAsLong() >= entry.seekDeadlineMs) entry.seekState = SeekState.UNCONFIRMED;
    }

    private void flush(Entry entry) {
        expireSeek(entry);
        try {
            if (entry.seekState == SeekState.QUEUED) {
                entry.seekState = SeekState.DISPATCHED; // dispatch is not evidence of arrival
                entry.seekDeadlineMs = clock.getAsLong() + SeekTarget.GIVE_UP_MS;
                entry.receiver.control("seek", entry.seekTargetMs);
            }
            if (!entry.stopped && !entry.queuedPlayback.isEmpty()) {
                String action = entry.queuedPlayback; entry.queuedPlayback = "";
                entry.receiver.control(action, 0);
            }
        } catch (RuntimeException failure) {
            if (entry.seekState == SeekState.QUEUED || entry.seekState == SeekState.DISPATCHED) entry.seekState = SeekState.FAILED;
            entry.queuedPlayback = ""; entry.state = State.FAILED;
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
