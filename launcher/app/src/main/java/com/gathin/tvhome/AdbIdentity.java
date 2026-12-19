package com.gathin.tvhome;

import android.content.Context;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import java.io.File;
import java.io.IOException;
import java.math.BigInteger;
import java.nio.file.Files;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.SecureRandom;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.security.spec.PKCS8EncodedKeySpec;
import java.util.Arrays;
import java.util.Date;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * The RSA key Homeboard pairs with its own TV's adbd, made on the TV and never leaving it
 * (docs/plans/2026-12-19-tv-cleanup-on-the-tv.md, Safety → The key).
 *
 * <p>The TLS stack Homeboard ships (Conscrypt from the APK) cannot sign with an Android Keystore key, so the RSA key is
 * kept in no-backup storage sealed with a Keystore AES‑GCM key: a copy of the app's files is useless without this TV's
 * Keystore. Never logged; {@link #toString} names no key material.
 */
final class AdbIdentity {
    /** Seals and opens the private key at rest. The real one is Android Keystore; tests use a fake. */
    interface Sealer {
        byte[] seal(byte[] plain) throws Exception;
        byte[] open(byte[] sealed) throws Exception;
    }

    static final String DIRECTORY = "adb-identity";
    private final PrivateKey privateKey;
    private final X509Certificate certificate;

    private AdbIdentity(PrivateKey privateKey, X509Certificate certificate) {
        this.privateKey = privateKey;
        this.certificate = certificate;
    }

    PrivateKey privateKey() { return privateKey; }
    X509Certificate certificate() { return certificate; }

    @Override public String toString() { return "AdbIdentity(" + certificate.getSubjectX500Principal().getName() + ")"; }

    static AdbIdentity load(Context context) throws Exception {
        return load(new File(context.getNoBackupFilesDir(), DIRECTORY), new KeystoreSealer());
    }

    /** The saved identity in dir, or a new one saved there. A key that will not open is replaced, so pairing again. */
    static synchronized AdbIdentity load(File dir, Sealer sealer) throws Exception {
        File key = new File(dir, "key.sealed"), cert = new File(dir, "cert.der");
        if (key.isFile() && cert.isFile()) {
            try {
                byte[] pkcs8 = sealer.open(Files.readAllBytes(key.toPath()));
                PrivateKey privateKey = KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(pkcs8));
                Arrays.fill(pkcs8, (byte) 0);
                X509Certificate c = (X509Certificate) CertificateFactory.getInstance("X.509")
                        .generateCertificate(new java.io.ByteArrayInputStream(Files.readAllBytes(cert.toPath())));
                return new AdbIdentity(privateKey, c);
            } catch (Exception unreadable) {
                // Keystore cleared (a restore onto another TV, or a reset of the app's keys): start again.
            }
        }
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048, new SecureRandom());
        KeyPair pair = generator.generateKeyPair();
        long now = System.currentTimeMillis();
        X509Certificate c = SelfSignedCertificate.create(pair, LibAdbTvAdb.DEVICE_NAME,
                new Date(now - 24L * 3600_000L), new Date(now + 30L * 365 * 24 * 3600_000L),
                new BigInteger(63, new SecureRandom()).add(BigInteger.ONE));
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("cannot make " + dir);
        byte[] pkcs8 = pair.getPrivate().getEncoded();
        byte[] sealed = sealer.seal(pkcs8);
        Arrays.fill(pkcs8, (byte) 0);
        write(new File(dir, "key.sealed"), sealed);
        write(new File(dir, "cert.der"), c.getEncoded());
        return new AdbIdentity(pair.getPrivate(), c);
    }

    /** Forgets the key here; the TV's own list still shows it until forgotten there or 7 days pass. */
    static synchronized void forget(File dir) {
        for (String name : new String[]{"key.sealed", "cert.der"}) {
            File f = new File(dir, name);
            if (f.exists() && !f.delete()) f.deleteOnExit();
        }
    }

    private static void write(File file, byte[] data) throws IOException {
        File tmp = new File(file.getPath() + ".tmp");
        Files.write(tmp.toPath(), data);
        tmp.setReadable(false, false); tmp.setReadable(true, true);
        if (!tmp.renameTo(file)) throw new IOException("cannot save " + file.getName());
    }

    /** AES‑256‑GCM in Android Keystore; the stored form is the 12‑byte IV followed by the ciphertext. */
    static final class KeystoreSealer implements Sealer {
        private static final String ALIAS = "homeboard-adb-identity";

        private static SecretKey key() throws Exception {
            KeyStore store = KeyStore.getInstance("AndroidKeyStore");
            store.load(null);
            if (store.getKey(ALIAS, null) instanceof SecretKey k) return k;
            KeyGenerator g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
            g.init(new KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256).build());
            return g.generateKey();
        }

        @Override public byte[] seal(byte[] plain) throws Exception {
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.ENCRYPT_MODE, key());
            byte[] iv = c.getIV(), body = c.doFinal(plain), out = new byte[iv.length + body.length];
            System.arraycopy(iv, 0, out, 0, iv.length);
            System.arraycopy(body, 0, out, iv.length, body.length);
            return out;
        }

        @Override public byte[] open(byte[] sealed) throws Exception {
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(128, sealed, 0, 12));
            return c.doFinal(sealed, 12, sealed.length - 12);
        }
    }
}
