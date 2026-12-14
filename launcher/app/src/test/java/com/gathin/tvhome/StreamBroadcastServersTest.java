package com.gathin.tvhome;

import org.junit.Test;
import static org.junit.Assert.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;

/** Local receiver harness: independent peers fetch ranges and leave independently. */
public class StreamBroadcastServersTest {
    private static final byte[] FILE = "0123456789abcdefghijklmnopqrstuvwxyz".getBytes(StandardCharsets.US_ASCII);
    private static final class Source implements StreamFileServer.Source {
        private final AtomicInteger closed;
        Source(AtomicInteger closed) { this.closed = closed; }
        public long size() { return FILE.length; }
        public String mime() { return "video/mp4"; }
        public int read(long position, byte[] buffer, int offset, int length) {
            int count = (int) Math.min(length, FILE.length - position);
            if (count <= 0) return -1;
            System.arraycopy(FILE, (int) position, buffer, offset, count); return count;
        }
        public void close() { closed.incrementAndGet(); }
    }

    private static String request(String address, String peer, String range) throws Exception {
        URL url = new URL(address);
        try (Socket socket = new Socket()) {
            socket.bind(new InetSocketAddress(InetAddress.getByName(peer), 0));
            socket.connect(new InetSocketAddress(url.getHost(), url.getPort()), 2000);
            socket.setSoTimeout(2000);
            socket.getOutputStream().write(("GET " + url.getFile() + " HTTP/1.1\r\nRange: bytes=" + range + "\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
            return new String(socket.getInputStream().readAllBytes(), StandardCharsets.US_ASCII);
        }
    }

    @Test public void independentPeersServeRangesAndRemovingOneLeavesTheOther() throws Exception {
        AtomicInteger closed = new AtomicInteger();
        try (StreamBroadcastServers group = new StreamBroadcastServers(() -> new Source(closed), InetAddress.getByName("127.0.0.1"), "test.mp4", System::currentTimeMillis)) {
            String one = group.add("one", InetAddress.getByName("127.0.0.1"));
            String two = group.add("two", InetAddress.getByName("127.0.0.2"));
            assertNotEquals(new URL(one).getPath(), new URL(two).getPath());
            assertTrue(request(one, "127.0.0.1", "0-4").endsWith("01234"));
            assertTrue(request(two, "127.0.0.2", "10-14").endsWith("abcde"));
            try { assertEquals("", request(one, "127.0.0.2", "0-4")); }
            catch (SocketException expected) { /* peer rejected */ }
            group.remove("one");
            assertEquals(1, closed.get()); assertEquals(1, group.size());
            assertTrue(request(two, "127.0.0.2", "20-24").endsWith("klmno"));
        }
        assertEquals(2, closed.get());
    }

    @Test public void failedScreenDoesNotDisturbExistingScreen() throws Exception {
        AtomicInteger opened = new AtomicInteger(), closed = new AtomicInteger();
        try (StreamBroadcastServers group = new StreamBroadcastServers(() -> {
            if (opened.incrementAndGet() == 2) throw new IOException("unavailable");
            return new Source(closed);
        }, InetAddress.getByName("127.0.0.1"), "test.mp4", System::currentTimeMillis)) {
            String first = group.add("one", InetAddress.getByName("127.0.0.1"));
            try { group.add("two", InetAddress.getByName("127.0.0.2")); fail("expected failure"); }
            catch (IOException expected) { assertEquals("unavailable", expected.getMessage()); }
            assertEquals(1, group.size());
            assertTrue(request(first, "127.0.0.1", "0-2").endsWith("012"));
        }
        assertEquals(1, closed.get());
    }
}
