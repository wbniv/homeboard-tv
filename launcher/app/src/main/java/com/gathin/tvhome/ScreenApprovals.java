package com.gathin.tvhome;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;
import java.net.InetAddress;
import java.net.URI;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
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
 * when last approved) so a new process lists them (docs/plans/2026-12-18-stream-screens-remembered.md); their tokens live in memory only.
 *
 * <p>A scan from this app also pairs the phone with that TV (docs/plans/2026-12-19-prefer-homeboard-pairing.md): a P-256 key in the
 * Keystore, one per TV, whose public half the TV keeps, and the TV's own public key pinned here. A paired TV is renewed silently with a
 * signed challenge whenever its short session is gone, so it stays usable until it is removed on the TV or forgotten here. What is saved is
 * public: the pairing's id and the TV's public key, never a token and never a private key.
 */
final class ScreenApprovals {
    private static final String TAG = "HomeboardPairing";
    private static final ScheduledExecutorService EXPIRY = Executors.newSingleThreadScheduledExecutor(runnable -> {
        Thread worker = new Thread(runnable, "screen-approval-expiry"); worker.setDaemon(true); return worker;
    });
    /** Backoff for a paired TV that is not open, while the page is in front: 10 s, 20 s, 40 s, then every 60 s. */
    static final long FIRST_RETRY = 10_000, LAST_RETRY = 60_000;
    enum State { CHECKING, READY, EXPIRED, NOT_OPEN, REMOVED, IDENTITY_CHANGED }
    interface Check { LocalHttp.Answer status(InetAddress address, int port, String deviceId, String token) throws Exception; }
    /** A JSON POST to a TV's phone link; the token may be empty. */
    interface Net { LocalHttp.Answer post(InetAddress address, int port, String path, String token, String json) throws Exception; }
    /** Where the remembered TVs are kept: a JSON list without tokens. */
    interface Store { String load(); void save(String json); }
    /** Told when anything listed changes, and when a scan has paired or could not. Called on a worker thread. */
    interface Listener { void changed(); default void paired(String name, boolean full) { } }
    private static final Store FORGETFUL = new Store() { @Override public String load() { return ""; } @Override public void save(String json) { } };
    static final class Screen {
        final String id, name;
        final State state;
        final InetAddress address;
        final boolean paired;
        Screen(Entry entry) { this(entry.id, entry.name, entry.state, entry.address, entry.pairId != null); }
        Screen(String id, String name, State state, InetAddress address) { this(id, name, state, address, false); }
        Screen(String id, String name, State state, InetAddress address, boolean paired) { this.id = id; this.name = name; this.state = state; this.address = address; this.paired = paired; }
    }
    private static final class Entry {
        final String id, name;
        String token;
        InetAddress address;
        final int port;
        State state = State.CHECKING;
        long deadline;
        long approvedAt;   // wall-clock time of the last approval; 0 for a TV never approved, which is not remembered
        String pairId, tvKey;   // both set once paired; public values only
        boolean renewing;
        long nextTry, delay = FIRST_RETRY;
        Entry(String id, String name, String token, InetAddress address, int port) {
            this.id = id; this.name = name; this.token = token; this.address = address; this.port = port;
        }
        String alias() { return "pair:" + id; }
    }
    /** What one renewal found. */
    private static final class Outcome {
        final State state; final String token; final long remaining; final InetAddress at;
        Outcome(State state, String token, long remaining, InetAddress at) { this.state = state; this.token = token; this.remaining = remaining; this.at = at; }
    }
    private final Map<String, Entry> entries = new LinkedHashMap<>();
    private final Executor executor;
    private final Check check;
    private final Net net;
    private final LongSupplier clock, wall;
    private Store store = FORGETFUL;
    private PairingKeys keys;
    private String phoneName = "Phone";
    private volatile Listener listener;
    /** The addresses of the Cast screens now on the network: where a paired TV that moved may be. */
    private Set<InetAddress> castAddresses = new LinkedHashSet<>();

    ScreenApprovals(LongSupplier clock) {
        this(clock, System::currentTimeMillis, new ThreadPoolExecutor(4, 4, 0, TimeUnit.MILLISECONDS, new ArrayBlockingQueue<>(16), runnable -> {
            Thread worker = new Thread(runnable, "screen-approval"); worker.setDaemon(true); return worker;
        }), (address, port, deviceId, token) -> {
            LocalHttp.Answer probe = LocalHttp.postJson(address.getHostAddress(), port, "/api/status", "", "{}");
            if (probe.status != 200) return probe;
            if (!deviceId.equals(new JSONObject(probe.body).optString("tvId", ""))) return new LocalHttp.Answer(412, "{}");
            return LocalHttp.postJson(address.getHostAddress(), port, "/api/status", token, "{}");
        }, (address, port, path, token, json) -> LocalHttp.postJson(address.getHostAddress(), port, path, token, json), null);
    }

