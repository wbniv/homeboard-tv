package com.gathin.tvhome.spake2;

import java.nio.charset.StandardCharsets;

/**
 * SPAKE2 over Ed25519 as BoringSSL runs it (SPAKE2_CTX), the one exchange adb's pairing needs: each side sends one
 * 32-byte message made from the password and gets the same 64-byte key from the other's message when both used the
 * same password. libadb's PairingAuthCtx uses only this interface (a local change listed in its provenance.json).
 *
 * <p>Before the first public release the implementation behind {@link #adbClient()} and {@link #adbServer()} changes
 * (spake2-java is LGPL-3.0; libvlc loses its GPL parts). Spake2Test pins the behaviour a replacement must keep.
 */
public interface Spake2 {
    /** adb's names, NUL included: adb passes sizeof() of its C strings to SPAKE2_CTX_new. */
    byte[] ADB_CLIENT_NAME = "adb pair client\u0000".getBytes(StandardCharsets.UTF_8);
    byte[] ADB_SERVER_NAME = "adb pair server\u0000".getBytes(StandardCharsets.UTF_8);
    int MESSAGE_BYTES = 32;
    int KEY_BYTES = 64;

    /** Our message for this password; once per instance. */
    byte[] start(byte[] password);

    /** The shared key from their message; once, after {@link #start}. Throws IllegalArgumentException for a message that is not a point. */
    byte[] finish(byte[] theirMessage);

    /** Wipes the secrets. */
    void destroy();

    /** The pairing client, as Homeboard is to the TV's adbd (SPAKE2's Alice). */
    static Spake2 adbClient() { return new Spake2Java(true, ADB_CLIENT_NAME, ADB_SERVER_NAME); }

    /** The pairing server, as adbd is (Bob); tests run the two against each other. */
    static Spake2 adbServer() { return new Spake2Java(false, ADB_SERVER_NAME, ADB_CLIENT_NAME); }
}
