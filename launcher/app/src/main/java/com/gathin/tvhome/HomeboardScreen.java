package com.gathin.tvhome;

import java.io.IOException;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import org.json.JSONObject;

/**
 * One paired Homeboard TV that plays the stream. All network work runs on this screen's own serial worker, so a slow TV holds up nobody
 * else. Details passed to the observer are for the log; the page has its own words for each state.
 */
final class HomeboardScreen implements StreamScreens.Receiver {
    interface Transport {
        LocalHttp.Answer post(String path, String body) throws IOException;
        default LocalHttp.Answer probe() throws IOException { return post("/api/status", "{}"); }
    }
    private static final class Refused extends IOException {
        final int status;
        Refused(int status) { super("Screen refused the request: " + status); this.status = status; }
    }
    /** How often to look at the TV, and how often while a jump is on its way (the TV cannot push, so this is a cadence). */
    static final long POLL_MS = 1000, CLOSE_POLL_MS = 300;
    private static final long START_TIMEOUT_MS = 30_000, VOLUME_MS = 3_000;
    /** Looks in a row at a TV that no longer shows this video before that is believed. */
    private static final int GONE_LOOKS = 2;

    private final Transport transport;
    private final String expectedDeviceId, sourceUrl, replaces;
    private final boolean replaceApproved;
    private final Runnable release, unconfirmed;
    private final Patience patience;
    /** Null when the video starts here from its beginning, with sound. */
    private final StreamSession.Joining joining;
    private final ScheduledExecutorService worker = Executors.newSingleThreadScheduledExecutor(r -> { Thread t = new Thread(r, "homeboard-screen"); t.setDaemon(true); return t; });
    private StreamScreens.Observer observer;
    private boolean started, stopping, leaving, released, drainScheduled, seen, everReady, loading, closely;
    private int notOurs;
    private volatile String instance = "";
    private String desiredPlayback;
    private Long desiredSeek;
    private VolumeCommand desiredVolume;
    private long startTime, volumeAt;
    private ScheduledFuture<?> nextPoll;
    private static final class VolumeCommand {
        final String action; final int level; final long generation;
        VolumeCommand(String action, int level, long generation) { this.action = action; this.level = level; this.generation = generation; }
    }

    HomeboardScreen(StreamSession.Target target, String sourceUrl, StreamSession.Release release) {
        this(network(target), target.deviceId, sourceUrl, target.replaceApproved, target.replaces, target.joining, release, release::unconfirmed, new Patience(HomeboardScreen::now));
    }

    private static Transport network(StreamSession.Target target) {
        String host = target.peer.getHostAddress();
        return new Transport() {
            private volatile String token = target.token;
            /**
             * A paired TV's session can lapse during a stream (the link restarted, or 15 minutes idle): the phone renews it silently and sends the
             * request once more (docs/plans/2026-12-19-prefer-homeboard-pairing.md, part 2). A TV that is not paired answers as before.
             */
            public LocalHttp.Answer post(String path, String body) throws IOException {
                String used = token;
                LocalHttp.Answer answer = LocalHttp.postJson(host, target.port, path, used, body);
                if (answer.status != 403) return answer;
                String fresh = StreamActivity.approvals().renewed(target.deviceId, used, 10_000);
                if (fresh == null || fresh.equals(used)) return answer;
                token = fresh;
                return LocalHttp.postJson(host, target.port, path, fresh, body);
            }
            public LocalHttp.Answer probe() throws IOException { return LocalHttp.postJson(host, target.port, "/api/status", "", "{}"); }   // who is there, before any credential is sent
        };
    }

    HomeboardScreen(Transport transport, String expectedDeviceId, String sourceUrl, boolean replaceApproved, Runnable release) {
        this(transport, expectedDeviceId, sourceUrl, replaceApproved, "", null, release, () -> { }, new Patience(HomeboardScreen::now));
    }

