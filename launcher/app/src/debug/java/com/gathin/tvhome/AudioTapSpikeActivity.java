package com.gathin.tvhome;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.audiofx.Visualizer;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.TextView;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * Debug only: the audio-tap spike of docs/plans/2026-12-10-video-widget-with-visualizers.md. Plays the stereo oracle
 * (left 440 Hz, right 880 Hz) through libvlc and reports, as HB_SPIKE lines, what each route hears:
 *  - route A: the system-capture service (ScopeCaptureConsent then ScopeCaptureService) feeding the hub as SYSTEM;
 *  - route C: android.media.audiofx.Visualizer on the output mix (session 0).
 * Extras: "route" = "A", "C" or "AC" (default both); "file" = an asset name (default the stereo oracle).
 */
public class AudioTapSpikeActivity extends Activity {
    private static final String TAG = "HB_SPIKE";
    private final Handler handler = new Handler(Looper.getMainLooper());
    private VideoEngine engine;
    private Visualizer visualizer;
    private TextView status;
    private String routes;

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        FrameLayout root = new FrameLayout(this);
        status = new TextView(this);
        status.setTextSize(20);
        status.setTextColor(0xFFFFFFFF);
        status.setBackgroundColor(0xFF000000);
        status.setPadding(40, 40, 40, 40);
        root.addView(status);
        setContentView(root);
        routes = getIntent().getStringExtra("route") == null ? "AC" : getIntent().getStringExtra("route");
        String name = getIntent().getStringExtra("file") == null ? "oracle_stereo_440_880.mp4" : getIntent().getStringExtra("file");
        say("spike: routes " + routes + ", file " + name);
        SpikeProbe.enabled = true;
        SpikeProbe.sink = line -> runOnUiThread(() -> {
            status.append(line + "\n");
            String[] lines = status.getText().toString().split("\n");
            if (lines.length > 14) status.setText(String.join("\n", java.util.Arrays.copyOfRange(lines, lines.length - 14, lines.length)) + "\n");
        });
        play(name);
        if (routes.contains("A")) routeA();
        if (routes.contains("C")) routeC();
    }

    private void say(String text) { Log.i(TAG, text); status.append(text + "\n"); }

    private void play(String name) {
        try {
            File file = new File(getCacheDir(), name);
            try (InputStream in = getAssets().open(name); OutputStream out = new FileOutputStream(file)) {
                byte[] buffer = new byte[65536];
                for (int n; (n = in.read(buffer)) > 0; ) out.write(buffer, 0, n);
            }
            engine = new VideoEngine(this);
            ((FrameLayout) status.getParent()).addView(engine.view(this), new FrameLayout.LayoutParams(2, 2));   // in the window so libvlc attaches
            engine.open(Uri.fromFile(file), 0);
            say("playing " + name + " through libvlc");
        } catch (Exception e) {
            say("play failed: " + e);
        }
    }

    /** Route A: the existing capture consent and service; the hub is told to listen to SYSTEM. */
    private void routeA() {
        AudioSignalHub.INSTANCE.subscribe();
        AudioSignalHub.INSTANCE.foreground = true;
        AudioSignalHub.INSTANCE.select(AudioSignalHub.Source.SYSTEM);
        say("route A: asking for the screen-capture consent; press Start now (OK) on the system dialog");
        startActivity(new Intent(this, ScopeCaptureConsent.class));
    }

    /** Route C: a Visualizer on the output mix. */
    private void routeC() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            say("route C: RECORD_AUDIO not granted; asking");
            requestPermissions(new String[] {Manifest.permission.RECORD_AUDIO}, 5);
            return;
        }
        startVisualizer();
    }

    @Override public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(code, permissions, results);
        if (code == 5) {
            if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) startVisualizer();
            else say("route C: RECORD_AUDIO refused");
        }
    }

    private void startVisualizer() {
        try {
            visualizer = new Visualizer(0);
            int size = Visualizer.getCaptureSizeRange()[1];
            visualizer.setCaptureSize(size);
            visualizer.setEnabled(true);
            say("route C: Visualizer(0) attached, capture size " + size + ", rate " + visualizer.getSamplingRate() / 1000 + " Hz");
            handler.postDelayed(new Runnable() {
                @Override public void run() {
                    try {
                        byte[] wave = new byte[size], fft = new byte[size];
                        visualizer.getWaveForm(wave);
                        visualizer.getFft(fft);
                        double sum = 0;
                        for (byte b : wave) { double v = ((b & 255) - 128) / 128.0; sum += v * v; }
                        int best = 1; double bestMag = 0;
                        for (int k = 1; k < size / 2; k++) {
                            double mag = Math.hypot(fft[2 * k], fft[2 * k + 1]);
                            if (mag > bestMag) { bestMag = mag; best = k; }
                        }
                        double hz = best * (visualizer.getSamplingRate() / 1000.0) / size;
                        String line = String.format(java.util.Locale.ROOT, "route=C rms=%.4f peak=%.0f Hz (bin %d, magnitude %.0f)",
                                Math.sqrt(sum / size), hz, best, bestMag);
                        Log.i(TAG, line);
                        say(line);
                    } catch (RuntimeException e) {
                        Log.i(TAG, "route=C read failed: " + e);
                    }
                    handler.postDelayed(this, 1000);
                }
            }, 1500);
        } catch (RuntimeException e) {
            say("route C failed: " + e);
        }
    }

    @Override protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        SpikeProbe.enabled = false;
        SpikeProbe.sink = null;
        if (visualizer != null) { visualizer.setEnabled(false); visualizer.release(); }
        if (engine != null) engine.release();
        AudioSignalHub.INSTANCE.unsubscribe();
        ScopeCaptureService.stop(this);
        super.onDestroy();
    }
}
