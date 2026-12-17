package com.gathin.tvhome;

import java.io.IOException;
import java.net.InetAddress;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * One video on its list of screens: the file ({@link StreamSource}), an address for each screen that only that screen may read, and the
 * connections. Every stream from the phone is one of these, on one screen or several.
 */
final class StreamSession implements AutoCloseable {
    interface Release extends Runnable { void unconfirmed(); }
    interface Receivers { StreamScreens.Receiver create(Target target, String url, Release release); }

    static final class Target {
        final String id, deviceId, name, token;
        final InetAddress peer;
        final int port;
        final boolean replaceApproved;
        /** Our own playback on this screen that the next video may replace without asking; empty for none. */
        final String replaces;
        final com.google.android.gms.cast.CastDevice castDevice;
        Target(String id, String deviceId, String name, InetAddress peer, int port, String token, boolean replaceApproved) {
            this(id, deviceId, name, peer, port, token, replaceApproved, "", null);
        }
        private Target(String id, String deviceId, String name, InetAddress peer, int port, String token, boolean replaceApproved, String replaces,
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
            this.token = token; this.replaceApproved = replaceApproved; this.replaces = replaces; this.castDevice = castDevice;
        }
        static Target cast(com.google.android.gms.cast.CastDevice device, String name, boolean replaceApproved) {
            if (device == null || device.getInetAddress() == null || device.getDeviceId() == null)
                throw new IllegalArgumentException("Cast screen is unavailable");
            return new Target("cast:" + device.getDeviceId(), device.getDeviceId(), name, device.getInetAddress(), 1, null, replaceApproved, "", device);
        }
        boolean cast() { return castDevice != null; }
        /** The same screen, for the video that follows {@code playback} on it. */
        Target following(String playback) { return new Target(id, deviceId, name, peer, port, token, false, playback == null ? "" : playback, castDevice); }
        Target replacing() { return new Target(id, deviceId, name, peer, port, token, true, "", castDevice); }
    }

    private final StreamScreens group;
    private StreamSource source;
    /** The screens as they were added, for Retry, Replace and the next video. */
    private final Map<String, Target> targets = new HashMap<>();
    private final Map<String, EndpointReceiver> endpoints = new HashMap<>();
    private long sentBefore;
    private final Receivers receivers;
    private final InetAddress bind;
    private final LongSupplier clock;
    private final Drain drain = new Drain();
    private final AtomicBoolean unconfirmedStop = new AtomicBoolean();
    private final ExecutorService preparation = new ThreadPoolExecutor(StreamScreens.MAX_SCREENS,
        StreamScreens.MAX_SCREENS, 0, TimeUnit.MILLISECONDS,
        new ArrayBlockingQueue<>(StreamScreens.MAX_SCREENS), runnable -> {
            Thread worker = new Thread(runnable, "stream-prepare"); worker.setDaemon(true); return worker;
        });
    private boolean closed;

    StreamSession(android.content.Context context, StreamSource source, InetAddress bind, LongSupplier clock) {
        this(source, bind, clock, defaultReceivers(context));
    }

    StreamSession(StreamSource source, InetAddress bind, LongSupplier clock, Receivers receivers) {
        if (source == null || bind == null || clock == null || receivers == null) throw new IllegalArgumentException("Missing stream input");
        this.source = source; this.bind = bind; this.clock = clock; this.receivers = receivers;
        group = new StreamScreens(clock);
    }

    private static Receivers defaultReceivers(android.content.Context context) {
        android.content.Context app = context.getApplicationContext();
        return (target, url, release) -> target.cast()
            ? new CastScreen(new CastLink(app, target.castDevice), url, target.replaceApproved || !target.replaces.isEmpty(), app.getString(R.string.hb_stream_cannot_play_video), release, release::unconfirmed)
            : new HomeboardScreen(target, url, release);
    }

