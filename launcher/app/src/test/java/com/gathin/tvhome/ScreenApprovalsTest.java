package com.gathin.tvhome;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk = 34)
public class ScreenApprovalsTest {
    private static LocalHttp.Answer status(String id, String state, long remaining) throws Exception {
        return new LocalHttp.Answer(200, new JSONObject().put("tvId", id).put("status", state).put("remaining", remaining).toString());
    }

    @Test public void separateVerifiedScreensKeepTheirOwnCredentialsAndExpire() {
        AtomicLong clock = new AtomicLong(100);
        ScreenApprovals approvals = new ScreenApprovals(clock::get, Runnable::run,
            (address, port, id, token) -> status(token.equals("secret-a") ? "a" : "b", clock.get() >= 1_100 ? "expired" : "approved", clock.get() >= 1_100 ? 0 : 1_000));
        approvals.offer("a", "Kitchen", "http://192.168.1.2:8080", "secret-a");
        approvals.offer("b", "Bedroom", "http://192.168.1.3:8081", "secret-b");
        assertEquals(ScreenApprovals.State.READY, approvals.screens().get(0).state);
        assertEquals("secret-a", approvals.target("a", false).token);
        assertEquals("secret-b", approvals.target("b", true).token);
        assertEquals("homeboard:b", approvals.target("b", true).id);
        assertTrue(approvals.target("b", true).replaceApproved);
        clock.addAndGet(1_000);
        assertEquals(ScreenApprovals.State.EXPIRED, approvals.screens().get(0).state);
        assertThrows(IllegalStateException.class, () -> approvals.target("a", false));
        approvals.remove("a"); assertEquals(1, approvals.screens().size());
    }

    @Test public void changedIdentityAndExpiredApprovalAreNotSelectable() {
        ScreenApprovals approvals = new ScreenApprovals(() -> 0, Runnable::run,
            (address, port, id, token) -> token.equals("wrong") ? status("different", "approved", 1_000) : status("expired", "expired", 0));
        approvals.offer("a", "Kitchen", "http://192.168.1.2:8080", "wrong");
        approvals.offer("expired", "Bedroom", "http://192.168.1.3:8081", "expired");
        assertEquals(ScreenApprovals.State.IDENTITY_CHANGED, approvals.screens().get(0).state);
        assertEquals(ScreenApprovals.State.EXPIRED, approvals.screens().get(1).state);
        assertThrows(IllegalStateException.class, () -> approvals.target("a", false));
        assertThrows(IllegalStateException.class, () -> approvals.target("expired", false));
    }

    @Test public void rechecksAnExtendedSessionWithoutExtendingItself() {
        AtomicLong clock = new AtomicLong(0);
        java.util.concurrent.atomic.AtomicInteger checks = new java.util.concurrent.atomic.AtomicInteger();
        ScreenApprovals approvals = new ScreenApprovals(clock::get, Runnable::run, (address, port, id, token) -> {
            checks.incrementAndGet();
            return status("a", clock.get() >= 2_000 ? "expired" : "approved", clock.get() >= 2_000 ? 0 : 1_000);
        });
        approvals.offer("a", "TV", "http://192.168.1.2:8080", "secret");
        clock.set(1_000);
        assertEquals(ScreenApprovals.State.READY, approvals.screens().get(0).state);
        assertEquals(2, checks.get());
        clock.set(2_000);
        assertEquals(ScreenApprovals.State.EXPIRED, approvals.screens().get(0).state);
        assertThrows(IllegalStateException.class, () -> approvals.target("a", false));
    }

    @Test public void staleVerificationCannotReplaceANewerApproval() {
        List<Runnable> tasks = new ArrayList<>();
        ScreenApprovals approvals = new ScreenApprovals(() -> 0, tasks::add,
            (address, port, id, token) -> token.equals("old") ? status("other", "approved", 1_000) : status("a", "approved", 1_000));
        approvals.offer("a", "Old", "http://192.168.1.2:8080", "old");
        approvals.offer("a", "New", "http://192.168.1.3:8080", "new");
        tasks.get(1).run(); tasks.get(0).run();
        assertEquals(ScreenApprovals.State.READY, approvals.screens().get(0).state);
        assertEquals("New", approvals.screens().get(0).name);
        assertEquals("new", approvals.target("a", false).token);
    }

