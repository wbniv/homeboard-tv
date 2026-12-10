package com.gathin.tvhome;

import android.app.Activity;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.TextView;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import org.videolan.libvlc.util.VLCVideoLayout;

/**
 * Debug only: plays one clip under each decoding and subtitle variant, one after another, and measures the pixels each shows
 * (PictureProbe). Logs HB_VARIANT lines; libvlc's own messages are in the same log. Answers: which variants draw a correct
 * picture, and which draw subtitle text, without driving the UI by hand. Run as a job with app logs
 * (dev/device/video-variant-probe.json). Extras (optional): "file" overrides the clip.
 */
public class VideoVariantProbeActivity extends Activity {
    private static final String TAG = "HB_VARIANT";
    private static final String FONT = "/system/fonts/Roboto-Regular.ttf";
    private record Variant(String name, boolean hardware, boolean subtitleSurface, List<String> options, boolean selectSubtitle) { }

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final List<Variant> variants = new ArrayList<>();
    private final List<String> lines = new ArrayList<>();
    private FrameLayout root;
    private TextView status;
    private VideoEngine engine;
    private VLCVideoLayout layout;
    private int index;
    private String file;

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        setContentView(root);
        status = new TextView(this);
        status.setTextColor(Color.YELLOW);
        status.setTextSize(15);
        status.setBackgroundColor(0xAA000000);
        file = getIntent().getStringExtra("file") == null ? "sub_static_srt.mkv" : getIntent().getStringExtra("file");
        List<String> none = List.of(), nodr = List.of(":no-mediacodec-dr"), font = List.of(":freetype-font=" + FONT),
                both = List.of(":no-mediacodec-dr", ":freetype-font=" + FONT);
        variants.add(new Variant("hw-nosub", true, false, none, true));
        variants.add(new Variant("hw-sub", true, true, none, true));
        variants.add(new Variant("hw-sub-nodr", true, true, nodr, true));
        variants.add(new Variant("hw-sub-nodr-font", true, true, both, true));
        variants.add(new Variant("sw-nosub", false, false, none, true));
        variants.add(new Variant("sw-sub", false, true, none, true));
        variants.add(new Variant("sw-sub-font", false, true, font, true));
        variants.add(new Variant("hw-sub-nodr-unselected", true, true, nodr, false));
        Log.i(TAG, "start file=" + file + " variants=" + variants.size());
        next();
    }

    private void next() {
        if (engine != null) { engine.release(); engine = null; }
        if (layout != null) { root.removeView(layout); layout = null; }
        if (index >= variants.size()) {
            Log.i(TAG, "DONE");
            say("DONE");
            return;
        }
        Variant v = variants.get(index++);
        VideoEngine.hardwareDecoding = v.hardware();
        VideoEngine.subtitleSurface = v.subtitleSurface();
        VideoEngine.extraOptions = v.options();
        try {
            File cached = new File(getCacheDir(), file);
            try (InputStream in = getAssets().open(file); OutputStream out = new FileOutputStream(cached)) {
                byte[] buffer = new byte[65536];
                for (int n; (n = in.read(buffer)) > 0; ) out.write(buffer, 0, n);
            }
            layout = new VLCVideoLayout(this);
            root.addView(layout, 0, new FrameLayout.LayoutParams(-1, -1));
            root.removeView(status);
            root.addView(status, new FrameLayout.LayoutParams(-2, -2, Gravity.START | Gravity.TOP));
            engine = new VideoEngine(this);
            engine.attach(layout, v.subtitleSurface());
            engine.open(Uri.fromFile(cached), 0);
            Log.i(TAG, v.name() + " started");
            // A deliberate sampling schedule: libvlc has no "subtitle drawn" event. Select the track once playing, then look.
            handler.postDelayed(() -> selectSubtitle(v), 2500);
            handler.postDelayed(() -> look(v), 5500);
        } catch (Exception e) {
            say(v.name() + " failed: " + e);
            handler.post(this::next);
        }
    }

    private void selectSubtitle(Variant v) {
        if (engine == null) return;
        StringBuilder tracks = new StringBuilder();
        int chosen = Integer.MIN_VALUE;
        for (VideoEngine.Track t : engine.subtitleTracks()) { tracks.append(t.id()).append('=').append(t.name()).append(';'); if (t.id() >= 0 && chosen == Integer.MIN_VALUE) chosen = t.id(); }
        Log.i(TAG, v.name() + " subtitle tracks: " + tracks + (v.selectSubtitle() && chosen != Integer.MIN_VALUE ? " selecting " + chosen : " not selecting"));
        if (v.selectSubtitle() && chosen != Integer.MIN_VALUE) engine.setSubtitleTrack(chosen);
    }

    private void look(Variant v) {
        PictureProbe.capture(this, null, stats -> {
            VideoEngine.Health h = engine == null ? VideoEngine.Health.NONE : engine.health();
            say(v.name() + ": " + stats + " time=" + (engine == null ? 0 : engine.timeMs()) + " displayed=" + h.displayed() + " lost=" + h.lost());
            handler.postDelayed(this::next, 300);
        });
    }

    private void say(String line) {
        Log.i(TAG, line);
        lines.add(line);
        if (lines.size() > 14) lines.remove(0);
        status.setText(String.join("\n", lines));
    }

    @Override protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        if (engine != null) engine.release();
        super.onDestroy();
    }
}
