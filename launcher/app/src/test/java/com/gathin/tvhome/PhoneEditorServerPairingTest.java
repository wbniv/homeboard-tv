package com.gathin.tvhome;

import static org.junit.Assert.*;

import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/** The TV's pairing endpoints over real HTTP (docs/plans/2026-12-19-prefer-homeboard-pairing.md, verification step 3). */
@RunWith(RobolectricTestRunner.class) @Config(sdk = 34)
public class PhoneEditorServerPairingTest {
    private final PairingKeys.Software phone = new PairingKeys.Software();

    /** Pairs from a fresh scan as the app does; returns the pairing's id. */
    private String pair(PairingTestTv tv, String name) throws Exception {
        String scanned = tv.scan(name);
        LocalHttp.Answer answer = tv.post("/api/pair-phone", scanned, new JSONObject().put("publicKey", phone.create("pair:" + name)).put("name", name));
        assertEquals(answer.body, 200, answer.status);
        JSONObject body = new JSONObject(answer.body);
        assertEquals(tv.id, body.getString("tvId"));
        assertEquals(tv.phones.tvKey(), body.getString("tvKey"));
        return body.getString("pairId");
    }

    private JSONObject renew(PairingTestTv tv, String name, String pairId) throws Exception {
        String phoneNonce = PairingCrypto.nonce();
        LocalHttp.Answer first = tv.post("/api/paired-session", "", new JSONObject().put("pairId", pairId).put("phoneNonce", phoneNonce));
        assertEquals(first.body, 200, first.status);
        JSONObject challenge = new JSONObject(first.body);
        assertTrue(PairingCrypto.verify(tv.phones.tvKey(), PairingCrypto.tvChallenge(tv.id, phoneNonce, challenge.getString("tvNonce")), challenge.getString("signature")));
        String signature = phone.sign("pair:" + name, PairingCrypto.phoneAnswer(tv.id, pairId, challenge.getString("tvNonce")));
        LocalHttp.Answer second = tv.post("/api/paired-session", "", new JSONObject().put("pairId", pairId).put("tvNonce", challenge.getString("tvNonce")).put("signature", signature));
        assertEquals(second.body, 200, second.status);
        return new JSONObject(second.body);
    }

    @Test public void aRenewedSessionOpensTheEditorAndItsChangeIsNamedByItsDevice() throws Exception {
        try (PairingTestTv tv = new PairingTestTv("tv-1")) {
            String pairId = pair(tv, "Pixel 8");
            assertEquals("the TV says it paired", java.util.List.of("Pixel 8 paired"), tv.notices);
            tv.session.dropPaired(pairId);   // its scanned session lapsed
            JSONObject session = renew(tv, "Pixel 8", pairId);
            String token = session.getString("token");
            assertEquals("approved", session.getString("status"));
            assertTrue(session.getLong("remaining") > 0);
            assertEquals(200, tv.post("/api/state", token, new JSONObject()).status);
            assertEquals(200, tv.post("/api/ops", token, new JSONObject().put("label", "Moved Rain")).status);
            assertEquals(java.util.List.of("Pixel 8: Moved Rain"), tv.history);
            assertEquals("a renewal is not a new pairing", 1, tv.notices.size());
        }
    }

    @Test public void onlyAScanPairsAndEachScanPairsOnce() throws Exception {
        try (PairingTestTv tv = new PairingTestTv("tv-1")) {
            String allowed = tv.session.request("", "Typed");
            tv.session.approve(allowed, true);
            LocalHttp.Answer typed = tv.post("/api/pair-phone", allowed, new JSONObject().put("publicKey", phone.create("pair:typed")).put("name", "Typed"));
            assertEquals("allowed after typing the address, not scanned", 403, typed.status);
            tv.clock.addAndGet(PhoneEditorSession.REQUEST_GAP);
            String scanned = tv.scan("Pixel 8");
            assertEquals(200, tv.post("/api/pair-phone", scanned, new JSONObject().put("publicKey", phone.create("pair:a")).put("name", "Pixel 8")).status);
            assertEquals("the same scan again", 403, tv.post("/api/pair-phone", scanned, new JSONObject().put("publicKey", phone.create("pair:b")).put("name", "Pixel 8")).status);
            assertEquals("no session at all", 403, tv.post("/api/pair-phone", "", new JSONObject().put("publicKey", phone.create("pair:c")).put("name", "x")).status);
            assertEquals(1, tv.phones.count());
        }
    }