    @Test public void rejectsNonlocalAddressesAndHeaderInjection() {
        ScreenApprovals approvals = new ScreenApprovals(() -> 0, Runnable::run, (address, port, id, token) -> status("a", "approved", 1_000));
        assertThrows(IllegalArgumentException.class, () -> approvals.offer("a", "TV", "http://8.8.8.8:8080", "ok"));
        assertThrows(IllegalArgumentException.class, () -> approvals.offer("a", "TV", "http://example.org:8080", "ok"));
        assertThrows(IllegalArgumentException.class, () -> approvals.offer("a", "TV", "http://192.168.1.2:8080", "bad\r\nheader"));
        assertTrue(approvals.screens().isEmpty());
    }

    // ---- remembered TVs (docs/plans/2026-12-18-stream-screens-remembered.md, verification steps 1 and 2) ----

    private static final class Saved implements ScreenApprovals.Store {
        final AtomicReference<String> json = new AtomicReference<>("");
        @Override public String load() { return json.get(); }
        @Override public void save(String value) { json.set(value); }
    }
    private static ScreenApprovals restarted(Saved saved, AtomicLong wall) {
        ScreenApprovals approvals = new ScreenApprovals(() -> 0, wall::get, Runnable::run, (address, port, id, token) -> status(id, "approved", 60_000));
        approvals.remember(saved); return approvals;
    }
    private static String ids(ScreenApprovals approvals) {
        StringBuilder ids = new StringBuilder(); for (ScreenApprovals.Screen s : approvals.screens()) ids.append(ids.length() == 0 ? "" : " ").append(s.id); return ids.toString();
    }

    @Test public void anApprovedTvOutlivesTheProcessAsExpiredWithoutItsToken() throws Exception {
        Saved saved = new Saved(); AtomicLong wall = new AtomicLong(1_700_000_000_000L);
        ScreenApprovals before = restarted(saved, wall);
        before.offer("cast2", "Cast2", "http://192.168.4.27:8080", "secret-token-2");
        assertEquals(ScreenApprovals.State.READY, before.screens().get(0).state);
        assertFalse("no token is saved", saved.json.get().contains("secret-token-2"));
        org.json.JSONObject kept = new org.json.JSONArray(saved.json.get()).getJSONObject(0);
        assertEquals("cast2", kept.getString("id")); assertEquals("Cast2", kept.getString("name"));
        assertEquals("192.168.4.27", kept.getString("address")); assertEquals(1_700_000_000_000L, kept.getLong("approved"));
        assertFalse(kept.has("token"));

        ScreenApprovals after = restarted(saved, wall);   // a new process
        ScreenApprovals.Screen tv = after.screens().get(0);
        assertEquals("cast2", tv.id); assertEquals("Cast2", tv.name); assertEquals("192.168.4.27", tv.address.getHostAddress());
        assertEquals(ScreenApprovals.State.EXPIRED, tv.state);
        assertThrows("an expired TV cannot be streamed to", IllegalStateException.class, () -> after.target("cast2", false));
        after.offer("cast2", "Cast2", "http://192.168.4.27:8080", "fresh");
        assertEquals("scanning it again makes it ready", "fresh", after.target("cast2", false).token);
    }

    @Test public void unreadableRecordsAreSkippedAndTheRestRestored() {
        Saved saved = new Saved();
        saved.json.set("[{\"id\":\"far\",\"name\":\"Far\",\"address\":\"8.8.8.8\",\"port\":8080,\"approved\":5},{\"id\":\"ok\",\"name\":\"OK\",\"address\":\"192.168.1.9\",\"port\":8080,\"approved\":5},7]");
        assertEquals("ok", ids(restarted(saved, new AtomicLong(10))));
        saved.json.set("not json"); assertEquals("", ids(restarted(saved, new AtomicLong(10))));
    }

