package com.gathin.tvhome;

import android.app.Activity;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.OpenableColumns;
import android.view.Gravity;
import android.view.View;
import android.graphics.drawable.GradientDrawable;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.SeekBar;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * The phone's screen for streaming a video to the TV (docs/plans/2026-12-13-stream-from-phone.md). The paired page opens it with an
 * explicit intent that carries the TV's address and the session the page already has, so there is no second pairing. The user picks a
 * video from the system picker and starts {@link StreamService}, which serves it; the screen can then be closed or the phone locked.
 */
public final class StreamActivity extends Activity {
    private static final int PICK = 41, NOTIFICATIONS = 42;
    private String tv = "", token = "", tvName = "";
    private Uri video; private String videoName = ""; private long videoSize;
    private TextView target, chosen, status;
    private Button choose, start;
    /** The VTR row and scrubber, shown while the TV plays the stream (docs/plans/2026-12-13-phone-page-redesign.md, stage 1). */
    private LinearLayout vtr; private SeekBar scrubber; private TextView elapsed, remaining;
    private ImageButton keyStop, keyBack, keyPlay, keyForward;
    private boolean scrubbing;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable refresh = new Runnable() { @Override public void run() { show(); handler.postDelayed(this, 1000); } };

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        readLink(getIntent());
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        LinearLayout column = new LinearLayout(this); column.setOrientation(LinearLayout.VERTICAL); column.setPadding(pad, pad * 2, pad, pad);
        column.setBackgroundColor(Color.parseColor("#101a23"));
        TextView title = text(getString(R.string.hb_stream_title), 22, true);
        target = text("", 16, false); chosen = text("", 15, false); status = text("", 15, false);
        choose = button(getString(R.string.hb_stream_choose), v -> pick());
        start = button("", v -> begin());
        buildVtr();
        TextView keep = text(getString(R.string.hb_stream_keep), 13, false); keep.setTextColor(Color.parseColor("#b5c6cd"));
        for (View v : new View[]{title, target, choose, chosen, start, vtr, status, keep}) column.addView(v, new LinearLayout.LayoutParams(-1, -2));
        ScrollView scroll = new ScrollView(this); scroll.setBackgroundColor(Color.parseColor("#101a23")); scroll.addView(column);
        setContentView(scroll);
    }

    @Override protected void onNewIntent(Intent intent) { super.onNewIntent(intent); setIntent(intent); readLink(intent); }
    @Override protected void onResume() { super.onResume(); handler.post(refresh); }
    @Override protected void onPause() { handler.removeCallbacks(refresh); super.onPause(); }

    /** {@code homeboard://stream?tv=http://IP:PORT&token=...&name=Bedroom TV}, sent by the paired page to this app only. */
    private void readLink(Intent intent) {
        Uri data = intent == null ? null : intent.getData();
        if (data == null || !"homeboard".equals(data.getScheme())) return;
        String link = data.getQueryParameter("tv");
        if (link != null && link.matches("http://[0-9.]{7,15}:[0-9]{4,5}")) tv = link;   // the TV's address on the LAN, as the page saw it
        String t = data.getQueryParameter("token"); if (t != null && t.length() <= 200) token = t;
        String n = data.getQueryParameter("name"); tvName = n == null ? "" : n.length() > 60 ? n.substring(0, 60) : n;
    }

    private void pick() {
        Intent open = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("video/*");
        startActivityForResult(open, PICK);
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        if (request != PICK || result != RESULT_OK || data == null || data.getData() == null) return;
        video = data.getData(); videoName = "video"; videoSize = 0;
        try (Cursor c = getContentResolver().query(video, null, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                int n = c.getColumnIndex(OpenableColumns.DISPLAY_NAME), s = c.getColumnIndex(OpenableColumns.SIZE);
                if (n >= 0 && c.getString(n) != null) videoName = c.getString(n);
                if (s >= 0 && !c.isNull(s)) videoSize = c.getLong(s);
            }
        }
        show();
    }

    private void begin() {
        if (video == null || tv.isEmpty() || token.isEmpty()) return;
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, NOTIFICATIONS);   // the service runs without it, but its notification (and Stop) would be hidden
        Intent service = new Intent(this, StreamService.class).setData(video).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                .putExtra(StreamService.EXTRA_TV, tv).putExtra(StreamService.EXTRA_TOKEN, token).putExtra(StreamService.EXTRA_TV_NAME, tvName).putExtra(StreamService.EXTRA_NAME, videoName);
        startForegroundService(service);
    }

    private void show() {
        if (StreamService.sessionEnded) { token = ""; StreamService.sessionEnded = false; }   // the TV no longer knows this session: only the page can give a new one
        boolean linked = !tv.isEmpty() && !token.isEmpty();
        String name = tvName.isEmpty() ? "TV" : tvName;
        target.setText(linked ? getString(R.string.hb_stream_to_tv, name) : getString(R.string.hb_stream_no_tv));
        chosen.setText(video == null ? "" : getString(R.string.hb_stream_chosen, videoName, size(videoSize)));
        String state = StreamService.state;
        boolean running = state.equals("starting") || state.equals("serving");
        choose.setEnabled(linked && !running);
        start.setText(getString(state.equals("ended") || state.equals("failed") ? R.string.hb_stream_again : R.string.hb_stream_start, name));
        start.setEnabled(linked && video != null && !running); start.setVisibility(running ? View.GONE : View.VISIBLE);
        showVtr(state.equals("serving"));
        switch (state) {
            case "starting": status.setText(R.string.hb_stream_starting); break;
            case "serving": status.setText(getString(R.string.hb_stream_status_serving, name, size(StreamService.bytesSent))); break;
            case "ended": status.setText(R.string.hb_stream_stopped); break;
            case "failed": status.setText(getString(R.string.hb_stream_failed, StreamService.detail)); break;
            default: status.setText("");
        }
    }

    private void buildVtr() {
        vtr = new LinearLayout(this); vtr.setOrientation(LinearLayout.VERTICAL);
        scrubber = new SeekBar(this); scrubber.setMax(1000); scrubber.setContentDescription(getString(R.string.hb_stream_scrubber));
        elapsed = text("", 13, false); remaining = text("", 13, false); remaining.setGravity(Gravity.END);
        LinearLayout times = new LinearLayout(this);
        times.addView(elapsed, new LinearLayout.LayoutParams(0, -2, 1)); times.addView(remaining, new LinearLayout.LayoutParams(0, -2, 1));
        LinearLayout keys = new LinearLayout(this); keys.setGravity(Gravity.CENTER_VERTICAL);
        keyStop = vtrKey(R.drawable.ic_vtr_stop, R.string.hb_stream_stop, 52, 0xFFFF9D8F, 0xFF1C2B38);
        keyBack = vtrKey(R.drawable.ic_vtr_back, R.string.hb_stream_vtr_back, 60, 0xFFEDF5F7, 0xFF1C2B38);
        keyPlay = vtrKey(R.drawable.ic_vtr_play, R.string.hb_stream_vtr_play, 76, 0xFF06241A, 0xFF8FE3C7);
        keyForward = vtrKey(R.drawable.ic_vtr_forward, R.string.hb_stream_vtr_forward, 60, 0xFFEDF5F7, 0xFF1C2B38);
        View divider = new View(this); divider.setBackgroundColor(0xFF2B3A47);
        divider.setLayoutParams(new LinearLayout.LayoutParams(1, (int) (46 * getResources().getDisplayMetrics().density)));   // Stop sits apart from the playback keys
        keys.addView(keyStop); keys.addView(spacer()); keys.addView(divider); keys.addView(spacer());
        keys.addView(keyBack); keys.addView(spacer()); keys.addView(keyPlay); keys.addView(spacer()); keys.addView(keyForward);
        keyStop.setOnClickListener(v -> startService(new Intent(this, StreamService.class).setAction(StreamService.ACTION_STOP)));   // closes the TV's player too, then ends the stream
        keyBack.setOnClickListener(v -> StreamService.control("skip", -10_000));
        keyForward.setOnClickListener(v -> StreamService.control("skip", 30_000));
        keyPlay.setOnClickListener(v -> StreamService.control(StreamService.tvPlaying ? "pause" : "play", 0));
        scrubber.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                if (!fromUser) return;
                long length = StreamService.tvLengthMs, target = length * progress / 1000;
                elapsed.setText(clock(target)); remaining.setText("\u2212" + clock(Math.max(0, length - target)));   // the target shows while dragging
            }
            @Override public void onStartTrackingTouch(SeekBar bar) { scrubbing = true; }
            @Override public void onStopTrackingTouch(SeekBar bar) {
                scrubbing = false;
                StreamService.control("seek", StreamService.tvLengthMs * bar.getProgress() / 1000);   // once, on release
            }
        });
        vtr.addView(scrubber, new LinearLayout.LayoutParams(-1, -2)); vtr.addView(times, new LinearLayout.LayoutParams(-1, -2)); vtr.addView(keys, new LinearLayout.LayoutParams(-1, -2));
        vtr.setVisibility(View.GONE);
    }

    private View spacer() { View v = new View(this); v.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1)); return v; }

    private ImageButton vtrKey(int icon, int description, int sizeDp, int iconColor, int fill) {
        float d = getResources().getDisplayMetrics().density;
        ImageButton key = new ImageButton(this);
        key.setImageResource(icon); key.setColorFilter(iconColor); key.setContentDescription(getString(description));
        GradientDrawable disc = new GradientDrawable(); disc.setShape(GradientDrawable.OVAL); disc.setColor(fill); disc.setStroke((int) d, 0xFF2B3A47);
        key.setBackground(disc); key.setScaleType(android.widget.ImageView.ScaleType.CENTER_INSIDE);
        int pad = (int) (sizeDp * d * 0.28f); key.setPadding(pad, pad, pad, pad);
        key.setLayoutParams(new LinearLayout.LayoutParams((int) (sizeDp * d), (int) (sizeDp * d)));
        return key;
    }

    /** The row is live while the TV is playing this stream; before that, or after the TV closes its player, it is dimmed and does nothing. */
    private void showVtr(boolean serving) {
        vtr.setVisibility(serving ? View.VISIBLE : View.GONE);
        if (!serving) return;
        boolean live = StreamService.tvActive && StreamService.tvLengthMs > 0;
        for (View k : new View[]{keyBack, keyPlay, keyForward, scrubber}) { k.setEnabled(live); k.setAlpha(live ? 1f : 0.4f); }
        keyStop.setEnabled(true);
        boolean playing = StreamService.tvPlaying;
        keyPlay.setImageResource(playing ? R.drawable.ic_vtr_pause : R.drawable.ic_vtr_play);
        keyPlay.setContentDescription(getString(playing ? R.string.hb_stream_vtr_pause : R.string.hb_stream_vtr_play));
        if (scrubbing) return;
        long length = StreamService.tvLengthMs, position = Math.min(StreamService.tvPositionMs, length);
        scrubber.setProgress(length > 0 ? (int) (position * 1000 / length) : 0);
        elapsed.setText(live ? clock(position) : ""); remaining.setText(live && length > 0 ? "\u2212" + clock(length - position) : "");
    }

    static String clock(long ms) {
        long s = Math.max(0, ms) / 1000, h = s / 3600, m = s % 3600 / 60;
        return h > 0 ? String.format(java.util.Locale.ROOT, "%d:%02d:%02d", h, m, s % 60) : String.format(java.util.Locale.ROOT, "%d:%02d", m, s % 60);
    }

    private static String size(long bytes) {
        if (bytes <= 0) return "0 MB";
        return bytes >= 1L << 30 ? String.format(java.util.Locale.ROOT, "%.1f GB", bytes / (double) (1L << 30)) : String.format(java.util.Locale.ROOT, "%d MB", Math.max(1, bytes >> 20));
    }

    private TextView text(String value, int sp, boolean bold) {
        TextView v = new TextView(this); v.setText(value); v.setTextSize(sp); v.setTextColor(Color.parseColor("#edf5f7"));
        if (bold) v.setTypeface(Typeface.DEFAULT_BOLD);
        int gap = (int) (10 * getResources().getDisplayMetrics().density); v.setPadding(0, gap, 0, gap); v.setGravity(Gravity.START);
        return v;
    }

    private Button button(String label, View.OnClickListener action) {
        Button b = new Button(this); b.setText(label); b.setOnClickListener(action); b.setAllCaps(false); b.setMinHeight((int) (52 * getResources().getDisplayMetrics().density));
        return b;
    }
}
