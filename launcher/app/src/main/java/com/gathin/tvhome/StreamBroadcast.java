package com.gathin.tvhome;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.LongSupplier;

/** Owns independent receiver operations; receiver callbacks describe observed, not requested, state. */
final class StreamBroadcast implements AutoCloseable {
    enum State { CONNECTING, BUFFERING, PLAYING, PAUSED, FAILED, ENDED }
    enum SeekState { NONE, QUEUED, DISPATCHED, UNCONFIRMED, EXPIRED, FAILED }
    static final int MAX_SCREENS = 8;
    static final long STARTUP_SEEK_TIMEOUT_MS = 30_000;
    interface Observer { void update(State state, String detail); }
    interface Receiver {
        /** Begin asynchronously; implementations report connection and playback through the observer. */
        void start(Observer observer);
        /** Enqueue work and return promptly; network I/O belongs to the receiver. */
        void control(String action, long positionMs);
        /** Stop only playback owned by this receiver and release its resources. */
        void stop();
    }
    static final class Status {
        final String id, name, detail;
        final State state;
        final SeekState seekState;
        final long seekTargetMs;
        final String queuedPlayback;
        Status(String id, String name, State state, String detail, SeekState seekState, long seekTargetMs, String queuedPlayback) {
            this.id = id; this.name = name; this.state = state; this.detail = detail;
            this.seekState = seekState; this.seekTargetMs = seekTargetMs; this.queuedPlayback = queuedPlayback;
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
        String queuedPlayback = "";
        Entry(String id, String name, Receiver receiver) { this.id = id; this.name = name; this.receiver = receiver; }
    }
    private final Map<String, Entry> entries = new LinkedHashMap<>();
    private final LongSupplier clock;
    private boolean closed;
    private String playbackIntent = "";

    StreamBroadcast() { this(() -> System.nanoTime() / 1_000_000); }
    StreamBroadcast(LongSupplier clock) { if (clock == null) throw new IllegalArgumentException("Missing clock"); this.clock = clock; }

    synchronized void add(String id, String name, Receiver receiver) {
        if (closed) throw new IllegalStateException("Broadcast is closed");
        if (id == null || id.isEmpty() || name == null || receiver == null) throw new IllegalArgumentException("Missing screen");
        if (entries.containsKey(id)) throw new IllegalArgumentException("Screen already exists");
        if (entries.size() >= MAX_SCREENS) throw new IllegalStateException("Too many screens");
        Entry entry = new Entry(id, name, receiver); entry.queuedPlayback = playbackIntent; entries.put(id, entry);
        try { receiver.start((state, detail) -> update(entry, state, detail)); }
        catch (RuntimeException failure) { update(entry, State.FAILED, failure.getMessage()); stop(entry); }
    }

    private synchronized void update(Entry entry, State state, String detail) {
        if (entries.get(entry.id) != entry || entry.stopped || state == null) return;
        entry.state = state; entry.detail = detail == null ? "" : detail;
        expireSeek(entry);
        if (state == State.PLAYING || state == State.PAUSED) flush(entry);
        else if (state == State.FAILED || state == State.ENDED) {
            entry.queuedPlayback = "";
            if (entry.seekState == SeekState.QUEUED || entry.seekState == SeekState.DISPATCHED) entry.seekState = SeekState.FAILED;
            stop(entry);
        }
    }

    synchronized List<Status> statuses() {
        List<Status> result = new ArrayList<>();
        for (Entry entry : entries.values()) {
            expireSeek(entry);
            result.add(new Status(entry.id, entry.name, entry.state, entry.detail, entry.seekState, entry.seekTargetMs, entry.queuedPlayback));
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
                entry.seekTargetMs = positionMs; entry.seekState = SeekState.QUEUED;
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
