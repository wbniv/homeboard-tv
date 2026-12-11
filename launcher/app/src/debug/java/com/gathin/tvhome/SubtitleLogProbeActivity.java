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
import java.util.ArrayList;
import java.util.List;

/**
 * Debug only: plays the always-on SRT clip once per variant, one after another, each with libvlc's verbose log on, a subtitle
 * track selected and libvlc's own marquee (yellow "MARQUEE TEST") switched on. The marquee goes through the same text
 * renderer and subpicture path as subtitles but needs no subtitle track, so it separates "the overlay path is broken" from
 * "this track is not decoded or timed". The variants change the view type (SurfaceView or TextureView), the overlay surface and the video output module.
 *
 * Variant i runs from 10 s * i; its log lines are labelled HB_SUBLOG variant=<label>, and the recipe
 * (dev/device/subtitle-log-probe.json) captures a frame 7 s into each. Add a variant to {@link #VARIANTS} and a capture to the
 * recipe to try another idea without a new probe.
 */
public class SubtitleLogProbeActivity extends Activity {
    private static final String TAG = "HB_SUBLOG";
    static final int SLOT_MS = 10_000;

    private record Variant(String label, List<String> options, boolean surface, boolean texture) {}

    private static final List<String> MARQUEE = List.of("--sub-source=marq", "--marq-marquee=MARQUEE TEST", "--marq-size=72", "--marq-color=16776960", "--marq-position=0");
    private static final List<Variant> VARIANTS = List.of(
            new Variant("surfaceview-baseline", List.of(), false, false),
            new Variant("textureview-no-overlay", List.of(), false, true),
            new Variant("textureview-overlay", List.of(), true, true),
            new Variant("textureview-android_display", List.of("--vout=android_display"), true, true));

    private final Handler handler = new Handler(Looper.getMainLooper());
    private FrameLayout root;
    private VideoEngine engine;

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        setContentView(root);
        String name = getIntent().getStringExtra("file") == null ? "sub_static_srt.mkv" : getIntent().getStringExtra("file");
        File cached = new File(getCacheDir(), name);
        try (InputStream in = getAssets().open(name); OutputStream out = new FileOutputStream(cached)) {
            byte[] buffer = new byte[65536];
            for (int n; (n = in.read(buffer)) > 0; ) out.write(buffer, 0, n);
        } catch (Throwable e) {
            Log.i(TAG, "could not copy " + name + ": " + e);
            return;
        }
        for (int i = 0; i < VARIANTS.size(); i++) {
            Variant variant = VARIANTS.get(i);
            handler.postDelayed(() -> run(variant, cached), (long) i * SLOT_MS);
        }
    }

    private void run(Variant variant, File file) {
        String tag = "variant=" + variant.label() + " ";
        stopEngine();
        List<String> options = new ArrayList<>(List.of("--avi-index=3", "--verbose=2"));
        options.addAll(MARQUEE);
        options.addAll(variant.options());
        try {
            VideoEngine.recreateLibVlc(this, options);
            Log.i(TAG, tag + "libvlc created with " + options);
        } catch (Throwable refused) {
            Log.i(TAG, tag + "libvlc refused " + options + ": " + refused);
            return;
        }
        VideoEngine.hardwareDecoding = false;
        VideoEngine.subtitleSurface = variant.surface();
        VideoEngine.textureView = variant.texture();
        VideoEngine.extraOptions = List.of();
        Log.i(TAG, tag + "start file=" + file.getName() + " software decoding, subtitle surface " + variant.surface() + ", TextureView " + variant.texture());
        try {
            engine = new VideoEngine(this);
            root.addView(engine.view(this), new FrameLayout.LayoutParams(-1, -1));
            engine.open(Uri.fromFile(file), 0);
        } catch (Throwable e) {
            Log.i(TAG, tag + "failed: " + e);
            return;
        }
        VideoEngine started = engine;
        // Tracks appear shortly after playback starts; libvlc has no "tracks ready" event for the list, so look a little later.
        handler.postDelayed(() -> {
            if (engine != started) return;
            StringBuilder tracks = new StringBuilder();
            int chosen = Integer.MIN_VALUE;
            for (VideoEngine.Track t : started.subtitleTracks()) { tracks.append(t.id()).append('=').append(t.name()).append(';'); if (t.id() >= 0 && chosen == Integer.MIN_VALUE) chosen = t.id(); }
            Log.i(TAG, tag + "subtitle tracks: " + tracks + " selecting " + chosen);
            if (chosen != Integer.MIN_VALUE) started.setSubtitleTrack(chosen);
        }, 3000);
        handler.postDelayed(() -> {
            if (engine == started) Log.i(TAG, tag + "done time=" + started.timeMs() + " displayed=" + started.health().displayed());
        }, SLOT_MS - 500);
    }

    private void stopEngine() {
        if (engine == null) return;
        root.removeAllViews();
        engine.release();
        engine = null;
    }

    @Override protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        stopEngine();
        VideoEngine.textureView = false;
        super.onDestroy();
    }
}
