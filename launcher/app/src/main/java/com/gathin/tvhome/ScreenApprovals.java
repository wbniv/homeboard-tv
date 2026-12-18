package com.gathin.tvhome;

import android.content.Context;
import android.content.SharedPreferences;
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
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Separately checked phone approvals; never put tokens in saved UI state. The TVs this phone approved are remembered (id, name, address and
 * when last approved) so a new process lists them as expired; their tokens live in memory only (docs/plans/2026-12-18-stream-screens-remembered.md).
 */
final class ScreenApprovals {
    private static final ScheduledExecutorService EXPIRY = Executors.newSingleThreadScheduledExecutor(runnable -> {
        Thread worker = new Thread(runnable, "screen-approval-expiry"); worker.setDaemon(true); return worker;
    });
    enum State { CHECKING, READY, EXPIRED, IDENTITY_CHANGED, UNREACHABLE }
    interface Check { LocalHttp.Answer status(InetAddress address, int port, String deviceId, String token) throws Exception; }
    /** Where the remembered TVs are kept: a JSON list without tokens. */
    interface Store { String load(); void save(String json); }
    private static final Store FORGETFUL = new Store() { @Override public String load() { return ""; } @Override public void save(String json) { } };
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
        long approvedAt;   // wall-clock time of the last approval; 0 for a TV never approved, which is not remembered
        Entry(String id, String name, String token, InetAddress address, int port) {
            this.id = id; this.name = name; this.token = token; this.address = address; this.port = port;
        }
    }
    private final Map<String, Entry> entries = new LinkedHashMap<>();
    private final Executor executor;
    private final Check check;
    private final LongSupplier clock, wall;
    private Store store = FORGETFUL;

    ScreenApprovals(LongSupplier clock) {
        this(clock, System::currentTimeMillis, new ThreadPoolExecutor(4, 4, 0, TimeUnit.MILLISECONDS, new ArrayBlockingQueue<>(16), runnable -> {
            Thread worker = new Thread(runnable, "screen-approval"); worker.setDaemon(true); return worker;
        }), (address, port, deviceId, token) -> {
            LocalHttp.Answer probe = LocalHttp.postJson(address.getHostAddress(), port, "/api/status", "", "{}");
            if (probe.status != 200) return probe;
            if (!deviceId.equals(new JSONObject(probe.body).optString("tvId", ""))) return new LocalHttp.Answer(412, "{}");
            return LocalHttp.postJson(address.getHostAddress(), port, "/api/status", token, "{}");
        });
    }

    ScreenApprovals(LongSupplier clock, Executor executor, Check check) { this(clock, System::currentTimeMillis, executor, check); }

    ScreenApprovals(LongSupplier clock, LongSupplier wall, Executor executor, Check check) {
        if (clock == null || wall == null || executor == null || check == null) throw new IllegalArgumentException("Missing approval input");
        this.clock = clock; this.wall = wall; this.executor = executor; this.check = check;
    }

    /** The app's own store for remembered TVs. */
    static Store saved(Context context) {
        SharedPreferences prefs = context.getApplicationContext().getSharedPreferences("screen_approvals", Context.MODE_PRIVATE);
        return new Store() {
            @Override public String load() { return prefs.getString("remembered", ""); }
            @Override public void save(String json) { prefs.edit().putString("remembered", json).apply(); }
        };
    }

    /** Lists the TVs approved before this process, each expired, and keeps the list from now on. Only the first store counts. */
    synchronized void remember(Store saved) {
        if (store != FORGETFUL || saved == null) return;
        store = saved;
        JSONArray list;
        try { String json = saved.load(); list = new JSONArray(json == null || json.isEmpty() ? "[]" : json); }
        catch (RuntimeException | JSONException unreadable) { list = new JSONArray(); }
        for (int i = 0; i < list.length() && entries.size() < StreamScreens.MAX_SCREENS; i++) {
            try {
                JSONObject tv = list.getJSONObject(i);
                String id = tv.getString("id"), name = tv.getString("name");
                int port = tv.getInt("port"); long approved = tv.getLong("approved");
                if (!id.matches("[A-Za-z0-9_-]{1,128}") || name.isBlank() || name.length() > 128 || port < 1 || port > 65535 || approved <= 0 || entries.containsKey(id)) continue;
                Entry entry = new Entry(id, name, null, localAddress(tv.getString("address")), port);
                entry.state = State.EXPIRED; entry.approvedAt = approved;
                entries.put(id, entry);
            } catch (JSONException | IllegalArgumentException unusable) { /* the others still count */ }
        }
        save();
    }

    /** What is remembered: never a token. */
    private void save() {
        JSONArray list = new JSONArray();
        try {
            for (Entry entry : entries.values()) if (entry.approvedAt > 0) list.put(new JSONObject().put("id", entry.id).put("name", entry.name)
                .put("address", entry.address.getHostAddress()).put("port", entry.port).put("approved", entry.approvedAt));
            store.save(list.toString());
        } catch (JSONException | RuntimeException unsaved) { /* it is still listed until the app ends */ }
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
            if (!entries.containsKey(id) && entries.size() >= StreamScreens.MAX_SCREENS) {
                Entry oldest = null;   // make room by forgetting the TV approved longest ago that does not work now
                for (Entry e : entries.values()) if (e.state != State.READY && (oldest == null || e.approvedAt < oldest.approvedAt)) oldest = e;
                if (oldest == null) throw new IllegalStateException("Too many screens");
                entries.remove(oldest.id); oldest.token = null; save();
            }
            Entry old = entries.put(id, entry);
            if (old != null) { old.token = null; entry.approvedAt = old.approvedAt; }   // still remembered while the new code is checked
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
                entry.approvedAt = wall.getAsLong();
                // A different TV answering at an old TV's address has replaced it there.
                entries.values().removeIf(other -> { boolean gone = other != entry && other.address.equals(entry.address); if (gone) other.token = null; return gone; });
                save();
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

    synchronized void remove(String id) { Entry removed = entries.remove(id); if (removed != null) { removed.token = null; save(); } }
    private void expire(Entry entry) {
        if (entry.state != State.READY || clock.getAsLong() < entry.deadline) return;
        // Status is read-only: a live stream may have extended its approval, but this check does not.
        entry.state = State.CHECKING;
        try { executor.execute(() -> verify(entry)); }
        catch (RejectedExecutionException unavailable) { entry.state = State.UNREACHABLE; entry.token = null; }
    }
}
