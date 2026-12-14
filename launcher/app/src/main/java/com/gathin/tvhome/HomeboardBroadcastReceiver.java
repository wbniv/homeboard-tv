package com.gathin.tvhome;

import java.io.IOException;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.json.JSONObject;

/**
 * One paired Homeboard screen. All network work runs on this receiver's own serial worker.
 * Not wired into the product yet; the group workflow and lifecycle remain under development.
 */
final class HomeboardBroadcastReceiver implements StreamBroadcast.Receiver {
    interface Transport { LocalHttp.Answer post(String path, String body) throws IOException; }
    private static final class Refused extends IOException {
        final int status;
        Refused(int status) { super("Screen refused the request"); this.status = status; }
    }
    private static final long POLL_MS = 1000, START_TIMEOUT_MS = 30_000;
    private final Transport transport;
    private final String sourceUrl;
    private final boolean replaceApproved;
    private final Runnable release;
    private final Runnable unconfirmed;
    private final ScheduledExecutorService worker = Executors.newSingleThreadScheduledExecutor();
    private StreamBroadcast.Observer observer;
    private boolean started, stopping, released, drainScheduled, seen, everReady, loading;
    private String instance = "", desiredPlayback;
    private Long desiredSeek;
    private long startTime;

    HomeboardBroadcastReceiver(String host, int port, String token, String sourceUrl, boolean replaceApproved, Runnable release) {
        this((path, body) -> LocalHttp.postJson(host, port, path, token, body), sourceUrl, replaceApproved, release);
    }

    HomeboardBroadcastReceiver(String host, int port, String token, String sourceUrl, boolean replaceApproved, Runnable release, Runnable unconfirmed) {
        this((path, body) -> LocalHttp.postJson(host, port, path, token, body), sourceUrl, replaceApproved, release, unconfirmed);
    }

    HomeboardBroadcastReceiver(Transport transport, String sourceUrl, boolean replaceApproved, Runnable release) {
        this(transport, sourceUrl, replaceApproved, release, () -> { });
    }

    HomeboardBroadcastReceiver(Transport transport, String sourceUrl, boolean replaceApproved, Runnable release, Runnable unconfirmed) {
        if (transport == null || sourceUrl == null || sourceUrl.isEmpty() || release == null || unconfirmed == null) throw new IllegalArgumentException("Missing receiver input");
        this.transport = transport; this.sourceUrl = sourceUrl; this.replaceApproved = replaceApproved; this.release = release; this.unconfirmed = unconfirmed;
    }

    @Override public synchronized void start(StreamBroadcast.Observer observer) {
        if (started || stopping || observer == null) throw new IllegalStateException("Receiver already started");
        started = true; this.observer = observer; startTime = System.nanoTime();
        worker.execute(this::open);
    }

    private void open() {
        try {
            JSONObject current = request("/api/video-status", new JSONObject());
            if (isStopping()) { cleanup(); return; }
            if (current.optBoolean("active") && !replaceApproved) { fail("Screen is already playing"); return; }
            String expected = current.optBoolean("active") ? current.optString("instanceId", "") : "";
            if (current.optBoolean("active") && expected.isEmpty()) throw new IOException("Screen did not identify existing playback");
            loading = true;
            JSONObject result = request("/api/video-play-conditional", new JSONObject().put("url", sourceUrl).put("expectedInstanceId", expected));
            instance = result.optString("instanceId", "");
            if (instance.isEmpty()) throw new IOException("Screen did not identify the playback");
            loading = false;
            if (isStopping()) { stopOwned(); cleanup(); return; }
            poll();
        } catch (Exception failure) {
            if (loading && (!(failure instanceof Refused) || ((Refused) failure).status >= 500)) unconfirmed.run();
            if (isStopping()) cleanup(); else fail("Unable to start playback");
        }
    }

    private void poll() {
        if (isStopping()) { stopOwned(); cleanup(); return; }
        try {
            JSONObject status = request("/api/video-status", new JSONObject().put("keepAlive", true));
            if (isStopping()) { stopOwned(); cleanup(); return; }
            boolean ours = status.optBoolean("active") && instance.equals(status.optString("instanceId", ""));
            if (ours) {
                seen = true;
                boolean ready = status.optBoolean("ready", false);
                if (!ready && !everReady && TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startTime) >= START_TIMEOUT_MS) {
                    fail("Playback did not become ready"); return;
                }
                if (!ready) report(StreamBroadcast.State.BUFFERING, "");
                else { everReady = true; report(status.optBoolean("playing") ? StreamBroadcast.State.PLAYING : StreamBroadcast.State.PAUSED, ""); }
            } else if (seen) { fail("Playback was replaced"); return; }
            else if (TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startTime) >= START_TIMEOUT_MS) { fail("Playback did not start"); return; }
            worker.schedule(this::poll, POLL_MS, TimeUnit.MILLISECONDS);
        } catch (Exception failure) { if (isStopping()) { stopOwned(); cleanup(); } else fail("Screen disconnected"); }
    }

    /** Coalesce pending seeks and play/pause commands instead of growing a queue while the screen is slow. */
    @Override public synchronized void control(String action, long positionMs) {
        if (stopping || !started) return;
        if ("seek".equals(action)) desiredSeek = Math.max(0, positionMs);
        else if ("play".equals(action) || "pause".equals(action)) desiredPlayback = action;
        else throw new IllegalArgumentException("Unknown playback action");
        if (!drainScheduled) { drainScheduled = true; worker.execute(this::drain); }
    }

    private void drain() {
        while (true) {
            Long seek; String playback;
            synchronized (this) {
                if (stopping) { drainScheduled = false; return; }
                seek = desiredSeek; playback = desiredPlayback; desiredSeek = null; desiredPlayback = null;
                if (seek == null && playback == null) { drainScheduled = false; return; }
            }
            try {
                if (seek != null) command("seek", seek);
                if (playback != null && !isStopping()) command(playback, 0);
            } catch (Exception failure) { fail("Playback control failed"); return; }
        }
    }

    private void command(String action, long positionMs) throws Exception {
        JSONObject body = new JSONObject().put("action", action).put("instanceId", instance);
        if (action.equals("seek")) body.put("positionMs", positionMs);
        request("/api/video-control-conditional", body);
    }

    private JSONObject request(String path, JSONObject body) throws Exception {
        LocalHttp.Answer answer = transport.post(path, body.toString());
        if (answer.status / 100 != 2) throw new Refused(answer.status);
        return new JSONObject(answer.body);
    }

    @Override public synchronized void stop() {
        if (stopping) return;
        stopping = true; desiredSeek = null; desiredPlayback = null;
        worker.execute(() -> { stopOwned(); cleanup(); });
    }

    private void stopOwned() {
        if (instance.isEmpty()) return;
        try { command("stop", 0); }
        catch (Refused refused) { if (refused.status != 409) unconfirmed.run(); }
        catch (Exception ignored) { unconfirmed.run(); /* never send an unguarded stop */ }
        instance = "";
    }

    private synchronized boolean isStopping() { return stopping; }
    private void report(StreamBroadcast.State state, String detail) {
        StreamBroadcast.Observer target;
        synchronized (this) { target = stopping ? null : observer; }
        if (target != null) target.update(state, detail);
    }
    private void fail(String detail) {
        report(StreamBroadcast.State.FAILED, detail);
        synchronized (this) { stopping = true; }
        stopOwned();
        cleanup();
    }
    private synchronized void cleanup() {
        if (released) return;
        released = true;
        try { release.run(); } finally { worker.shutdownNow(); }
    }
}