    ScreenApprovals(LongSupplier clock, Executor executor, Check check) { this(clock, System::currentTimeMillis, executor, check); }

    ScreenApprovals(LongSupplier clock, LongSupplier wall, Executor executor, Check check) {
        this(clock, wall, executor, check, (address, port, path, token, json) -> { throw new java.io.IOException("No network in this test"); }, null);
    }

    ScreenApprovals(LongSupplier clock, LongSupplier wall, Executor executor, Check check, Net net, PairingKeys keys) {
        if (clock == null || wall == null || executor == null || check == null || net == null) throw new IllegalArgumentException("Missing approval input");
        this.clock = clock; this.wall = wall; this.executor = executor; this.check = check; this.net = net; this.keys = keys;
    }

    /** The app's own store for remembered TVs. */
    static Store saved(Context context) {
        SharedPreferences prefs = context.getApplicationContext().getSharedPreferences("screen_approvals", Context.MODE_PRIVATE);
        return new Store() {
            @Override public String load() { return prefs.getString("remembered", ""); }
            @Override public void save(String json) { prefs.edit().putString("remembered", json).apply(); }
        };
    }

    /** Pairs from now on, with keys from {@code keys} and this phone's name as the TV will list it. The first call counts. */
    synchronized void pairWith(PairingKeys keys, String phoneName) {
        if (this.keys == null && keys != null) this.keys = keys;
        if (phoneName != null && !phoneName.isBlank()) this.phoneName = phoneName;
    }

    void listen(Listener listener) { this.listener = listener; }
    private void changed() { Listener l = listener; if (l != null) l.changed(); }

