package com.gathin.tvhome;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Base64;
import java.util.function.LongSupplier;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/** Bounded, authenticated status capability; it never contains Trello credentials. */
final class TrelloEnrollmentStatus {
    enum State { PENDING, CONNECTED, FAILED, CANCELLED }
    private static final long LIFETIME_MS = 5 * 60 * 1000L;
    private static final int MAX_QUERIES = 180;
    private final String session;
    private final LongSupplier clock;
    private final long expiresAt;
    private final byte[] key;
    private State state = State.PENDING;
    private int queries;
    private boolean closed;

    TrelloEnrollmentStatus(byte[] secret, String session, LongSupplier clock) throws GeneralSecurityException {
        if (secret.length != 32 || !session.matches("[A-Za-z0-9_-]{22}")) throw new IllegalArgumentException("Invalid capability");
        this.session = session;
        this.clock = clock;
        expiresAt = clock.getAsLong() + LIFETIME_MS;
        key = mac(secret, "homeboard-trello-status-v1");
    }

    synchronized void finish(State result) {
        if (result == State.PENDING) throw new IllegalArgumentException("Terminal state required");
        if (!closed && state == State.PENDING) state = result;
    }

    /** Returns state and MAC only for a valid, session-bound query. */
    synchronized Reply query(String sessionId, String nonce, String signature) throws GeneralSecurityException {
        if (closed || clock.getAsLong() >= expiresAt) { close(); throw new GeneralSecurityException("Expired"); }
        if (++queries > MAX_QUERIES) { close(); throw new GeneralSecurityException("Query limit"); }
        if (!session.equals(sessionId) || !nonce.matches("[A-Za-z0-9_-]{22}")) throw new GeneralSecurityException("Invalid request");
        byte[] supplied;
        try { supplied = Base64.getUrlDecoder().decode(signature); }
        catch (IllegalArgumentException invalid) { throw new GeneralSecurityException("Invalid request", invalid); }
        byte[] expected = mac(key, "query|" + session + "|" + nonce);
        if (!MessageDigest.isEqual(expected, supplied)) throw new GeneralSecurityException("Invalid request");
        String value = state.name().toLowerCase(java.util.Locale.ROOT);
        return new Reply(value, encode(mac(key, "reply|" + session + "|" + nonce + "|" + value)));
    }

    synchronized void close() { closed = true; Arrays.fill(key, (byte) 0); }
    private static byte[] mac(byte[] key, String message) throws GeneralSecurityException {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(key, "HmacSHA256"));
        return mac.doFinal(message.getBytes(StandardCharsets.UTF_8));
    }
    private static String encode(byte[] value) { return Base64.getUrlEncoder().withoutPadding().encodeToString(value); }
    static final class Reply {
        final String state, signature;
        Reply(String state, String signature) { this.state = state; this.signature = signature; }
    }
}
