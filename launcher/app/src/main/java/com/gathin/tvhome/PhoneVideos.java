package com.gathin.tvhome;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.storage.StorageManager;
import android.util.Log;
import org.json.JSONObject;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * "Play on the TV" from the paired-phone page (docs/plans/2026-12-11-play-from-phone.md): play a link (Phase 0), and
 * receive a video in resumable slices, then play it (layer 1). Runs on the phone server's worker threads, never the UI
 * thread; the player starts only after the answer has reached the phone.
 */
final class PhoneVideos {
    private static final String TAG = "HB_SENT";
    static final Set<String> SCHEMES = Set.of("http", "https", "rtsp", "ftp");
    private static final Pattern RANGE = Pattern.compile("bytes (\\d{1,15})-(\\d{1,15})/(\\d{1,15})");

    /** What the TV does with an accepted request; the Android implementation starts the player and shows progress. */
    interface Screen {
        void play(Uri uri, String instanceId);
        boolean reserve(String expectedId, String instanceId, java.util.function.BooleanSupplier authorized) throws Exception;
        /** {@code startMs} is where to start, or -1 for the player's own choice; {@code muted} opens it without sound. */
        void playReserved(Uri uri, String instanceId, long startMs, boolean muted);
        /** {@code percent} of {@code name} received, or {@code name == null} when nothing is arriving. */
        void receiving(String name, int percent);
        /** What the TV is playing after {@code action} (pause, play, stop; null only reads), as {@link NowPlaying#apply}. */
        JSONObject nowPlaying(String action) throws Exception;
        /** As above, with the position (seek) or the step (skip) in milliseconds. */
        default JSONObject nowPlaying(String action, long value) throws Exception { return nowPlaying(action); }
        /** A seek that stands for a skip of {@code shownStep} milliseconds (0 for none), so the player can show its mark. */
        default JSONObject nowPlaying(String action, long value, long shownStep) throws Exception { return nowPlaying(action, value); }
        JSONObject nowPlaying(String action, long value, long shownStep, String expectedId) throws Exception;
        default JSONObject volume(String action, int level) throws Exception { return new JSONObject().put("available", false); }
        JSONObject volume(String action, int level, String expectedId) throws Exception;
    }

    private final SentVideoStore store;
    private final Screen screen;

    PhoneVideos(SentVideoStore store, Screen screen) { this.store = store; this.screen = screen; }

    static File folder(Context context) { return new File(context.getFilesDir(), "sent-videos"); }

    static SentVideoStore store(Context context) {
        File dir = folder(context);
        StorageManager storage = context.getSystemService(StorageManager.class);
        return new SentVideoStore(dir, System::currentTimeMillis, new SentVideoStore.Space() {
            public long allocatable() throws IOException { return storage.getAllocatableBytes(storage.getUuidForPath(existing(dir))); }
            public void allocate(long bytes) throws IOException { storage.allocateBytes(storage.getUuidForPath(existing(dir)), bytes); }
        });
    }

    private static File existing(File dir) throws IOException {
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("Cannot create " + dir);
        return dir;
    }

    /** Clean up off the main thread: on app start and whenever the phone editor opens. Logs what fits, for hardware checks. */
    static void sweepLater(Context context) {
        Context app = context.getApplicationContext();
        new Thread(() -> {
            try {
                SentVideoStore store = store(app);
                int removed = store.sweep();
                Log.i(TAG, "sweep removed=" + removed + " allocatable=" + store.maxBytes());
            } catch (IOException | RuntimeException unavailable) {
                Log.w(TAG, "sweep failed", unavailable);
            }
        }, "sent-video-sweep").start();
    }