    /**
     * Lists the TVs approved before this process and keeps the list from now on. Only the first store counts. A paired TV is checked at once
     * and renewed with no scan; one never paired is listed as expired.
     */
    void remember(Store saved) {
        List<Entry> renew = new ArrayList<>();
        synchronized (this) {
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
                    String pairId = tv.optString("pairId", ""), tvKey = tv.optString("tvKey", "");
                    if (keys != null && PairingCrypto.field(pairId) && !tvKey.isEmpty()) {
                        try { PairingCrypto.publicKey(tvKey); entry.pairId = pairId; entry.tvKey = tvKey; entry.state = State.CHECKING; renew.add(entry); }
                        catch (IllegalArgumentException badKey) { /* listed as never paired */ }
                    }
                    entries.put(id, entry);
                } catch (JSONException | IllegalArgumentException unusable) { /* the others still count */ }
            }
            save();
        }
        for (Entry entry : renew) startRenewal(entry);
    }

    /** What is remembered: never a token, never a private key. */
    private void save() {
        JSONArray list = new JSONArray();
        try {
            for (Entry entry : entries.values()) if (entry.approvedAt > 0) {
                JSONObject tv = new JSONObject().put("id", entry.id).put("name", entry.name)
                    .put("address", entry.address.getHostAddress()).put("port", entry.port).put("approved", entry.approvedAt);
                if (entry.pairId != null) tv.put("pairId", entry.pairId).put("tvKey", entry.tvKey);
                list.put(tv);
            }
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
                entries.remove(oldest.id); discard(oldest); save();
            }
            Entry old = entries.put(id, entry);
            if (old != null) {   // still remembered, and still paired, while the new code is checked
                old.token = null; entry.approvedAt = old.approvedAt;
                if (old.address.equals(address) && old.port == entry.port) { entry.pairId = old.pairId; entry.tvKey = old.tvKey; }
                else if (old.pairId != null && keys != null) keys.delete(old.alias());   // a TV somewhere else pairs again
            }
        }
        try { executor.execute(() -> verify(entry)); }
        catch (RejectedExecutionException unavailable) { synchronized (this) { if (entries.get(id) == entry) { entry.state = State.NOT_OPEN; entry.token = null; } } }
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
            if (answer.status != 200) state = answer.status == 403 ? State.EXPIRED : answer.status == 412 ? State.IDENTITY_CHANGED : State.NOT_OPEN;
            else {
                JSONObject body = new JSONObject(answer.body);
                if (!entry.id.equals(body.optString("tvId", ""))) state = State.IDENTITY_CHANGED;
                else if (!"approved".equals(body.optString("status", "")) || (remaining = body.optLong("remaining", 0)) <= 0) state = State.EXPIRED;
                else state = State.READY;
            }
        } catch (Exception unavailable) { state = State.NOT_OPEN; }
        boolean pair, renew;
        synchronized (this) {
            if (entries.get(entry.id) != entry) return;
            renew = state != State.READY && state != State.IDENTITY_CHANGED && entry.pairId != null;   // a paired TV gets a new session by itself
            if (renew) { entry.token = null; entry.state = State.CHECKING; }
            else ready(entry, state, token, remaining, entry.address);
            pair = state == State.READY && entry.pairId == null && keys != null;
        }
        if (renew) { startRenewal(entry); return; }
        changed();
        if (pair) pair(entry, token);
    }

    /** Records what a check or a renewal found. Holds the lock. */
    private void ready(Entry entry, State state, String token, long remaining, InetAddress at) {
        entry.state = state;
        if (state != State.READY) { entry.token = null; return; }
        entry.token = token; entry.address = at; entry.approvedAt = wall.getAsLong(); entry.delay = FIRST_RETRY; entry.nextTry = 0;
        // A different TV answering at an old TV's address has replaced it there.
        entries.values().removeIf(other -> { boolean gone = other != entry && other.address.equals(entry.address); if (gone) discard(other); return gone; });
        save();
        long lifetime = Math.min(remaining, PhoneEditorSession.IDLE);
        entry.deadline = clock.getAsLong() + lifetime;
        EXPIRY.schedule(() -> { synchronized (ScreenApprovals.this) { if (entries.get(entry.id) == entry) expire(entry); } }, lifetime, TimeUnit.MILLISECONDS);
    }

    /** A TV that is no longer listed: its token goes, and so does its key. Holds the lock. */
    private void discard(Entry entry) {
        entry.token = null;
        if (entry.pairId != null && keys != null) keys.delete(entry.alias());
        entry.pairId = null; entry.tvKey = null;
    }

    /** Pairing, once per TV, right after a scan from this app (part 1). */
    private void pair(Entry entry, String token) {
        PairingKeys with = keys;
        String publicKey;
        try { publicKey = with.create(entry.alias()); }
        catch (Exception noKeystore) { Log.w(TAG, "no pairing key for " + entry.name + ": " + noKeystore.getClass().getSimpleName()); return; }
        boolean done = false, full = false;
        try {
            LocalHttp.Answer answer = net.post(entry.address, entry.port, "/api/pair-phone", token, new JSONObject().put("publicKey", publicKey).put("name", phoneName).toString());
            if (answer.status == 200) {
                JSONObject body = new JSONObject(answer.body);
                String pairId = body.optString("pairId", ""), tvKey = body.optString("tvKey", "");
                if (entry.id.equals(body.optString("tvId", "")) && PairingCrypto.field(pairId)) {
                    PairingCrypto.publicKey(tvKey);
                    synchronized (this) {
                        if (entries.get(entry.id) == entry) { entry.pairId = pairId; entry.tvKey = tvKey; save(); done = true; }
                    }
                }
            } else full = answer.status == 409;
        } catch (Exception refused) { /* the scan still works for this session */ }
        if (!done) with.delete(entry.alias());
        Log.i(TAG, done ? "paired with " + entry.name : full ? "pairing refused by " + entry.name + ": 8 phones paired" : "not paired with " + entry.name);
        Listener l = listener;
        if (l != null && (done || full)) l.paired(entry.name, full);
        changed();
    }

    // ---- silent renewal (part 2) ---------------------------------------------------------------------------

    private void startRenewal(Entry entry) {
        synchronized (this) {
            if (entries.get(entry.id) != entry || entry.pairId == null || entry.renewing) return;
            entry.renewing = true;
        }
        try { executor.execute(() -> renew(entry)); }
        catch (RejectedExecutionException busy) { synchronized (this) { entry.renewing = false; if (entry.state == State.CHECKING) entry.state = State.NOT_OPEN; entry.nextTry = clock.getAsLong() + entry.delay; } }
    }

    private void renew(Entry entry) {
        Entry snapshot; List<InetAddress> tries = new ArrayList<>();
        synchronized (this) {
            snapshot = new Entry(entry.id, entry.name, null, entry.address, entry.port);
            snapshot.pairId = entry.pairId; snapshot.tvKey = entry.tvKey;
            tries.add(entry.address);
            for (InetAddress cast : castAddresses) if (!cast.equals(entry.address)) tries.add(cast);   // a TV that moved: try where Cast screens are
        }
        Outcome found = snapshot.pairId == null ? new Outcome(State.EXPIRED, null, 0, null) : attempt(snapshot, tries);
        synchronized (this) {
            entry.renewing = false;
            notifyAll();
            if (entries.get(entry.id) == entry && snapshot.pairId != null && snapshot.pairId.equals(entry.pairId)) {
                if (found.state == State.REMOVED) {
                    Log.i(TAG, "removed on " + entry.name);
                    if (keys != null) keys.delete(entry.alias());
                    entry.pairId = null; entry.tvKey = null; entry.state = State.REMOVED; entry.token = null; save();
                } else if (found.state == State.READY) {
                    if (!found.at.equals(entry.address)) Log.i(TAG, entry.name + " moved; its new address is kept");
                    ready(entry, State.READY, found.token, found.remaining, found.at);
                } else {
                    entry.state = found.state; entry.token = null;
                    entry.nextTry = clock.getAsLong() + entry.delay; entry.delay = Math.min(entry.delay * 2, LAST_RETRY);
                }
            }
        }
        changed();
    }

    /**
     * One renewal, against the remembered address and then the others. A TV whose signature does not check out is sent nothing more: no phone
     * signature. Nothing here touches the list.
     */
    private Outcome attempt(Entry tv, List<InetAddress> tries) {
        boolean someoneElse = false;
        for (InetAddress at : tries) {
            boolean home = at.equals(tv.address);
            try {
                String phoneNonce = PairingCrypto.nonce();
                LocalHttp.Answer first = net.post(at, tv.port, "/api/paired-session", "", new JSONObject().put("pairId", tv.pairId).put("phoneNonce", phoneNonce).toString());
                if (first.status == 401) { if (unpaired(tv, first, phoneNonce)) return new Outcome(State.REMOVED, null, 0, at); someoneElse |= home; continue; }
                if (first.status != 200) continue;
                JSONObject challenge = new JSONObject(first.body);
                String tvNonce = challenge.optString("tvNonce", "");
                if (!tv.id.equals(challenge.optString("tvId", "")) || !PairingCrypto.field(tvNonce)
                        || !PairingCrypto.verify(tv.tvKey, PairingCrypto.tvChallenge(tv.id, phoneNonce, tvNonce), challenge.optString("signature", ""))) {
                    someoneElse |= home; continue;   // not the TV this phone paired with
                }
                String signature = keys.sign(tv.alias(), PairingCrypto.phoneAnswer(tv.id, tv.pairId, tvNonce));
                LocalHttp.Answer second = net.post(at, tv.port, "/api/paired-session", "", new JSONObject().put("pairId", tv.pairId).put("tvNonce", tvNonce).put("signature", signature).toString());
                if (second.status == 401 && unpaired(tv, second, tvNonce)) return new Outcome(State.REMOVED, null, 0, at);
                if (second.status != 200) return new Outcome(State.NOT_OPEN, null, 0, at);
                JSONObject session = new JSONObject(second.body);
                String token = session.optString("token", "");
                long remaining = session.optLong("remaining", 0);
                if (!token.matches("[A-Za-z0-9_-]{1,200}") || remaining <= 0) return new Outcome(State.NOT_OPEN, null, 0, at);
                return new Outcome(State.READY, token, remaining, at);
            } catch (Exception unavailable) { /* nothing listening there: the next address */ }
        }
        return new Outcome(someoneElse ? State.IDENTITY_CHANGED : State.NOT_OPEN, null, 0, null);
    }

    /** A 401 counts only with the paired TV's signature over our nonce: anyone else saying "unpaired" is ignored. */
    private static boolean unpaired(Entry tv, LocalHttp.Answer answer, String nonce) {
        try {
            JSONObject body = new JSONObject(answer.body);
            return tv.id.equals(body.optString("tvId", "")) && nonce.equals(body.optString("nonce", ""))
                && PairingCrypto.verify(tv.tvKey, PairingCrypto.unpaired(tv.id, nonce), body.optString("signature", ""));
        } catch (Exception unreadable) { return false; }
    }

    /** While the page is in front: renews each paired TV that is not open, with backoff. Never called in the background. */
    void tick() {
        List<Entry> due = new ArrayList<>();
        synchronized (this) {
            long now = clock.getAsLong();
            for (Entry e : entries.values()) if (e.pairId != null && !e.renewing && e.state == State.NOT_OPEN && now >= e.nextTry) due.add(e);
        }
        for (Entry e : due) startRenewal(e);
    }

    /**
     * The Cast screens now on the network. A Cast screen that appears may be a paired TV that woke or came back to Homeboard, or one that
     * moved: each paired TV that is not open is renewed now, and a new address is also tried.
     */
    void castScreens(Collection<InetAddress> now) {
        List<Entry> due = new ArrayList<>();
        synchronized (this) {
            Set<InetAddress> next = new LinkedHashSet<>(now);
            boolean appeared = false;
            for (InetAddress a : next) appeared |= !castAddresses.contains(a);
            castAddresses = next;
            if (appeared) for (Entry e : entries.values()) if (e.pairId != null && !e.renewing && e.state == State.NOT_OPEN) { e.delay = FIRST_RETRY; due.add(e); }
        }
        for (Entry e : due) startRenewal(e);
    }

    /**
     * A fresh session for a paired TV whose session lapsed during a stream, or for the editor: waits up to {@code timeoutMs} for a renewal
     * and returns its token, or null. {@code lapsed} is the token that stopped working; a newer one already here is returned at once.
     */
    String renewed(String id, String lapsed, long timeoutMs) {
        Entry entry;
        synchronized (this) {
            entry = entries.get(id);
            if (entry == null || entry.pairId == null) return null;
            boolean live = entry.state == State.READY && entry.token != null && clock.getAsLong() < entry.deadline;
            if (live && !entry.token.equals(lapsed)) return entry.token;
            if (entry.state == State.READY) { entry.token = null; entry.state = State.CHECKING; }
        }
        startRenewal(entry);
        long until = System.nanoTime() / 1_000_000 + timeoutMs;
        synchronized (this) {
            try {
                for (long left = timeoutMs; entry.renewing && left > 0; left = until - System.nanoTime() / 1_000_000) wait(left);
            } catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); }
            return entries.get(id) == entry && entry.state == State.READY ? entry.token : null;
        }
    }

    /** The editor's address with a fresh session in its fragment, for Edit this TV's dashboard; null when the TV cannot give one now. */
    String editorLink(String id, long timeoutMs) {
        String token = renewed(id, null, timeoutMs);
        synchronized (this) {
            Entry entry = entries.get(id);
            if (token == null || entry == null) return null;
            return "http://" + entry.address.getHostAddress() + ":" + entry.port + "/#session=" + token;
        }
    }

    synchronized boolean paired(String id) { Entry e = entries.get(id); return e != null && e.pairId != null; }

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

    /**
     * Forget this TV (part 3). It leaves the list at once; when paired, the TV is told with a session of its own when it can be reached, and
     * the key and the record go whatever the answer.
     */
    void remove(String id) {
        Entry removed;
        synchronized (this) {
            removed = entries.remove(id);
            if (removed == null) return;
            save();
            if (removed.pairId == null || keys == null) { removed.token = null; return; }
        }
        Entry tv = removed;
        Runnable tell = () -> {
            try {
                String token = tv.state == State.READY && clock.getAsLong() < tv.deadline ? tv.token : null;
                LocalHttp.Answer told = token == null ? null : net.post(tv.address, tv.port, "/api/paired-forget", token, "{}");
                if (told == null || told.status != 200) {   // no session, or it lapsed: a fresh one, only to say goodbye
                    Outcome renewed = attempt(tv, List.of(tv.address));
                    if (renewed.state == State.READY) net.post(tv.address, tv.port, "/api/paired-forget", renewed.token, "{}");
                }
            } catch (Exception unreachable) { /* the TV keeps listing this phone until someone removes it there */ }
            finally { synchronized (ScreenApprovals.this) { tv.token = null; if (!entries.containsKey(tv.id) || entries.get(tv.id).pairId == null) keys.delete(tv.alias()); tv.pairId = null; } }
        };
        try { executor.execute(tell); } catch (RejectedExecutionException busy) { synchronized (this) { keys.delete(tv.alias()); tv.pairId = null; tv.token = null; } }
    }

    private void expire(Entry entry) {
        if (entry.state != State.READY || clock.getAsLong() < entry.deadline) return;
        // Status is read-only: a live stream may have extended its approval, but this check does not.
        entry.state = State.CHECKING;
        try { executor.execute(() -> verify(entry)); }
        catch (RejectedExecutionException unavailable) { entry.state = State.NOT_OPEN; entry.token = null; }
    }
}
