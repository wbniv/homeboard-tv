package com.gathin.tvhome;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.widget.TextView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.graphics.Bitmap;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.MultiFormatWriter;
import com.google.zxing.common.BitMatrix;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;

/** Bounded debug fixture server. The URLs contain credentials; keep captures private. */
public final class StreamPlaybackProbeActivity extends Activity {
    private StreamFileServer first, second;
    private final Handler timer = new Handler(Looper.getMainLooper());
    private Runnable announce;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        TextView text = new TextView(this);
        text.setTextSize(14);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.addView(text);
        setContentView(content);
        try {
            String host = getIntent().getStringExtra("host");
            String peer = getIntent().getStringExtra("peer");
            String peer2 = getIntent().getStringExtra("peer2");
            if (host == null || peer == null || peer2 == null) throw new IllegalArgumentException("Missing addresses");
            byte[] data;
            try (InputStream in = getAssets().open("stream-probe/fixture.mp4"); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                byte[] buf = new byte[8192];
                for (int n; (n = in.read(buf)) != -1;) out.write(buf, 0, n);
                data = out.toByteArray();
            }
            InetAddress bind = InetAddress.getByName(host);
            first = new StreamFileServer(new Bytes(data), bind, InetAddress.getByName(peer), "fixture.mp4", SystemClock::elapsedRealtime);
            second = new StreamFileServer(new Bytes(data), bind, InetAddress.getByName(peer2), "fixture.mp4", SystemClock::elapsedRealtime);
            String castUrl = first.url(host), tabletUrl = second.url(host);
            String urls = "Private test URLs\nCast: " + castUrl + "\nTablet: " + tabletUrl;
            long started = SystemClock.elapsedRealtime();
            BitMatrix qr = new MultiFormatWriter().encode(castUrl + "\n" + tabletUrl, BarcodeFormat.QR_CODE, 600, 600);
            Bitmap bitmap = Bitmap.createBitmap(600, 600, Bitmap.Config.ARGB_8888);
            for (int y = 0; y < 600; y++) for (int x = 0; x < 600; x++) bitmap.setPixel(x, y, qr.get(x, y) ? 0xff000000 : 0xffffffff);
            ImageView image = new ImageView(this);
            image.setImageBitmap(bitmap);
            content.addView(image, new LinearLayout.LayoutParams(600, 600));
            // QR and screen contain short-lived bearer URLs; captures and recipes stay private.
            // Samples report cumulative bytes, not video bitrate or proof of playback.
            announce = new Runnable() { @Override public void run() {
                Intent battery = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
                int level = battery == null ? -1 : battery.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
                int scale = battery == null ? -1 : battery.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
                int temperature = battery == null ? -1 : battery.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1);
                int status = battery == null ? -1 : battery.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
                String sample = "elapsed_ms=" + (SystemClock.elapsedRealtime() - started)
                        + " cast_bytes=" + first.bytesSent() + " tablet_bytes=" + second.bytesSent()
                        + " cast_requests=" + first.activeRequests() + " tablet_requests=" + second.activeRequests()
                        + " battery_level=" + level + " battery_scale=" + scale
                        + " battery_temp_tenths_c=" + temperature + " battery_status=" + status;
                Log.i("HB_STREAM_VIDEO_PROBE", sample);
                text.setText(urls + "\n" + sample);
                timer.postDelayed(this, 10_000);
            } };
            timer.post(announce);
            timer.postDelayed(() -> { closeServers(); content.removeView(image); text.setText("Fixture server expired"); }, 2_700_000);
        } catch (Exception e) {
            text.setText("Fixture server failed: " + e.getClass().getSimpleName() + ": " + e.getMessage());
            closeServers();
        }
    }

    @Override protected void onStop() { closeServers(); super.onStop(); }
    @Override protected void onDestroy() { timer.removeCallbacksAndMessages(null); closeServers(); super.onDestroy(); }
    private void closeServers() { if (announce != null) timer.removeCallbacks(announce); if (first != null) first.close(); if (second != null) second.close(); }

    private static final class Bytes implements StreamFileServer.Source {
        private final byte[] data;
        Bytes(byte[] data) { this.data = data; }
        @Override public long size() { return data.length; }
        @Override public String mime() { return "video/mp4"; }
        @Override public int read(long position, byte[] buffer, int offset, int length) {
            if (position >= data.length) return -1;
            int n = Math.min(length, data.length - (int) position);
            System.arraycopy(data, (int) position, buffer, offset, n);
            return n;
        }
        @Override public void close() throws IOException { }
    }
}
