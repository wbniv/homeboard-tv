package com.gathin.tvhome;

import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Log;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.spec.ECGenParameterSpec;
import java.util.HashMap;
import java.util.Map;

/**
 * Signing keys for pairing, one per alias (docs/plans/2026-12-19-prefer-homeboard-pairing.md). The app's keys live in the Android Keystore:
 * P-256, made inside it and never exportable, so only the public half ever leaves; {@link Software} is for JVM tests only. Nothing here
 * logs a key or a signature.
 */
interface PairingKeys {
    /** Makes a new key pair under {@code alias}, replacing any old one, and returns its public key (X.509, base64url). */
    String create(String alias) throws GeneralSecurityException;
    /** The public key under {@code alias}, or null when there is none. */
    String publicKey(String alias) throws GeneralSecurityException;
    /** A signature over {@code data} with the private key under {@code alias}, base64url. */
    String sign(String alias, byte[] data) throws GeneralSecurityException;
    /** Deletes the key under {@code alias}; nothing when there is none. */
    void delete(String alias);

    /**
     * The Android Keystore. {@code unlockedOnly}: the key signs only while the device is unlocked (the phone's keys; Android 9 and later).
     * StrongBox is used where the device has it.
     */
    static PairingKeys keystore(Context context, boolean unlockedOnly) {
        boolean strongBox = Build.VERSION.SDK_INT >= 28 && context.getPackageManager().hasSystemFeature(PackageManager.FEATURE_STRONGBOX_KEYSTORE);
        return new Keystore(strongBox, unlockedOnly);
    }

    final class Keystore implements PairingKeys {
        private static final String STORE = "AndroidKeyStore";
        private final boolean strongBox, unlockedOnly;
        Keystore(boolean strongBox, boolean unlockedOnly) { this.strongBox = strongBox; this.unlockedOnly = unlockedOnly; }

        private static KeyStore store() throws GeneralSecurityException {
            KeyStore store = KeyStore.getInstance(STORE);
            try { store.load(null); } catch (java.io.IOException unreadable) { throw new GeneralSecurityException("Keystore unavailable", unreadable); }
            return store;
        }

        @Override public synchronized String create(String alias) throws GeneralSecurityException {
            delete(alias);
            KeyPair pair;
            try { pair = generate(alias, strongBox, unlockedOnly); }
            catch (GeneralSecurityException | RuntimeException first) {
                // StrongBox can be listed and still refuse an EC key; a phone without a lock screen can refuse "unlocked only". The key stays in the
                // Keystore either way, and a phone without a lock screen is never locked, so the second try gives up nothing it had.
                Log.w("HomeboardPairing", "key with " + (strongBox ? "StrongBox" : "TEE") + (unlockedOnly ? ", unlocked only" : "") + " refused: " + first.getClass().getSimpleName());
                delete(alias);
                try { pair = generate(alias, false, unlockedOnly); }
                catch (GeneralSecurityException | RuntimeException second) { delete(alias); pair = generate(alias, false, false); }
            }
            return PairingCrypto.encode(pair.getPublic().getEncoded());
        }

        private static KeyPair generate(String alias, boolean strongBox, boolean unlockedOnly) throws GeneralSecurityException {
            KeyGenParameterSpec.Builder spec = new KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_SIGN | KeyProperties.PURPOSE_VERIFY)
                .setAlgorithmParameterSpec(new ECGenParameterSpec("secp256r1")).setDigests(KeyProperties.DIGEST_SHA256);
            if (Build.VERSION.SDK_INT >= 28) { if (unlockedOnly) spec.setUnlockedDeviceRequired(true); if (strongBox) spec.setIsStrongBoxBacked(true); }
            KeyPairGenerator generator = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, STORE);
            generator.initialize(spec.build());
            return generator.generateKeyPair();
        }

        @Override public String publicKey(String alias) throws GeneralSecurityException {
            KeyStore store = store();
            java.security.cert.Certificate certificate = store.getCertificate(alias);
            return certificate == null ? null : PairingCrypto.encode(certificate.getPublicKey().getEncoded());
        }

        @Override public String sign(String alias, byte[] data) throws GeneralSecurityException {
            java.security.Key key = store().getKey(alias, null);
            if (!(key instanceof PrivateKey)) throw new GeneralSecurityException("No pairing key");
            Signature signer = Signature.getInstance(PairingCrypto.ALGORITHM);
            signer.initSign((PrivateKey) key); signer.update(data);
            return PairingCrypto.encode(signer.sign());
        }

        @Override public void delete(String alias) {
            try { KeyStore store = store(); if (store.containsAlias(alias)) store.deleteEntry(alias); }
            catch (GeneralSecurityException unavailable) { /* nothing to delete */ }
        }
    }

    /** Key pairs in memory, for JVM tests, where there is no Keystore. Never used by the app. */
    final class Software implements PairingKeys {
        final Map<String, KeyPair> pairs = new HashMap<>();
        @Override public synchronized String create(String alias) throws GeneralSecurityException {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
            generator.initialize(new ECGenParameterSpec("secp256r1"));
            KeyPair pair = generator.generateKeyPair(); pairs.put(alias, pair);
            return PairingCrypto.encode(pair.getPublic().getEncoded());
        }
        @Override public synchronized String publicKey(String alias) { KeyPair pair = pairs.get(alias); return pair == null ? null : PairingCrypto.encode(pair.getPublic().getEncoded()); }
        @Override public synchronized String sign(String alias, byte[] data) throws GeneralSecurityException {
            KeyPair pair = pairs.get(alias);
            if (pair == null) throw new GeneralSecurityException("No pairing key");
            Signature signer = Signature.getInstance(PairingCrypto.ALGORITHM);
            signer.initSign(pair.getPrivate()); signer.update(data);
            return PairingCrypto.encode(signer.sign());
        }
        @Override public synchronized void delete(String alias) { pairs.remove(alias); }
        synchronized boolean has(String alias) { return pairs.containsKey(alias); }
    }
}