    /**
     * One JSON request. {@code after} runs a step once the answer has been sent (the player start), because starting it
     * pauses Home and that stops the server.
     */
    JSONObject command(String path, JSONObject body, Consumer<Runnable> after, java.util.function.BooleanSupplier authorized) throws Exception {
        switch (path) {
            case "/api/video-upload/start": {
                long size = body.optLong("size", -1);
                if (size <= 0) throw new PhoneConfiguration.Invalid("videoFile", "Choose a video file");
                try {
                    return store.start(PhoneConfiguration.bounded(body, "name", 1024), size, body.optLong("lastModified", 0)).json();
                } catch (SentVideoStore.Busy busy) {
                    throw new PhoneEditorServer.Rejected(409, "videoBusy", "The TV is receiving another video", null);
                }
            }
            case "/api/video-status":
                return screen.nowPlaying(null);
            case "/api/video-volume":
            case "/api/video-volume-conditional": {
                String action = body.optString("action", "get");
                if (!Set.of("get", "set", "mute", "unmute").contains(action)) throw new PhoneConfiguration.Invalid("action", "Unknown volume action");
                int level = body.optInt("level", -1);
                if (action.equals("set") && (level < 0 || level > 100)) throw new PhoneConfiguration.Invalid("level", "Volume must be between 0 and 100");
                String expected = body.has("instanceId") ? PhoneConfiguration.bounded(body, "instanceId", 64) : null;
                if (path.equals("/api/video-volume-conditional") && expected == null) throw new PhoneConfiguration.Invalid("instanceId", "Playback identifier required");
                if (expected != null && expected.isEmpty()) throw new PhoneConfiguration.Invalid("instanceId", "Playback identifier required");
                JSONObject result = screen.volume(action, level, expected);
                if (result.optBoolean("ownershipLost")) throw new PhoneEditorServer.Rejected(409, "playbackChanged", "Playback has changed", null);
                return result;
            }
            case "/api/video-control":
            case "/api/video-control-conditional": {
                String action = body.optString("action");
                if (!NowPlaying.ACTIONS.contains(action)) throw new PhoneConfiguration.Invalid("action", "Unknown action");
                long value = 0;
                if (action.equals("seek")) value = body.optLong("positionMs", -1);
                else if (action.equals("skip")) value = body.optLong("deltaMs", 0);
                if (action.equals("seek") && (value < 0 || value > 48L * 3_600_000)) throw new PhoneConfiguration.Invalid("positionMs", "A position in milliseconds");
                if (action.equals("skip") && (value == 0 || Math.abs(value) > 3_600_000)) throw new PhoneConfiguration.Invalid("deltaMs", "A step of up to an hour, in milliseconds");
                long shown = action.equals("seek") ? body.optLong("skipMs", 0) : 0;
                if (Math.abs(shown) > 3_600_000) throw new PhoneConfiguration.Invalid("skipMs", "A step of up to an hour, in milliseconds");
                String expected = body.has("instanceId") ? PhoneConfiguration.bounded(body, "instanceId", 64) : null;
                if (path.equals("/api/video-control-conditional") && expected == null) throw new PhoneConfiguration.Invalid("instanceId", "Playback identifier required");
                if (expected != null && expected.isEmpty()) throw new PhoneConfiguration.Invalid("instanceId", "Playback identifier required");
                JSONObject result = screen.nowPlaying(action, value, shown, expected);
                if (result.optBoolean("ownershipLost")) throw new PhoneEditorServer.Rejected(409, "playbackChanged", "Playback has changed", null);
                return result;
            }
            case "/api/video-upload/space":
                return new JSONObject().put("maxBytes", store.maxBytes());
            case "/api/video-upload/status":
                try { return store.status(body.optString("uploadId")).json(); } catch (SentVideoStore.Unknown gone) { throw unknown(); }
            case "/api/video-upload/cancel":
                try { store.cancel(body.optString("uploadId")); } catch (SentVideoStore.Unknown gone) { /* already gone */ }
                screen.receiving(null, 0);
                return new JSONObject().put("ok", true);
            case "/api/video-play":
            case "/api/video-play-conditional": {
                Uri uri;
                if (body.has("uploadId")) {
                    File file;
                    try { file = store.finished(body.optString("uploadId")); } catch (SentVideoStore.Unknown gone) { throw unknown(); }
                    if (file == null) throw new PhoneEditorServer.Rejected(409, "videoIncomplete", "The video has not all arrived yet", null);
                    uri = Uri.fromFile(file);
                } else {
                    uri = Uri.parse(checkUrl(body.optString("url")));
                }
                screen.receiving(null, 0);
                String instanceId = java.util.UUID.randomUUID().toString();
                if (path.equals("/api/video-play-conditional")) {
                    String expected = PhoneConfiguration.bounded(body, "expectedInstanceId", 64);
                    long startMs = body.has("positionMs") ? body.optLong("positionMs", -1) : -1;
                    if (body.has("positionMs") && (startMs < 0 || startMs > 48L * 3_600_000)) throw new PhoneConfiguration.Invalid("positionMs", "A position in milliseconds");
                    boolean muted = body.optBoolean("muted", false);
                    if (!screen.reserve(expected, instanceId, authorized)) throw new PhoneEditorServer.Rejected(409, "playbackChanged", "Playback has changed", null);
                    after.accept(() -> screen.playReserved(uri, instanceId, startMs, muted));
                } else after.accept(() -> screen.play(uri, instanceId));
                return new JSONObject().put("ok", true).put("instanceId", instanceId);
            }
            default: throw new IllegalArgumentException("Unknown action");
        }
    }