    @Test public void atMostEightAreRememberedAndANewApprovalReplacesTheOldest() {
        Saved saved = new Saved(); AtomicLong wall = new AtomicLong(1_000);
        ScreenApprovals first = restarted(saved, wall);
        for (int i = 0; i < StreamScreens.MAX_SCREENS; i++) { wall.incrementAndGet(); first.offer("tv" + i, "TV " + i, "http://192.168.1." + (10 + i) + ":8080", "t" + i); }
        ScreenApprovals later = restarted(saved, wall);
        assertEquals("tv0 tv1 tv2 tv3 tv4 tv5 tv6 tv7", ids(later));
        wall.incrementAndGet(); later.offer("tv3", "TV 3", "http://192.168.1.13:8080", "again");   // approved again, so it is no longer among the oldest
        ScreenApprovals third = restarted(saved, wall);
        for (int i = 8; i < 12; i++) { wall.incrementAndGet(); third.offer("tv" + i, "TV " + i, "http://192.168.1." + (10 + i) + ":8080", "t" + i); }
        assertEquals("each new approval replaced the one approved longest ago", "tv3 tv5 tv6 tv7 tv8 tv9 tv10 tv11", ids(third));
        assertEquals("tv3 tv5 tv6 tv7 tv8 tv9 tv10 tv11", ids(restarted(saved, wall)));
    }

    @Test public void aDifferentTvAtAnOldAddressReplacesIt() {
        Saved saved = new Saved(); AtomicLong wall = new AtomicLong(1_000);
        ScreenApprovals approvals = restarted(saved, wall);
        approvals.offer("old", "Bedroom TV", "http://192.168.4.61:8080", "a");
        approvals.offer("other", "Kitchen", "http://192.168.4.39:8080", "b");
        approvals.offer("new", "Cast1", "http://192.168.4.61:8080", "c");   // the TV at .61 was reset and has a new identity
        assertEquals("other new", ids(approvals));
        assertEquals("other new", ids(restarted(saved, wall)));
    }

    @Test public void forgettingATvForgetsItAfterARestart() {
        Saved saved = new Saved(); AtomicLong wall = new AtomicLong(1_000);
        ScreenApprovals approvals = restarted(saved, wall);
        approvals.offer("a", "A", "http://192.168.1.2:8080", "x"); approvals.offer("b", "B", "http://192.168.1.3:8080", "y");
        approvals.remove("a");
        assertEquals("b", ids(restarted(saved, wall)));
    }
    // ---- pairing (docs/plans/2026-12-19-prefer-homeboard-pairing.md, verification steps 1 and 6) ----

    private static final java.net.InetAddress CAST2 = at(27), MOVED = at(30), ELSEWHERE = at(31);
    private static java.net.InetAddress at(int host) { try { return java.net.InetAddress.getByAddress(new byte[]{(byte) 192, (byte) 168, 4, (byte) host}); } catch (Exception e) { throw new AssertionError(e); } }

    /** A phone process: its approvals over {@code net}, with its keys and saved list. */
    private static ScreenApprovals phone(PairingTestTv tv, ScreenApprovals.Net net, PairingKeys keys, Saved saved, java.util.concurrent.Executor executor) {
        ScreenApprovals approvals = new ScreenApprovals(tv.clock::get, tv.wall::get, executor, (address, port, id, token) -> {
            LocalHttp.Answer probe = net.post(address, port, "/api/status", "", "{}");
            if (probe.status != 200) return probe;
            if (!id.equals(new JSONObject(probe.body).optString("tvId", ""))) return new LocalHttp.Answer(412, "{}");
            return net.post(address, port, "/api/status", token, "{}");
        }, net, keys);
        approvals.pairWith(null, "Pixel 8");
        approvals.remember(saved);
        return approvals;
    }
    private static ScreenApprovals scanned(PairingTestTv tv, PairingKeys keys, Saved saved) {
        ScreenApprovals approvals = phone(tv, tv.net(CAST2), keys, saved, Runnable::run);
        approvals.offer(tv.id, "Cast2", "http://192.168.4.27:" + tv.port(), tv.scan("Pixel 8"));
        return approvals;
    }
    private static ScreenApprovals.State state(ScreenApprovals approvals) { return approvals.screens().get(0).state; }

