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
import android.os.SystemClock;
import android.provider.OpenableColumns;
import android.view.Gravity;
import android.view.View;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.TextUtils;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Button;

/**
 * The phone's screen for streaming a video to the TV (docs/plans/2026-12-13-stream-from-phone.md). The paired page opens it with an
 * explicit intent that carries the TV's address and the session the page already has, so there is no second pairing. The user picks a
 * video from the system picker and starts {@link StreamService}, which serves it; the screen can then be closed or the phone locked.
 */
public final class StreamActivity extends Activity {
    private static final int PICK = 41, NOTIFICATIONS = 42, PICK_FOLDER = 43;
    private static final BroadcastApprovals BROADCAST_APPROVALS = new BroadcastApprovals(SystemClock::elapsedRealtime);
    static BroadcastApprovals broadcastApprovals() { return BROADCAST_APPROVALS; }
    private String tv = "", token = "", tvName = "";
    private String tvId = "";
    private static final class ScreenLink {
        final String tv, token, name, id;
        ScreenLink(String tv, String token, String name, String id) { this.tv = tv; this.token = token; this.name = name; this.id = id; }
    }
    private boolean castSelected;
    private String castName = "", castDeviceId = "";
    private long castSelectedAt;
    private Uri video, videoFolder; private String videoName = ""; private long videoSize;
    private int inputError;
    private int selectionRevision, selectionAssessment;
    private boolean checkingSelection, replaceWhenChecked;
    private TextView target, fileName, fileMeta, status;
    private ActionButton choose, chooseAnother, start, destination, groupOpen;
    /** The chosen video and what acts on it live in one card; choosing a different video is a separate section below it. */
    private LinearLayout nowCard; private TextView cardHeader, sectionHeader; private View divider;
    private View hint;
    private LinearLayout volumePanel; private TextView volumeLabel, volumeMessage; private SeekBar volumeSeek; private Button volumeMute;
    private boolean volumeDragging;
    private boolean castVolumeChanging;
    private int castVolumeGeneration;
    private Double castVolumeTarget; private Boolean castMuteTarget;
    private final java.util.concurrent.ExecutorService volumeExecutor = java.util.concurrent.Executors.newSingleThreadExecutor();
    private boolean homeVolumeAvailable, homeVolumeMuted, homeVolumePolling, homeVolumeChanging, volumeError;
    private int homeVolumeLevel;
    private long homeVolumeCheckedAt;
    private String homeVolumeTarget = "", homeVolumeCredential = "";
    private static final int MUTED = 0xFFB5C6CD, ACCENT = 0xFF8FE3C7, ACCENT_DARK = 0xFF06241A, TEXT = 0xFFEDF5F7, DISC = 0xFF1C2B38, LINE = 0xFF2B3A47;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable refresh = new Runnable() { @Override public void run() { show(); handler.postDelayed(this, StreamService.SEEK.pending() ? 250 : 1000); } };   // quicker while a seek is on its way
    /** The VTR row and scrubber, shown while the TV plays the stream (docs/plans/2026-12-13-phone-page-redesign.md, stage 1). */
    private LinearLayout vtr; private ScrubberView scrubber; private TextView elapsed, remaining;
    private ImageButton keyStop, keyBack, keyPlay, keyForward;
    private boolean scrubbing;
    private int seenArrivals, seenFailures;
    private long failedUntil;

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        Object retained = getLastNonConfigurationInstance();
        if (retained instanceof ScreenLink) {
            ScreenLink link = (ScreenLink) retained; tv = link.tv; token = link.token; tvName = link.name; tvId = link.id;
        }
        readLink(getIntent());
        if (saved != null) {
            castSelected = saved.getBoolean("castSelected"); castName = saved.getString("castName", ""); castDeviceId = saved.getString("castDeviceId", ""); castSelectedAt = saved.getLong("castSelectedAt");
            videoFolder = saved.getParcelable("videoFolder");
            Uri previous = saved.getParcelable("selectedVideo"); if (previous != null) setVideo(previous);
        } else if (StreamService.casting()) {
            com.google.android.gms.cast.framework.CastSession current = CastDestinations.session(this);
            if (current != null && current.getCastDevice() != null) {
                castSelected = true; castName = current.getCastDevice().getFriendlyName(); castDeviceId = current.getCastDevice().getDeviceId();
            }
        }
        int pad = dp(20);
        LinearLayout column = new LinearLayout(this); column.setOrientation(LinearLayout.VERTICAL); column.setPadding(pad, pad * 2, pad, pad);
        column.setBackgroundColor(Color.parseColor("#101a23"));
        TextView title = text(getString(R.string.hb_stream_title), 22, true);
        target = text("", 15, false); target.setTextColor(MUTED);
        destination = new ActionButton(R.drawable.ic_stream_cast, false); destination.setLabel(getString(R.string.hb_stream_change_destination));
        destination.setOnClickListener(v -> chooseDestination());
        groupOpen = new ActionButton(R.drawable.ic_stream_cast, false);
        groupOpen.setOnClickListener(v -> {
            Intent intent = new Intent(this, BroadcastActivity.class).putExtra(StreamService.EXTRA_NAME, videoName);
            if (video != null) intent.setData(video).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(intent);
        });
        choose = new ActionButton(R.drawable.ic_stream_choose, false); choose.setLabel(getString(R.string.hb_stream_choose)); choose.setOnClickListener(v -> pick());
        chooseAnother = new ActionButton(R.drawable.ic_stream_choose, false); chooseAnother.setLabel(getString(R.string.hb_stream_choose_another)); chooseAnother.setOnClickListener(v -> pick());   // works while streaming: the new video replaces the old
        fileName = text("", 18, true); fileName.setMaxLines(2); fileName.setEllipsize(TextUtils.TruncateAt.MIDDLE);   // a long name keeps its start and its extension
        fileMeta = text("", 14, false); fileMeta.setTextColor(MUTED);
        buildVtr();
        start = new ActionButton(R.drawable.ic_stream_cast, true); start.setOnClickListener(v -> {
            if (StreamService.state.equals("preparing")) startService(new Intent(this, StreamService.class).setAction(StreamService.ACTION_STOP)); else begin();
        });
        status = text("", 15, false);
        buildVolume();
        hint = card(text(getString(R.string.hb_stream_keep), 14, false));
        cardHeader = text("", 12, true); cardHeader.setTextColor(MUTED); cardHeader.setAllCaps(true); cardHeader.setLetterSpacing(0.06f);
        nowCard = new LinearLayout(this); nowCard.setOrientation(LinearLayout.VERTICAL); nowCard.setPadding(dp(16), dp(8), dp(16), dp(16));
        GradientDrawable cardShape = new GradientDrawable(); cardShape.setCornerRadius(dp(16)); cardShape.setColor(0xFF16222D); cardShape.setStroke(dp(1), LINE);
        nowCard.setBackground(cardShape);
        for (View v : new View[]{cardHeader, fileName, fileMeta, vtr, start, hint}) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            if (v == vtr || v == start || v == hint) lp.topMargin = dp(12);
            nowCard.addView(v, lp);
        }
        divider = new View(this); divider.setBackgroundColor(LINE);
        sectionHeader = text(getString(R.string.hb_stream_something_else), 12, true); sectionHeader.setTextColor(MUTED); sectionHeader.setAllCaps(true); sectionHeader.setLetterSpacing(0.06f);
        for (View v : new View[]{title, target, destination, groupOpen, choose, nowCard, volumePanel, status, divider, sectionHeader, chooseAnother}) {
            LinearLayout.LayoutParams lp = v == divider ? new LinearLayout.LayoutParams(-1, 1) : new LinearLayout.LayoutParams(-1, -2);
            if (v == choose || v == nowCard || v == chooseAnother) lp.topMargin = dp(12);
            if (v == divider) lp.topMargin = dp(24);
            column.addView(v, lp);
        }
        ScrollView scroll = new ScrollView(this); scroll.setBackgroundColor(Color.parseColor("#101a23")); scroll.addView(column);
        setContentView(scroll);
        Uri shared = sharedVideo(getIntent());
        if (shared != null) setVideo(shared);
        checkSelection();
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent); setIntent(intent); readLink(intent);
        Uri shared = sharedVideo(intent); if (shared != null) { setVideo(shared); checkSelection(); }
    }

    static Uri sharedVideo(Intent intent) {
        if (intent == null || !Intent.ACTION_SEND.equals(intent.getAction())) return null;
        Uri shared = intent.getParcelableExtra(Intent.EXTRA_STREAM);
        return shared != null ? shared : intent.getData();
    }
    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out); out.putBoolean("castSelected", castSelected); out.putString("castName", castName); out.putString("castDeviceId", castDeviceId); out.putLong("castSelectedAt", castSelectedAt); out.putParcelable("selectedVideo", video); out.putParcelable("videoFolder", videoFolder);
    }
    @Override public Object onRetainNonConfigurationInstance() { return new ScreenLink(tv, token, tvName, tvId); }
    @Override protected void onResume() { super.onResume(); handler.post(refresh); }
    @Override protected void onPause() { handler.removeCallbacks(refresh); super.onPause(); }
    @Override protected void onDestroy() { selectionRevision++; volumeExecutor.shutdownNow(); super.onDestroy(); }

    /** {@code homeboard://stream?tv=http://IP:PORT&token=...&name=Bedroom TV}, sent by the paired page to this app only. */
    private void readLink(Intent intent) {
        Uri data = intent == null ? null : intent.getData();
        if (data == null || !"homeboard".equals(data.getScheme())) return;
        String link = data.getQueryParameter("tv");
        String t = data.getQueryParameter("token");
        intent.setData(null); // the credential stays in memory, not in the activity's retained intent
        castSelected = false; castName = ""; castDeviceId = "";
        if (link == null || !link.matches("http://[0-9.]{7,15}:[0-9]{4,5}") || t == null || !t.matches("[A-Za-z0-9_-]{1,200}")) {
            tv = ""; token = ""; tvName = ""; tvId = ""; return;
        }
        tv = link; token = t;
        String n = data.getQueryParameter("name"); tvName = n == null ? "" : n.length() > 60 ? n.substring(0, 60) : n;
        String id = data.getQueryParameter("tvId"); tvId = id == null || id.length() > 128 ? "" : id;
        if (link != null && t != null && id != null) {
            try { BROADCAST_APPROVALS.offer(id, tvName.isEmpty() ? "TV" : tvName, link, t); }
            catch (IllegalArgumentException | IllegalStateException invalid) { /* an unverified link is not a screen approval */ }
        }
    }

    private void pick() {
        if (videoFolder != null) browseFolder();
        else new android.app.AlertDialog.Builder(this).setTitle(R.string.hb_stream_choose)
                .setItems(new String[]{getString(R.string.hb_folder_choose), getString(R.string.hb_folder_single)},
                        (dialog, which) -> { if (which == 0) pickFolder(); else pickFile(); }).setNegativeButton(android.R.string.cancel, null).show();
    }

    private void pickFolder() {
        Intent open = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivityForResult(open, PICK_FOLDER);
    }

    private void pickFile() {
        Intent open = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("video/*");
        startActivityForResult(open, PICK);
    }

    private void browseFolder() {
        try {
            FolderVideoBrowser.show(this, videoFolder, castSelected, new FolderVideoBrowser.Actions() {
                @Override public void selected(Uri uri) { selectVideo(uri); }
                @Override public void chooseFolder() { pickFolder(); }
                @Override public void chooseFile() { pickFile(); }
            });
        } catch (IllegalArgumentException | SecurityException unavailable) {
            videoFolder = null; inputError = R.string.hb_folder_unavailable; show(); pickFile();
        }
    }

    private void selectVideo(Uri selected) {
        boolean replace = running(); setVideo(selected); checkSelection();
        if (replace) { if (checkingSelection) replaceWhenChecked = true; else begin(); }
        show();
    }

    /** The file picker and Share flow get the same advisory check as the folder list. */
    private void checkSelection() {
        int revision = ++selectionRevision; selectionAssessment = 0; checkingSelection = false; replaceWhenChecked = false;
        if (!castSelected || video == null || !CastPlaybackRules.mkv(videoName)) return;
        Uri selected = video; checkingSelection = true; selectionAssessment = R.string.hb_folder_checking;
        new Thread(() -> {
            int result;
            try { result = MkvPreparation.eligible(getApplicationContext(), selected) ? R.string.hb_folder_can_prepare : R.string.hb_folder_unsupported; }
            catch (Exception unavailable) { result = R.string.hb_folder_unknown; }
            final int assessment = result;
            handler.post(() -> {
                if (revision != selectionRevision || isFinishing() || isDestroyed()) return;
                checkingSelection = false; selectionAssessment = assessment;
                if (replaceWhenChecked) { replaceWhenChecked = false; if (running() && assessment != R.string.hb_folder_unsupported) begin(); }
                show();
            });
        }, "selected-video-check").start();
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        if (result != RESULT_OK || data == null || data.getData() == null) return;
        if (request == PICK_FOLDER) {
            videoFolder = data.getData();
            browseFolder();
        } else if (request == PICK) selectVideo(data.getData());
    }

    private void setVideo(Uri selected) {
        video = selected; videoName = "video"; videoSize = 0; inputError = 0;
        try (Cursor c = getContentResolver().query(video, null, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                int n = c.getColumnIndex(OpenableColumns.DISPLAY_NAME), s = c.getColumnIndex(OpenableColumns.SIZE);
                if (n >= 0 && c.getString(n) != null) videoName = c.getString(n);
                if (s >= 0 && !c.isNull(s)) videoSize = c.getLong(s);
            }
        } catch (RuntimeException unavailable) { video = null; inputError = R.string.hb_stream_file_unavailable; }
    }

    private void chooseDestination() {
        Runnable open = () -> CastDestinations.choose(this, tv.isEmpty() || token.isEmpty() ? "" : (tvName.isEmpty() ? "TV" : tvName), new CastDestinations.Choice() {
            @Override public void homeboard() { castSelected = false; castName = ""; castDeviceId = ""; checkSelection(); show(); }
            @Override public void cast(String name, String deviceId) { castSelected = true; castName = name; castDeviceId = deviceId; castSelectedAt = SystemClock.elapsedRealtime(); checkSelection(); show(); }
        });
        if (running()) {
            new android.app.AlertDialog.Builder(this).setTitle(R.string.hb_stream_switch_title).setMessage(R.string.hb_stream_switch_message)
                .setNegativeButton(android.R.string.cancel, null).setPositiveButton(R.string.hb_stream_change, (d, w) -> {
                    startService(new Intent(this, StreamService.class).setAction(StreamService.ACTION_STOP)); open.run();
                }).show();
        } else open.run();
    }

    private void begin() {
        if (checkingSelection || selectionAssessment == R.string.hb_folder_unsupported) return;
        if (video == null || (!castSelected && (tv.isEmpty() || token.isEmpty()))) return;
        if (castSelected) {
            com.google.android.gms.cast.framework.CastSession selected = CastDestinations.session(this);
            if (selected == null || !selected.isConnected() || selected.getCastDevice() == null
                    || !castDeviceId.equals(selected.getCastDevice().getDeviceId())) return;
        }
        if (castSelected && !CastPlaybackRules.supported(videoName) && !CastPlaybackRules.mkv(videoName)) {
            inputError = R.string.hb_stream_compatible; show(); return;
        }
        selectionAssessment = 0;
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, NOTIFICATIONS);   // the service runs without it, but its notification (and Stop) would be hidden
        Intent service = new Intent(this, StreamService.class).setData(video).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                .putExtra(StreamService.EXTRA_TV, tv).putExtra(StreamService.EXTRA_TOKEN, token).putExtra(StreamService.EXTRA_TV_NAME, castSelected ? castName : tvName).putExtra(StreamService.EXTRA_NAME, videoName)
                .putExtra(StreamService.EXTRA_CAST, castSelected).putExtra(StreamService.EXTRA_CAST_ID, castDeviceId);
        startForegroundService(service);
    }

    private void show() {
        if (StreamService.sessionEnded) { token = ""; BROADCAST_APPROVALS.remove(tvId); StreamService.sessionEnded = false; }   // the TV no longer knows this session: only the page can give a new one
        if (StreamService.broadcasting) {
            target.setText(R.string.hb_group_active); destination.setVisibility(View.GONE); choose.setVisibility(View.GONE);
            nowCard.setVisibility(View.GONE); volumePanel.setVisibility(View.GONE); status.setVisibility(View.GONE);
            divider.setVisibility(View.GONE); sectionHeader.setVisibility(View.GONE); chooseAnother.setVisibility(View.GONE);
            groupOpen.setVisibility(View.VISIBLE); groupOpen.setEnabled(true); groupOpen.setLabel(getString(R.string.hb_group_open));
            return;
        }
        destination.setVisibility(View.VISIBLE);
        com.google.android.gms.cast.framework.CastSession cast = castSelected ? CastDestinations.session(this) : null;
        boolean linked = castSelected ? cast != null && cast.isConnected() && cast.getCastDevice() != null
                && castDeviceId.equals(cast.getCastDevice().getDeviceId()) : !tv.isEmpty() && !token.isEmpty();
        String name = castSelected ? castName : tvName.isEmpty() ? "TV" : tvName;
        showVolume(cast, linked, name);
        String state = StreamService.state;
        boolean running = running();
        destination.setLabel(getString(linked || castSelected ? R.string.hb_stream_change_destination : R.string.hb_stream_destination));
        target.setText(linked ? getString(state.equals("preparing") ? R.string.hb_stream_preparing_to : running ? R.string.hb_stream_to_tv : R.string.hb_stream_ready, name) : castSelected ? getString(castSelectedAt > 0 && SystemClock.elapsedRealtime() - castSelectedAt > 30_000 ? R.string.hb_stream_cast_connection_failed : R.string.hb_stream_cast_connecting, name) : getString(R.string.hb_stream_no_tv));
        // What is shown comes from the service while it streams, so the screen is right after it is left and reopened.
        boolean haveVideo = video != null || running;
        groupOpen.setVisibility(!running ? View.VISIBLE : View.GONE);
        groupOpen.setLabel(getString(R.string.hb_group_choose));
        String shownName = running && !StreamService.currentName.isEmpty() ? StreamService.currentName : videoName;
        long shownSize = running && StreamService.currentSize > 0 ? StreamService.currentSize : videoSize;
        choose.setVisibility(haveVideo ? View.GONE : View.VISIBLE); choose.setEnabled(true);
        nowCard.setVisibility(haveVideo ? View.VISIBLE : View.GONE);
        divider.setVisibility(haveVideo ? View.VISIBLE : View.GONE); sectionHeader.setVisibility(haveVideo ? View.VISIBLE : View.GONE);
        chooseAnother.setVisibility(haveVideo ? View.VISIBLE : View.GONE); chooseAnother.setEnabled(true);
        cardHeader.setText(state.equals("preparing") ? R.string.hb_stream_preparing_title : running ? R.string.hb_stream_now_streaming : R.string.hb_stream_selected);
        fileName.setText(shownName);
        fileMeta.setText(!running && castSelected && CastPlaybackRules.mkv(shownName) ? getString(R.string.hb_stream_mkv_notice, size(shownSize)) : running && !state.equals("preparing") ? getString(R.string.hb_stream_size_sent, size(shownSize), size(StreamService.bytesSent)) : size(shownSize));
        hint.setVisibility(state.equals("preparing") ? View.GONE : View.VISIBLE);
        start.setLabel(state.equals("preparing") ? getString(R.string.hb_stream_cancel_preparing) : getString(R.string.hb_stream_start, name));
        start.setEnabled(state.equals("preparing") || (linked && video != null && !checkingSelection && selectionAssessment != R.string.hb_folder_unsupported)); start.setVisibility(!running || state.equals("preparing") ? View.VISIBLE : View.GONE);
        showVtr(state.equals("serving"));
        switch (state) {
            case "starting": status.setText(R.string.hb_stream_starting); break;
            case "preparing": status.setText(R.string.hb_stream_preparing); break;
            case "buffering": status.setText(R.string.hb_stream_buffering); break;
            case "ended": status.setText(selectionAssessment != 0 ? getString(selectionAssessment) : getString(R.string.hb_stream_stopped)); break;
            case "failed": status.setText(selectionAssessment != 0 ? getString(selectionAssessment) : getString(R.string.hb_stream_failed, StreamService.detail)); break;
            default: status.setText(inputError != 0 ? getString(inputError) : selectionAssessment != 0 ? getString(selectionAssessment) : "");
        }
        if (volumeError) status.setText(R.string.hb_stream_volume_failed);
        status.setVisibility(status.getText().length() == 0 ? View.GONE : View.VISIBLE);
    }

    private void buildVolume() {
        volumePanel = new LinearLayout(this); volumePanel.setOrientation(LinearLayout.VERTICAL);
        volumeLabel = text("", 15, true); volumeMessage = text("", 14, false);
        volumeSeek = new SeekBar(this); volumeSeek.setMax(100);
        volumeMute = new Button(this);
        volumeMute.setCompoundDrawableTintList(volumeMute.getTextColors());
        volumeMute.setCompoundDrawablePadding(dp(8));
        volumePanel.addView(volumeLabel); volumePanel.addView(volumeSeek); volumePanel.addView(volumeMute); volumePanel.addView(volumeMessage);
        volumeSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar bar, int value, boolean fromUser) { if (fromUser && !volumeDragging) setScreenVolume(value, null); }
            public void onStartTrackingTouch(SeekBar bar) { volumeDragging = true; }
            public void onStopTrackingTouch(SeekBar bar) { volumeDragging = false; setScreenVolume(bar.getProgress(), null); }
        });
        volumeMute.setOnClickListener(v -> {
            if (!castSelected) { setScreenVolume(null, !homeVolumeMuted); return; }
            com.google.android.gms.cast.framework.CastSession current = CastDestinations.session(this);
            try {
                if (current != null && current.isConnected()) {
                    com.google.android.gms.cast.framework.media.RemoteMediaClient media = StreamService.castVolumeClient(current);
                    setScreenVolume(null, media != null ? !media.getMediaStatus().isMute() : !current.isMute());
                }
            }
            catch (RuntimeException failure) { volumeMessage.setText(R.string.hb_stream_volume_failed); }
        });
    }

    private void setScreenVolume(Integer level, Boolean mute) {
        if (castSelected) { setCastVolume(level == null ? null : level / 100.0, mute); return; }
        if (!homeVolumeAvailable || !tv.equals(homeVolumeTarget) || !token.equals(homeVolumeCredential)
                || SystemClock.elapsedRealtime() - homeVolumeCheckedAt >= 8000) return;
        requestHomeVolume(level != null ? "set" : Boolean.TRUE.equals(mute) ? "mute" : "unmute", level == null ? -1 : level);
    }

    private void requestHomeVolume(String action, int level) {
        if (tv.isEmpty() || token.isEmpty() || castSelected || isDestroyed()) return;
        if (action.equals("get")) {
            if (homeVolumeChanging || homeVolumePolling || SystemClock.elapsedRealtime() - homeVolumeCheckedAt < 3000) return;
            homeVolumePolling = true; homeVolumeCheckedAt = SystemClock.elapsedRealtime();
        } else { if (homeVolumeChanging) return; homeVolumeChanging = true; volumeError = false; volumeSeek.setEnabled(false); volumeMute.setEnabled(false); }
        final String target = tv, credential = token, instance = StreamService.homePlaybackInstance(tv, token);
        volumeExecutor.execute(() -> {
            org.json.JSONObject response = null;
            try {
                java.net.URL url = new java.net.URL(target);
                org.json.JSONObject body = new org.json.JSONObject().put("action", action);
                if (!instance.isEmpty()) body.put("instanceId", instance);
                if (level >= 0) body.put("level", level);
                LocalHttp.Answer answer = LocalHttp.postJson(url.getHost(), url.getPort(), instance.isEmpty() ? "/api/video-volume" : "/api/video-volume-conditional", credential, body.toString());
                if (answer.status / 100 == 2) response = new org.json.JSONObject(answer.body);
            } catch (Exception ignored) { }
            final org.json.JSONObject result = response;
            handler.post(() -> {
                if (isDestroyed()) return;
                if (action.equals("get")) homeVolumePolling = false;
                else homeVolumeChanging = false;
                if (castSelected || !target.equals(tv) || !credential.equals(token)) return;
                if (action.equals("get") && homeVolumeChanging) return;
                homeVolumeTarget = target; homeVolumeCredential = credential; homeVolumeAvailable = result != null && result.optBoolean("available", false);
                if (homeVolumeAvailable) { homeVolumeLevel = result.optInt("level", 0); homeVolumeMuted = result.optBoolean("muted", false); if (!action.equals("get")) volumeMessage.setText(""); }
                else if (!action.equals("get")) volumeError = true;
                show();
            });
        });
    }

    private void setCastVolume(Double volume, Boolean mute) {
        com.google.android.gms.cast.framework.CastSession current = CastDestinations.session(this);
        try {
            if (current == null || !current.isConnected() || current.getCastDevice() == null
                    || !castDeviceId.equals(current.getCastDevice().getDeviceId())) throw new IllegalStateException();
            com.google.android.gms.cast.framework.media.RemoteMediaClient media = StreamService.castVolumeClient(current);
            if (media != null) {
                if (castVolumeChanging) return;
                castVolumeChanging = true; volumeError = false;
                castVolumeTarget = volume; castMuteTarget = mute;
                volumeMessage.setText(R.string.hb_stream_volume_changing);
                volumeSeek.setEnabled(false); volumeMute.setEnabled(false);
                int generation = ++castVolumeGeneration;
                com.google.android.gms.common.api.PendingResult<com.google.android.gms.cast.framework.media.RemoteMediaClient.MediaChannelResult> result =
                        volume != null ? media.setStreamVolume(volume) : media.setStreamMute(Boolean.TRUE.equals(mute));
                result.setResultCallback(answer -> {
                    if (isDestroyed() || generation != castVolumeGeneration) return;
                    if (CastDestinations.session(this) != current || StreamService.castVolumeClient(current) != media) {
                        castVolumeChanging = false; castVolumeTarget = null; castMuteTarget = null; volumeMessage.setText(""); show(); return;
                    }
                    if (!answer.getStatus().isSuccess()) { castVolumeChanging = false; castVolumeTarget = null; castMuteTarget = null; volumeMessage.setText(""); volumeError = true; }
                    else try { media.requestStatus(); } catch (RuntimeException disconnected) {
                        castVolumeChanging = false; castVolumeTarget = null; castMuteTarget = null; volumeMessage.setText(""); volumeError = true;
                    }
                    show();
                });
                handler.postDelayed(() -> {
                    if (isDestroyed() || generation != castVolumeGeneration || !castVolumeChanging) return;
                    castVolumeGeneration++; castVolumeChanging = false; castVolumeTarget = null; castMuteTarget = null; volumeMessage.setText(""); volumeError = true; show();
                }, 10000);
                return;
            }
            if (volume != null) current.setVolume(volume);
            if (mute != null) current.setMute(mute);
            current.requestStatus(); volumeMessage.setText("");
        } catch (java.io.IOException | RuntimeException failure) {
            castVolumeGeneration++; castVolumeChanging = false; castVolumeTarget = null; castMuteTarget = null; volumeMessage.setText("");
            volumeError = true; show();
        }
    }

    private void showVolume(com.google.android.gms.cast.framework.CastSession current, boolean linked, String name) {
        if (!castSelected && linked) requestHomeVolume("get", -1);
        boolean homeAvailable = !castSelected && linked && homeVolumeAvailable && tv.equals(homeVolumeTarget) && token.equals(homeVolumeCredential)
                && SystemClock.elapsedRealtime() - homeVolumeCheckedAt < 8000;
        boolean visible = castSelected ? linked && current != null : homeAvailable;
        if (!visible) { volumePanel.setVisibility(View.GONE); return; }
        volumeLabel.setText(getString(R.string.hb_stream_volume, name));
        boolean available = visible;
        if (available && castSelected) {
            try {
                com.google.android.gms.cast.framework.media.RemoteMediaClient media = StreamService.castVolumeClient(current);
                com.google.android.gms.cast.MediaStatus mediaStatus = media == null ? null : media.getMediaStatus();
                if (castVolumeChanging && mediaStatus == null) {
                    castVolumeChanging = false; castVolumeTarget = null; castMuteTarget = null; volumeMessage.setText(""); castVolumeGeneration++;
                }
                if (castVolumeChanging && mediaStatus != null
                        && (castVolumeTarget == null || Math.abs(mediaStatus.getStreamVolume() - castVolumeTarget) < 0.025)
                        && (castMuteTarget == null || mediaStatus.isMute() == castMuteTarget)) {
                    castVolumeChanging = false; castVolumeTarget = null; castMuteTarget = null; volumeMessage.setText(""); castVolumeGeneration++;
                }
                boolean muted = mediaStatus == null ? current.isMute() : mediaStatus.isMute();
                int level = (int) Math.round((mediaStatus == null ? current.getVolume() : mediaStatus.getStreamVolume()) * 100);
                volumeLabel.setText(getString(mediaStatus == null ? R.string.hb_stream_volume_value : R.string.hb_stream_playback_volume_value, name, level));
                volumeSeek.setContentDescription(getString(mediaStatus == null ? R.string.hb_stream_volume : R.string.hb_stream_playback_volume, name));
                if (!volumeDragging && !castVolumeChanging) volumeSeek.setProgress(level);
                volumeMute.setText(muted ? R.string.hb_stream_unmute : R.string.hb_stream_mute);
                volumeMute.setCompoundDrawablesRelativeWithIntrinsicBounds(muted ? R.drawable.ic_stream_volume_off : R.drawable.ic_stream_volume_on, 0, 0, 0);
            } catch (RuntimeException unavailable) { available = false; }
        } else if (homeAvailable) {
            volumeLabel.setText(getString(R.string.hb_stream_playback_volume_value, name, homeVolumeLevel));
            volumeSeek.setContentDescription(getString(R.string.hb_stream_playback_volume, name));
            if (!volumeDragging && !homeVolumeChanging) volumeSeek.setProgress(homeVolumeLevel);
            volumeMute.setText(homeVolumeMuted ? R.string.hb_stream_unmute : R.string.hb_stream_mute);
            volumeMute.setCompoundDrawablesRelativeWithIntrinsicBounds(homeVolumeMuted ? R.drawable.ic_stream_volume_off : R.drawable.ic_stream_volume_on, 0, 0, 0);
        }
        volumePanel.setVisibility(available ? View.VISIBLE : View.GONE);
        volumeSeek.setEnabled(available && !homeVolumeChanging && !castVolumeChanging); volumeMute.setEnabled(available && !homeVolumeChanging && !castVolumeChanging);
        if (!available) { volumeMute.setText(R.string.hb_stream_mute); volumeMessage.setText(R.string.hb_stream_volume_unavailable); }
        else if (volumeMessage.getText().toString().equals(getString(R.string.hb_stream_volume_unavailable))) volumeMessage.setText("");
    }

    private static boolean running() { return StreamService.state.equals("starting") || StreamService.state.equals("preparing") || StreamService.state.equals("buffering") || StreamService.state.equals("serving"); }

    private void buildVtr() {
        vtr = new LinearLayout(this); vtr.setOrientation(LinearLayout.VERTICAL);
        scrubber = new ScrubberView(this); scrubber.setContentDescription(getString(R.string.hb_stream_scrubber));
        elapsed = text("", 13, false); remaining = text("", 13, false); remaining.setGravity(Gravity.END);
        LinearLayout times = new LinearLayout(this);
        times.addView(elapsed, new LinearLayout.LayoutParams(0, -2, 1)); times.addView(remaining, new LinearLayout.LayoutParams(0, -2, 1));
        LinearLayout keys = new LinearLayout(this); keys.setGravity(Gravity.CENTER_VERTICAL);
        keyStop = vtrKey(R.drawable.ic_vtr_stop, R.string.hb_stream_stop, 52, 0xFFEDF5F7, 0xFF1C2B38);   // a plain square: a red one reads as record on a VTR (Will, 2026-12-13)
        keyBack = vtrKey(R.drawable.ic_vtr_back, R.string.hb_stream_vtr_back, 60, 0xFFEDF5F7, 0xFF1C2B38);
        keyPlay = vtrKey(R.drawable.ic_vtr_play, R.string.hb_stream_vtr_play, 76, 0xFF06241A, 0xFF8FE3C7);
        keyForward = vtrKey(R.drawable.ic_vtr_forward, R.string.hb_stream_vtr_forward, 60, 0xFFEDF5F7, 0xFF1C2B38);
        View divider = new View(this); divider.setBackgroundColor(0xFF2B3A47);
        divider.setLayoutParams(new LinearLayout.LayoutParams(1, (int) (46 * getResources().getDisplayMetrics().density)));   // Stop sits apart from the playback keys
        keys.addView(keyStop); keys.addView(spacer()); keys.addView(divider); keys.addView(spacer());
        keys.addView(keyBack); keys.addView(spacer()); keys.addView(keyPlay); keys.addView(spacer()); keys.addView(keyForward);
        keyStop.setOnClickListener(v -> startService(new Intent(this, StreamService.class).setAction(StreamService.ACTION_STOP)));   // closes the TV's player too, then ends the stream
        keyBack.setOnClickListener(v -> { StreamService.skip(-10_000); showTargetNow(); });   // the target shows at once and stays until the TV is there
        keyForward.setOnClickListener(v -> { StreamService.skip(30_000); showTargetNow(); });
        keyPlay.setOnClickListener(v -> StreamService.control(StreamService.tvPlaying ? "pause" : "play", 0));
        scrubber.listener = new ScrubberView.Listener() {
            @Override public void onScrub(long ms) {
                scrubbing = true;
                long length = StreamService.tvLengthMs;
                elapsed.setText(clock(ms)); remaining.setText("\u2212" + clock(Math.max(0, length - ms)));   // the target's time shows while dragging
            }
            @Override public void onSeek(long ms) { scrubbing = false; StreamService.seek(ms); scrubber.setPending(StreamService.SEEK.target()); handler.removeCallbacks(refresh); handler.post(refresh); }   // once, on release; the target shows at once
            @Override public void onCancel() { scrubbing = false; }
        };
        vtr.addView(scrubber, new LinearLayout.LayoutParams(-1, dp(90))); vtr.addView(times, new LinearLayout.LayoutParams(-1, -2)); vtr.addView(keys, new LinearLayout.LayoutParams(-1, -2));
        vtr.setVisibility(View.GONE);
    }

    /** A seek or skip was just sent: draw its target now and refresh quickly, not at the next slow tick. */
    private void showTargetNow() { scrubber.setPending(StreamService.SEEK.target()); handler.removeCallbacks(refresh); handler.post(refresh); }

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
        for (View k : new View[]{keyBack, keyPlay, keyForward}) { k.setEnabled(live); k.setAlpha(live ? 1f : 0.4f); }
        keyStop.setEnabled(true);
        boolean playing = StreamService.tvPlaying;
        keyPlay.setImageResource(playing ? R.drawable.ic_vtr_pause : R.drawable.ic_vtr_play);
        keyPlay.setContentDescription(getString(playing ? R.string.hb_stream_vtr_pause : R.string.hb_stream_vtr_play));
        long length = StreamService.tvLengthMs, position = Math.min(StreamService.tvPositionMs, length), target = StreamService.SEEK.target();
        scrubber.setPlayback(position, length, live); scrubber.setPending(target);
        int arrivals = StreamService.seekArrivals, failures = StreamService.seekFailures;
        if (arrivals != seenArrivals) { seenArrivals = arrivals; scrubber.arrived(); }
        if (failures != seenFailures) { seenFailures = failures; scrubber.failed(); failedUntil = SystemClock.uptimeMillis() + 4_000; }
        if (scrubbing) return;
        boolean couldNot = SystemClock.uptimeMillis() < failedUntil;
        elapsed.setText(!live ? "" : target >= 0 ? clock(position) + " \u2192 " + clock(target) : clock(position));
        remaining.setText(!live ? "" : target >= 0 ? "" : couldNot ? getString(R.string.hb_stream_jump_failed) : length > 0 ? "\u2212" + clock(length - position) : "");
    }

    static String clock(long ms) {
        long s = Math.max(0, ms) / 1000, h = s / 3600, m = s % 3600 / 60;
        return h > 0 ? String.format(java.util.Locale.ROOT, "%d:%02d:%02d", h, m, s % 60) : String.format(java.util.Locale.ROOT, "%d:%02d", m, s % 60);
    }

    private int dp(int value) { return (int) (value * getResources().getDisplayMetrics().density); }

    /** A rounded panel around a note, so the one thing worth reading before the screen goes dark does not look like footnote text. */
    private View card(TextView inside) {
        FrameLayoutCard c = new FrameLayoutCard(this);
        inside.setTextColor(0xFFD5E2E8);
        c.addView(inside);
        return c;
    }
    private static final class FrameLayoutCard extends LinearLayout {
        FrameLayoutCard(Activity a) {
            super(a);
            float d = a.getResources().getDisplayMetrics().density;
            GradientDrawable bg = new GradientDrawable(); bg.setCornerRadius(12 * d); bg.setColor(0xFF16222D); bg.setStroke((int) d, LINE);
            setBackground(bg); setPadding((int) (14 * d), (int) (6 * d), (int) (14 * d), (int) (6 * d));
        }
    }

    /** An icon and a label centred in a rounded button: primary is the mint action, the other the dark one. Dimmed while it does nothing. */
    private final class ActionButton extends LinearLayout {
        private final TextView label;
        ActionButton(int iconRes, boolean primary) {
            super(StreamActivity.this);
            int ink = primary ? ACCENT_DARK : TEXT;
            setOrientation(HORIZONTAL); setGravity(Gravity.CENTER); setClickable(true); setFocusable(true); setMinimumHeight(dp(54)); setPadding(dp(16), 0, dp(16), 0);
            GradientDrawable shape = new GradientDrawable(); shape.setCornerRadius(dp(14)); shape.setColor(primary ? ACCENT : DISC); shape.setStroke(dp(1), primary ? ACCENT : LINE);
            GradientDrawable mask = new GradientDrawable(); mask.setCornerRadius(dp(14)); mask.setColor(Color.WHITE);
            setBackground(new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), shape, mask));
            ImageView icon = new ImageView(StreamActivity.this); icon.setImageResource(iconRes); icon.setColorFilter(ink);
            addView(icon, new LinearLayout.LayoutParams(dp(24), dp(24)));
            label = new TextView(StreamActivity.this); label.setTextColor(ink); label.setTextSize(16); label.setTypeface(Typeface.DEFAULT_BOLD); label.setGravity(Gravity.CENTER); label.setMaxLines(2);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2); lp.setMarginStart(dp(10)); addView(label, lp);
        }
        void setLabel(CharSequence text) { label.setText(text); setContentDescription(text); }
        @Override public void setEnabled(boolean enabled) { super.setEnabled(enabled); setAlpha(enabled ? 1f : 0.4f); }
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

}
