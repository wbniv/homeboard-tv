package com.gathin.tvhome;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

/**
 * One plain HTTP POST to a device on the home network (the TV's phone editor, which is unencrypted by design, see its pairing
 * text). The app forbids cleartext HTTP in general (network security config), and that rule applies to Android's web classes, not to a
 * socket, so this small client is the only place that speaks cleartext, and it refuses any address that is not private: loopback is
 * allowed for tests, everything else must be a site-local (192.168.x.x, 10.x.x.x, 172.16-31.x.x) or link-local address.
 */
final class LocalHttp {
    private LocalHttp() { }

    /** The status and the body of an answer. */
    static final class Answer { final int status; final String body; Answer(int status, String body) { this.status = status; this.body = body; } }

    /**
     * Sends a JSON POST and returns the answer. {@code token} goes in the editor's session header, and {@code Origin} names the TV's own
     * address, which the editor requires on every POST (a browser adds it by itself; a plain request must say it).
     */
    static Answer postJson(String host, int port, String path, String token, String json) throws IOException {
        InetAddress address = InetAddress.getByName(host);
        if (!(address.isSiteLocalAddress() || address.isLinkLocalAddress() || address.isLoopbackAddress()))
            throw new IOException("Only devices on the home network can be reached this way");
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(address, port), 5000);
            socket.setSoTimeout(15000);
            byte[] body = json.getBytes(StandardCharsets.UTF_8);
            String head = "POST " + path + " HTTP/1.1\r\nHost: " + host + ":" + port + "\r\nContent-Type: application/json\r\nOrigin: http://" + host + ":" + port + "\r\nContent-Length: " + body.length
                    + "\r\nX-Homeboard-Session: " + token + "\r\nConnection: close\r\n\r\n";
            OutputStream out = socket.getOutputStream();
            out.write(head.getBytes(StandardCharsets.ISO_8859_1)); out.write(body); out.flush();
            InputStream in = socket.getInputStream();
            java.io.ByteArrayOutputStream all = new java.io.ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            for (int n = in.read(buffer); n >= 0 && all.size() < 65536; n = in.read(buffer)) all.write(buffer, 0, n);   // Connection: close ends the answer
            String text = all.toString("ISO-8859-1");
            int lineEnd = text.indexOf('\n');
            String[] parts = (lineEnd < 0 ? text : text.substring(0, lineEnd)).trim().split(" ");
            if (parts.length < 2 || !parts[0].startsWith("HTTP/")) throw new IOException("Not an HTTP answer");
            int split = text.indexOf("\r\n\r\n");
            return new Answer(Integer.parseInt(parts[1]), split < 0 ? "" : new String(text.substring(split + 4).getBytes("ISO-8859-1"), StandardCharsets.UTF_8));
        } catch (NumberFormatException bad) { throw new IOException("Not an HTTP answer"); }
    }
}
