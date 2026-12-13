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

    /** Sends a JSON POST and returns the status code. {@code token} goes in the editor's session header. */
    static int postJson(String host, int port, String path, String token, String json) throws IOException {
        InetAddress address = InetAddress.getByName(host);
        if (!(address.isSiteLocalAddress() || address.isLinkLocalAddress() || address.isLoopbackAddress()))
            throw new IOException("Only devices on the home network can be reached this way");
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(address, port), 5000);
            socket.setSoTimeout(15000);
            byte[] body = json.getBytes(StandardCharsets.UTF_8);
            String head = "POST " + path + " HTTP/1.1\r\nHost: " + host + ":" + port + "\r\nContent-Type: application/json\r\nContent-Length: " + body.length
                    + "\r\nX-Homeboard-Session: " + token + "\r\nConnection: close\r\n\r\n";
            OutputStream out = socket.getOutputStream();
            out.write(head.getBytes(StandardCharsets.ISO_8859_1)); out.write(body); out.flush();
            InputStream in = socket.getInputStream();
            StringBuilder line = new StringBuilder();
            for (int c = in.read(); c >= 0 && c != '\n'; c = in.read()) if (c != '\r') line.append((char) c);
            String[] parts = line.toString().split(" ");
            if (parts.length < 2 || !parts[0].startsWith("HTTP/")) throw new IOException("Not an HTTP answer");
            return Integer.parseInt(parts[1]);
        } catch (NumberFormatException bad) { throw new IOException("Not an HTTP answer"); }
    }
}
