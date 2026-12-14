package com.gathin.tvhome;

import java.io.IOException;
import java.net.InetAddress;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;

/** Owns one source and independent, peer-restricted endpoints for a broadcast generation. */
final class StreamBroadcastRuntime implements AutoCloseable {
    interface Sources { StreamFileServer.Source open() throws IOException; }
    interface Receivers { StreamBroadcast.Receiver create(Target target, String url, Runnable release); }

    static final class Target {
        final String id, name, token;
        final InetAddress peer;
        final int port;
        final boolean replaceApproved;
        Target(String id, String name, InetAddress peer, int port, String token, boolean replaceApproved) {
            if (id == null || id.isEmpty() || name == null || name.isEmpty() || peer == null || port < 1 || port > 65535 || token == null || token.isEmpty())
                throw new IllegalArgumentException("Incomplete screen approval");
            if (!peer.isSiteLocalAddress() && !peer.isLoopbackAddress()) throw new IllegalArgumentException("Screen is not on the local network");
            this.id = id; this.name = name; this.peer = peer; this.port = port; this.token = token; this.replaceApproved = replaceApproved;
        }
    }

    private final StreamBroadcast group;
    private final Sources sources;
    private final Receivers receivers;
    private final InetAddress bind;
    private final String name;
    private final LongSupplier clock;
    private final ExecutorService preparation = new ThreadPoolExecutor(StreamBroadcast.MAX_SCREENS,
        StreamBroadcast.MAX_SCREENS, 0, TimeUnit.MILLISECONDS,
        new ArrayBlockingQueue<>(StreamBroadcast.MAX_SCREENS), runnable -> {
            Thread worker = new Thread(runnable, "broadcast-prepare"); worker.setDaemon(true); return worker;
        });
    private boolean closed;

    StreamBroadcastRuntime(Sources sources, InetAddress bind, String name, LongSupplier clock) {
        this(sources, bind, name, clock, (target, url, release) -> new HomeboardBroadcastReceiver(
            target.peer.getHostAddress(), target.port, target.token, url, target.replaceApproved, release));
    }

    StreamBroadcastRuntime(Sources sources, InetAddress bind, String name, LongSupplier clock, Receivers receivers) {
        if (sources == null || bind == null || clock == null || receivers == null) throw new IllegalArgumentException("Missing broadcast input");
        this.sources = sources; this.bind = bind; this.name = name; this.clock = clock; this.receivers = receivers;
        group = new StreamBroadcast(clock);
    }

    synchronized void add(Target target) {
        if (closed) throw new IllegalStateException("Broadcast is closed");
        if (target == null) throw new IllegalArgumentException("Missing screen");
        group.add(target.id, target.name, new EndpointReceiver(target));
    }

    synchronized void remove(String id) { if (!closed) group.remove(id); }
    synchronized void control(String action, long positionMs) { if (!closed) group.control(action, positionMs); }
    synchronized List<StreamBroadcast.Status> statuses() { return group.statuses(); }

    @Override public synchronized void close() {
        if (closed) return;
        closed = true; group.close(); preparation.shutdown();
    }

    private final class EndpointReceiver implements StreamBroadcast.Receiver {
        private final Target target;
        private StreamBroadcast.Observer observer;
        private StreamBroadcast.Receiver delegate;
        private StreamFileServer endpoint;
        private boolean stopped, starting;

        EndpointReceiver(Target target) { this.target = target; }
        @Override public synchronized void start(StreamBroadcast.Observer observer) {
            this.observer = observer;
            try { preparation.execute(this::prepare); }
            catch (RejectedExecutionException unavailable) { throw new IllegalStateException("Screen preparation is busy", unavailable); }
        }
        private void prepare() {
            StreamFileServer.Source source = null;
            StreamFileServer opened = null;
            try {
                synchronized (this) { if (stopped) return; }
                source = sources.open();
                if (source == null || source.size() <= 0) throw new IOException("File is unavailable or empty");
                boolean cancelled;
                synchronized (this) { cancelled = stopped; }
                if (cancelled) { StreamFileServer.Source owned = source; source = null; owned.close(); return; }
                opened = new StreamFileServer(source, bind, target.peer, name, clock);
                source = null; // the endpoint owns it
                StreamBroadcast.Receiver receiver;
                synchronized (this) {
                    if (stopped) { opened.close(); return; }
                    endpoint = opened;
                    opened = null;
                    delegate = receivers.create(target, endpoint.url(bind.getHostAddress()), this::release);
                    if (delegate == null) throw new IllegalStateException("Receiver unavailable");
                    receiver = delegate;
                    starting = true;
                }
                try { receiver.start(observer); }
                finally {
                    boolean stop;
                    synchronized (this) { starting = false; stop = stopped; }
                    if (stop) stopDelegate(receiver);
                }
            } catch (Exception failure) {
                if (source != null) try { source.close(); } catch (IOException ignored) { }
                if (opened != null) opened.close();
                release();
                synchronized (this) { if (stopped) return; }
                observer.update(StreamBroadcast.State.FAILED, "Could not prepare this screen");
            }
        }
        @Override public void control(String action, long positionMs) {
            StreamBroadcast.Receiver receiver;
            synchronized (this) { receiver = stopped ? null : delegate; }
            if (receiver != null) receiver.control(action, positionMs);
        }
        @Override public void stop() {
            StreamBroadcast.Receiver receiver;
            synchronized (this) {
                if (stopped) return;
                stopped = true;
                receiver = starting ? null : delegate;
            }
            if (receiver != null) stopDelegate(receiver);
        }
        private void stopDelegate(StreamBroadcast.Receiver receiver) {
            try { receiver.stop(); } catch (RuntimeException failure) { release(); }
        }
        private void release() {
            StreamFileServer owned;
            synchronized (this) { owned = endpoint; endpoint = null; }
            if (owned != null) owned.close();
        }
    }
}