    HomeboardScreen(Transport transport, String expectedDeviceId, String sourceUrl, boolean replaceApproved, String replaces, StreamSession.Joining joining, Runnable release, Runnable unconfirmed, Patience patience) {
        if (transport == null || expectedDeviceId == null || expectedDeviceId.isEmpty() || sourceUrl == null || sourceUrl.isEmpty() || replaces == null
                || release == null || unconfirmed == null || patience == null) throw new IllegalArgumentException("Missing receiver input");
        this.transport = transport; this.expectedDeviceId = expectedDeviceId; this.sourceUrl = sourceUrl; this.replaceApproved = replaceApproved;
        this.replaces = replaces; this.release = release; this.unconfirmed = unconfirmed; this.patience = patience; this.joining = joining;
    }

    private static long now() { return System.nanoTime() / 1_000_000; }

    @Override public synchronized void start(StreamScreens.Observer observer) {
        if (started || stopping || observer == null) throw new IllegalStateException("Receiver already started");
        started = true; this.observer = observer; startTime = now();
        worker.execute(this::open);
    }

    private void open() {
        try {
            LocalHttp.Answer probe = transport.probe();
            if (probe.status == 403) { fail(StreamScreens.State.APPROVAL_EXPIRED, "Screen approval expired"); return; }
            if (probe.status != 200) throw new IOException("Screen identity unavailable");
            if (!expectedDeviceId.equals(new JSONObject(probe.body).optString("tvId", ""))) { fail(StreamScreens.State.IDENTITY_CHANGED, "Screen identity changed"); return; }
            if (isStopping()) { cleanup(); return; }
            JSONObject approval = request("/api/status", new JSONObject());
            if (!expectedDeviceId.equals(approval.optString("tvId", ""))) { fail(StreamScreens.State.IDENTITY_CHANGED, "Screen identity changed"); return; }
            if (!"approved".equals(approval.optString("status", ""))) { fail(StreamScreens.State.APPROVAL_EXPIRED, "Screen approval expired"); return; }
            if (isStopping()) { cleanup(); return; }
            JSONObject current = request("/api/video-status", new JSONObject());
            if (isStopping()) { cleanup(); return; }
            boolean active = current.optBoolean("active");
            String expected = active ? current.optString("instanceId", "") : "";
            if (active && expected.isEmpty()) throw new IOException("Screen did not identify existing playback");
            if (active && !replaceApproved && !expected.equals(replaces)) { fail(StreamScreens.State.BUSY, "Screen is already playing"); return; }
            loading = true;
            JSONObject play = new JSONObject().put("url", sourceUrl).put("expectedInstanceId", expected).put("tvId", expectedDeviceId);
            if (joining != null) play.put("positionMs", joining.positionMs()).put("muted", joining.muted());   // asked now, not when the screen was added: preparing may have taken minutes
            JSONObject result = request("/api/video-play-conditional", play);
            instance = result.optString("instanceId", "");
            if (instance.isEmpty()) throw new IOException("Screen did not identify the playback");
            loading = false; patience.answered();
            if (isStopping()) { stopOwned(); cleanup(); return; }
            poll();
        } catch (Exception failure) {
            if (loading && (!(failure instanceof Refused) || ((Refused) failure).status >= 500)) unconfirmed.run();
            if (isStopping()) cleanup();
            else if (failure instanceof Refused && ((Refused) failure).status == 403) fail(StreamScreens.State.APPROVAL_EXPIRED, "Screen approval expired");
            else if (failure instanceof Refused && ((Refused) failure).status == 412) fail(StreamScreens.State.IDENTITY_CHANGED, "Screen identity changed");
            else if (failure instanceof Refused && ((Refused) failure).status == 409) fail(StreamScreens.State.TAKEN_OVER, "Screen playback changed");
            else fail(StreamScreens.State.FAILED, "");
        }
    }

    private void poll() {
        if (isStopping()) { stopOwned(); cleanup(); return; }
        try {
            JSONObject status = request("/api/video-status", new JSONObject().put("keepAlive", true));   // a stream the user started is activity, so the TV does not drop the phone link while the video is paused
            if (isStopping()) { stopOwned(); cleanup(); return; }
            patience.answered();
            if (!observe(status)) return;
            retryCommands();
        } catch (Exception failure) {
            if (isStopping()) { stopOwned(); cleanup(); return; }
            if (failure instanceof Refused && ((Refused) failure).status == 403) { fail(StreamScreens.State.APPROVAL_EXPIRED, "Screen approval expired"); return; }
            switch (patience.missed()) {
                case GONE: fail(StreamScreens.State.FAILED, ""); return;
                case QUIET: report(StreamScreens.State.NOT_ANSWERING, ""); break;
                default: break;
            }
        }
        schedulePoll();
    }

