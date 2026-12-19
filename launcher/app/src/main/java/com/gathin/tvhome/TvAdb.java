package com.gathin.tvhome;

import java.io.Closeable;

/**
 * The ADB client TV cleanup needs, and nothing more: pair once with a code, connect, run one shell command and read its
 * output (docs/plans/2026-12-19-tv-cleanup-on-the-tv.md). Only {@link CleanupCommands} may call {@link #shell}; a source
 * scan test fails the build when any other class does, or when any class but the one implementation names the library.
 *
 * <p>An interface so the library behind it can change without touching the rest: the pairing's SPAKE2 is LGPL‑3.0 in
 * spake2-java, and a permissive route (BoringSSL's SPAKE2, as Shizuku pairs) may replace it.
 */
interface TvAdb extends Closeable {
    /** The pairing code was not the one on the screen: Android shows a new code, and the person types that. */
    final class WrongCode extends Exception {
        WrongCode(Throwable cause) { super("pairing code refused", cause); }
    }

    /** The TV's adbd knows no pairing for this app's key (never paired, forgotten, or 7 days unused). */
    final class NotPaired extends Exception {
        NotPaired(Throwable cause) { super("not paired", cause); }
    }

    /** Pairs this app's key with adbd's pairing service at host:port, using the 6-digit code. Blocking. */
    void pair(String host, int port, String code) throws Exception;

    /** Connects to adbd's TLS service at host:port with the paired key. Blocking. */
    void connect(String host, int port) throws Exception;

    /** Runs one command through adbd's {@code shell:} service and returns everything it printed. Blocking. */
    String shell(String command) throws Exception;

    /** Ends the connection; never throws. */
    @Override void close();
}
