package com.gathin.tvhome;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;
import java.security.GeneralSecurityException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * The phones paired with this TV (docs/plans/2026-12-19-prefer-homeboard-pairing.md). Each is a name, a P-256 public key, when it paired
 * and when it was last used: never a secret. The TV's own signing key is in its Keystore. A paired phone gets a session by answering a
 * single-use challenge; a pairing never lapses by itself and ends only when a person removes it, on the TV or from the phone.
 */
final class PairedPhones {
    static final int MAX = 8, MAX_FAILURES = 10, MAX_NONCES = 64;
    static final long NONCE_LIFE = 30_000, FAILURE_WINDOW = 60_000, BLOCK = 5 * 60_000;
    static final String TV_KEY = "hb-tv-pairing";
    private static final String TAG = "HomeboardPairing";

    interface Store { String load(); void save(String json); }

    static final class Phone {
        final String pairId, name, publicKey; final long paired; long lastUsed;
        Phone(String pairId, String name, String publicKey, long paired, long lastUsed) {
            this.pairId = pairId; this.name = name; this.publicKey = publicKey; this.paired = paired; this.lastUsed = lastUsed;
        }
        Phone copy() { return new Phone(pairId, name, publicKey, paired, lastUsed); }
    }
    /** The first answer to a renewal: the TV's nonce and its signature over the TV id and both nonces. */
    static final class Challenge { final String tvNonce, signature; Challenge(String tvNonce, String signature) { this.tvNonce = tvNonce; this.signature = signature; } }
    /** This TV has {@link #MAX} paired phones; nothing is removed to make room. */
    static final class Full extends Exception { Full() { super("This TV has " + MAX + " paired phones. Remove one under Devices first."); } }
    /** The pairing is not known here. {@code nonce} is what the TV signs with {@link #unpairedSignature} so the phone can believe it. */
    static final class Unpaired extends Exception { final String nonce; Unpaired(String nonce) { super("Not paired"); this.nonce = nonce; } }
    /** A bad signature, or a nonce that is unknown, used, too old or someone else's. */
    static final class Refused extends Exception { Refused() { super("Pairing check failed"); } }
    /** Too many failures from one address: {@link #MAX_FAILURES} a minute blocks it for {@link #BLOCK}. */
    static final class Blocked extends Exception { Blocked() { super("Too many attempts"); } }

    private static final class Nonce { final String pairId; final long at; Nonce(String pairId, long at) { this.pairId = pairId; this.at = at; } }

    private final Store store;
    private final PairingKeys keys;
    private final LongSupplier clock, wall;
    private final Supplier<String> tvId;
    private final LinkedHashMap<String, Phone> phones = new LinkedHashMap<>();
    private final LinkedHashMap<String, Nonce> nonces = new LinkedHashMap<>();
    private final Map<String, Deque<Long>> failures = new HashMap<>();
    private final Map<String, Long> blocked = new HashMap<>();
    private volatile Consumer<String> removed = pairId -> { };

    PairedPhones(Store store, PairingKeys keys, LongSupplier clock, LongSupplier wall, Supplier<String> tvId) {
        this.store = store; this.keys = keys; this.clock = clock; this.wall = wall; this.tvId = tvId;
        load();
    }

    private static PairedPhones shared;
    /** The TV's one list, kept in the {@code paired-phones} preferences, with its key in the Keystore. */
    static synchronized PairedPhones get(Context context) {
        if (shared == null) {
            Context app = context.getApplicationContext();
            SharedPreferences prefs = app.getSharedPreferences("paired-phones", Context.MODE_PRIVATE);
            shared = new PairedPhones(new Store() {
                @Override public String load() { return prefs.getString("phones", ""); }
                @Override public void save(String json) { prefs.edit().putString("phones", json).apply(); }
            }, PairingKeys.keystore(app, false), android.os.SystemClock::elapsedRealtime, System::currentTimeMillis,
                () -> PhoneConfigurationStore.tvId(PhoneConfigurationStore.preferences(app)));
        }
        return shared;
    }

    /** Called with a pairing's id when it is removed, so the session it holds ends at once. */
    void onRemoved(Consumer<String> listener) { removed = listener == null ? pairId -> { } : listener; }

    private void load() {
        try {
            String json = store.load();
            JSONArray list = new JSONArray(json == null || json.isEmpty() ? "[]" : json);
            for (int i = 0; i < list.length() && phones.size() < MAX; i++) {
                try {
                    JSONObject p = list.getJSONObject(i);
                    String pairId = p.getString("pairId"), key = p.getString("publicKey");
                    if (!PairingCrypto.field(pairId)) continue;
                    PairingCrypto.publicKey(key);
                    phones.put(pairId, new Phone(pairId, PhoneEditorSession.deviceName(p.optString("name"), ""), key, p.getLong("paired"), p.optLong("lastUsed", 0)));
                } catch (JSONException | IllegalArgumentException unusable) { /* the others still count */ }
            }
        } catch (JSONException | RuntimeException unreadable) { phones.clear(); }
    }

    private void save() {
        JSONArray list = new JSONArray();
        try {
            for (Phone p : phones.values()) list.put(new JSONObject().put("pairId", p.pairId).put("name", p.name).put("publicKey", p.publicKey)
                .put("paired", p.paired).put("lastUsed", p.lastUsed));
            store.save(list.toString());
        } catch (JSONException | RuntimeException unsaved) { Log.w(TAG, "paired phones not saved"); }
    }

