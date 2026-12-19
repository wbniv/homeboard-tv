package com.gathin.tvhome;

import android.os.Build;
import io.github.muntashirakon.adb.AbsAdbConnectionManager;
import io.github.muntashirakon.adb.AdbAuthenticationFailedException;
import io.github.muntashirakon.adb.AdbPairingRequiredException;
import io.github.muntashirakon.adb.AdbStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.PrivateKey;
import java.security.cert.Certificate;
import java.util.concurrent.TimeUnit;

/**
 * {@link TvAdb} on the vendored libadb-android (vendor/libadb-android, Apache‑2.0) with spake2-java (LGPL‑3.0) for the
 * pairing. The only class that names the library: replacing it replaces the library.
 */
final class LibAdbTvAdb implements TvAdb {
    /** Shown on the TV under Wireless debugging → Paired devices, where the person can forget it. One
     *  word: Android keeps only the key name's first word ("Homeboard on this TV" was listed as "Homeboard", Cast1). */
    static final String DEVICE_NAME = "Homeboard";
    /** A shell command's whole output is read; more than this is not something cleanup ever asks for. */
    private static final int MAX_OUTPUT = 16 * 1024 * 1024;

    private final Manager manager;

    LibAdbTvAdb(AdbIdentity identity) throws Exception {
        manager = new Manager(identity);
    }

    @Override public void pair(String host, int port, String code) throws Exception {
        try {
            manager.pair(host, port, code);
        } catch (IOException e) {
            // PairingConnectionCtx: SPAKE2 messages that do not agree, or peer info that will not decrypt, mean the
            // code was wrong. A refused or reset socket is not a wrong code.
            String m = String.valueOf(e.getMessage());
            if (m.contains("Exchanging message") || m.contains("peer info")) throw new WrongCode(e);
            throw e;
        }
    }

    @Override public void connect(String host, int port) throws Exception {
        try {
            manager.connect(host, port);
        } catch (AdbPairingRequiredException | AdbAuthenticationFailedException e) {
            throw new NotPaired(e);
        }
        if (!manager.isConnected()) throw new NotPaired(null);
    }

    @Override public String shell(String command) throws Exception {
        try (AdbStream stream = manager.openStream("shell:" + command); InputStream in = stream.openInputStream()) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            for (int n; (n = in.read(buffer)) != -1; ) {
                out.write(buffer, 0, n);
                if (out.size() > MAX_OUTPUT) throw new IOException("shell output over " + MAX_OUTPUT + " bytes");
            }
            return out.toString(StandardCharsets.UTF_8.name());
        }
    }

    @Override public void close() {
        try { manager.disconnect(); } catch (Exception ignored) { /* already gone */ }
    }

    private static final class Manager extends AbsAdbConnectionManager {
        private final AdbIdentity identity;

        Manager(AdbIdentity identity) {
            this.identity = identity;
            setApi(Build.VERSION.SDK_INT);
            setTimeout(10, TimeUnit.SECONDS);
            setThrowOnUnauthorised(true);
        }

        @Override protected PrivateKey getPrivateKey() { return identity.privateKey(); }
        @Override protected Certificate getCertificate() { return identity.certificate(); }
        @Override protected String getDeviceName() { return DEVICE_NAME; }
    }
}