    synchronized void add(Target target) { group.add(open(target).id, target.name, receiver(target, "")); }
    synchronized void addAtReference(Target target) { group.addAtReference(open(target).id, target.name, receiver(target, "")); }
    synchronized void retry(Target target, boolean atReference) { group.retry(open(target).id, target.name, receiver(target, ""), atReference); }
    /** Tries a screen again as it was added; {@code replace} also takes over whatever is playing there. */
    synchronized void retry(String id, boolean replace) {
        Target target = targets.get(id);
        if (target == null) throw new IllegalArgumentException("Unknown screen");
        retry(replace ? target.replacing() : target, group.reference() != null);
    }

    private Target open(Target target) {
        if (closed) throw new IllegalStateException("The stream is over");
        if (target == null) throw new IllegalArgumentException("Missing screen");
        return target;
    }
    private EndpointReceiver receiver(Target target, String follows) {
        EndpointReceiver old = endpoints.get(target.id);
        if (old != null) sentBefore += old.sent();
        EndpointReceiver next = new EndpointReceiver(follows.isEmpty() ? target : target.following(follows), source);
        targets.put(target.id, target); endpoints.put(target.id, next);
        return next;
    }

    /** Another video for the same screens. A screen somebody else has taken, or that needs a new approval, stays as it is. */
    synchronized void play(StreamSource next) {
        if (closed || next == null) throw new IllegalStateException("The stream is over");
        StreamSource old = source; source = next;
        group.forgetIntent();
        sentBefore = 0;
        for (StreamScreens.Status status : group.statuses()) {
            if (status.state.over() && status.state != StreamScreens.State.FAILED && status.state != StreamScreens.State.ENDED) continue;
            Target target = targets.get(status.id);
            group.replace(status.id, status.name, receiver(target, group.playback(status.id)));
        }
        sentBefore = 0;
        old.close();
    }

    synchronized void remove(String id) {
        if (closed) return;
        EndpointReceiver endpoint = endpoints.remove(id);
        if (endpoint != null) sentBefore += endpoint.sent();
        targets.remove(id); group.remove(id);
    }
    synchronized void control(String action, long positionMs) { if (!closed) group.control(action, positionMs); }
    synchronized boolean skip(long deltaMs) { return !closed && group.skip(deltaMs); }
    synchronized void volume(String id, String action, int level) { if (!closed) group.volume(id, action, level); }
    synchronized List<StreamScreens.Status> statuses() { return group.statuses(); }
    synchronized StreamScreens.Reference reference() { return group.reference(); }
    synchronized long target() { return group.target(); }
    synchronized int seekArrivals() { return group.seekArrivals(); }
    synchronized int seekFailures() { return group.seekFailures(); }
    synchronized boolean allOver() { return group.allOver(); }
    synchronized String name() { return source.name; }
    /** Bytes of this video sent to all its screens. */
    synchronized long bytesSent() { long sum = sentBefore; for (EndpointReceiver endpoint : endpoints.values()) sum += endpoint.sent(); return sum; }
    synchronized long size() { long size = 0; for (EndpointReceiver endpoint : endpoints.values()) size = Math.max(size, endpoint.size); return size; }
    boolean stopUnconfirmed() { return unconfirmedStop.get(); }

    /** Ends a screen that has stopped asking for the file without saying why (StreamIdle). Called now and then by the service. */
    synchronized void dropQuietScreens() {
        for (StreamScreens.Status status : group.statuses()) {
            EndpointReceiver endpoint = endpoints.get(status.id);
            if (endpoint != null && !status.state.over() && endpoint.quiet(status.state.ready())) endpoint.giveUp();
        }
    }

    @Override public void close() { close(null); }

    /** Completion runs once every preparation and receiver has released its source. */
    synchronized void close(Runnable completion) {
        if (closed) return;
        closed = true; group.close(); preparation.shutdown();
        StreamSource last = source;
        drain.close(() -> { last.close(); if (completion != null) completion.run(); });
    }

    private static final class Drain {
        private int pending;
        private boolean closed;
        private Runnable completion;
        synchronized void add() { if (closed) throw new IllegalStateException("The stream is over"); pending++; }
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

