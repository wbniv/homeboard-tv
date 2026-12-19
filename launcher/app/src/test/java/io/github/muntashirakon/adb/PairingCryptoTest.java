package io.github.muntashirakon.adb;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import org.junit.Test;
import static org.junit.Assert.*;

/**
 * In libadb's package because PairingAuthCtx is package-private; it is Homeboard's test, not vendored code.
 *
 * Regression, Cast1 2026-12-19: with spake2-java 2.2.1 the right pairing code failed against the TV's adbd. Its Ed25519
 * point decoding sign-extended s[31] and its field arithmetic overflowed, so two SPAKE2 contexts with the same
 * password disagreed or threw "not on the curve" for most random messages. Re-pinned at 39dc3b8
 * (dev/vendor-adb-client.py); every one of many random pairings must now agree end to end, as libadb runs them.
 */
public class PairingCryptoTest {
    @Test public void clientAndServerAgreeForEveryRandomPairing() {
        SecureRandom random = new SecureRandom();
        for (int i = 0; i < 48; i++) {
            // A 6-digit code followed by 64 bytes of TLS keying material, as PairingConnectionCtx builds the password.
            byte[] password = new byte[6 + 64];
            random.nextBytes(password);
            PairingAuthCtx client = PairingAuthCtx.createAlice(password), server = PairingAuthCtx.createBob(password);
            assertNotNull(client); assertNotNull(server);
            assertTrue("run " + i + ": the client takes the server's message", client.initCipher(server.getMsg()));
            assertTrue("run " + i + ": the server takes the client's message", server.initCipher(client.getMsg()));
            byte[] info = ("peer info " + i).getBytes(StandardCharsets.UTF_8);
            assertArrayEquals("run " + i + ": the server reads what the client sealed", info, server.decrypt(client.encrypt(info)));
        }
    }

    @Test public void aWrongCodeIsRefused() {
        byte[] a = new byte[70], b = new byte[70];
        new SecureRandom().nextBytes(a);
        System.arraycopy(a, 0, b, 0, 70);
        b[0] ^= 1;
        PairingAuthCtx client = PairingAuthCtx.createAlice(a), server = PairingAuthCtx.createBob(b);
        assertTrue(client.initCipher(server.getMsg()));
        assertTrue(server.initCipher(client.getMsg()));
        assertNull("a different password cannot open the peer info", server.decrypt(client.encrypt(new byte[]{1, 2, 3})));
    }
}
