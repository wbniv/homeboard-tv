package com.gathin.tvhome;

import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.interfaces.ECPublicKey;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;

/**
 * What a paired phone and its TV sign, and how a signature is checked (docs/plans/2026-12-19-prefer-homeboard-pairing.md, part 2).
 * ECDSA P-256 with SHA-256. Each side signs a context string that names its role, so a signature made as the TV can never pass as the
 * phone's, and the other way round. Every field is base64url or a TV id, so none can contain the separator.
 */
final class PairingCrypto {
    private PairingCrypto() { }
    static final String ALGORITHM = "SHA256withECDSA";
    private static final String FIELD = "[A-Za-z0-9_-]{1,200}";

    /** What the TV signs in its first answer: its id, the phone's nonce and its own. */
    static byte[] tvChallenge(String tvId, String phoneNonce, String tvNonce) { return context("tv", tvId, phoneNonce, tvNonce); }
    /** What the phone signs in its second request: the TV's id, its pairing and the TV's nonce. */
    static byte[] phoneAnswer(String tvId, String pairId, String tvNonce) { return context("phone", tvId, pairId, tvNonce); }
    /** What the TV signs when it does not know the pairing, so a phone deletes its key only when the real TV says so. */
    static byte[] unpaired(String tvId, String nonce) { return context("unpaired", tvId, nonce); }

    private static byte[] context(String role, String... fields) {
        StringBuilder text = new StringBuilder("hb-pair-v1|").append(role);
        for (String field : fields) {
            if (field == null || !field.matches(FIELD)) throw new IllegalArgumentException("Invalid pairing field");
            text.append('|').append(field);
        }
        return text.toString().getBytes(StandardCharsets.UTF_8);
    }

    static boolean field(String value) { return value != null && value.matches(FIELD); }

    /** A fresh single-use value: 24 random bytes, base64url. */
    static String nonce() { byte[] bytes = new byte[24]; new SecureRandom().nextBytes(bytes); return encode(bytes); }
    static String encode(byte[] bytes) { return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes); }

    /** A P-256 public key from its X.509 form, base64url; anything else is refused. */
    static PublicKey publicKey(String encoded) {
        try {
            if (encoded == null || encoded.length() > 400) throw new IllegalArgumentException("Invalid public key");
            PublicKey key = KeyFactory.getInstance("EC").generatePublic(new X509EncodedKeySpec(Base64.getUrlDecoder().decode(encoded)));
            if (!(key instanceof ECPublicKey) || ((ECPublicKey) key).getParams().getCurve().getField().getFieldSize() != 256)
                throw new IllegalArgumentException("Not a P-256 key");
            return key;
        } catch (IllegalArgumentException invalid) { throw invalid; }
        catch (Exception invalid) { throw new IllegalArgumentException("Invalid public key", invalid); }
    }

    /** Whether {@code signature} is {@code key}'s over {@code data}; false for anything malformed. */
    static boolean verify(String key, byte[] data, String signature) {
        try {
            if (signature == null || signature.length() > 200) return false;
            Signature check = Signature.getInstance(ALGORITHM);
            check.initVerify(publicKey(key)); check.update(data);
            return check.verify(Base64.getUrlDecoder().decode(signature));
        } catch (Exception malformed) { return false; }
    }
}
