package com.gathin.tvhome;

import java.net.InetAddress;
import java.net.URI;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;
import org.json.JSONObject;

/** In-memory, separately checked phone approvals; never put tokens in saved UI state. */
final class ScreenApprovals {
    private static final ScheduledExecutorService EXPIRY = Executors.newSingleThreadScheduledExecutor(runnable -> {
        Thread worker = new Thread(runnable, "screen-approval-expiry"); worker.setDaemon(true); return worker;
    });
    enum State { CHECKING, READY, EXPIRED, IDENTITY_CHANGED, UNREACHABLE }
    interface Check { LocalHttp.Answer status(InetAddress address, int port, String deviceId, String token) throws Exception; }
    static final class Screen {
        final String id, name;
        final State state;
        final InetAddress address;
        Screen(Entry entry) { this(entry.id, entry.name, entry.state, entry.address); }
        Screen(String id, String name, State state, InetAddress address) { this.id = id; this.name = name; this.state = state; this.address = address; }
    }
    private static final class Entry {
        final String id, name;
        String token;
        final InetAddress address;
        final int port;
        State state = State.CHECKING;
        long deadline;
        Entry(String id, String name, String token, InetAddress address, int port) {
            this.id = id; this.name = name; this.token = token; this.address = address; this.port = port;
        }
    }
    private final Map<String, Entry> entries = new LinkedHashMap<>();
    private final Executor executor;
    private final Check check;
    private final LongSupplier clock;

    ScreenApprovals(LongSupplier clock) {
        this(clock, new ThreadPoolExecutor(4, 4, 0, TimeUnit.MILLISECONDS, new ArrayBlockingQueue<>(16), runnable -> {
            Thread worker = new Thread(runnable, "screen-approval"); worker.setDaemon(true); return worker;
        }), (address, port, deviceId, token) -> {
            LocalHttp.Answer probe = LocalHttp.postJson(address.getHostAddress(), port, "/api/status", "", "{}");
            if (probe.status != 200) return probe;
            if (!deviceId.equals(new JSONObject(probe.body).optString("tvId", ""))) return new LocalHttp.Answer(412, "{}");
            return LocalHttp.postJson(address.getHostAddress(), port, "/api/status", token, "{}");
        });
    }

    ScreenApprovals(LongSupplier clock, Executor executor, Check check) {
        if (clock == null || executor == null || check == null) throw new IllegalArgumentException("Missing approval input");
        this.clock = clock; this.executor = executor; this.check = check;
    }

    /** A link is a candidate only; the target verifies both approval and identity. */
    void offer(String id, String name, String url, String token) {
        if (id == null || !id.matches("[A-Za-z0-9_-]{1,128}") || name == null || name.isBlank() || name.length() > 128
                || token == null || !token.matches("[A-Za-z0-9_-]{1,200}")) throw new IllegalArgumentException("Invalid screen approval");
        URI uri;
        try { uri = URI.create(url); } catch (RuntimeException invalid) { throw new IllegalArgumentException("Invalid screen address", invalid); }
        if (!"http".equals(uri.getScheme()) || uri.getHost() == null || uri.getUserInfo() != null || uri.getPort() < 1
                || uri.getPort() > 65535 || uri.getQuery() != null || uri.getFragment() != null
                || (uri.getRawPath() != null && !uri.getRawPath().isEmpty())) throw new IllegalArgumentException("Invalid screen address");
        InetAddress address = localAddress(uri.getHost());
        Entry entry = new Entry(id, name, token, address, uri.getPort());
        synchronized (this) {
            if (!entries.containsKey(id) && entries.size() >= StreamScreens.MAX_SCREENS) entries.values().removeIf(old -> old.state != State.READY);   // make room by forgetting approvals that no longer work
            if (!entries.containsKey(id) && entries.size() >= StreamScreens.MAX_SCREENS) throw new IllegalStateException("Too many screens");
            Entry old = entries.put(id, entry);
            if (old != null) old.token = null;
        }
        try { executor.execute(() -> verify(entry)); }
        catch (RejectedExecutionException unavailable) { synchronized (this) { if (entries.get(id) == entry) { entry.state = State.UNREACHABLE; entry.token = null; } } }
    }

    private static InetAddress localAddress(String host) {
        String[] parts = host.split("\\.", -1);
        if (parts.length != 4) throw new IllegalArgumentException("Invalid screen address");
        byte[] bytes = new byte[4];
        try {
            for (int i = 0; i < 4; i++) {
                if (!parts[i].matches("0|[1-9][0-9]{0,2}")) throw new IllegalArgumentException("Invalid screen address");
                int value = Integer.parseInt(parts[i]);
                if (value > 255) throw new IllegalArgumentException("Invalid screen address");
                bytes[i] = (byte) value;
            }
            InetAddress address = InetAddress.getByAddress(bytes);
            if (!address.isSiteLocalAddress()) throw new IllegalArgumentException("Screen is not on the local network");
            return address;
        } catch (java.net.UnknownHostException impossible) { throw new IllegalArgumentException("Invalid screen address", impossible); }
    }

    private void verify(Entry entry) {
        String token;
        synchronized (this) {
            if (entries.get(entry.id) != entry || entry.token == null) return;
            token = entry.token;
        }
        State state; long remaining = 0;
        try {
            LocalHttp.Answer answer = check.status(entry.address, entry.port, entry.id, token);
            if (answer.status != 200) state = answer.status == 403 ? State.EXPIRED : answer.status == 412 ? State.IDENTITY_CHANGED : State.UNREACHABLE;
            else {
                JSONObject body = new JSONObject(answer.body);
                if (!entry.id.equals(body.optString("tvId", ""))) state = State.IDENTITY_CHANGED;
                else if (!"approved".equals(body.optString("status", "")) || (remaining = body.optLong("remaining", 0)) <= 0) state = State.EXPIRED;
                else state = State.READY;
            }
        } catch (Exception unavailable) { state = State.UNREACHABLE; }
        synchronized (this) {
            if (entries.get(entry.id) != entry) return;
            entry.state = state;
            if (state == State.READY) {
                long lifetime = Math.min(remaining, PhoneEditorSession.IDLE);
                entry.deadline = clock.getAsLong() + lifetime;
                EXPIRY.schedule(() -> { synchronized (ScreenApprovals.this) { if (entries.get(entry.id) == entry) expire(entry); } }, lifetime, TimeUnit.MILLISECONDS);
            } else entry.token = null;
        }
    }

    synchronized List<Screen> screens() {
        List<Screen> result = new ArrayList<>();
        for (Entry entry : entries.values()) { expire(entry); result.add(new Screen(entry)); }
        return result;
    }

    synchronized StreamSession.Target target(String id, boolean replaceApproved) {
        Entry entry = entries.get(id);
        if (entry == null) throw new IllegalArgumentException("Unknown screen");
        expire(entry);
        if (entry.state != State.READY) throw new IllegalStateException("Screen approval unavailable");
        return new StreamSession.Target("homeboard:" + entry.id, entry.id, entry.name, entry.address, entry.port, entry.token, replaceApproved);
    }

    synchronized void remove(String id) { Entry removed = entries.remove(id); if (removed != null) removed.token = null; }
    private void expire(Entry entry) {
        if (entry.state != State.READY || clock.getAsLong() < entry.deadline) return;
        // Status is read-only: a live stream may have extended its approval, but this check does not.
        entry.state = State.CHECKING;
        try { executor.execute(() -> verify(entry)); }
        catch (RejectedExecutionException unavailable) { entry.state = State.UNREACHABLE; entry.token = null; }
    }
}