    @Test public void aScanFromTheAppPairsAndOnlyPublicValuesAreSaved() throws Exception {
        try (PairingTestTv tv = new PairingTestTv("tv-1")) {
            PairingKeys.Software keys = new PairingKeys.Software(); Saved saved = new Saved();
            ScreenApprovals approvals = scanned(tv, keys, saved);
            assertEquals(ScreenApprovals.State.READY, state(approvals));
            assertTrue(approvals.paired(tv.id));
            assertEquals(java.util.List.of("Pixel 8 paired"), tv.notices);
            JSONObject kept = new org.json.JSONArray(saved.json.get()).getJSONObject(0);
            assertEquals(tv.phones.phones().get(0).pairId, kept.getString("pairId"));
            assertEquals("the TV's key is pinned", tv.phones.tvKey(), kept.getString("tvKey"));
            assertFalse(kept.has("token"));
            assertFalse("no session token", saved.json.get().contains(approvals.target(tv.id, false).token));
            String privateKey = PairingCrypto.encode(keys.pairs.get("pair:tv-1").getPrivate().getEncoded());
            assertFalse("no private key", saved.json.get().contains(privateKey.substring(0, 40)));
            assertEquals("one key, for this TV", java.util.Set.of("pair:tv-1"), keys.pairs.keySet());
            assertEquals("the TV holds the phone's public key", keys.publicKey("pair:tv-1"), tv.phones.phones().get(0).publicKey);
        }
    }

    @Test public void aNewProcessListsAPairedTvAsCheckingAndReachesReadyWithNoScan() throws Exception {
        try (PairingTestTv tv = new PairingTestTv("tv-1")) {
            PairingKeys.Software keys = new PairingKeys.Software(); Saved saved = new Saved();
            ScreenApprovals before = scanned(tv, keys, saved);
            String old = before.target(tv.id, false).token;
            tv.session.dropPaired(tv.phones.phones().get(0).pairId);   // 15 minutes idle, or the link restarted
            List<Runnable> work = new ArrayList<>();
            ScreenApprovals after = phone(tv, tv.net(CAST2), keys, saved, work::add);
            assertEquals(ScreenApprovals.State.CHECKING, state(after));
            assertTrue(after.screens().get(0).paired);
            while (!work.isEmpty()) work.remove(0).run();
            assertEquals(ScreenApprovals.State.READY, state(after));
            String token = after.target(tv.id, false).token;
            assertNotEquals(old, token);
            assertEquals(200, tv.post("/api/state", token, new JSONObject()).status);
            assertEquals("no second pairing", 1, tv.phones.count());
        }
    }

    @Test public void removedOnTheTvGivesRemovedAndDeletesTheKey() throws Exception {
        try (PairingTestTv tv = new PairingTestTv("tv-1")) {
            PairingKeys.Software keys = new PairingKeys.Software(); Saved saved = new Saved();
            ScreenApprovals before = scanned(tv, keys, saved);
            String token = before.target(tv.id, false).token;
            tv.phones.remove(tv.phones.phones().get(0).pairId);
            assertFalse("removal takes effect at once", tv.session.authorized(token, false));
            ScreenApprovals after = phone(tv, tv.net(CAST2), keys, saved, Runnable::run);
            assertEquals(ScreenApprovals.State.REMOVED, state(after));
            assertFalse(keys.has("pair:tv-1"));
            assertFalse(new JSONObject(new org.json.JSONArray(saved.json.get()).getJSONObject(0).toString()).has("pairId"));
            tv.clock.addAndGet(PhoneEditorSession.REQUEST_GAP);
            after.offer(tv.id, "Cast2", "http://192.168.4.27:" + tv.port(), tv.scan("Pixel 8"));
            assertTrue("a scan pairs again", after.paired(tv.id));
        }
    }

    /** A device at the TV's address that answers as the TV but cannot sign as it gets no phone signature (threat model: a spoofed TV). */
    @Test public void aWrongTvSignatureGivesDifferentTvAndSendsNoPhoneSignature() throws Exception {
        try (PairingTestTv tv = new PairingTestTv("tv-1")) {
            PairingKeys.Software keys = new PairingKeys.Software(), attacker = new PairingKeys.Software(); Saved saved = new Saved();
            scanned(tv, keys, saved);
            attacker.create("fake");
            List<String> sent = new ArrayList<>();
            ScreenApprovals.Net spoof = (address, port, path, token, json) -> {
                sent.add(json);
                JSONObject asked = new JSONObject(json);
                String nonce = PairingCrypto.nonce();
                return new LocalHttp.Answer(200, new JSONObject().put("tvId", "tv-1").put("tvNonce", nonce)
                    .put("signature", attacker.sign("fake", PairingCrypto.tvChallenge("tv-1", asked.optString("phoneNonce", "AAAA"), nonce))).toString());
            };
            ScreenApprovals after = phone(tv, spoof, keys, saved, Runnable::run);
            assertEquals(ScreenApprovals.State.IDENTITY_CHANGED, state(after));
            assertEquals("only the first step was sent", 1, sent.size());
            for (String body : sent) assertFalse(body.contains("signature"));
            assertTrue("the pairing is kept for the real TV", keys.has("pair:tv-1"));

            ScreenApprovals.Net unsignedNo = (address, port, path, token, json) -> new LocalHttp.Answer(401, new JSONObject().put("tvId", "tv-1")
                .put("nonce", new JSONObject(json).getString("phoneNonce")).put("signature", attacker.sign("fake", PairingCrypto.unpaired("tv-1", new JSONObject(json).getString("phoneNonce")))).toString());
            assertEquals("a 401 the TV did not sign removes nothing", ScreenApprovals.State.IDENTITY_CHANGED, state(phone(tv, unsignedNo, keys, saved, Runnable::run)));
            assertTrue(keys.has("pair:tv-1"));
        }
    }

