package com.gathin.tvhome;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Owns independent receiver operations; receiver callbacks describe observed, not requested, state. */
final class StreamBroadcast implements AutoCloseable {
    enum State { CONNECTING, BUFFERING, PLAYING, PAUSED, FAILED, ENDED }
    interface Observer { void update(State state, String detail); }
    interface Receiver {
        /** Begin asynchronously; implementations report connection and playback through the observer. */
        void start(Observer observer);
        void control(String action, long positionMs);
        /** Stop only playback owned by this receiver and release its resources. */
        void stop();
    }
    static final class Status {
        final String id, name, detail;
        final State state;
        Status(String id, String name, State state, String detail) {
            this.id = id; this.name = name; this.state = state; this.detail = detail;
        }
    }
    private static final class Entry {
        final String id, name;
        final Receiver receiver;
        State state = State.CONNECTING;
        String detail = "";
        boolean stopped;
        Entry(String id, String name, Receiver receiver) { this.id = id; this.name = name; this.receiver = receiver; }
    }
    private final Map<String, Entry> entries = new LinkedHashMap<>();
    private boolean closed;

    synchronized void add(String id, String name, Receiver receiver) {
        if (closed) throw new IllegalStateException("Broadcast is closed");
        if (id == null || id.isEmpty() || name == null || receiver == null) throw new IllegalArgumentException("Missing screen");
        if (entries.containsKey(id)) throw new IllegalArgumentException("Screen already exists");
        Entry entry = new Entry(id, name, receiver); entries.put(id, entry);
        try { receiver.start((state, detail) -> update(entry, state, detail)); }
        catch (RuntimeException failure) { update(entry, State.FAILED, failure.getMessage()); stop(entry); }
    }

    private synchronized void update(Entry entry, State state, String detail) {
        if (entries.get(entry.id) != entry || entry.stopped || state == null) return;
        entry.state = state; entry.detail = detail == null ? "" : detail;
    }

    synchronized List<Status> statuses() {
        List<Status> result = new ArrayList<>();
        for (Entry entry : entries.values()) result.add(new Status(entry.id, entry.name, entry.state, entry.detail));
        return result;
    }

    /** A command failure belongs to that screen; the remaining screens still receive the command. */
    synchronized void control(String action, long positionMs) {
        for (Entry entry : entries.values()) {
            if (entry.state != State.PLAYING && entry.state != State.PAUSED) continue;
            try { entry.receiver.control(action, positionMs); }
            catch (RuntimeException failure) { update(entry, State.FAILED, failure.getMessage()); }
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
