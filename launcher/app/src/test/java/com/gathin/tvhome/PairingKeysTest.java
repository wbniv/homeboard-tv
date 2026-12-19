package com.gathin.tvhome;

import static org.junit.Assert.*;

import java.security.KeyPairGenerator;
import java.security.spec.ECGenParameterSpec;
import org.junit.Test;

/** The signatures a paired phone and its TV exchange (docs/plans/2026-12-19-prefer-homeboard-pairing.md, verification step 1). */
public class PairingKeysTest {
    @Test public void aKeySignsAndOnlyItsSignatureChecksOut() throws Exception {
        PairingKeys.Software keys = new PairingKeys.Software();
        String phone = keys.create("pair:tv"), other = keys.create("pair:other");
        byte[] data = PairingCrypto.phoneAnswer("tv", "pairing", PairingCrypto.nonce());
        String signature = keys.sign("pair:tv", data);
        assertTrue(PairingCrypto.verify(phone, data, signature));
        assertFalse("another key's signature", PairingCrypto.verify(other, data, signature));
        assertFalse("other data", PairingCrypto.verify(phone, PairingCrypto.phoneAnswer("tv", "pairing", PairingCrypto.nonce()), signature));
        assertEquals("the public key is what was made", phone, keys.publicKey("pair:tv"));
    }

    @Test public void aSignatureMadeForOneRoleNeverPassesForAnother() throws Exception {
        PairingKeys.Software keys = new PairingKeys.Software();
        String key = keys.create("k"), a = "AAAA", b = "BBBB";
        String asTv = keys.sign("k", PairingCrypto.tvChallenge("tv", a, b));
        assertTrue(PairingCrypto.verify(key, PairingCrypto.tvChallenge("tv", a, b), asTv));
        assertFalse(PairingCrypto.verify(key, PairingCrypto.phoneAnswer("tv", a, b), asTv));
        assertFalse(PairingCrypto.verify(key, PairingCrypto.unpaired("tv", a), keys.sign("k", PairingCrypto.tvChallenge("tv", a, a))));
        assertFalse("another TV's id", PairingCrypto.verify(key, PairingCrypto.tvChallenge("tv2", a, b), asTv));
    }

    @Test public void aDeletedKeyCannotSign() throws Exception {
        PairingKeys.Software keys = new PairingKeys.Software();
        keys.create("pair:tv"); keys.delete("pair:tv");
        assertNull(keys.publicKey("pair:tv"));
        assertThrows(java.security.GeneralSecurityException.class, () -> keys.sign("pair:tv", new byte[]{1}));
    }

    @Test public void onlyP256PublicKeysAndPlainFieldsAreAccepted() throws Exception {
        KeyPairGenerator p384 = KeyPairGenerator.getInstance("EC"); p384.initialize(new ECGenParameterSpec("secp384r1"));
        String big = PairingCrypto.encode(p384.generateKeyPair().getPublic().getEncoded());
        assertThrows(IllegalArgumentException.class, () -> PairingCrypto.publicKey(big));
        assertThrows(IllegalArgumentException.class, () -> PairingCrypto.publicKey("not-a-key"));
        assertThrows(IllegalArgumentException.class, () -> PairingCrypto.publicKey(null));
        assertFalse(PairingCrypto.verify("garbage", new byte[]{1}, "AAAA"));
        assertThrows("a separator cannot be smuggled into a signed field", IllegalArgumentException.class, () -> PairingCrypto.phoneAnswer("tv|x", "p", "n"));
        assertNotEquals(PairingCrypto.nonce(), PairingCrypto.nonce());
    }
}