    @Test public void refusedAndTimedOutConnectionsGiveNotOpen() throws Exception {
        try (PairingTestTv tv = new PairingTestTv("tv-1")) {
            PairingKeys.Software keys = new PairingKeys.Software(); Saved saved = new Saved();
            scanned(tv, keys, saved);
            ScreenApprovals refused = phone(tv, (a, p, path, t, j) -> { throw new java.net.ConnectException("Connection refused"); }, keys, saved, Runnable::run);
            assertEquals(ScreenApprovals.State.NOT_OPEN, state(refused));
            ScreenApprovals silent = phone(tv, (a, p, path, t, j) -> { throw new java.net.SocketTimeoutException("Read timed out"); }, keys, saved, Runnable::run);
            assertEquals(ScreenApprovals.State.NOT_OPEN, state(silent));
            ScreenApprovals closed = phone(tv, (a, p, path, t, j) -> new LocalHttp.Answer(403, "{\"error\":\"Session expired; reconnect on the TV\"}"), keys, saved, Runnable::run);
            assertEquals("the link is not listening", ScreenApprovals.State.NOT_OPEN, state(closed));
            assertTrue(keys.has("pair:tv-1"));
        }
    }

    @Test public void notOpenIsRetriedWithBackoffOnlyWhenTicked() throws Exception {
        try (PairingTestTv tv = new PairingTestTv("tv-1")) {
            PairingKeys.Software keys = new PairingKeys.Software(); Saved saved = new Saved();
            scanned(tv, keys, saved);
            java.util.concurrent.atomic.AtomicInteger tries = new java.util.concurrent.atomic.AtomicInteger();
            java.util.concurrent.atomic.AtomicBoolean open = new java.util.concurrent.atomic.AtomicBoolean();
            ScreenApprovals.Net net = tv.net(CAST2);
            ScreenApprovals approvals = phone(tv, (a, p, path, t, j) -> {
                if (j.contains("phoneNonce")) tries.incrementAndGet();
                if (!open.get()) throw new java.net.ConnectException("refused");
                return net.post(a, p, path, t, j);
            }, keys, saved, Runnable::run);
            assertEquals(ScreenApprovals.State.NOT_OPEN, state(approvals)); assertEquals(1, tries.get());
            List<Long> gaps = new ArrayList<>(); long last = tv.clock.get();
            for (int second = 0; second < 200; second++) {
                tv.clock.addAndGet(1_000); int was = tries.get(); approvals.tick();
                if (tries.get() > was) { gaps.add((tv.clock.get() - last) / 1_000); last = tv.clock.get(); }
            }
            assertEquals("10 s, 20 s, 40 s, then every 60 s", List.of(10L, 20L, 40L, 60L, 60L), gaps);
            open.set(true);
            approvals.castScreens(List.of(CAST2));   // the TV woke and announces Cast: renewed at once
            assertEquals(ScreenApprovals.State.READY, state(approvals));
        }
    }

