package com.gathin.tvhome;

import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.LongSupplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Serves one file from the phone to the TV over the Wi‑Fi, with byte ranges (docs/plans/2026-12-13-stream-from-phone.md). The TV's
 * player opens {@link #url} like any web address and seeks by asking for ranges. The path carries an unguessable token, only the
 * TV's address may read it, and there is one file. Plain Java so the ranges and the rules are tested on the JVM; the Android service
 * supplies a {@link Source} over a content URI.
 */
final class StreamFileServer implements Closeable {
    /** Where the bytes come from. {@link #read} is positional and safe to call from several threads at once. */
    interface Source extends Closeable {
        long size() throws IOException;
        String mime();
        int read(long position, byte[] buffer, int offset, int length) throws IOException;
    }

    private static final Pattern RANGE = Pattern.compile("bytes=(\\d*)-(\\d*)");
    private static final int BUFFER = 256 * 1024;

    private final Source source;
    private final InetAddress onlyClient;
    private final String name, token;
    private final LongSupplier clock;
    private final ServerSocket server;
    private final ExecutorService connections = Executors.newCachedThreadPool(r -> { Thread t = new Thread(r, "stream-file"); t.setDaemon(true); return t; });
    private final AtomicLong lastRequest, sent = new AtomicLong();
    private final AtomicInteger active = new AtomicInteger();
    private volatile boolean closed;

    /**
     * @param bind the address to listen on (the phone's Wi‑Fi address; loopback in tests)
     * @param onlyClient the only address allowed to read (the TV), or null to allow any (tests)
     */
    StreamFileServer(Source source, InetAddress bind, InetAddress onlyClient, String name, LongSupplier clock) throws IOException {
        this.source = source; this.onlyClient = onlyClient; this.name = name == null || name.isBlank() ? "video" : name; this.clock = clock;
        byte[] random = new byte[18]; new SecureRandom().nextBytes(random);
        token = Base64.getUrlEncoder().withoutPadding().encodeToString(random);
        lastRequest = new AtomicLong(clock.getAsLong());
        server = new ServerSocket(0, 8, bind);
        Thread acceptor = new Thread(this::accept, "stream-file-accept"); acceptor.setDaemon(true); acceptor.start();
    }

    int port() { return server.getLocalPort(); }
    String token() { return token; }
    /** The address to give the player, written with {@code host} (the phone's address as the TV sees it). */
    String url(String host) {
        String leaf;
        try { leaf = URLEncoder.encode(name.replaceAll("[\\\\/]", "_"), "UTF-8").replace("+", "%20"); } catch (java.io.UnsupportedEncodingException never) { throw new IllegalStateException(never); }
        return "http://" + host + ":" + port() + "/" + token + "/" + leaf;
    }
    /** When the TV last asked for anything, or when serving began. */
    long lastRequestAt() { return lastRequest.get(); }
    int activeRequests() { return active.get(); }
    long bytesSent() { return sent.get(); }

    @Override public void close() {
        closed = true;
        try { server.close(); } catch (IOException ignored) { }
        connections.shutdownNow();
        try { source.close(); } catch (IOException ignored) { }
    }

    private void accept() {
        while (!closed) {
            try { Socket s = server.accept(); connections.execute(() -> serve(s)); }
            catch (IOException e) { if (closed) return; }
        }
    }

    private void serve(Socket socket) {
        active.incrementAndGet();
        try (Socket peer = socket) {
            if (onlyClient != null && !onlyClient.equals(peer.getInetAddress())) return;   // anyone but the TV is dropped without an answer
            peer.setSoTimeout(15_000);
            InputStream in = peer.getInputStream(); OutputStream out = peer.getOutputStream();
            String line = readLine(in);
            if (line == null) return;
            String[] parts = line.split(" ");
            Map<String, String> headers = new HashMap<>();
            for (String h = readLine(in); h != null && !h.isEmpty(); h = readLine(in)) { int i = h.indexOf(':'); if (i > 0) headers.put(h.substring(0, i).trim().toLowerCase(Locale.ROOT), h.substring(i + 1).trim()); }
            lastRequest.set(clock.getAsLong());
            if (parts.length < 2 || !(parts[0].equals("GET") || parts[0].equals("HEAD"))) { status(out, 405, "Method Not Allowed"); return; }
            if (!parts[1].startsWith("/" + token + "/") && !parts[1].equals("/" + token)) { status(out, 404, "Not Found"); return; }
            long size = source.size(), start = 0, end = size - 1; boolean partial = false;
            String range = headers.get("range");
            if (range != null) {
                Matcher m = RANGE.matcher(range.trim());
                if (!m.matches() || (m.group(1).isEmpty() && m.group(2).isEmpty())) { status(out, 416, "Range Not Satisfiable"); return; }
                if (m.group(1).isEmpty()) start = Math.max(0, size - Long.parseLong(m.group(2)));
                else { start = Long.parseLong(m.group(1)); if (!m.group(2).isEmpty()) end = Math.min(end, Long.parseLong(m.group(2))); }
                if (start >= size || start > end) { status(out, 416, "Range Not Satisfiable"); return; }
                partial = true;
            }
            StringBuilder head = new StringBuilder(partial ? "HTTP/1.1 206 Partial Content\r\n" : "HTTP/1.1 200 OK\r\n");
            head.append("Content-Type: ").append(source.mime()).append("\r\nAccept-Ranges: bytes\r\nContent-Length: ").append(end - start + 1).append("\r\nConnection: close\r\n");
            if (partial) head.append("Content-Range: bytes ").append(start).append('-').append(end).append('/').append(size).append("\r\n");
            out.write(head.append("\r\n").toString().getBytes(StandardCharsets.ISO_8859_1));
            if (parts[0].equals("HEAD")) { out.flush(); return; }
            byte[] buffer = new byte[BUFFER];
            for (long pos = start; pos <= end; ) {
                int n = source.read(pos, buffer, 0, (int) Math.min(buffer.length, end - pos + 1));
                if (n <= 0) throw new IOException("File ended early");
                out.write(buffer, 0, n); pos += n; sent.addAndGet(n);
                lastRequest.set(clock.getAsLong());   // a long read keeps the stream alive
            }
            out.flush();
        } catch (IOException gone) { /* the player closed the connection (a seek), or the file went away */ }
        finally { active.decrementAndGet(); }
    }

    private static String readLine(InputStream in) throws IOException {
        StringBuilder sb = new StringBuilder();
        for (int c = in.read(); c >= 0; c = in.read()) {
            if (c == '\n') return sb.toString();
            if (c != '\r') sb.append((char) c);
            if (sb.length() > 8192) throw new IOException("Header too long");
        }
        return sb.length() == 0 ? null : sb.toString();
    }

    private static void status(OutputStream out, int code, String text) throws IOException {
        out.write(("HTTP/1.1 " + code + " " + text + "\r\nContent-Length: 0\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.ISO_8859_1)); out.flush();
    }
}
