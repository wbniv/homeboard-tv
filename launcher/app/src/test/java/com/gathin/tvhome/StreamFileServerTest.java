package com.gathin.tvhome;

import org.junit.Test;
import static org.junit.Assert.*;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;

/** The phone-side file server for streaming to the TV: exact ranges, the token and client rules, concurrent and abandoned reads. */
public class StreamFileServerTest {
    /** A file made of known bytes, so any range can be checked without storing a copy. */
    private static final class Pattern implements StreamFileServer.Source {
        final long size; Pattern(long size) { this.size = size; }
        public long size() { return size; }
        public String mime() { return "video/mp4"; }
        public int read(long position, byte[] buffer, int offset, int length) {
            int n = (int) Math.min(length, size - position);
            for (int i = 0; i < n; i++) buffer[offset + i] = at(position + i);
            return n;
        }
        public void close() { }
        static byte at(long p) { return (byte) (p * 31 + (p >> 8) * 7 + (p >> 20)); }
    }

    private static final InetAddress LOOPBACK = InetAddress.getLoopbackAddress();

    private static StreamFileServer server(long size, InetAddress only, java.util.function.LongSupplier clock) throws IOException {
        return new StreamFileServer(new Pattern(size), LOOPBACK, only, "holiday clip.mp4", clock);
    }
    private static HttpURLConnection open(StreamFileServer s, String range, String method) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(s.url("127.0.0.1")).openConnection();
        c.setRequestMethod(method); c.setConnectTimeout(5000); c.setReadTimeout(10000);
        if (range != null) c.setRequestProperty("Range", range);
        return c;
    }
    private static byte[] body(HttpURLConnection c) throws IOException {
        try (InputStream in = c.getInputStream(); ByteArrayOutputStream out = new ByteArrayOutputStream()) { in.transferTo(out); return out.toByteArray(); }
    }
    private static void sameAsFile(byte[] got, long start) {
        for (int i = 0; i < got.length; i++) if (got[i] != Pattern.at(start + i)) fail("byte " + (start + i) + " is wrong");
    }

    @Test public void everyKindOfRangeReturnsExactlyTheRightBytes()throws Exception {
        long size = 5_000_003;
        try (StreamFileServer s = server(size, null, System::currentTimeMillis)) {
            HttpURLConnection whole = open(s, null, "GET");
            assertEquals(200, whole.getResponseCode());assertEquals("bytes", whole.getHeaderField("Accept-Ranges"));assertEquals(String.valueOf(size), whole.getHeaderField("Content-Length"));
            byte[] all = body(whole);assertEquals(size, all.length);sameAsFile(all, 0);
            for (long[] r : new long[][]{{0, 99}, {1_048_576, 1_048_576 + 4095}, {size - 10, size - 1}, {4_999_990, 9_999_999}}) {
                HttpURLConnection c = open(s, "bytes=" + r[0] + "-" + r[1], "GET");
                long end = Math.min(r[1], size - 1);
                assertEquals(206, c.getResponseCode());
                assertEquals("bytes " + r[0] + "-" + end + "/" + size, c.getHeaderField("Content-Range"));
                byte[] got = body(c);assertEquals(end - r[0] + 1, got.length);sameAsFile(got, r[0]);
            }
            HttpURLConnection open = open(s, "bytes=4999000-", "GET");
            byte[] tail = body(open);assertEquals(size - 4_999_000, tail.length);sameAsFile(tail, 4_999_000);
            HttpURLConnection suffix = open(s, "bytes=-1000", "GET");
            byte[] last = body(suffix);assertEquals(1000, last.length);sameAsFile(last, size - 1000);
            assertEquals(416, open(s, "bytes=" + size + "-", "GET").getResponseCode());
            assertEquals(416, open(s, "bytes=abc", "GET").getResponseCode());
        }
    }

    @Test public void headGivesTheLengthAndNoBody()throws Exception {
        try (StreamFileServer s = server(123_456, null, System::currentTimeMillis)) {
            HttpURLConnection c = open(s, null, "HEAD");
            assertEquals(200, c.getResponseCode());assertEquals("123456", c.getHeaderField("Content-Length"));assertEquals("video/mp4", c.getHeaderField("Content-Type"));
        }
    }

    @Test public void aWrongTokenIsRefusedAndAnotherClientAddressGetsNoAnswer()throws Exception {
        try (StreamFileServer s = server(1000, null, System::currentTimeMillis)) {
            HttpURLConnection wrong = (HttpURLConnection) new URL("http://127.0.0.1:" + s.port() + "/AAAAAAAAAAAAAAAAAAAAAAAA/clip.mp4").openConnection();
            assertEquals(404, wrong.getResponseCode());
        }
        // The TV's address is not the loopback address, so a reader on the loopback is dropped, which a client sees as a reset or an empty answer.
        try (StreamFileServer s = server(1000, InetAddress.getByName("192.0.2.1"), System::currentTimeMillis)) {
            HttpURLConnection c = open(s, null, "GET");
            try { c.getResponseCode(); fail("another address must not be answered"); } catch (IOException expected) { /* dropped */ }
        }
    }

    @Test public void overlappingReadsDoNotMixAndAnAbandonedReadLeavesTheOthersAlone()throws Exception {
        long size = 64L << 20;
        try (StreamFileServer s = server(size, null, System::currentTimeMillis)) {
            ExecutorService pool = Executors.newFixedThreadPool(4);
            List<Future<byte[]>> reads = new ArrayList<>();
            long[] starts = {0, 20L << 20, 40L << 20, 60L << 20};
            for (long start : starts) reads.add(pool.submit(() -> body(open(s, "bytes=" + start + "-" + (start + (3L << 20) - 1), "GET"))));
            // A reader that takes a little and closes, as the player does when it seeks.
            Socket abandoned = new Socket("127.0.0.1", s.port());
            abandoned.getOutputStream().write(("GET /" + s.token() + "/x.mp4 HTTP/1.1\r\nRange: bytes=0-\r\n\r\n").getBytes());
            abandoned.getInputStream().read(new byte[1024]);abandoned.close();
            for (int i = 0; i < starts.length; i++) { byte[] got = reads.get(i).get(30, TimeUnit.SECONDS);assertEquals(3L << 20, got.length);sameAsFile(got, starts[i]); }
            pool.shutdownNow();
            long deadline = System.nanoTime() + 5_000_000_000L;
            while (s.activeRequests() > 0 && System.nanoTime() < deadline) Thread.sleep(20);   // a failure guard: the abandoned read must end on its own
            assertEquals("the abandoned read ended", 0, s.activeRequests());
        }
    }

    @Test public void theServerSaysWhenTheTVLastAskedSoTheServiceCanStopItself()throws Exception {
        AtomicLong now = new AtomicLong(1_000);
        try (StreamFileServer s = server(1000, null, now::get)) {
            assertEquals(1_000, s.lastRequestAt());
            now.set(50_000);body(open(s, "bytes=0-9", "GET"));
            assertEquals(50_000, s.lastRequestAt());
            // The client can finish reading before the server thread records the write.
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
            while (s.activeRequests() > 0 && System.nanoTime() < deadline) Thread.sleep(10);
            assertEquals("the response finished", 0, s.activeRequests());
            assertEquals(10, s.bytesSent());
        }
    }
}
