package com.gathin.tvhome;

import static org.junit.Assert.*;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import org.json.JSONObject;
import org.junit.Test;

/**
 * A page paired with one listener, then talking to a restarted one on the same address (Configure from phone opened again,
 * 2026-12-11 Pixel run): the new listener must refuse the old token and invitation cleanly, and a fresh pairing must work.
 */
public class PhoneEditorRestartTest {
    private static PhoneEditorServer listener(PhoneEditorSession session, int port) throws Exception {
        PhoneEditorServer server = new PhoneEditorServer("127.0.0.1", port, new PhoneEditorServer.Host() {
            public JSONObject command(String path, JSONObject body, String credential) throws Exception { return new JSONObject().put("ok", true); }
            public void pairing(String request, String code) { }
        }, session, Map.of("/", "Editor".getBytes(StandardCharsets.UTF_8)));
        server.open();
        return server;
    }

    private static int[] status = new int[1];

    private static JSONObject post(PhoneEditorServer server, String path, JSONObject body, String token) throws Exception {
        String host = server.url().substring("http://".length());
        byte[] bytes = body.toString().getBytes(StandardCharsets.UTF_8);
        try (Socket socket = new Socket("127.0.0.1", server.getListeningPort())) {
            socket.setSoTimeout(5000);
            socket.getOutputStream().write(("POST " + path + " HTTP/1.1\r\nHost: " + host + "\r\nOrigin: " + server.url()
                + "\r\nContent-Type: application/json\r\nX-Homeboard-Session: " + token + "\r\nContent-Length: " + bytes.length + "\r\n\r\n").getBytes(StandardCharsets.ISO_8859_1));
            socket.getOutputStream().write(bytes);
            ByteArrayOutputStream all = new ByteArrayOutputStream(); InputStream in = socket.getInputStream(); byte[] b = new byte[4096]; int n;
            while ((n = in.read(b)) > 0) all.write(b, 0, n);
            String text = all.toString("UTF-8");
            status[0] = Integer.parseInt(text.substring(9, 12));
            return new JSONObject(text.substring(text.indexOf("\r\n\r\n") + 4));
        }
    }

    @Test public void aRestartedListenerRefusesTheOldPageCleanlyAndAcceptsANewPairing() throws Exception {
        AtomicLong clock = new AtomicLong();
        PhoneEditorSession first = new PhoneEditorSession(clock::get);
        PhoneEditorServer a = listener(first, 0);
        int port = a.getListeningPort();
        String oldInvitation = first.invitation();
        String oldToken = post(a, "/api/pair", new JSONObject().put("invitation", oldInvitation), "").getString("token");
        first.approve(oldToken, true);
        assertEquals("approved", post(a, "/api/status", new JSONObject(), oldToken).getString("status"));
        a.stop();   // Home left the screen: the listener and its session end

        PhoneEditorSession second = new PhoneEditorSession(clock::get);
        PhoneEditorServer b = listener(second, port);   // Configure from phone opened again, same address and port
        try {
            assertEquals("the old page learns it must reconnect", "expired", post(b, "/api/status", new JSONObject(), oldToken).getString("status"));
            post(b, "/api/video-play", new JSONObject().put("url", "http://x/y.mp4"), oldToken);
            assertEquals("an old token is refused, never mistaken for the new session", 403, status[0]);
            JSONObject stale = post(b, "/api/pair", new JSONObject().put("invitation", oldInvitation), "");
            assertEquals(422, status[0]);
            assertTrue(stale.getString("error").contains("Invitation expired"));
            clock.addAndGet(10_001);
            String fresh = post(b, "/api/pair", new JSONObject().put("invitation", ""), "").getString("token");
            second.approve(fresh, true);
            assertEquals("approved", post(b, "/api/status", new JSONObject(), fresh).getString("status"));
            assertNotEquals(oldToken, fresh);
        } finally { b.stop(); }
    }
}
