package com.gathin.tvhome;

import static org.junit.Assert.*;

import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/** The TV's paired phones (docs/plans/2026-12-19-prefer-homeboard-pairing.md, verification step 2 and the threat model). */
@RunWith(RobolectricTestRunner.class) @Config(sdk = 34)
public class PairedPhonesTest {
    private final AtomicLong clock = new AtomicLong(1_000), wall = new AtomicLong(1_766_000_000_000L);
    private final AtomicReference<String> saved = new AtomicReference<>("");
    private final PairingKeys.Software tvKeys = new PairingKeys.Software(), phoneKeys = new PairingKeys.Software();
    private PhoneEditorSession session = new PhoneEditorSession(clock::get);
    private PairedPhones phones() {
        PairedPhones phones = new PairedPhones(new PairedPhones.Store() {
            @Override public String load() { return saved.get(); }
            @Override public void save(String json) { saved.set(json); }
        }, tvKeys, clock::get, wall::get, () -> "tv-1");
        phones.onRemoved(session::dropPaired);
        return phones;
    }
    private PairedPhones.Phone pair(PairedPhones phones, String name) throws Exception { return phones.pair(name, phoneKeys.create("pair:" + name)); }
    private String sign(String name, String pairId, String tvNonce) throws Exception { return phoneKeys.sign("pair:" + name, PairingCrypto.phoneAnswer("tv-1", pairId, tvNonce)); }

    /** One full renewal; the session it gives. */
    private String renew(PairedPhones phones, PairedPhones.Phone phone) throws Exception {
        String phoneNonce = PairingCrypto.nonce();
        PairedPhones.Challenge challenge = phones.challenge("192.168.4.50", phone.pairId, phoneNonce);
        assertTrue("the TV signs its id and both nonces", PairingCrypto.verify(phones.tvKey(), PairingCrypto.tvChallenge("tv-1", phoneNonce, challenge.tvNonce), challenge.signature));
        PairedPhones.Phone answered = phones.answer("192.168.4.50", phone.pairId, challenge.tvNonce, sign(phone.name, phone.pairId, challenge.tvNonce));
        return session.joinPaired(answered.pairId, answered.name);
    }

    @Test public void aGoodSignatureGivesASession() throws Exception {
        PairedPhones phones = phones(); PairedPhones.Phone pixel = pair(phones, "Pixel 8");
        String token = renew(phones, pixel);
        assertTrue(session.authorized(token, false));
        assertEquals("Pixel 8", session.name(token));
        assertEquals(pixel.pairId, session.pairIdOf(token));
        assertEquals("a second renewal replaces the first session", 1, session.clientCount());
        String again = renew(phones, pixel);
        assertFalse(session.authorized(token, false)); assertTrue(session.authorized(again, false));
    }

    @Test public void anUnknownPairingIsRefusedWithTheTvsSignature() throws Exception {
        PairedPhones phones = phones(); pair(phones, "Pixel 8");
        String nonce = PairingCrypto.nonce();
        PairedPhones.Unpaired unpaired = assertThrows(PairedPhones.Unpaired.class, () -> phones.challenge("192.168.4.50", "nobody", nonce));
        assertEquals(nonce, unpaired.nonce);
        assertTrue(PairingCrypto.verify(phones.tvKey(), PairingCrypto.unpaired("tv-1", nonce), phones.unpairedSignature(nonce)));
        assertThrows(PairedPhones.Unpaired.class, () -> phones.answer("192.168.4.50", "nobody", PairingCrypto.nonce(), "AAAA"));
    }

    @Test public void aBadSignatureIsRefused() throws Exception {
        PairedPhones phones = phones(); PairedPhones.Phone pixel = pair(phones, "Pixel 8"); pair(phones, "Pixel 6a");
        PairedPhones.Challenge challenge = phones.challenge("192.168.4.50", pixel.pairId, PairingCrypto.nonce());
        assertThrows("signed by another phone's key", PairedPhones.Refused.class,
            () -> phones.answer("192.168.4.50", pixel.pairId, challenge.tvNonce, sign("Pixel 6a", pixel.pairId, challenge.tvNonce)));
        assertEquals("no session", 0, session.clientCount());
    }

