package com.gathin.tvhome;

import org.junit.Test;
import static org.junit.Assert.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;

/** The one cleartext client in the app: it sends what the TV's editor expects, and refuses addresses that are not on the home network. */
public class LocalHttpTest {
    @Test public void sendsTheJsonAndTheSessionHeaderAndReturnsTheStatus()throws Exception {
        try (ServerSocket server = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            ExecutorService pool = Executors.newSingleThreadExecutor();
            Future<String> seen = pool.submit(() -> {
                try (Socket s = server.accept()) {
                    BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.ISO_8859_1));
                    StringBuilder head = new StringBuilder(); String line; int length = 0;
                    while ((line = in.readLine()) != null && !line.isEmpty()) { head.append(line).append('\n'); if (line.toLowerCase().startsWith("content-length:")) length = Integer.parseInt(line.substring(15).trim()); }
                    char[] body = new char[length]; int got = 0; while (got < length) got += in.read(body, got, length - got);
                    s.getOutputStream().write("HTTP/1.1 204 No Content\r\nContent-Length: 0\r\n\r\n".getBytes()); s.getOutputStream().flush();
                    return head + new String(body);
                }
            });
            int code = LocalHttp.postJson("127.0.0.1", server.getLocalPort(), "/api/video-play", "tok123", "{\"url\":\"http://192.168.4.25:8080/t/a.mp4\"}");
            assertEquals(204, code);
            String request = seen.get(5, TimeUnit.SECONDS);
            assertTrue(request, request.startsWith("POST /api/video-play HTTP/1.1"));
            assertTrue(request, request.contains("X-Homeboard-Session: tok123"));
            assertTrue(request, request.contains("Host: 127.0.0.1:" + server.getLocalPort()));
            assertTrue(request, request.endsWith("{\"url\":\"http://192.168.4.25:8080/t/a.mp4\"}"));
            pool.shutdownNow();
        }
    }

    @Test public void anAddressOutsideTheHomeNetworkIsRefusedBeforeAnythingIsSent() {
        for (String host : new String[]{"8.8.8.8", "93.184.216.34", "1.1.1.1"}) {
            try { LocalHttp.postJson(host, 80, "/x", "t", "{}"); fail(host + " must be refused"); }
            catch (IOException expected) { assertTrue(expected.getMessage(), expected.getMessage().contains("home network")); }
        }
    }
}