    @Test public void theNinthPhoneIsToldWhy() throws Exception {
        try (PairingTestTv tv = new PairingTestTv("tv-1")) {
            for (int i = 1; i <= PairedPhones.MAX; i++) { pair(tv, "Phone " + i); tv.clock.addAndGet(PhoneEditorSession.REQUEST_GAP); for (PhoneEditorSession.Client c : tv.session.clients()) tv.session.disconnect(c.tag); }
            String scanned = tv.scan("Phone 9");
            LocalHttp.Answer refused = tv.post("/api/pair-phone", scanned, new JSONObject().put("publicKey", phone.create("pair:9")).put("name", "Phone 9"));
            assertEquals(409, refused.status);
            assertEquals("This TV has 8 paired phones. Remove one under Devices first.", new JSONObject(refused.body).getString("error"));
            assertEquals(PairedPhones.MAX, tv.phones.count());
        }
    }

    @Test public void aBrowserSessionFromAScanStillLapsesAfter15MinutesIdle() throws Exception {
        try (PairingTestTv tv = new PairingTestTv("tv-1")) {
            String browser = tv.scan("iPhone");
            assertEquals(200, tv.post("/api/state", browser, new JSONObject()).status);
            tv.clock.addAndGet(PhoneEditorSession.IDLE);
            assertEquals(403, tv.post("/api/state", browser, new JSONObject()).status);
        }
    }

    @Test public void anUnknownPairingIs401WithTheTvsSignatureAndForgetDeletesIt() throws Exception {
        try (PairingTestTv tv = new PairingTestTv("tv-1")) {
            String pairId = pair(tv, "Pixel 8");
            String token = renew(tv, "Pixel 8", pairId).getString("token");
            assertEquals(200, tv.post("/api/paired-forget", token, new JSONObject()).status);
            assertEquals(0, tv.phones.count());
            assertFalse("its session ended", tv.session.authorized(token, false));
            String nonce = PairingCrypto.nonce();
            LocalHttp.Answer gone = tv.post("/api/paired-session", "", new JSONObject().put("pairId", pairId).put("phoneNonce", nonce));
            assertEquals(401, gone.status);
            JSONObject body = new JSONObject(gone.body);
            assertTrue(PairingCrypto.verify(tv.phones.tvKey(), PairingCrypto.unpaired(tv.id, nonce), body.getString("signature")));
        }
    }

    @Test public void theRateLimitBlocksTheEleventhFailureInAMinute() throws Exception {
        try (PairingTestTv tv = new PairingTestTv("tv-1")) {
            for (int i = 0; i < PairedPhones.MAX_FAILURES; i++)
                assertEquals(401, tv.post("/api/paired-session", "", new JSONObject().put("pairId", "guess" + i).put("phoneNonce", PairingCrypto.nonce())).status);
            assertEquals(429, tv.post("/api/paired-session", "", new JSONObject().put("pairId", "guess").put("phoneNonce", PairingCrypto.nonce())).status);
        }
    }

    @Test public void theNewEndpointsKeepTheOriginCheck() throws Exception {
        try (PairingTestTv tv = new PairingTestTv("tv-1")) {
            java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(tv.server.url() + "/api/paired-session").openConnection();
            c.setRequestMethod("POST"); c.setDoOutput(true); c.setRequestProperty("Content-Type", "application/json"); c.setRequestProperty("Origin", "http://attacker.invalid");
            c.getOutputStream().write("{\"pairId\":\"x\",\"phoneNonce\":\"AAAA\"}".getBytes());
            assertEquals(403, c.getResponseCode());
        }
    }
}