    @Test public void aNonceCannotBeReplayedNorUsedAfter30SecondsNorByAnotherPairing() throws Exception {
        PairedPhones phones = phones(); PairedPhones.Phone pixel = pair(phones, "Pixel 8"), other = pair(phones, "Pixel 6a");
        PairedPhones.Challenge first = phones.challenge("192.168.4.50", pixel.pairId, PairingCrypto.nonce());
        String signature = sign("Pixel 8", pixel.pairId, first.tvNonce);
        phones.answer("192.168.4.50", pixel.pairId, first.tvNonce, signature);
        assertThrows("reused", PairedPhones.Refused.class, () -> phones.answer("192.168.4.50", pixel.pairId, first.tvNonce, signature));

        PairedPhones.Challenge old = phones.challenge("192.168.4.50", pixel.pairId, PairingCrypto.nonce());
        clock.addAndGet(31_000);
        assertThrows("31 seconds old", PairedPhones.Refused.class, () -> phones.answer("192.168.4.50", pixel.pairId, old.tvNonce, sign("Pixel 8", pixel.pairId, old.tvNonce)));

        PairedPhones.Challenge theirs = phones.challenge("192.168.4.50", other.pairId, PairingCrypto.nonce());
        assertThrows("issued to another pairing", PairedPhones.Refused.class, () -> phones.answer("192.168.4.50", pixel.pairId, theirs.tvNonce, sign("Pixel 8", pixel.pairId, theirs.tvNonce)));
        assertThrows("burnt by the failed try", PairedPhones.Refused.class, () -> phones.answer("192.168.4.50", other.pairId, theirs.tvNonce, sign("Pixel 6a", other.pairId, theirs.tvNonce)));
    }

    @Test public void removeEndsTheLiveSessionAtOnce() throws Exception {
        PairedPhones phones = phones(); PairedPhones.Phone pixel = pair(phones, "Pixel 8"), other = pair(phones, "Pixel 6a");
        String token = renew(phones, pixel), theirs = renew(phones, other);
        assertTrue(phones.remove(pixel.pairId));
        assertFalse("its session ended with it", session.authorized(token, false));
        assertTrue("the other phone carries on", session.authorized(theirs, false));
        assertThrows(PairedPhones.Unpaired.class, () -> phones.challenge("192.168.4.50", pixel.pairId, PairingCrypto.nonce()));
        assertEquals(1, phones.removeAll());
        assertFalse(session.authorized(theirs, false));
        assertEquals(0, phones().count());
    }

    @Test public void theNinthPhoneIsRefusedAndNoPairedPhoneIsDropped() throws Exception {
        PairedPhones phones = phones();
        for (int i = 1; i <= PairedPhones.MAX; i++) pair(phones, "Phone " + i);
        PairedPhones.Full full = assertThrows(PairedPhones.Full.class, () -> pair(phones, "Phone 9"));
        assertEquals("This TV has 8 paired phones. Remove one under Devices first.", full.getMessage());
        assertEquals(PairedPhones.MAX, phones.count());
        for (int i = 1; i <= PairedPhones.MAX; i++) { String name = "Phone " + i; assertTrue(name, phones.phones().stream().anyMatch(p -> p.name.equals(name))); }
    }

    @Test public void aPairingUnusedForAYearStillRenews() throws Exception {
        PairedPhones phones = phones(); PairedPhones.Phone pixel = pair(phones, "Pixel 8");
        clock.addAndGet(365L * 24 * 3_600_000); wall.addAndGet(365L * 24 * 3_600_000);
        session = new PhoneEditorSession(clock::get);   // the link has restarted many times since
        PairedPhones restarted = phones();
        assertTrue(session.authorized(renew(restarted, pixel), false));
        assertEquals(wall.get(), restarted.phones().get(0).lastUsed);
    }

    @Test public void whatTheTvKeepsIsPublic() throws Exception {
        PairedPhones phones = phones(); PairedPhones.Phone pixel = pair(phones, "Pixel 8"); renew(phones, pixel);
        JSONObject record = new JSONArray(saved.get()).getJSONObject(0);
        assertEquals("pairId name publicKey paired lastUsed", String.join(" ", iterable(record.keys())));
        assertEquals(pixel.publicKey, record.getString("publicKey"));
        assertFalse(saved.get().contains("token"));
        assertEquals("only the TV's own key is in its key store", java.util.Set.of(PairedPhones.TV_KEY), tvKeys.pairs.keySet());
    }

    @Test public void tenFailuresAMinuteBlockTheEleventhForFiveMinutes() throws Exception {
        PairedPhones phones = phones(); PairedPhones.Phone pixel = pair(phones, "Pixel 8");
        for (int i = 0; i < PairedPhones.MAX_FAILURES; i++) assertThrows(PairedPhones.Unpaired.class, () -> phones.challenge("192.168.4.66", "guess", PairingCrypto.nonce()));
        assertThrows(PairedPhones.Blocked.class, () -> phones.challenge("192.168.4.66", "guess", PairingCrypto.nonce()));
        assertThrows("blocked even with a real pairing", PairedPhones.Blocked.class, () -> phones.challenge("192.168.4.66", pixel.pairId, PairingCrypto.nonce()));
        assertNotNull("another address is not blocked", phones.challenge("192.168.4.50", pixel.pairId, PairingCrypto.nonce()));
        clock.addAndGet(PairedPhones.BLOCK);
        assertNotNull(phones.challenge("192.168.4.66", pixel.pairId, PairingCrypto.nonce()));
    }

    private static java.util.List<String> iterable(java.util.Iterator<String> keys) { java.util.List<String> list = new java.util.ArrayList<>(); keys.forEachRemaining(list::add); return list; }
}