    private final class EndpointReceiver implements StreamScreens.Receiver {
        private final Target target;
        private final StreamSource video;
        private StreamScreens.Observer observer;
        private StreamScreens.Receiver delegate;
        private StreamFileServer endpoint;
        private boolean stopped, starting, released, releaseRequested, leaving;
        private volatile long size;
        private long sentAtEnd;

        EndpointReceiver(Target target, StreamSource video) { this.target = target; this.video = video; }
        synchronized long sent() { return endpoint == null ? sentAtEnd : endpoint.bytesSent(); }
        synchronized boolean quiet(boolean playing) {
            return endpoint != null && StreamIdle.shouldStop(endpoint.activeRequests(), endpoint.lastRequestAt(), clock.getAsLong(), endpoint.bytesSent() > 0, playing);
        }
        void giveUp() { observer.update(StreamScreens.State.FAILED, ""); }
        @Override public synchronized void start(StreamScreens.Observer observer) {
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
                if (video.needsPreparing(target.cast())) observer.update(StreamScreens.State.PREPARING, "");
                source = video.open(target.cast(), this::isStopped);
                size = source == null ? 0 : source.size();
                if (size <= 0) throw new IOException("File is unavailable or empty");
                if (video.needsPreparing(target.cast())) observer.update(StreamScreens.State.CONNECTING, "");
                boolean cancelled;
                synchronized (this) { cancelled = stopped; }
                if (cancelled) { StreamFileServer.Source owned = source; source = null; owned.close(); return; }
                opened = new StreamFileServer(source, bind, target.peer, video.servedName(target.cast()), clock);
                source = null; // the endpoint owns it
                StreamScreens.Receiver receiver;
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
                    if (stop) endDelegate(receiver);
                    if (releaseNow) release();
                }
                handedOff = true;
            } catch (Exception failure) {
                if (source != null) try { source.close(); } catch (IOException ignored) { }
                if (opened != null) opened.close();
                synchronized (this) { if (stopped) return; }
                observer.update(StreamScreens.State.FAILED, failure instanceof StreamSource.Unplayable || video.needsPreparing(target.cast()) ? String.valueOf(failure.getMessage()) : "");
            } finally {
                if (!handedOff) release();
            }
        }
        private synchronized boolean isStopped() { return stopped; }
        private synchronized StreamScreens.Receiver live() { return stopped ? null : delegate; }
        @Override public void watchClosely(boolean closely) { StreamScreens.Receiver receiver = live(); if (receiver != null) receiver.watchClosely(closely); }
        @Override public String playback() { StreamScreens.Receiver receiver = live(); return receiver == null ? "" : receiver.playback(); }
        @Override public void leave() { synchronized (this) { leaving = true; } stop(); }
        @Override public void control(String action, long positionMs) {
            StreamScreens.Receiver receiver;
            synchronized (this) { receiver = stopped ? null : delegate; }
            if (receiver != null) receiver.control(action, positionMs);
        }
        @Override public void volume(String action, int level, long generation) {
            StreamScreens.Receiver receiver;
            synchronized (this) { receiver = stopped ? null : delegate; }
            if (receiver == null) throw new IllegalStateException("Screen volume unavailable");
            receiver.volume(action, level, generation);
        }
        @Override public void stop() {
            StreamScreens.Receiver receiver;
            synchronized (this) {
                if (stopped) return;
                stopped = true;
                receiver = starting ? null : delegate;
            }
            if (receiver != null) endDelegate(receiver);
        }
        private void endDelegate(StreamScreens.Receiver receiver) {
            boolean leave;
            synchronized (this) { leave = leaving; }
            try { if (leave) receiver.leave(); else receiver.stop(); } catch (RuntimeException failure) { unconfirmedStop.set(true); release(); }
        }
        private void release() {
            StreamFileServer owned;
            synchronized (this) {
                if (released) return;
                if (starting) { releaseRequested = true; return; }
                released = true; owned = endpoint; if (owned != null) sentAtEnd = owned.bytesSent(); endpoint = null;
            }
            try { if (owned != null) owned.close(); }
            finally { drain.done(); }
        }
    }
}
