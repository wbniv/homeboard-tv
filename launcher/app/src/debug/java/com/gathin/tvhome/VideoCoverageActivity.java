package com.gathin.tvhome;

import android.app.Activity;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.os.Debug;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.TextView;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONObject;
import org.videolan.libvlc.MediaPlayer;
import org.videolan.libvlc.util.VLCVideoLayout;

/**
 * Debug only. Plays every fixture in assets/manifest.tsv through {@link VideoEngine} one after another and logs
 * one HB_VIDEO_COVERAGE line per file, then a summary. Launch it as the job's activity
 * (docs/plans/2026-12-10-video-player.md, Verification step 2). An optional string extra "only" keeps the files
 * whose name contains it. The next file starts when libvlc reports the end or an error; the deadline is a guard.
 */
public class VideoCoverageActivity extends Activity {
    private static final String TAG = "HB_VIDEO_COVERAGE";
    /** A long file is stopped after this much playback and recorded as "limit", which counts as playing. */
    private static final long PLAY_LIMIT_MS = 8000;
    private record Row(String name, String expect, boolean video, boolean audio) { }

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final List<Row> rows = new ArrayList<>();
    private final List<String> screen = new ArrayList<>();
    private final List<String> table = new ArrayList<>();
    private VLCVideoLayout layout;
    private TextView status;
    private VideoEngine engine;
    private int index, pass, fail, info;
    private Row current;
    private long openedAt, firstPlayingAt, timeMs, lengthMs;
    private boolean playing, ended, errored, voutSeen, finished;
    private PictureProbe.Stats picture;   // what the screen showed shortly after playback began (null: not sampled)
    private int attempt;          // 0 = detected demuxer, then one more per VideoEngine.RETRY_DEMUXERS entry
    private String forced = "";   // demuxer that finally worked or the last one tried
    private Runnable guard;

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        layout = new VLCVideoLayout(this);
        root.addView(layout, new FrameLayout.LayoutParams(-1, -1));
        status = new TextView(this);
        status.setTextColor(Color.WHITE);
        status.setTextSize(15);
        status.setBackgroundColor(0xaa000000);
        status.setPadding(24, 12, 24, 12);
        root.addView(status, new FrameLayout.LayoutParams(-2, -2, Gravity.START | Gravity.BOTTOM));
        setContentView(root);
        String only = getIntent().getStringExtra("only");
        String url = getIntent().getStringExtra("url");   // play one URL directly, with the runner's own surface
        VideoEngine.hardwareDecoding = !getIntent().getBooleanExtra("software", false);
        VideoEngine.subtitleSurface = getIntent().getBooleanExtra("sub", false);
        String opts = getIntent().getStringExtra("opts");
        VideoEngine.extraOptions = opts == null || opts.isEmpty() ? java.util.List.of() : java.util.List.of(opts.split(","));
        try (BufferedReader in = new BufferedReader(new InputStreamReader(getAssets().open("manifest.tsv")))) {
            in.readLine(); // header
            for (String line; (line = in.readLine()) != null; ) {
                String[] cell = line.split("\t");
                if (cell.length >= 6 && (only == null || cell[0].contains(only))) rows.add(new Row(cell[0], cell[5], !cell[2].equals("-"), !cell[3].equals("-")));
            }
        } catch (Exception e) {
            Log.e(TAG, "no manifest: " + e);
        }
        if (url != null) { rows.clear(); rows.add(new Row(url, "play", true, true)); }
        Log.i(TAG, "start files=" + rows.size() + " options=" + VideoEngine.options() + " hw=" + VideoEngine.hardwareDecoding);
        next();
    }

    private void next() {
        if (index >= rows.size()) { summary(); return; }
        current = rows.get(index++);
        playing = ended = errored = voutSeen = finished = false;
        timeMs = lengthMs = 0;
        picture = null;
        attempt = 0;
        forced = "";
        boolean remote = current.name().startsWith("http");
        File file = new File(getCacheDir(), remote ? "remote.bin" : current.name());
        if (!remote) {
            try (InputStream in = getAssets().open(current.name()); OutputStream out = new FileOutputStream(file)) {
                byte[] buffer = new byte[65536];
                for (int n; (n = in.read(buffer)) > 0; ) out.write(buffer, 0, n);
            } catch (Exception e) {
                record("copy-failed: " + e);
                return;
            }
        }
        if (engine != null) engine.release();
        engine = new VideoEngine(this);
        engine.attach(layout, false);
        engine.setListener(this::onEvent);
        openedAt = SystemClock.elapsedRealtime();
        status.setText((index) + "/" + rows.size() + "  " + current.name());
        currentFile = file;
        engine.open(remote ? Uri.parse(current.name()) : Uri.fromFile(file), 0);
        guard = () -> record("timeout");
        handler.postDelayed(guard, current.expect().equals("heavy") ? 25000 : 12000);
    }

    private File currentFile;

    /** Reopens the file with the next forced demuxer. Returns false when none is left. */
    private boolean retry() {
        if (attempt >= VideoEngine.RETRY_DEMUXERS.size() || current.name().startsWith("http")) return false;
        forced = VideoEngine.RETRY_DEMUXERS.get(attempt++);
        playing = ended = errored = voutSeen = false;
        timeMs = lengthMs = 0;
        engine.release();
        engine = new VideoEngine(this);
        engine.attach(layout, false);
        engine.setListener(this::onEvent);
        engine.open(Uri.fromFile(currentFile), 0, forced);
        return true;
    }

    /** True once the engine has decoded anything at all. */
    private boolean produced() {
        VideoEngine.Health h = engine.health();
        return h.displayed() > 0 || h.decodedVideo() > 0 || h.playedAudio() > 0 || h.decodedAudio() > 0 || timeMs >= 500;
    }

    private void onEvent(MediaPlayer.Event e) {
        if (finished) return;
        switch (e.type) {
            case MediaPlayer.Event.Playing -> {
                if (!playing) { firstPlayingAt = SystemClock.elapsedRealtime(); sampleSoon(current); }
                playing = true;
            }
            case MediaPlayer.Event.Vout -> voutSeen |= e.getVoutCount() > 0;
            case MediaPlayer.Event.TimeChanged -> { timeMs = e.getTimeChanged(); if (timeMs >= PLAY_LIMIT_MS) record("limit"); }
            case MediaPlayer.Event.LengthChanged -> lengthMs = e.getLengthChanged();
            case MediaPlayer.Event.EndReached -> {
                ended = true;
                // An end at once with nothing played may only mean the probe failed: try the other demuxers first.
                if (!produced() && retry()) return;
                record("ended");
            }
            case MediaPlayer.Event.EncounteredError -> { errored = true; record("error"); }
            default -> { }
        }
    }

    /** Files whose picture is flat or oddly shaped by design, so a flat-picture check would be wrong for them. */
    private static boolean pictureCheckSkipped(Row row) {
        String n = row.name();
        return !row.video() || n.startsWith("sync_") || n.startsWith("sub_static") || n.startsWith("layout_portrait") || n.startsWith("layout_square")
                || n.startsWith("layout_tiny") || n.startsWith("broken_") || n.startsWith("raw_") || n.startsWith("audio_only");
    }

    /** Looks at the real pixels a little after playback starts (a deliberate sample: libvlc has no "picture is right" event). */
    private void sampleSoon(Row row) {
        if (pictureCheckSkipped(row)) return;
        handler.postDelayed(() -> {
            if (finished || current != row) return;
            int w = getWindow().getDecorView().getWidth(), h = getWindow().getDecorView().getHeight();
            // the middle of the screen, clear of the black bars beside a 4:3 picture
            PictureProbe.capture(this, new android.graphics.Rect(w * 15 / 100, h * 10 / 100, w * 85 / 100, h * 90 / 100), stats -> { if (current == row) picture = stats; });
        }, 900);
    }

    private void record(String how) {
        if (finished) return;
        finished = true;
        handler.removeCallbacks(guard);
        VideoEngine.Health health = engine == null ? VideoEngine.Health.NONE : engine.health();
        String description = engine == null ? "" : engine.describe();
        boolean video = description.contains("video:");
        String verdict = verdict(how, health, video);
        if (verdict.startsWith("PASS")) pass++; else if (verdict.startsWith("FAIL")) fail++; else info++;
        try {
            JSONObject json = new JSONObject();
            json.put("file", current.name()).put("expect", current.expect()).put("how", how).put("verdict", verdict)
                .put("playing", playing).put("vout", voutSeen).put("timeMs", timeMs).put("lengthMs", lengthMs)
                .put("firstPlayingMs", playing ? firstPlayingAt - openedAt : -1).put("wallMs", SystemClock.elapsedRealtime() - openedAt)
                .put("tracks", description).put("damaged", health.damaged()).put("corrupted", health.corrupted())
                .put("discontinuities", health.discontinuities()).put("decodedVideo", health.decodedVideo())
                .put("displayed", health.displayed()).put("lost", health.lost()).put("playedAudio", health.playedAudio())
                .put("nativeHeapMb", Debug.getNativeHeapAllocatedSize() >> 20);
            Log.i(TAG, json.toString());
        } catch (Exception e) {
            Log.e(TAG, "json: " + e);
        }
        table.add(String.format(java.util.Locale.ROOT, "%-14s %-7s %-40s %-8s t=%d/%d disp=%d dec=%d lost=%d aud=%d dmg=%s %s",
                verdict, current.expect(), current.name(), how, timeMs, lengthMs, health.displayed(), health.decodedVideo(),
                health.lost(), health.playedAudio(), health.damaged(), description));
        if (picture != null) table.set(table.size() - 1, table.get(table.size() - 1) + " pic=[" + picture + "]");
        table.set(table.size() - 1, table.get(table.size() - 1) + " corrupt=" + health.corrupted() + " jumps=" + health.discontinuities()
                + " heavy=" + health.heavy() + " forced=" + (forced.isEmpty() ? "-" : forced));
        screen.add(verdict.charAt(0) + " " + current.name() + " [" + how + "]");
        if (screen.size() > 14) screen.remove(0);
        status.setText(String.join("\n", screen));
        handler.post(this::next);
    }

    /** play: opens and plays. partial: plays something and never hangs. broken: is refused. heavy: reported only. */
    /** True when the screen was sampled and was mostly one colour: the failure a displayed-picture count cannot see. */
    private boolean pictureFlat() { return picture != null && picture.ok() && picture.flat() > 0.85f; }

    private String verdict(String how, VideoEngine.Health health, boolean video) {
        // libvlc reports "ended" at 0 ms, with no error, for a file with nothing playable, so an end alone is not progress.
        boolean produced = health.displayed() > 0 || health.decodedVideo() > 0 || health.playedAudio() > 0 || health.decodedAudio() > 0;
        boolean progressed = timeMs >= 500 || (ended && produced);
        // Real playback means something was shown or heard. Time alone is not enough: a forced demuxer on junk can
        // advance the clock for seconds with no picture and no sound (mangled_ts_junk_prefix.ts, run 3).
        boolean real = health.displayed() >= 3 || health.playedAudio() >= 3;
        switch (current.expect()) {
            case "play": {
                boolean pictureOk = (!current.video() || health.displayed() > 0 || voutSeen) && !pictureFlat();
                boolean soundOk = !current.audio() || health.playedAudio() > 0;
                boolean ok = !errored && playing && progressed && pictureOk && soundOk;
                return ok ? "PASS" : "FAIL (" + how + ", played " + timeMs + " ms)";
            }
            case "partial":
                return !how.equals("timeout") && playing && real ? "PASS" + (health.damaged() ? " damaged" : "") + (forced.isEmpty() ? "" : " via-" + forced) : "FAIL (" + how + ", played " + timeMs + " ms)";
            case "broken":
                return errored || !playing || !real ? "PASS refused" : "FAIL played " + timeMs + " ms";
            default:
                return "INFO " + how + " " + (health.lost() * 100 / Math.max(1, health.decodedVideo())) + "% lost";
        }
    }

    private void summary() {
        for (String line : table) Log.i(TAG, "ROW " + line);   // one burst at the end: libvlc's own logging pushes earlier lines out of logcat
        Log.i(TAG, "SUMMARY pass=" + pass + " fail=" + fail + " info=" + info + " of " + rows.size() + " nativeHeapMb=" + (Debug.getNativeHeapAllocatedSize() >> 20));
        screen.add("DONE pass=" + pass + " fail=" + fail + " info=" + info);
        status.setText(String.join("\n", screen));
        if (engine != null) { engine.release(); engine = null; }
    }

    @Override protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        if (engine != null) engine.release();
        super.onDestroy();
    }
}
