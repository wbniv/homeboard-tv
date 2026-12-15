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
import java.util.concurrent.atomic.AtomicBoolean;

/** Owns one source and independent, peer-restricted endpoints for a broadcast generation. */
final class StreamBroadcastRuntime implements AutoCloseable {
    interface Sources { StreamFileServer.Source open() throws IOException; }
    interface Release extends Runnable { void unconfirmed(); }
    interface Receivers { StreamBroadcast.Receiver create(Target target, String url, Release release); }

    static final class Target {
        final String id, deviceId, name, token;
        final InetAddress peer;
        final int port;
        final boolean replaceApproved;
        final com.google.android.gms.cast.CastDevice castDevice;
        Target(String id, String deviceId, String name, InetAddress peer, int port, String token, boolean replaceApproved) {
            this(id, deviceId, name, peer, port, token, replaceApproved, null);
        }
        private Target(String id, String deviceId, String name, InetAddress peer, int port, String token, boolean replaceApproved,
                       com.google.android.gms.cast.CastDevice castDevice) {
            if (id == null || id.isEmpty() || deviceId == null || deviceId.isEmpty() || name == null || name.isEmpty() || peer == null
                    || (castDevice == null && (port < 1 || port > 65535 || token == null || token.isEmpty())))
                throw new IllegalArgumentException("Incomplete screen approval");
            if (id.length() > 256 || deviceId.length() > 128 || name.length() > 128 || (token != null && !token.matches("[A-Za-z0-9_-]{1,200}")))
                throw new IllegalArgumentException("Invalid screen approval");
            if (!peer.isSiteLocalAddress() && !peer.isLoopbackAddress()) throw new IllegalArgumentException("Screen is not on the local network");
            if (castDevice != null && (!deviceId.equals(castDevice.getDeviceId()) || castDevice.getInetAddress() == null
                    || !peer.equals(castDevice.getInetAddress()))) throw new IllegalArgumentException("Cast screen identity changed");
            this.id = id; this.deviceId = deviceId; this.name = name; this.peer = peer; this.port = port;
            this.token = token; this.replaceApproved = replaceApproved; this.castDevice = castDevice;
        }
        static Target cast(com.google.android.gms.cast.CastDevice device, String name, boolean replaceApproved) {
            if (device == null || device.getInetAddress() == null || device.getDeviceId() == null)
                throw new IllegalArgumentException("Cast screen is unavailable");
            return new Target("cast:" + device.getDeviceId(), device.getDeviceId(), name, device.getInetAddress(), 1, null, replaceApproved, device);
        }
    }

    private final StreamBroadcast group;
    private final Sources sources;
    private final Receivers receivers;
    private final InetAddress bind;
    private final String name;
    private final LongSupplier clock;
    private final Drain drain = new Drain();
    private final AtomicBoolean unconfirmedStop = new AtomicBoolean();
    private final ExecutorService preparation = new ThreadPoolExecutor(StreamBroadcast.MAX_SCREENS,
        StreamBroadcast.MAX_SCREENS, 0, TimeUnit.MILLISECONDS,
        new ArrayBlockingQueue<>(StreamBroadcast.MAX_SCREENS), runnable -> {
            Thread worker = new Thread(runnable, "broadcast-prepare"); worker.setDaemon(true); return worker;
        });
    private boolean closed;

    StreamBroadcastRuntime(Sources sources, InetAddress bind, String name, LongSupplier clock) {
        this(null, sources, bind, name, clock, defaultReceivers(null, name));
    }

    StreamBroadcastRuntime(android.content.Context context, Sources sources, InetAddress bind, String name, LongSupplier clock) {
        this(context, sources, bind, name, clock, defaultReceivers(context, name));
    }

    StreamBroadcastRuntime(Sources sources, InetAddress bind, String name, LongSupplier clock, Receivers receivers) {
        this(null, sources, bind, name, clock, receivers);
    }

    private static Receivers defaultReceivers(android.content.Context context, String name) {
        android.content.Context appContext = context == null ? null : context.getApplicationContext();
        return (target, url, release) -> {
            if (target.castDevice != null) {
                if (appContext == null) throw new IllegalStateException("Cast receiver requires an Android context");
                return new CastBroadcastReceiver(appContext, target.castDevice, url, name, target.replaceApproved, release, release::unconfirmed);
            }
            return new HomeboardBroadcastReceiver(target.peer.getHostAddress(), target.port, target.token, target.deviceId,
                url, target.replaceApproved, release, release::unconfirmed);
        };
    }

    private StreamBroadcastRuntime(android.content.Context context, Sources sources, InetAddress bind, String name, LongSupplier clock, Receivers receivers) {
        if (sources == null || bind == null || clock == null || receivers == null) throw new IllegalArgumentException("Missing broadcast input");
        this.sources = sources; this.bind = bind; this.name = name; this.clock = clock; this.receivers = receivers;
        group = new StreamBroadcast(clock);
    }

