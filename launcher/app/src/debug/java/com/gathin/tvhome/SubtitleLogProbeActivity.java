package com.gathin.tvhome;

import android.app.Activity;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.WindowManager;
import android.widget.FrameLayout;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.List;

/**
 * Debug only: plays the always-on SRT clip with the subtitle surface on and a subtitle track selected, with libvlc's verbose
 * log (-vv) on, so the log shows what its text renderer does. Everything of interest is between the HB_SUBLOG start and done
 * lines. Run as a job with app logs (dev/device/subtitle-log-probe.json).
 */
public class SubtitleLogProbeActivity extends Activity {
    private static final String TAG = "HB_SUBLOG";
    private final Handler handler = new Handler(Looper.getMainLooper());
    private VideoEngine engine;

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        setContentView(root);
        String name = getIntent().getStringExtra("file") == null ? "sub_static_srt.mkv" : getIntent().getStringExtra("file");
        // The first run died at start-up with no log, most likely the short "-vv" being refused at creation. The long form,
        // with a fallback to default options and every step reported, cannot take the activity down.
        for (List<String> options : List.of(List.of("--avi-index=3", "--verbose=2"), List.of("--avi-index=3"))) {
            try {
                VideoEngine.recreateLibVlc(this, options);
                Log.i(TAG, "libvlc created with " + options);
                break;
            } catch (RuntimeException refused) {
                Log.i(TAG, "libvlc refused " + options + ": " + refused);
            }
        }
        VideoEngine.hardwareDecoding = false;
        VideoEngine.subtitleSurface = true;
        VideoEngine.extraOptions = List.of();
        Log.i(TAG, "start file=" + name + " verbose libvlc, software decoding, subtitle surface on");
        try {
            File cached = new File(getCacheDir(), name);
            try (InputStream in = getAssets().open(name); OutputStream out = new FileOutputStream(cached)) {
                byte[] buffer = new byte[65536];
                for (int n; (n = in.read(buffer)) > 0; ) out.write(buffer, 0, n);
            }
            engine = new VideoEngine(this);
            root.addView(engine.view(this), new FrameLayout.LayoutParams(-1, -1));
            engine.open(Uri.fromFile(cached), 0);
        } catch (Throwable e) {
            Log.i(TAG, "failed: " + e);
            return;
        }
        // Tracks appear shortly after playback starts; libvlc has no "tracks ready" event for the list, so look a little later.
        handler.postDelayed(() -> {
            StringBuilder tracks = new StringBuilder();
            int chosen = Integer.MIN_VALUE;
            for (VideoEngine.Track t : engine.subtitleTracks()) { tracks.append(t.id()).append('=').append(t.name()).append(';'); if (t.id() >= 0 && chosen == Integer.MIN_VALUE) chosen = t.id(); }
            Log.i(TAG, "subtitle tracks: " + tracks + " selecting " + chosen);
            if (chosen != Integer.MIN_VALUE) engine.setSubtitleTrack(chosen);
        }, 3000);
        handler.postDelayed(() -> Log.i(TAG, "done time=" + engine.timeMs() + " displayed=" + engine.health().displayed()), 11000);
    }

    @Override protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        if (engine != null) engine.release();
        super.onDestroy();
    }
}