    @Test public void aTvThatMovedIsFoundAtACastAddressAndADifferentTvThereIsNot() throws Exception {
        try (PairingTestTv tv = new PairingTestTv("tv-1"); PairingTestTv other = new PairingTestTv("tv-2")) {
            PairingKeys.Software keys = new PairingKeys.Software(); Saved saved = new Saved();
            scanned(tv, keys, saved);
            ScreenApprovals.Net theirs = other.net(ELSEWHERE), ours = tv.net(MOVED);
            ScreenApprovals.Net network = (a, p, path, t, j) -> a.equals(ELSEWHERE) ? theirs.post(a, p, path, t, j) : ours.post(a, p, path, t, j);
            ScreenApprovals approvals = phone(tv, network, keys, saved, Runnable::run);
            assertEquals(ScreenApprovals.State.NOT_OPEN, state(approvals));
            approvals.castScreens(List.of(ELSEWHERE));
            assertEquals("a different TV is not taken for it", ScreenApprovals.State.NOT_OPEN, state(approvals));
            assertEquals(CAST2, approvals.screens().get(0).address);
            assertTrue(keys.has("pair:tv-1"));
            approvals.castScreens(List.of(ELSEWHERE, MOVED));
            assertEquals(ScreenApprovals.State.READY, state(approvals));
            assertEquals("its new address is kept", MOVED, approvals.screens().get(0).address);
            assertEquals("192.168.4.30", new org.json.JSONArray(saved.json.get()).getJSONObject(0).getString("address"));
        }
    }

    @Test public void aSessionThatLapsedDuringAStreamIsRenewed() throws Exception {
        try (PairingTestTv tv = new PairingTestTv("tv-1")) {
            ScreenApprovals approvals = scanned(tv, new PairingKeys.Software(), new Saved());
            String token = approvals.target(tv.id, false).token;
            tv.session.dropPaired(tv.phones.phones().get(0).pairId);
            String fresh = approvals.renewed(tv.id, token, 5_000);
            assertNotNull(fresh); assertNotEquals(token, fresh);
            assertEquals(200, tv.post("/api/video-status", fresh, new JSONObject()).status);
            assertEquals("a newer token is handed out as it is", fresh, approvals.renewed(tv.id, token, 5_000));
            assertTrue(approvals.editorLink(tv.id, 5_000).endsWith("/#session=" + fresh));
        }
    }

    @Test public void forgetThisTvTellsTheTvAndDeletesTheKey() throws Exception {
        try (PairingTestTv tv = new PairingTestTv("tv-1")) {
            PairingKeys.Software keys = new PairingKeys.Software(); Saved saved = new Saved();
            ScreenApprovals approvals = scanned(tv, keys, saved);
            tv.session.dropPaired(tv.phones.phones().get(0).pairId);
            approvals.remove(tv.id);
            assertEquals(0, tv.phones.count());
            assertFalse(keys.has("pair:tv-1"));
            assertEquals("[]", saved.json.get());
        }
    }

    @Test public void forgetThisTvWithTheTvAwayStillDeletesTheKey() throws Exception {
        try (PairingTestTv tv = new PairingTestTv("tv-1")) {
            PairingKeys.Software keys = new PairingKeys.Software(); Saved saved = new Saved();
            scanned(tv, keys, saved);
            ScreenApprovals away = phone(tv, (a, p, path, t, j) -> { throw new java.net.ConnectException("refused"); }, keys, saved, Runnable::run);
            away.remove(tv.id);
            assertFalse(keys.has("pair:tv-1"));
            assertEquals("the TV keeps listing it until someone removes it there", 1, tv.phones.count());
        }
    }

    @Test public void aNinthPhoneIsToldAndKeepsNoKey() throws Exception {
        try (PairingTestTv tv = new PairingTestTv("tv-1")) {
            for (int i = 1; i <= PairedPhones.MAX; i++) tv.phones.pair("Phone " + i, new PairingKeys.Software().create("k"));
            PairingKeys.Software keys = new PairingKeys.Software();
            List<String> told = new ArrayList<>();
            ScreenApprovals approvals = phone(tv, tv.net(CAST2), keys, new Saved(), Runnable::run);
            approvals.listen(new ScreenApprovals.Listener() { @Override public void changed() { } @Override public void paired(String name, boolean full) { told.add(name + (full ? " full" : "")); } });
            approvals.offer(tv.id, "Cast2", "http://192.168.4.27:" + tv.port(), tv.scan("Pixel 8"));
            assertEquals(List.of("Cast2 full"), told);
            assertEquals("the scan still works for now", ScreenApprovals.State.READY, state(approvals));
            assertFalse(approvals.paired(tv.id)); assertFalse(keys.has("pair:tv-1"));
            assertEquals(PairedPhones.MAX, tv.phones.count());
        }
    }
}