    synchronized void add(Target target) {
        if (closed) throw new IllegalStateException("Broadcast is closed");
        if (target == null) throw new IllegalArgumentException("Missing screen");
        group.add(target.id, target.name, new EndpointReceiver(target));
    }

    synchronized void addAtReference(Target target) {
        if (closed) throw new IllegalStateException("Broadcast is closed");
        if (target == null) throw new IllegalArgumentException("Missing screen");
        group.addAtReference(target.id, target.name, new EndpointReceiver(target));
    }
    synchronized void retry(Target target, boolean atReference) {
        if (closed) throw new IllegalStateException("Broadcast is closed");
        if (target == null) throw new IllegalArgumentException("Missing screen");
        group.retry(target.id, target.name, new EndpointReceiver(target), atReference);
    }

    synchronized void remove(String id) { if (!closed) group.remove(id); }
    synchronized void control(String action, long positionMs) { if (!closed) group.control(action, positionMs); }
    synchronized void volume(String id, String action, int level) { if (!closed) group.volume(id, action, level); }
    synchronized List<StreamBroadcast.Status> statuses() { return group.statuses(); }
    synchronized StreamBroadcast.Reference reference() { return group.reference(); }
    boolean stopUnconfirmed() { return unconfirmedStop.get(); }

    @Override public void close() { close(null); }

    /** Completion runs once every preparation and receiver has released its source. */
    synchronized void close(Runnable completion) {
        if (closed) return;
        closed = true; group.close(); preparation.shutdown(); drain.close(completion);
    }

    private static final class Drain {
        private int pending;
        private boolean closed;
        private Runnable completion;
        synchronized void add() { if (closed) throw new IllegalStateException("Broadcast is closed"); pending++; }
        void done() {
            Runnable ready;
            synchronized (this) { pending--; ready = take(); }
            if (ready != null) ready.run();
        }
        void close(Runnable callback) {
            Runnable ready;
            synchronized (this) { closed = true; completion = callback; ready = take(); }
            if (ready != null) ready.run();
        }
        private Runnable take() {
            if (!closed || pending != 0) return null;
            Runnable result = completion; completion = null; return result;
        }
    }

    private final class EndpointReceiver implements StreamBroadcast.Receiver {
        private final Target target;
        private StreamBroadcast.Observer observer;
        private StreamBroadcast.Receiver delegate;
        private StreamFileServer endpoint;
        private boolean stopped, starting, released, releaseRequested;

        EndpointReceiver(Target target) { this.target = target; }
        @Override public synchronized void start(StreamBroadcast.Observer observer) {
            this.observer = observer;
            drain.add();
            try { preparation.execute(this::prepare); }
            catch (RejectedExecutionException unavailable) { release(); throw new IllegalStateException("Screen preparation is busy", unavailable); }
        }
        private void prepare() {
            StreamFileServer.Source source = null;
            StreamFileServer opened = null;
            boolean handedOff = false;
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
                    delegate = receivers.create(target, endpoint.url(bind.getHostAddress()), new Release() {
                        @Override public void run() { release(); }
                        @Override public void unconfirmed() { unconfirmedStop.set(true); }
                    });
                    if (delegate == null) throw new IllegalStateException("Receiver unavailable");
                    receiver = delegate;
                    starting = true;
                }
                try { receiver.start(observer); }
                finally {
                    boolean stop, releaseNow;
                    synchronized (this) { starting = false; stop = stopped; releaseNow = releaseRequested; }
                    if (stop) stopDelegate(receiver);
                    if (releaseNow) release();
                }
                handedOff = true;
            } catch (Exception failure) {
                if (source != null) try { source.close(); } catch (IOException ignored) { }
                if (opened != null) opened.close();
                synchronized (this) { if (stopped) return; }
                observer.update(StreamBroadcast.State.FAILED, "Could not prepare this screen");
            } finally {
                if (!handedOff) release();
            }
        }
        @Override public void control(String action, long positionMs) {
            StreamBroadcast.Receiver receiver;
            synchronized (this) { receiver = stopped ? null : delegate; }
            if (receiver != null) receiver.control(action, positionMs);
        }
        @Override public void volume(String action, int level, long generation) {
            StreamBroadcast.Receiver receiver;
            synchronized (this) { receiver = stopped ? null : delegate; }
            if (receiver == null) throw new IllegalStateException("Screen volume unavailable");
            receiver.volume(action, level, generation);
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
            try { receiver.stop(); } catch (RuntimeException failure) { unconfirmedStop.set(true); release(); }
        }
        private void release() {
            StreamFileServer owned;
            synchronized (this) {
                if (released) return;
                if (starting) { releaseRequested = true; return; }
                released = true; owned = endpoint; endpoint = null;
            }
            try { if (owned != null) owned.close(); }
            finally { drain.done(); }
        }
    }
}
