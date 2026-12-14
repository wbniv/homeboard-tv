package com.gathin.tvhome;

import android.app.Activity;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.Log;
import android.widget.TextView;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/** Debug-only, bounded synthetic TCP load. This is not a video or playback test. */
public final class StreamNetworkProbeActivity extends Activity {
    private static final String TAG = "HB_STREAM_NET_PROBE";
    private final ExecutorService workers = Executors.newCachedThreadPool();
    private final AtomicLong total = new AtomicLong();
    private final Object overlapLock = new Object();
    private int activeWriters;
    private long overlapStart, overlapBytes;
    private volatile String overlapSummary = "OVERLAP none recorded";
    private final java.util.Set<Socket> sockets = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private volatile boolean running = true;
    private volatile ServerSocket server;
    private TextView report;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        report = new TextView(this);
        report.setTextSize(20);
        report.setText("Synthetic network measurement · preparing");
        setContentView(report);
        workers.execute(this::runProbe);
    }

    private void say(String text) {
        Log.i(TAG, text);
        runOnUiThread(() -> report.setText("Synthetic network measurement\n" + text + "\n" + overlapSummary));
    }

    private void battery(String label) {
        Intent i = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (i == null) { say(label + " battery unavailable"); return; }
        say(label + " battery_level=" + i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                + " scale=" + i.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
                + " temp_tenths_c=" + i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1)
                + " plugged=" + i.getIntExtra(BatteryManager.EXTRA_PLUGGED, -1));
    }

    private void runProbe() {
        try {
            Intent i = getIntent();
            String mode = i.getStringExtra("mode");
            String secret = i.getStringExtra("secret");
            String peer = i.getStringExtra("peer");
            int port = i.getIntExtra("port", 18765);
            int seconds = i.getIntExtra("seconds", 60);
            if (secret == null || !secret.matches("[a-f0-9]{32}") || peer == null
                    || port < 1024 || port > 65535 || seconds < 5 || seconds > 840) {
                throw new IllegalArgumentException("Invalid probe parameters");
            }
            battery("START");
            if ("sender".equals(mode)) {
                String secondPeer = i.getStringExtra("peer2");
                sender(InetAddress.getByName(peer), secondPeer == null ? null : InetAddress.getByName(secondPeer),
                        port, secret, seconds);
            }
            else if ("receiver".equals(mode)) receiver(peer, port, secret, seconds,
                    i.getIntExtra("connections", 1));
            else throw new IllegalArgumentException("Invalid mode");
            battery("END");
        } catch (Exception e) {
            say("FAIL " + e.getClass().getSimpleName() + ": " + e.getMessage());
        } finally {
            running = false;
            closeServer();
        }
    }

    private void sender(InetAddress allowed, InetAddress allowed2, int port, String secret, int seconds) throws Exception {
        server = new ServerSocket(port);
        server.setSoTimeout(1000);
        long end = SystemClock.elapsedRealtime() + seconds * 1000L;
        say("SENDER_READY seconds=" + seconds);
        while (running && SystemClock.elapsedRealtime() < end) {
            try {
                Socket socket = server.accept();
                if (!allowed.equals(socket.getInetAddress()) && !socket.getInetAddress().equals(allowed2)) {
                    socket.close(); continue;
                }
                sockets.add(socket);
                workers.execute(() -> serve(socket, secret, end));
            } catch (java.net.SocketTimeoutException ignored) { }
        }
        closeServer();
        say("SENDER_END total_bytes=" + total.get());
    }

    private void serve(Socket socket, String secret, long end) {
        boolean writing = false;
        try (Socket s = socket) {
            s.setSoTimeout(5000);
            InputStream in = s.getInputStream();
            StringBuilder line = new StringBuilder();
            for (int c; (c = in.read()) >= 0 && c != '\n' && line.length() < 256;) {
                if (c != '\r') line.append((char) c);
            }
            if (!line.toString().equals("GET /" + secret + " HTTP/1.0")) return;
            OutputStream out = s.getOutputStream();
            out.write("HTTP/1.0 200 OK\r\nContent-Type: application/octet-stream\r\n\r\n".getBytes(StandardCharsets.US_ASCII));
            synchronized (overlapLock) {
                activeWriters++;
                writing = true;
                if (activeWriters == 2) {
                    overlapStart = SystemClock.elapsedRealtime();
                    overlapBytes = total.get();
                    Log.i(TAG, "OVERLAP_START elapsed_ms=" + overlapStart);
                }
            }
            byte[] bytes = new byte[64 * 1024];
            Arrays.fill(bytes, (byte) 0xa5);
            while (running && SystemClock.elapsedRealtime() < end) {
                out.write(bytes);
                total.addAndGet(bytes.length);
            }
        } catch (Exception e) { Log.i(TAG, "sender connection closed: " + e.getClass().getSimpleName()); }
        finally {
            if (writing) synchronized (overlapLock) {
                if (activeWriters == 2) {
                    long now = SystemClock.elapsedRealtime();
                    overlapSummary = "OVERLAP_END duration_ms=" + (now - overlapStart)
                            + " bytes_approx=" + (total.get() - overlapBytes);
                    Log.i(TAG, overlapSummary);
                }
                activeWriters--;
            }
            sockets.remove(socket);
        }
    }

    private void receiver(String host, int port, String secret, int seconds, int count) throws Exception {
        if (count < 1 || count > 2) throw new IllegalArgumentException("Invalid connection count");
        long deadline = SystemClock.elapsedRealtime() + 90_000L;
        Socket[] sockets = new Socket[count];
        for (int index = 0; index < count; index++) {
            while (running && SystemClock.elapsedRealtime() < deadline) {
                Socket s = new Socket();
                try { s.connect(new java.net.InetSocketAddress(host, port), 2000); sockets[index] = s; this.sockets.add(s); break; }
                catch (java.io.IOException e) { s.close(); Thread.sleep(1000); }
            }
            if (sockets[index] == null) throw new java.io.IOException("Sender unavailable");
        }
        long began = SystemClock.elapsedRealtime();
        java.util.concurrent.CountDownLatch done = new java.util.concurrent.CountDownLatch(count);
        java.util.concurrent.atomic.AtomicInteger failures = new java.util.concurrent.atomic.AtomicInteger();
        for (Socket socket : sockets) workers.execute(() -> {
            long received = 0;
            try (Socket s = socket) {
                s.setSoTimeout(5000);
                s.getOutputStream().write(("GET /" + secret + " HTTP/1.0\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
                InputStream in = s.getInputStream();
                int matched = 0;
                byte[] delimiter = {'\r', '\n', '\r', '\n'};
                StringBuilder header = new StringBuilder();
                while (matched < 4 && header.length() < 1024) {
                    int c = in.read(); if (c < 0) throw new java.io.EOFException();
                    header.append((char)c); matched = c == delimiter[matched] ? matched + 1 : 0;
                }
                if (matched != 4 || !header.toString().startsWith("HTTP/1.0 200 ")) throw new java.io.IOException("Bad response");
                byte[] b = new byte[64 * 1024];
                while (running && SystemClock.elapsedRealtime() - began < seconds * 1000L) {
                    int n = in.read(b);
                    if (n < 0) throw new java.io.EOFException("Sender ended before measurement");
                    received += n; total.addAndGet(n);
                }
                Log.i(TAG, "RECEIVER_CONNECTION bytes=" + received);
            } catch (Exception e) { failures.incrementAndGet(); Log.e(TAG, "RECEIVER_ERROR " + e.getClass().getSimpleName()); }
            finally { this.sockets.remove(socket); done.countDown(); }
        });
        if (!done.await(seconds + 10L, TimeUnit.SECONDS)) throw new java.io.IOException("Receiver timeout");
        long elapsed = SystemClock.elapsedRealtime() - began;
        say("RECEIVER_END connections=" + count + " failures=" + failures.get() + " bytes=" + total.get() + " elapsed_ms=" + elapsed);
    }

    private void closeServer() { try { if (server != null) server.close(); } catch (Exception ignored) { } }
    @Override protected void onDestroy() {
        running = false;
        closeServer();
        for (Socket socket : sockets) try { socket.close(); } catch (Exception ignored) { }
        workers.shutdownNow();
        super.onDestroy();
    }
}
