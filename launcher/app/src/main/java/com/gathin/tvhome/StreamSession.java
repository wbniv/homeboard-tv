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
    /** How a screen starts that does not start the video for everybody. Asked when it loads, which may be long after it was added. */
    interface Joining {
        long positionMs();
        boolean paused();
        boolean muted();
        /** The video's own volume to start at, 0 to 100, or -1 for the screen's own. */
        default int level() { return -1; }
    }

    static final class Target {
        final String id, deviceId, name, token;
        final InetAddress peer;
        final int port;
        final boolean replaceApproved;
        /** Our own playback on this screen that the next video may replace without asking; empty for none. */
        final String replaces;
        /** Null for a screen that starts the video from its beginning, with sound. */
        final Joining joining;
        final com.google.android.gms.cast.CastDevice castDevice;
        Target(String id, String deviceId, String name, InetAddress peer, int port, String token, boolean replaceApproved) {
            this(id, deviceId, name, peer, port, token, replaceApproved, "", null, null);
        }
        private Target(String id, String deviceId, String name, InetAddress peer, int port, String token, boolean replaceApproved, String replaces, Joining joining,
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
            this.token = token; this.replaceApproved = replaceApproved; this.replaces = replaces; this.joining = joining; this.castDevice = castDevice;
        }
        static Target cast(com.google.android.gms.cast.CastDevice device, String name, boolean replaceApproved) {
            if (device == null || device.getInetAddress() == null || device.getDeviceId() == null)
                throw new IllegalArgumentException("Cast screen is unavailable");
            return new Target("cast:" + device.getDeviceId(), device.getDeviceId(), name, device.getInetAddress(), 1, null, replaceApproved, "", null, device);
        }
        boolean cast() { return castDevice != null; }
        /** The same screen, for the video that follows {@code playback} on it. */
        Target following(String playback) { return new Target(id, deviceId, name, peer, port, token, false, playback == null ? "" : playback, joining, castDevice); }
        Target replacing() { return new Target(id, deviceId, name, peer, port, token, true, "", joining, castDevice); }
        Target joining(Joining how) { return new Target(id, deviceId, name, peer, port, token, replaceApproved, replaces, how, castDevice); }
    }

    private final StreamScreens group;
    private StreamSource source;
    /** The screens as they were added, for Retry, Replace and the next video. */
    private final Map<String, Target> targets = new HashMap<>();
    private final Map<String, EndpointReceiver> endpoints = new HashMap<>();
    private long sentBefore;
    /** Whether each screen starts with its sound off. */
    private final Map<String, Boolean> muted = new HashMap<>();
    private static final class Removed {
        final Target target; final boolean muted; final int level;
        Removed(Target target, boolean muted, int level) { this.target = target; this.muted = muted; this.level = level; }
    }
    private Removed removed;
    private String changeFrom = "", changeTo = "";
    private final Receivers receivers;
    private final ScreenSound sound;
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
    private long startMs;

    StreamSession(android.content.Context context, StreamSource source, InetAddress bind, LongSupplier clock) {
        this(source, bind, clock, defaultReceivers(context), ScreenSound.of(context));
    }

    StreamSession(StreamSource source, InetAddress bind, LongSupplier clock, Receivers receivers) {
        this(source, bind, clock, receivers, ScreenSound.inMemory());
    }
    StreamSession(StreamSource source, InetAddress bind, LongSupplier clock, Receivers receivers, ScreenSound sound) {
        if (source == null || bind == null || clock == null || receivers == null || sound == null) throw new IllegalArgumentException("Missing stream input");
        this.source = source; this.bind = bind; this.clock = clock; this.receivers = receivers; this.sound = sound;
        group = new StreamScreens(clock, sound);
    }

    /**
     * The sound a screen starts with: as it was in this stream, else as it was last left in any stream, else null for the screen's own. A
     * Cast receiver starts every video at 100 %, so this is what keeps a screen that was turned down from playing the next one at full volume.
     */
    private ScreenSound.Level startSound(String id) {
        ScreenSound.Level here = group.lastSound(id);
        return here != null ? here : sound.get(id);
    }
    private static int level(ScreenSound.Level sound) { return sound == null ? -1 : sound.level; }

    private static Receivers defaultReceivers(android.content.Context context) {
        android.content.Context app = context.getApplicationContext();
        return (target, url, release) -> target.cast()
            ? new CastScreen(new CastLink(app, target.castDevice), url, target.replaceApproved || !target.replaces.isEmpty(), target.joining, code -> app.getString(ScreenCodecs.failure(code)), release, release::unconfirmed)
            : new HomeboardScreen(target, url, release);
    }

    /** Where the video starts on the screens it starts on: 0 for the beginning, or where it stopped the last time it was streamed. */
    synchronized void startAt(long positionMs) { startMs = Math.max(0, positionMs); }

    /** A screen the video starts on: with sound, from the beginning or from {@link #startAt}. */
    synchronized void add(Target target) {
        ScreenSound.Level was = startSound(open(target).id);
        boolean silent = was != null && was.muted;
        muted.put(target.id, silent);
        group.add(target.id, target.name, receiver(target, "", from(silent, level(was))), level(was));
    }

    /** A screen that joins the running video where the others are. */
    synchronized void join(Target target, boolean silent) { join(target, silent, -1); }
    /** {@code silent} is what the user chose (an added screen joins muted, a changed one with sound); the level is the one it was left at. */
    private void join(Target target, boolean silent, int level) {
        int at = level >= 0 ? level : level(startSound(open(target).id));
        muted.put(target.id, silent); removed = null;
        group.join(target.id, target.name, receiver(target, "", where(target.id, silent, at)), at);
    }

    /** Tries a screen again in its place in the list, muted if it was added muted; {@code withSound} drops that. */
    synchronized void retry(Target target, boolean withSound) {
        if (!targets.containsKey(open(target).id)) throw new IllegalArgumentException("Unknown screen");
        if (withSound) muted.put(target.id, false);
        int at = level(startSound(target.id));
        group.rejoin(target.id, target.name, receiver(target, "", where(target.id, muted.getOrDefault(target.id, false), at)), at);
    }
    /** As above, with the address and approval it was added with; {@code replace} also takes over whatever is playing there. */
    synchronized void retry(String id, boolean replace, boolean withSound) {
        Target target = targets.get(id);
        if (target == null) throw new IllegalArgumentException("Unknown screen");
        retry(replace ? target.replacing() : target, withSound);
    }

    /** Moves the video from one screen to another: the new one joins with sound, and the old one plays until the new one does. */
    synchronized void change(String from, Target to) {
        if (!targets.containsKey(from) || targets.containsKey(open(to).id)) throw new IllegalArgumentException("Choose another screen");
        join(to, false); changeFrom = from; changeTo = to.id;
    }
    synchronized boolean changing() { return !changeTo.isEmpty(); }
    /** Lets the old screen of a change go once the new one plays. Called by the service at each look. */
    synchronized void settleChange() {
        if (changeTo.isEmpty()) return;
        StreamScreens.Status from = status(changeFrom), to = status(changeTo);
        if (from == null || to == null) { changeFrom = changeTo = ""; return; }
        if (to.state.ready()) { String old = changeFrom; changeFrom = changeTo = ""; remove(old); removed = null; }
    }
    private StreamScreens.Status status(String id) { for (StreamScreens.Status s : group.statuses()) if (s.id.equals(id)) return s; return null; }

    /** Where a screen that loads now starts. The questions are answered at that moment, on the screen's own thread. */
    private Joining where(String id, boolean silent, int level) {
        return new Joining() {
            @Override public long positionMs() { return group.joinPosition(id); }
            @Override public boolean paused() { return group.othersPaused(id); }
            @Override public boolean muted() { return silent; }
            @Override public int level() { return level; }
        };
    }
    /** How a screen starts the video for everybody: at {@link #startAt}, playing. Null for the plain start, from the beginning with sound. */
    private Joining from(boolean silent, int level) {
        long at = startMs;
        if (at == 0 && !silent && level < 0) return null;
        return new Joining() {
            @Override public long positionMs() { return at; }
            @Override public boolean paused() { return false; }
            @Override public boolean muted() { return silent; }
            @Override public int level() { return level; }
        };
    }

    private Target open(Target target) {
        if (closed) throw new IllegalStateException("The stream is over");
        if (target == null) throw new IllegalArgumentException("Missing screen");
        return target;
    }
    private EndpointReceiver receiver(Target target, String follows, Joining how) {
        EndpointReceiver old = endpoints.get(target.id);
        if (old != null) sentBefore += old.sent();
        EndpointReceiver next = new EndpointReceiver((follows.isEmpty() ? target : target.following(follows)).joining(how), source);
        targets.put(target.id, target); endpoints.put(target.id, next);
        return next;
    }

    /** Another video for the same screens. A screen somebody else has taken, or that needs a new approval, stays as it is. */
    synchronized void play(StreamSource next) { play(next, 0); }
    /** As above, starting at a position: where this video stopped the last time. A screen whose sound is off stays silent. */
    synchronized void play(StreamSource next, long positionMs) {
        if (closed || next == null) throw new IllegalStateException("The stream is over");
        StreamSource old = source; source = next; startAt(positionMs);
        group.forgetIntent();
        sentBefore = 0;
        for (StreamScreens.Status status : group.statuses()) {
            if (status.state.over() && status.state != StreamScreens.State.FAILED && status.state != StreamScreens.State.ENDED) continue;
            Target target = targets.get(status.id);
            ScreenSound.Level was = startSound(status.id);   // read before the row is replaced, and kept even when the last video ended
            boolean silent = was != null ? was.muted : status.volumeAvailable ? status.volumeMuted : muted.getOrDefault(status.id, false);
            group.replace(status.id, status.name, receiver(target, group.playback(status.id), from(silent, level(was))), level(was));
        }
        sentBefore = 0;
        old.close();
    }

    synchronized void remove(String id) {
        if (closed) return;
        StreamScreens.Status last = status(id);
        ScreenSound.Level was = group.lastSound(id);
        if (last != null) removed = new Removed(targets.get(id), was != null ? was.muted : last.volumeAvailable ? last.volumeMuted : muted.getOrDefault(id, false), level(was));
        EndpointReceiver endpoint = endpoints.remove(id);
        if (endpoint != null) sentBefore += endpoint.sent();
        targets.remove(id); muted.remove(id); group.remove(id);
    }
    /** Brings back the screen that was removed last, with the sound it had. False when there is none, or it is back already. */
    synchronized boolean putBack() {
        Removed back = removed; removed = null;
        if (closed || back == null || targets.containsKey(back.target.id)) return false;
        join(back.target, back.muted, back.level); return true;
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
    /** The video's preparation for Cast screens while it runs, or null. */
    synchronized StreamSource.Preparing preparing() { return source.preparing(); }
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