    /** One upload slice, {@code Content-Range: bytes a-b/total}. A wrong start answers 409 with the offset the TV has. */
    JSONObject upload(String uploadId, String contentRange, long length, InputStream in) throws Exception {
        Matcher m = RANGE.matcher(contentRange == null ? "" : contentRange.trim());
        if (!m.matches()) throw new PhoneEditorServer.Rejected(400, "videoRange", "Content-Range required", null);
        long start = Long.parseLong(m.group(1)), end = Long.parseLong(m.group(2)), total = Long.parseLong(m.group(3));
        if (end < start) throw new PhoneEditorServer.Rejected(400, "videoRange", "Content-Range required", null);
        try {
            SentVideoStore.Upload result = store.write(uploadId, start, end, total, length, in);
            screen.receiving(result.complete ? null : result.name, (int) (result.offset * 100 / Math.max(1, result.size)));
            return result.json();
        } catch (SentVideoStore.Conflict conflict) {
            throw new PhoneEditorServer.Rejected(409, "videoOffset", "Continue from the TV's position", new JSONObject().put("offset", conflict.offset));
        } catch (SentVideoStore.Unknown gone) {
            throw unknown();
        } catch (IllegalArgumentException bad) {
            throw new PhoneEditorServer.Rejected(400, "videoRange", "Slice does not match the video", null);
        }
    }

    private static PhoneEditorServer.Rejected unknown() {
        return new PhoneEditorServer.Rejected(404, "videoGone", "The TV no longer has this video; send it again", null);
    }

    /**
     * A link the player may open: http, https, rtsp or ftp with a host, at most 2048 characters, and no password in it (the
     * player keeps links for resume, and Homeboard stores no credentials). Page links such as YouTube are not media.
     */
    static String checkUrl(String raw) {
        String url = raw == null ? "" : raw.trim();
        if (url.isEmpty()) throw new PhoneConfiguration.Invalid("videoUrlEmpty", "Paste a video address");
        if (url.length() > 2048) throw new PhoneConfiguration.Invalid("videoUrlScheme", "That address is too long");
        URI uri;
        try { uri = new URI(url); } catch (URISyntaxException bad) { throw new PhoneConfiguration.Invalid("videoUrlScheme", "That is not a video address"); }
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (!SCHEMES.contains(scheme) || uri.getHost() == null || uri.getHost().isEmpty())
            throw new PhoneConfiguration.Invalid("videoUrlScheme", "That is not a video address");
        if (uri.getRawUserInfo() != null) throw new PhoneConfiguration.Invalid("videoUrlPassword", "Addresses with a password are not supported");
        String host = uri.getHost().toLowerCase(Locale.ROOT);
        if (host.equals("youtu.be") || host.equals("youtube.com") || host.endsWith(".youtube.com"))
            throw new PhoneConfiguration.Invalid("videoUrlPage", "YouTube pages cannot be played yet");
        return url;
    }