    /** The TV's public key, made the first time it is asked for. */
    synchronized String tvKey() throws GeneralSecurityException {
        String key = keys.publicKey(TV_KEY);
        if (key == null) { key = keys.create(TV_KEY); Log.i(TAG, "TV pairing key made (EC P-256)"); }
        return key;
    }

    /** Pairs a phone that scanned the code; refused when {@link #MAX} are paired. */
    synchronized Phone pair(String name, String publicKey) throws Full {
        PairingCrypto.publicKey(publicKey);
        if (phones.size() >= MAX) { Log.i(TAG, "pairing refused, " + MAX + " phones paired: " + name); throw new Full(); }
        String pairId = PairingCrypto.nonce();
        long now = wall.getAsLong();
        Phone phone = new Phone(pairId, name, publicKey, now, now);
        phones.put(pairId, phone); save();
        Log.i(TAG, "paired " + name);
        return phone.copy();
    }

    /** Step 1 of a renewal: a fresh nonce for this pairing, signed with the phone's own nonce. */
    synchronized Challenge challenge(String address, String pairId, String phoneNonce) throws Unpaired, Refused, Blocked, GeneralSecurityException {
        long now = clock.getAsLong();
        guard(address, now);
        if (!PairingCrypto.field(phoneNonce)) { failed(address, now); throw new Refused(); }
        if (!PairingCrypto.field(pairId) || !phones.containsKey(pairId)) { failed(address, now); throw new Unpaired(phoneNonce); }
        purge(now);
        while (nonces.size() >= MAX_NONCES) nonces.remove(nonces.keySet().iterator().next());
        String tvNonce = PairingCrypto.nonce();
        nonces.put(tvNonce, new Nonce(pairId, now));
        tvKey();
        return new Challenge(tvNonce, keys.sign(TV_KEY, PairingCrypto.tvChallenge(tvId.get(), phoneNonce, tvNonce)));
    }

    /** Step 2: the phone's signature over the TV id, its pairing and the TV's nonce. The nonce is burnt whatever the outcome. */
    synchronized Phone answer(String address, String pairId, String tvNonce, String signature) throws Unpaired, Refused, Blocked {
        long now = clock.getAsLong();
        guard(address, now);
        Nonce issued = tvNonce == null ? null : nonces.remove(tvNonce);
        Phone phone = PairingCrypto.field(pairId) ? phones.get(pairId) : null;
        if (phone == null) { failed(address, now); throw new Unpaired(PairingCrypto.field(tvNonce) ? tvNonce : PairingCrypto.nonce()); }
        if (issued == null || !issued.pairId.equals(pairId) || now - issued.at >= NONCE_LIFE
                || !PairingCrypto.verify(phone.publicKey, PairingCrypto.phoneAnswer(tvId.get(), pairId, tvNonce), signature)) {
            failed(address, now); Log.i(TAG, "renewal refused for " + phone.name); throw new Refused();
        }
        phone.lastUsed = wall.getAsLong(); save();
        return phone.copy();
    }

    /** The TV's signature saying it does not know a pairing, over {@code nonce}. */
    synchronized String unpairedSignature(String nonce) throws GeneralSecurityException {
        tvKey();
        return keys.sign(TV_KEY, PairingCrypto.unpaired(tvId.get(), nonce));
    }

    synchronized List<Phone> phones() { List<Phone> list = new ArrayList<>(); for (Phone p : phones.values()) list.add(p.copy()); return list; }
    synchronized int count() { return phones.size(); }

    /** Removes one pairing; its live session ends at once through {@link #onRemoved}. */
    boolean remove(String pairId) {
        Phone gone;
        synchronized (this) {
            gone = pairId == null ? null : phones.remove(pairId);
            if (gone == null) return false;
            nonces.values().removeIf(n -> n.pairId.equals(pairId));
            save();
        }
        Log.i(TAG, "removed " + gone.name);
        removed.accept(pairId);
        return true;
    }

    /** Removes every pairing. */
    int removeAll() {
        List<String> ids;
        synchronized (this) { ids = new ArrayList<>(phones.keySet()); phones.clear(); nonces.clear(); save(); }
        for (String id : ids) removed.accept(id);
        return ids.size();
    }

    private void guard(String address, long now) throws Blocked {
        Long until = blocked.get(address);
        if (until != null && now < until) throw new Blocked();
        if (until != null) blocked.remove(address);
    }
    private void failed(String address, long now) throws Blocked {
        Deque<Long> recent = failures.computeIfAbsent(address == null ? "" : address, a -> new ArrayDeque<>());
        while (!recent.isEmpty() && now - recent.peekFirst() >= FAILURE_WINDOW) recent.pollFirst();
        recent.addLast(now);
        if (failures.size() > 256) failures.keySet().removeIf(a -> !a.equals(address));
        if (recent.size() > MAX_FAILURES) { blocked.put(address, now + BLOCK); recent.clear(); Log.i(TAG, "renewals blocked for 5 minutes from one address"); throw new Blocked(); }
    }
    private void purge(long now) { for (Iterator<Nonce> it = nonces.values().iterator(); it.hasNext();) if (now - it.next().at >= NONCE_LIFE) it.remove(); }
}
