package com.gathin.tvhome;

import java.io.Closeable;
import java.io.IOException;
import java.net.InetAddress;
import java.util.HashMap;
import java.util.Map;
import java.util.function.LongSupplier;

/** Independent, peer-restricted file endpoints for the screens in a broadcast. */
final class StreamBroadcastServers implements Closeable {
    interface Sources { StreamFileServer.Source open() throws IOException; }

    private final Sources sources;
    private final InetAddress bind;
    private final String name;
    private final LongSupplier clock;
    private final Map<String, StreamFileServer> servers = new HashMap<>();
    private boolean closed;

    StreamBroadcastServers(Sources sources, InetAddress bind, String name, LongSupplier clock) {
        if (sources == null || bind == null || clock == null) throw new IllegalArgumentException("Missing broadcast input");
        this.sources = sources; this.bind = bind; this.name = name; this.clock = clock;
    }

    /** Each endpoint has its own token, source, peer restriction and lifetime. */
    synchronized String add(String id, InetAddress peer) throws IOException {
        if (closed) throw new IllegalStateException("Broadcast is closed");
        if (id == null || id.isEmpty() || peer == null) throw new IllegalArgumentException("Missing screen or address");
        if (servers.containsKey(id)) throw new IllegalArgumentException("Screen already exists");
        StreamFileServer.Source source = sources.open();
        try {
            StreamFileServer server = new StreamFileServer(source, bind, peer, name, clock);
            servers.put(id, server);
            return server.url(bind.getHostAddress());
        } catch (IOException | RuntimeException failure) {
            try { source.close(); } catch (IOException closeFailure) { failure.addSuppressed(closeFailure); }
            throw failure;
        }
    }

    synchronized void remove(String id) {
        StreamFileServer server = servers.remove(id);
        if (server != null) server.close();
    }

    synchronized int size() { return servers.size(); }

    @Override public synchronized void close() {
        if (closed) return;
        closed = true;
        for (StreamFileServer server : servers.values()) server.close();
        servers.clear();
    }
}
