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
import android.widget.Button;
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
    private Button choose, start, stop;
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
        stop = button(getString(R.string.hb_stream_stop_button), v -> startService(new Intent(this, StreamService.class).setAction(StreamService.ACTION_STOP)));
        TextView keep = text(getString(R.string.hb_stream_keep), 13, false); keep.setTextColor(Color.parseColor("#b5c6cd"));
        for (View v : new View[]{title, target, choose, chosen, start, stop, status, keep}) column.addView(v, new LinearLayout.LayoutParams(-1, -2));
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
        stop.setVisibility(running ? View.VISIBLE : View.GONE);
        switch (state) {
            case "starting": status.setText(R.string.hb_stream_starting); break;
            case "serving": status.setText(getString(R.string.hb_stream_status_serving, name, size(StreamService.bytesSent))); break;
            case "ended": status.setText(R.string.hb_stream_stopped); break;
            case "failed": status.setText(getString(R.string.hb_stream_failed, StreamService.detail)); break;
            default: status.setText("");
        }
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