    private synchronized void schedulePoll() {
        if (stopping || released) return;
        if (nextPoll != null) nextPoll.cancel(false);
        try { nextPoll = worker.schedule(this::poll, closely ? CLOSE_POLL_MS : POLL_MS, TimeUnit.MILLISECONDS); } catch (RejectedExecutionException over) { /* released meanwhile */ }
    }

    @Override public synchronized void watchClosely(boolean closely) {
        if (this.closely == closely) return;
        this.closely = closely;
        if (closely && nextPoll != null) schedulePoll();
    }

    /** Takes one look at the TV's player. False when this screen is done. */
    private boolean observe(JSONObject status) throws Exception {
        boolean active = status.optBoolean("active"), ours = active && instance.equals(status.optString("instanceId", ""));
        if (!ours) {
            if (seen && ++notOurs >= GONE_LOOKS) {
                if (active) fail(StreamScreens.State.TAKEN_OVER, "Playback was replaced"); else fail(StreamScreens.State.ENDED, "");
                return false;
            }
            if (!seen && now() - startTime >= START_TIMEOUT_MS) { fail(StreamScreens.State.FAILED, ""); return false; }
            return true;
        }
        seen = true; notOurs = 0;
        if (!status.optBoolean("ready", false)) {
            if (!everReady && now() - startTime >= START_TIMEOUT_MS) { fail(StreamScreens.State.FAILED, ""); return false; }
            report(StreamScreens.State.BUFFERING, ""); return true;
        }
        if (!everReady && joining != null && joining.muted() && !silent()) { fail(StreamScreens.State.CANNOT_MUTE, ""); return false; }
        everReady = true;
        report(status.optBoolean("playing") ? StreamScreens.State.PLAYING : StreamScreens.State.PAUSED, "");
        StreamScreens.Observer target = listener();
        if (target != null) target.position(status.optLong("positionMs", -1), status.optLong("lengthMs", -1));
        if (!closely && (volumeAt == 0 || now() - volumeAt >= VOLUME_MS)) { volumeAt = now(); pollVolume(); }
        return true;
    }

    /** Coalesce pending seeks and play/pause commands instead of growing a queue while the screen is slow. */
    @Override public synchronized void control(String action, long positionMs) {
        if (stopping || !started) return;
        if ("seek".equals(action)) desiredSeek = Math.max(0, positionMs);
        else if ("play".equals(action) || "pause".equals(action)) desiredPlayback = action;
        else throw new IllegalArgumentException("Unknown playback action");
        drainSoon();
    }

    @Override public synchronized void volume(String action, int level, long generation) {
        if (stopping || !started) throw new IllegalStateException("Screen disconnected");
        if (!"set".equals(action) && !"mute".equals(action) && !"unmute".equals(action)) throw new IllegalArgumentException("Unknown volume action");
        desiredVolume = new VolumeCommand(action, level, generation);
        drainSoon();
    }

    private synchronized void drainSoon() { if (!drainScheduled && !stopping) { drainScheduled = true; worker.execute(this::drain); } }
    /** A jump, pause or play the TV did not answer is sent again once it answers, unless a newer one replaced it. */
    private synchronized void retryCommands() { if (desiredSeek != null || desiredPlayback != null) drainSoon(); }

    /** Whether the TV confirms that this video makes no sound; a TV that opened it with sound is told once more. */
    private boolean silent() throws Exception {
        JSONObject volume = volumeRequest("get", 0);
        if (volume.optBoolean("available") && !volume.optBoolean("muted")) volume = volumeRequest("mute", 0);
        if (!volume.optBoolean("available") || !volume.optBoolean("muted")) return false;
        volumeAt = now(); reportVolume(volume, 0, false); return true;
    }

    private void pollVolume() {
        try { reportVolume(volumeRequest("get", 0), 0, false); }
        catch (Exception unavailable) { reportVolume(null, 0, false); }
    }

