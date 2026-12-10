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
    private record Row(String name, String expect) { }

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
        try (BufferedReader in = new BufferedReader(new InputStreamReader(getAssets().open("manifest.tsv")))) {
            in.readLine(); // header
            for (String line; (line = in.readLine()) != null; ) {
                String[] cell = line.split("\t");
                if (cell.length >= 6 && (only == null || cell[0].contains(only))) rows.add(new Row(cell[0], cell[5]));
            }
        } catch (Exception e) {
            Log.e(TAG, "no manifest: " + e);
        }
        Log.i(TAG, "start files=" + rows.size() + " options=" + VideoEngine.options());
        next();
    }

    private void next() {
        if (index >= rows.size()) { summary(); return; }
        current = rows.get(index++);
        playing = ended = errored = voutSeen = finished = false;
        timeMs = lengthMs = 0;
        File file = new File(getCacheDir(), current.name());
        try (InputStream in = getAssets().open(current.name()); OutputStream out = new FileOutputStream(file)) {
            byte[] buffer = new byte[65536];
            for (int n; (n = in.read(buffer)) > 0; ) out.write(buffer, 0, n);
        } catch (Exception e) {
            record("copy-failed: " + e);
            return;
        }
        if (engine != null) engine.release();
        engine = new VideoEngine(this);
        engine.attach(layout, false);
        engine.setListener(this::onEvent);
        openedAt = SystemClock.elapsedRealtime();
        status.setText((index) + "/" + rows.size() + "  " + current.name());
        engine.open(Uri.fromFile(file), 0);
        guard = () -> record("timeout");
        handler.postDelayed(guard, current.expect().equals("heavy") ? 25000 : 12000);
    }

    private void onEvent(MediaPlayer.Event e) {
        if (finished) return;
        switch (e.type) {
            case MediaPlayer.Event.Playing -> { if (!playing) firstPlayingAt = SystemClock.elapsedRealtime(); playing = true; }
            case MediaPlayer.Event.Vout -> voutSeen |= e.getVoutCount() > 0;
            case MediaPlayer.Event.TimeChanged -> timeMs = e.getTimeChanged();
            case MediaPlayer.Event.LengthChanged -> lengthMs = e.getLengthChanged();
            case MediaPlayer.Event.EndReached -> { ended = true; record("ended"); }
            case MediaPlayer.Event.EncounteredError -> { errored = true; record("error"); }
            default -> { }
        }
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
        screen.add(verdict.charAt(0) + " " + current.name() + " [" + how + "]");
        if (screen.size() > 14) screen.remove(0);
        status.setText(String.join("\n", screen));
        handler.post(this::next);
    }

    /** play: opens and plays. partial: plays something and never hangs. broken: is refused. heavy: reported only. */
    private String verdict(String how, VideoEngine.Health health, boolean video) {
        // libvlc reports "ended" at 0 ms, with no error, for a file with nothing playable, so an end alone is not progress.
        boolean produced = health.displayed() > 0 || health.decodedVideo() > 0 || health.playedAudio() > 0 || health.decodedAudio() > 0;
        boolean progressed = timeMs >= 500 || (ended && produced);
        switch (current.expect()) {
            case "play": {
                boolean audioOnly = !video;
                boolean ok = !errored && playing && progressed && (audioOnly ? health.playedAudio() > 0 : health.displayed() > 0 || voutSeen);
                return ok ? "PASS" : "FAIL (" + how + ", played " + timeMs + " ms)";
            }
            case "partial":
                return !how.equals("timeout") && playing && progressed ? "PASS" + (health.damaged() ? " damaged" : "") : "FAIL (" + how + ", played " + timeMs + " ms)";
            case "broken":
                return errored || !playing || !progressed ? "PASS refused" : "FAIL played " + timeMs + " ms";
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
