package com.gathin.tvhome;

import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import org.json.JSONObject;

/**
 * A Homeboard TV for pairing tests (docs/plans/2026-12-19-prefer-homeboard-pairing.md): the real phone link ({@link PhoneEditorServer},
 * {@link PhoneEditorSession}) and the real {@link PairedPhones}, on loopback, with software keys in place of the Keystore. Its Host keeps an
 * undo history named by device, as {@code PhoneEditor} does for {@code /api/ops}.
 */
final class PairingTestTv implements AutoCloseable {
    final String id;
    final AtomicLong clock = new AtomicLong(1_000), wall = new AtomicLong(1_766_000_000_000L);
    final PairingKeys.Software keys = new PairingKeys.Software();
    final AtomicReference<String> saved = new AtomicReference<>("");
    final PairedPhones phones;
    final PhoneEditorSession session;
    final PhoneEditorServer server;
    final List<String> history = Collections.synchronizedList(new ArrayList<>()), notices = Collections.synchronizedList(new ArrayList<>());

    PairingTestTv(String id) throws Exception {
        this.id = id;
        phones = new PairedPhones(new PairedPhones.Store() {
            @Override public String load() { return saved.get(); }
            @Override public void save(String json) { saved.set(json); }
        }, keys, clock::get, wall::get, () -> id);
        session = new PhoneEditorSession(clock::get);
        phones.onRemoved(session::dropPaired);
        PhoneEditorSession live = session;
        server = new PhoneEditorServer("127.0.0.1", 0, new PhoneEditorServer.Host() {
            @Override public JSONObject command(String path, JSONObject body, String credential) throws Exception {
                if (path.equals("/api/ops")) { history.add(live.name(credential) + ": " + body.optString("label", "change")); return new JSONObject().put("changed", true); }
                if (path.equals("/api/live-history")) return new JSONObject().put("history", new org.json.JSONArray(history));
                return new JSONObject().put("ok", true);
            }
            @Override public void pairing(String request, String code) { }
            @Override public String id() { return id; }
            @Override public String name() { return "Cast2"; }
            @Override public PairedPhones paired() { return phones; }
            @Override public void phonePaired(String name) { notices.add(name + " paired"); }
        }, session, Map.of("/", "Editor".getBytes(StandardCharsets.UTF_8)));
        server.open();
    }

    int port() { return server.getListeningPort(); }

    /** A session as from a scan of the code on the TV. */
    String scan(String name) { return session.join(session.invitation(), name); }

    /** A phone's view of the network: any site-local address in {@code here} reaches this TV; the rest refuse the connection. */
    ScreenApprovals.Net net(InetAddress... here) {
        return (address, port, path, token, json) -> {
            for (InetAddress a : here) if (a.equals(address)) return LocalHttp.postJson("127.0.0.1", port(), path, token, json);
            throw new java.net.ConnectException("Connection refused");
        };
    }

    LocalHttp.Answer post(String path, String token, JSONObject body) throws Exception { return LocalHttp.postJson("127.0.0.1", port(), path, token, body.toString()); }

    @Override public void close() { server.stop(); }
}
