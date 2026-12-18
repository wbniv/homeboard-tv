package com.gathin.tvhome;

import org.junit.Assume;
import org.junit.Test;
import static org.junit.Assert.*;
import java.io.*;
import java.net.*;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.concurrent.*;

/** Optional local harness using the generated H.264/AAC fixture and two simulated receivers. */
public class StreamVideoHarnessTest {
    private static final Path VIDEO = Path.of("/workspace/artifacts/video-fixtures/serve/mp4_h264_aac.mp4");
    private static final class VideoSource implements StreamFileServer.Source {
        final FileChannel file;
        VideoSource() throws IOException { file = FileChannel.open(VIDEO); }
        public long size() throws IOException { return file.size(); }
        public String mime() { return "video/mp4"; }
        public int read(long position, byte[] data, int offset, int length) throws IOException {
            return file.read(ByteBuffer.wrap(data, offset, length), position);
        }
        public void close() throws IOException { file.close(); }
    }
    private static byte[] fetch(String address, String peer, int first, int last) throws Exception {
        URL url = new URL(address);
        try (Socket socket = new Socket()) {
            socket.bind(new InetSocketAddress(InetAddress.getByName(peer), 0));
            socket.connect(new InetSocketAddress(url.getHost(), url.getPort()), 2000); socket.setSoTimeout(10000);
            socket.getOutputStream().write(("GET " + url.getFile() + " HTTP/1.1\r\nRange: bytes=" + first + "-" + last + "\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
            byte[] response = socket.getInputStream().readAllBytes();
            for (int i = 0; i < response.length - 3; i++) {
                if (response[i] == 13 && response[i + 1] == 10 && response[i + 2] == 13 && response[i + 3] == 10) {
                    assertTrue(new String(response, 0, i, StandardCharsets.US_ASCII).startsWith("HTTP/1.1 206"));
                    return Arrays.copyOfRange(response, i + 4, response.length);
                }
            }
            throw new IOException("No HTTP response");
        }
    }
    @Test public void twoReceiversFetchAndSeekRealVideoIndependently() throws Exception {
        Assume.assumeTrue("Generate video fixtures before running this optional harness", Files.isRegularFile(VIDEO));
        byte[] file = Files.readAllBytes(VIDEO);
        assertTrue(file.length > 64_000);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        InetAddress bind = InetAddress.getByName("127.0.0.1");
        try (StreamFileServer first = new StreamFileServer(new VideoSource(), bind, InetAddress.getByName("127.0.0.1"), "fixture.mp4", System::currentTimeMillis);
             StreamFileServer second = new StreamFileServer(new VideoSource(), bind, InetAddress.getByName("127.0.0.2"), "fixture.mp4", System::currentTimeMillis)) {
            String one = first.url("127.0.0.1"), two = second.url("127.0.0.1");
            Future<byte[]> a = pool.submit(() -> fetch(one, "127.0.0.1", 0, file.length - 1));
            Future<byte[]> b = pool.submit(() -> fetch(two, "127.0.0.2", 0, file.length - 1));
            byte[] receivedA = a.get(15, TimeUnit.SECONDS), receivedB = b.get(15, TimeUnit.SECONDS);
            assertArrayEquals(file, receivedA); assertArrayEquals(file, receivedB);
            Path output = Path.of("/workspace/launcher/app/build/stream-harness");
            Files.createDirectories(output);
            Files.write(output.resolve("receiver-a.mp4"), receivedA);
            Files.write(output.resolve("receiver-b.mp4"), receivedB);
            first.close();
            assertArrayEquals(Arrays.copyOfRange(file, 16384, 32768), fetch(two, "127.0.0.2", 16384, 32767));
        } finally { pool.shutdownNow(); }
    }
}