    /** The Android screen: the existing player through an explicit intent, and the receiving line on Home. */
    static Screen screen(MainActivity activity) {
        return new Screen() {
            public void play(Uri uri, String instanceId) {
                Intent intent = new Intent(Intent.ACTION_VIEW, uri).setClass(activity, VideoPlayerActivity.class)
                    .putExtra(VideoPlayerActivity.EXTRA_PLAYBACK_INSTANCE, instanceId);
                activity.runOnUiThread(() -> activity.startActivity(intent));
            }
            public boolean reserve(String expectedId, String instanceId, java.util.function.BooleanSupplier authorized) throws Exception {
                java.util.concurrent.FutureTask<Boolean> task = new java.util.concurrent.FutureTask<>(() -> NowPlaying.reserve(expectedId, instanceId, authorized));
                activity.runOnUiThread(task);
                try {
                    boolean reserved = task.get(4, java.util.concurrent.TimeUnit.SECONDS);
                    if (reserved) new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> NowPlaying.cancelReservation(instanceId), 15_000);
                    return reserved;
                }
                catch (java.util.concurrent.TimeoutException timeout) { task.cancel(false); throw timeout; }
            }
            public void playReserved(Uri uri, String instanceId, long startMs, boolean muted) {
                Intent intent = new Intent(Intent.ACTION_VIEW, uri).setClass(activity, VideoPlayerActivity.class)
                    .putExtra(VideoPlayerActivity.EXTRA_PLAYBACK_INSTANCE, instanceId).putExtra(VideoPlayerActivity.EXTRA_RESERVED_PLAYBACK, true)
                    .putExtra(VideoPlayerActivity.EXTRA_MUTED, muted);
                if (startMs >= 0) intent.putExtra(VideoPlayerActivity.EXTRA_START_MS, startMs);
                activity.runOnUiThread(() -> {
                    if (!NowPlaying.hasReservation(instanceId)) return;
                    try { activity.startActivity(intent); }
                    catch (RuntimeException failure) { NowPlaying.cancelReservation(instanceId); }
                });
            }
            public void receiving(String name, int percent) { activity.runOnUiThread(() -> activity.phoneReceiving(name, percent)); }
            @Override public JSONObject volume(String action, int level) throws Exception {
                return volume(action, level, null);
            }
            @Override public JSONObject volume(String action, int level, String expectedId) throws Exception {
                java.util.concurrent.FutureTask<JSONObject> task = new java.util.concurrent.FutureTask<>(() -> NowPlaying.volume(action, level, expectedId));
                activity.runOnUiThread(task);
                return task.get(4, java.util.concurrent.TimeUnit.SECONDS);
            }
            public JSONObject nowPlaying(String action) throws Exception { return nowPlaying(action, 0); }
            @Override public JSONObject nowPlaying(String action, long value) throws Exception { return nowPlaying(action, value, 0); }
            @Override public JSONObject nowPlaying(String action, long value, long shownStep) throws Exception {
                return nowPlaying(action, value, shownStep, null);
            }
            @Override public JSONObject nowPlaying(String action, long value, long shownStep, String expectedId) throws Exception {
                java.util.concurrent.FutureTask<JSONObject> task = new java.util.concurrent.FutureTask<>(() -> NowPlaying.apply(action, value, shownStep, expectedId));
                activity.runOnUiThread(task);
                return task.get(4, java.util.concurrent.TimeUnit.SECONDS);
            }
        };
    }
}