    private JSONObject volumeRequest(String action, int level) throws Exception {
        JSONObject body = new JSONObject().put("action", action).put("instanceId", instance);
        if ("set".equals(action)) body.put("level", level);
        return request("/api/video-volume-conditional", body);
    }

    private void reportVolume(JSONObject result, long generation, boolean failed) {
        StreamScreens.Observer target = listener();
        if (target != null) target.volume(result != null && result.optBoolean("available", false),
            result == null ? -1 : result.optInt("level", -1), result != null && result.optBoolean("muted", false), generation, failed, true);
    }

    private void drain() {
        while (true) {
            Long seek; String playback; VolumeCommand volume;
            synchronized (this) {
                seek = desiredSeek; playback = desiredPlayback; volume = desiredVolume;
                desiredSeek = null; desiredPlayback = null; desiredVolume = null;
                if (stopping || (seek == null && playback == null && volume == null)) { drainScheduled = false; return; }
            }
            try {
                if (seek != null) {
                    JSONObject after = command("seek", seek);
                    StreamScreens.Observer target = listener();
                    if (target != null) target.seekAccepted(seek);
                    seek = null;
                    if (!took(after)) return;
                }
                if (playback != null && !isStopping()) { JSONObject after = command(playback, 0); playback = null; if (!took(after)) return; }
            } catch (Exception failure) {
                if (isStopping()) { synchronized (this) { drainScheduled = false; } return; }
                if (failure instanceof Refused && ((Refused) failure).status == 403) { fail(StreamScreens.State.APPROVAL_EXPIRED, "Screen approval expired"); return; }
                if (failure instanceof Refused && ((Refused) failure).status == 409) { fail(StreamScreens.State.TAKEN_OVER, "Playback was replaced"); return; }
                synchronized (this) {   // one missed reply is not the end of a stream: the next answered look sends it again
                    if (desiredSeek == null) desiredSeek = seek;
                    if (desiredPlayback == null) desiredPlayback = playback;
                    drainScheduled = false;
                }
                if (volume != null) reportVolume(null, volume.generation, true);
                return;
            }
            if (volume != null && !isStopping()) {
                try { reportVolume(volumeRequest(volume.action, volume.level), volume.generation, false); }
                catch (Exception failure) { reportVolume(null, volume.generation, true); }
            }
        }
    }

    /** The TV answers a command with its state after it, so a pause shows at once and not at the next look. */
    private boolean took(JSONObject after) throws Exception { patience.answered(); return !after.has("active") || observe(after); }

    private JSONObject command(String action, long positionMs) throws Exception {
        JSONObject body = new JSONObject().put("action", action).put("instanceId", instance);
        if (action.equals("seek")) body.put("positionMs", positionMs);
        return request("/api/video-control-conditional", body);
    }

    private JSONObject request(String path, JSONObject body) throws Exception {
        LocalHttp.Answer answer = transport.post(path, body.toString());
        if (answer.status / 100 != 2) throw new Refused(answer.status);
        return new JSONObject(answer.body);
    }

    @Override public String playback() { return instance; }

    @Override public synchronized void leave() { leaving = true; stop(); }

    @Override public synchronized void stop() {
        if (stopping) return;
        stopping = true; desiredSeek = null; desiredPlayback = null; desiredVolume = null;
        worker.execute(() -> { stopOwned(); cleanup(); });
    }

    private void stopOwned() {
        if (instance.isEmpty()) return;
        synchronized (this) { if (leaving) return; }
        try { command("stop", 0); }
        catch (Refused refused) { if (refused.status != 409) unconfirmed.run(); }
        catch (Exception ignored) { unconfirmed.run(); /* never send an unguarded stop */ }
        instance = "";
    }

    private synchronized boolean isStopping() { return stopping; }
    private synchronized StreamScreens.Observer listener() { return stopping ? null : observer; }
    private void report(StreamScreens.State state, String detail) {
        StreamScreens.Observer target = listener();
        if (target != null) target.update(state, detail);
    }
    /** This screen is done. A video that ended by itself, or was closed or replaced on the TV, has nothing left to stop. */
    private void fail(StreamScreens.State state, String detail) {
        if (state == StreamScreens.State.ENDED || state == StreamScreens.State.TAKEN_OVER) instance = "";
        report(state, detail);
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
