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
                    s.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nConnection: close\r\n\r\n{\"ok\":true}".getBytes()); s.getOutputStream().flush();
                    return head + new String(body);
                }
            });
            LocalHttp.Answer answer = LocalHttp.postJson("127.0.0.1", server.getLocalPort(), "/api/video-play", "tok123", "{\"url\":\"http://192.168.4.25:8080/t/a.mp4\"}");
            assertEquals(200, answer.status);assertEquals("{\"ok\":true}", answer.body);
            String request = seen.get(5, TimeUnit.SECONDS);
            assertTrue(request, request.startsWith("POST /api/video-play HTTP/1.1"));
            assertTrue(request, request.contains("X-Homeboard-Session: tok123"));
            assertTrue(request, request.contains("Host: 127.0.0.1:" + server.getLocalPort()));
            assertTrue("the editor requires Origin on every POST: " + request, request.contains("Origin: http://127.0.0.1:" + server.getLocalPort()));
            assertTrue(request, request.endsWith("{\"url\":\"http://192.168.4.25:8080/t/a.mp4\"}"));
            pool.shutdownNow();
        }
    }

    /** The regression behind "The TV answered 403": the real editor server refuses a POST without its own Origin, which this client must send. */
    @Test public void theRealEditorServerAcceptsTheRequestTheAppSends()throws Exception {
        PhoneEditorSession session = new PhoneEditorSession(System::currentTimeMillis);
        PhoneEditorServer server = new PhoneEditorServer("127.0.0.1", 0, new PhoneEditorServer.Host() {
            public org.json.JSONObject command(String p, org.json.JSONObject body, String credential) throws Exception { return new org.json.JSONObject().put("ok", true).put("path", p); }
            public void pairing(String request, String code) { }
        }, session, java.util.Map.of("/", "Editor".getBytes(StandardCharsets.UTF_8)));
        server.open();
        try {
            String token = session.request(""); session.approve(token, true);
            int port = new URL(server.url()).getPort();
            LocalHttp.Answer answer = LocalHttp.postJson("127.0.0.1", port, "/api/video-play", token, "{\"url\":\"http://192.168.4.25:8080/t/a.mp4\"}");
            assertEquals(answer.body, 200, answer.status);
            assertTrue(answer.body, answer.body.contains("\"ok\":true"));
            LocalHttp.Answer wrong = LocalHttp.postJson("127.0.0.1", port, "/api/video-play", "not-a-session", "{}");
            assertEquals(403, wrong.status);assertTrue(wrong.body, wrong.body.contains("Approval expired"));
        } finally { server.stop(); }
    }

    @Test public void anAddressOutsideTheHomeNetworkIsRefusedBeforeAnythingIsSent() {
        for (String host : new String[]{"8.8.8.8", "93.184.216.34", "1.1.1.1"}) {
            try { LocalHttp.postJson(host, 80, "/x", "t", "{}"); fail(host + " must be refused"); }
            catch (IOException expected) { assertTrue(expected.getMessage(), expected.getMessage().contains("home network")); }
        }
    }
}
