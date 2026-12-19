package com.gathin.tvhome;

import com.gathin.tvhome.spake2.Spake2;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Arrays;
import org.junit.Test;
import static org.junit.Assert.*;

/**
 * The contract of Homeboard's SPAKE2 interface, which TV cleanup's pairing uses and nothing else does. spake2-java
 * (LGPL-3.0) is behind it now and is replaced before the first public release (libvlc loses its GPL parts, so the APK
 * stops being GPL); a replacement passes this test, then pairs with a real TV (docs/plans/2026-12-19-tv-cleanup-on-the-tv.md).
 */
public class Spake2Test {
    private static final SecureRandom RANDOM = new SecureRandom();

    private static byte[] password() {
        byte[] p = new byte[6 + 64]; // a 6-digit code and 64 bytes of TLS keying material, as adb builds it
        RANDOM.nextBytes(p);
        return p;
    }

    @Test public void adbNamesKeepTheirNul() {
        assertArrayEquals("adb pair client\0".getBytes(StandardCharsets.UTF_8), Spake2.ADB_CLIENT_NAME);
        assertArrayEquals("adb pair server\0".getBytes(StandardCharsets.UTF_8), Spake2.ADB_SERVER_NAME);
    }

    @Test public void clientAndServerWithOnePasswordGetOneKey() {
        for (int i = 0; i < 32; i++) {
            byte[] password = password();
            Spake2 client = Spake2.adbClient(), server = Spake2.adbServer();
            byte[] toServer = client.start(password), toClient = server.start(password);
            assertEquals(Spake2.MESSAGE_BYTES, toServer.length);
            assertEquals(Spake2.MESSAGE_BYTES, toClient.length);
            byte[] clientKey = client.finish(toClient), serverKey = server.finish(toServer);
            assertEquals(Spake2.KEY_BYTES, clientKey.length);
            assertArrayEquals("run " + i, clientKey, serverKey);
            client.destroy(); server.destroy();
        }
    }

    @Test public void differentPasswordsGetDifferentKeys() {
        byte[] a = password(), b = a.clone();
        b[0] ^= 1;
        Spake2 client = Spake2.adbClient(), server = Spake2.adbServer();
        byte[] toServer = client.start(a), toClient = server.start(b);
        assertFalse(Arrays.equals(client.finish(toClient), server.finish(toServer)));
    }

    @Test public void eachRunMakesAFreshMessage() {
        byte[] password = password();
        assertFalse(Arrays.equals(Spake2.adbClient().start(password), Spake2.adbClient().start(password)));
    }

    @Test public void aMessageOfTheWrongSizeIsRefused() {
        Spake2 client = Spake2.adbClient();
        client.start(password());
        try { client.finish(new byte[31]); fail("a 31-byte message was taken"); }
        catch (IllegalArgumentException expected) { }
    }

    @Test public void finishBeforeStartIsRefused() {
        try { Spake2.adbClient().finish(new byte[32]); fail("finish ran before start"); }
        catch (IllegalStateException expected) { }
    }
}
