package com.gathin.tvhome;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.res.ColorStateList;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.OpenableColumns;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The phone's page for streaming a video to a screen, or to several (docs/plans/2026-12-17-add-screen-while-streaming.md). The paired page
 * opens it with an explicit intent that carries the TV's address and the session the page already has, so there is no second pairing; Cast
 * screens are found on the network. It shows a {@link StreamState} and sends what the user does to {@link StreamService}, which streams on
 * its own: this page can be closed and the phone locked.
 */
public class StreamActivity extends Activity {
    private static final int PICK = 41, NOTIFICATIONS = 42, PICK_FOLDER = 43;
    private static final ScreenApprovals APPROVALS = new ScreenApprovals(SystemClock::elapsedRealtime);
    static ScreenApprovals approvals() { return APPROVALS; }
    private static final int MUTED = 0xFFB5C6CD, ACCENT = 0xFF8FE3C7, ACCENT_DARK = 0xFF06241A, TEXT = 0xFFEDF5F7, DISC = 0xFF1C2B38, LINE = 0xFF2B3A47, TROUBLE = 0xFFFFB4A2, PREPARING = 0xFFF2C94C;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable refresh = new Runnable() { @Override public void run() { APPROVALS.tick(); show(); handler.postDelayed(this, StreamService.state().targetMs >= 0 ? 250 : 1000); } };   // quicker while a jump is on its way; paired TVs that are not open are retried only while this page is in front
    /** Play on a paired TV being checked waits for the check's answer; this guard, 5 s after Play, takes its Cast screen when none came. */
    private static final long CHECK_GUARD_MS = 5_000;
    private boolean waitingForCheck, checkGuardPassed;
    private final Runnable checkGuard = () -> { if (!waitingForCheck) return; waitingForCheck = false; checkGuardPassed = true; begin(); };
    private final ScreenApprovals.Listener approvalsChanged = new ScreenApprovals.Listener() {
        @Override public void changed() { handler.post(StreamActivity.this::show); }
        @Override public void paired(String name, boolean full) { handler.post(() -> { if (!isDestroyed()) toast(getString(full ? R.string.hb_stream_pair_full : R.string.hb_stream_paired, name)); }); }
    };
    private final ServiceConnection connection = new ServiceConnection() {
        @Override public void onServiceConnected(ComponentName name, IBinder service) { remote = (StreamService.Remote) service; show(); }
        @Override public void onServiceDisconnected(ComponentName name) { remote = null; show(); }
    };
    private StreamService.Remote remote;
    private boolean bound;
    private ScreenFinder finder;
    /** The screens the next stream starts on, and the names they had when they were chosen. */
    private final Set<String> selected = new LinkedHashSet<>();
    private final Map<String, String> selectedNames = new LinkedHashMap<>();
    private Uri video, videoFolder;
    String videoName = "";   // the debug fixture names its packaged video, which has none
    private long videoSize;
    /** The chosen video's codecs, read when it is chosen; unknown until then, or when they cannot be read. */
    private VideoCodecs codecs = VideoCodecs.UNKNOWN;
    private int codecsRevision;
    private int inputError, selectionRevision;
    /** The folder list's words for the chosen MKV ("Dolby audio will be converted to stereo"), or null; and the plan they come from. */
    private String selectionAssessment;
    private MkvPlan selectionPlan;
    private boolean checkingSelection, replaceWhenChecked;
    private TextView title, target, fileName, fileMeta, status, cardHeader, prepareWords;
    private android.widget.ProgressBar prepareBar;
    private ActionButton choose, chooseAnother, start, destination, add, change;
    /** The chosen video and what acts on it live in one card, its screens in another; choosing a different video is a separate section below. */
    private LinearLayout nowCard, screensCard, screenRows;
    private final Map<String, ScreenRow> rows = new LinkedHashMap<>();
    private View hint;
    private LinearLayout resumeRow; private TextView resumeWords; private Button resumeToggle; private StreamResume resume; private boolean fromStart;
    private LinearLayout vtr; private ScrubberView scrubber; private TextView elapsed, remaining;
    private ImageButton keyStop, keyBack, keyPlay, keyForward;
    private boolean scrubbing;
    private int seenArrivals, seenFailures;
    private long failedUntil;
    private Chooser chooser;
    private GoToSheet goTo;
    /** A TV whose code was scanned while a stream runs and that the user wants in it, until its approval has been checked. */
    private String joining = "";
    private LinearLayout removedBar; private TextView removedWords;
    private final Runnable hideRemoved = () -> show(removedBar, false);
    private static final long PUT_BACK_MS = 10_000;

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        // A scan from this app pairs the phone with that TV: a Keystore key per TV, usable only while the phone is unlocked
        // (docs/plans/2026-12-19-prefer-homeboard-pairing.md). Paired TVs are renewed with no scan; the others are listed as expired.
        APPROVALS.pairWith(PairingKeys.keystore(this, true), Build.MODEL);
        APPROVALS.listen(approvalsChanged);
        APPROVALS.remember(ScreenApprovals.saved(this));
        finder = new ScreenFinder(this, APPROVALS, this::show);
        StreamState now = StreamService.state();
        seenArrivals = now.seekArrivals; seenFailures = now.seekFailures;
        if (saved != null) {
            ArrayList<String> ids = saved.getStringArrayList("selected"), names = saved.getStringArrayList("selectedNames");
            if (ids != null && names != null) for (int i = 0; i < ids.size(); i++) select(ids.get(i), names.get(i));
            videoFolder = saved.getParcelable("videoFolder");
            Uri previous = saved.getParcelable("selectedVideo"); if (previous != null) setVideo(previous);
        }
        readLink(getIntent());
        build();
        Uri shared = sharedVideo(getIntent());
        if (shared != null) setVideo(shared);
        fromStart = saved != null && video != null && video.equals(saved.getParcelable("selectedVideo")) && saved.getBoolean("fromStart");
        checkSelection();
    }

    private void build() {
        int pad = dp(20);
        LinearLayout column = new LinearLayout(this); column.setOrientation(LinearLayout.VERTICAL); column.setPadding(pad, dp(10), pad, dp(12));
        title = line(getString(R.string.hb_stream_title), 22, true);
        target = text("", 15, false); target.setTextColor(MUTED);
        destination = new ActionButton(R.drawable.ic_stream_cast, false); destination.setOnClickListener(v -> chooseScreens(Choosing.START));
        choose = new ActionButton(R.drawable.ic_stream_choose, false); choose.setLabel(getString(R.string.hb_stream_choose)); choose.setOnClickListener(v -> pick());
        chooseAnother = new ActionButton(R.drawable.ic_stream_choose, false); chooseAnother.setLabel(getString(R.string.hb_stream_choose_another)); chooseAnother.setOnClickListener(v -> pick());   // works while streaming: the new video replaces the old
        fileName = line("", 18, true); fileName.setMaxLines(2); fileName.setEllipsize(TextUtils.TruncateAt.MIDDLE);   // a long name keeps its start and its extension
        fileMeta = line("", 14, false); fileMeta.setTextColor(MUTED);
        prepareBar = new android.widget.ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal); prepareBar.setMax(100);   // a long film's conversion takes minutes: it shows it moving
        prepareBar.setProgressTintList(android.content.res.ColorStateList.valueOf(PREPARING)); prepareBar.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(LINE));
        prepareWords = line("", 14, false); prepareWords.setTextColor(MUTED);
        resume = new StreamResume(this);
        resumeRow = new LinearLayout(this); resumeRow.setGravity(Gravity.CENTER_VERTICAL);   // a video that stopped part-way: where it picks up, and the way to start over
        resumeWords = line("", 14, false); resumeWords.setTextColor(ACCENT);
        resumeToggle = small(v -> { fromStart = !fromStart; show(); });
        resumeRow.addView(resumeWords, new LinearLayout.LayoutParams(0, -2, 1)); resumeRow.addView(resumeToggle);
        buildVtr();
        start = new ActionButton(R.drawable.ic_stream_cast, true); start.setOnClickListener(v -> begin());
        status = text("", 15, false);
        hint = note(line(getString(R.string.hb_stream_keep), 14, false));
        cardHeader = heading("");
        nowCard = card();
        nowCard.setClipChildren(false);   // the scrubber's time bubble rises over the line above it
        for (View v : new View[]{cardHeader, fileName, fileMeta, prepareBar, prepareWords, resumeRow, vtr, start}) nowCard.addView(v, spaced(v == start ? 12 : v == resumeRow || v == prepareBar ? 4 : 0));
        screensCard = card();
        screenRows = new LinearLayout(this); screenRows.setOrientation(LinearLayout.VERTICAL);
        add = new ActionButton(R.drawable.ic_stream_add, false); add.setLabel(getString(R.string.hb_stream_add)); add.setOnClickListener(v -> chooseScreens(Choosing.ADD));
        change = new ActionButton(R.drawable.ic_stream_change, false); change.setLabel(getString(R.string.hb_stream_change)); change.setOnClickListener(v -> chooseScreens(Choosing.CHANGE));
        for (View v : new View[]{heading(getString(R.string.hb_stream_screens)), screenRows, add, change}) screensCard.addView(v, spaced(v == add || v == change ? 8 : 0));   // one above the other: side by side, "Change screen" broke over two lines
        for (View v : new View[]{title, target, destination, choose, nowCard, screensCard, status, chooseAnother, hint}) {   // what is used most comes first: the note is read once
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.topMargin = dp(v == choose || v == nowCard || v == screensCard || v == chooseAnother || v == hint ? 8 : 0);
            column.addView(v, lp);
        }
        ScrollView scroll = new ScrollView(this); scroll.setBackgroundColor(0xFF101A23); scroll.setFillViewport(true); scroll.addView(column);
        removedBar = new LinearLayout(this); removedBar.setGravity(Gravity.CENTER_VERTICAL); removedBar.setPadding(dp(16), dp(4), dp(8), dp(4)); removedBar.setVisibility(View.GONE); removedBar.setElevation(dp(6));
        GradientDrawable light = new GradientDrawable(); light.setCornerRadius(dp(14)); light.setColor(0xFFE8F0F2); removedBar.setBackground(light);
        removedWords = text("", 15, false); removedWords.setTextColor(0xFF101A23); removedWords.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        Button back = small(v -> putBack()); back.setText(R.string.hb_stream_put_back); back.setTextColor(0xFF0A6B4D); back.setTextSize(15); back.setTypeface(Typeface.DEFAULT_BOLD); back.setBackgroundColor(Color.TRANSPARENT);
        removedBar.addView(removedWords, new LinearLayout.LayoutParams(0, -2, 1)); removedBar.addView(back);
        FrameLayout page = new FrameLayout(this); page.addView(scroll);
        FrameLayout.LayoutParams foot = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM); foot.setMargins(dp(16), 0, dp(16), dp(24)); page.addView(removedBar, foot);
        setContentView(page);
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent); setIntent(intent); readLink(intent);
        Uri shared = sharedVideo(intent); if (shared != null) selectVideo(shared); else show();
    }

    static Uri sharedVideo(Intent intent) {
        if (intent == null || !Intent.ACTION_SEND.equals(intent.getAction())) return null;
        Uri shared = intent.getParcelableExtra(Intent.EXTRA_STREAM);
        return shared != null ? shared : intent.getData();
    }
    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putStringArrayList("selected", new ArrayList<>(selected)); out.putStringArrayList("selectedNames", new ArrayList<>(selectedNames.values()));
        out.putParcelable("selectedVideo", video); out.putBoolean("fromStart", fromStart); out.putParcelable("videoFolder", videoFolder);
    }
    @Override protected void onStart() { super.onStart(); finder.start(); bound = bindService(new Intent(this, StreamService.class), connection, Context.BIND_AUTO_CREATE); }
    @Override protected void onResume() { super.onResume(); handler.post(refresh); }
    @Override protected void onPause() { handler.removeCallbacks(refresh); super.onPause(); }
    @Override protected void onStop() {
        finder.stop();
        if (bound) { unbindService(connection); bound = false; remote = null; }
        super.onStop();
    }
    @Override protected void onDestroy() { handler.removeCallbacks(checkGuard); APPROVALS.listen(null); selectionRevision++; if (chooser != null) chooser.dialog.dismiss(); if (goTo != null) goTo.dialog.dismiss(); super.onDestroy(); }

    /** {@code homeboard://stream?tv=http://IP:PORT&token=...&name=Bedroom TV&tvId=...}, sent by the paired page to this app only. */
    private void readLink(Intent intent) {
        Uri data = intent == null ? null : intent.getData();
        if (data == null || !"homeboard".equals(data.getScheme())) return;
        intent.setData(null);   // the credential stays in memory, not in the activity's retained intent
        if ("edit".equals(data.getHost())) {   // the editor page's Reconnect: renew and reopen it, with no scan (part 4)
            String tv = data.getQueryParameter("tvId");
            for (ScreenApprovals.Screen screen : APPROVALS.screens()) if (screen.id.equals(tv) && screen.paired) { editDashboard(screen.id, screen.name); return; }
            toast(getString(R.string.hb_stream_edit_unavailable, getString(R.string.hb_stream_this_tv)));
            return;
        }
        String n = data.getQueryParameter("name"), id = data.getQueryParameter("tvId");
        String name = n == null || n.isBlank() ? "TV" : n.length() > 60 ? n.substring(0, 60) : n;
        try { APPROVALS.offer(id, name, data.getQueryParameter("tv"), data.getQueryParameter("token")); }
        catch (IllegalArgumentException | IllegalStateException | NullPointerException invalid) { return; }   // an unverified link is not a screen approval
        linked(ScreenFinder.HOMEBOARD + id, name);
    }

    /** The paired page sent this TV. Before a stream it is where the next one plays. */
    private void linked(String id, String name) {
        StreamState now = StreamService.state();
        if (now.running()) {
            for (StreamScreens.Status s : now.screens) if (s.id.equals(id) && !s.state.over()) return;   // it plays this video already
            new AlertDialog.Builder(this).setMessage(getString(R.string.hb_stream_add_scanned, name)).setNegativeButton(R.string.hb_stream_not_now, null)
                .setPositiveButton(R.string.hb_stream_add_confirm, (d, w) -> { joining = id; show(); }).show();
            return;
        }
        selected.clear(); selectedNames.clear(); select(id, name);
    }

    private void select(String id, String name) { selected.add(id); selectedNames.put(id, name); }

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
            FolderVideoBrowser.show(this, videoFolder, castInvolved(), new FolderVideoBrowser.Actions() {
                @Override public void selected(Uri uri) { selectVideo(uri); }
                @Override public void chooseFolder() { pickFolder(); }
                @Override public void chooseFile() { pickFile(); }
            });
        } catch (IllegalArgumentException | SecurityException unavailable) {
            videoFolder = null; inputError = R.string.hb_folder_unavailable; show(); pickFile();
        }
    }

    /** Whether the video has to play on a Cast screen, which takes fewer kinds of file. */
    private boolean castInvolved() {
        StreamState now = StreamService.state();
        if (now.running()) { for (StreamScreens.Status s : now.screens) if (!s.state.over() && s.id.startsWith(ScreenFinder.CAST)) return true; return false; }
        for (String id : selected) if (id.startsWith(ScreenFinder.CAST)) return true;
        return checkGuardPassed && checkingChosen();   // no answer came, so that TV plays through its Cast screen
    }

    private void selectVideo(Uri chosen) {
        boolean replace = StreamService.state().running(); setVideo(chosen); checkSelection();
        if (replace) { if (checkingSelection) replaceWhenChecked = true; else begin(); }
        show();
    }

    /**
     * The folder list, the file picker and Share all get the same advisory check. An MKV's plan is read whatever screens are chosen, so that a
     * Cast screen that cannot have it says why in the list of screens (docs/plans/2026-12-19-mkv-dolby-audio.md).
     */
    private void checkSelection() {
        int revision = ++selectionRevision; selectionAssessment = null; selectionPlan = null; checkingSelection = false; replaceWhenChecked = false;
        if (video == null || !CastPlaybackRules.mkv(videoName)) return;
        Uri checked = video; checkingSelection = true; selectionAssessment = getString(R.string.hb_folder_checking);
        android.content.Context app = getApplicationContext();
        new Thread(() -> {
            MkvPlan plan = null; String words;
            try { plan = MkvPreparation.plan(app, checked); words = plan.label(app); }
            catch (Exception unavailable) { words = app.getString(R.string.hb_folder_unknown); }
            final MkvPlan found = plan; final String assessment = words;
            handler.post(() -> {
                if (revision != selectionRevision || isFinishing() || isDestroyed()) return;
                checkingSelection = false; selectionAssessment = assessment; selectionPlan = found;
                if (replaceWhenChecked) { replaceWhenChecked = false; if (StreamService.state().running()) begin(); }
                show();
            });
        }, "selected-video-check").start();
    }

    /** The chosen MKV cannot be prepared for Cast screens, and one is involved. */
    private boolean refusedForCast() { return selectionPlan != null && selectionPlan.refused() && castInvolved(); }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        if (result != RESULT_OK || data == null || data.getData() == null) return;
        if (request == PICK_FOLDER) { videoFolder = data.getData(); browseFolder(); }
        else if (request == PICK) selectVideo(data.getData());
    }

    private void setVideo(Uri selected) {
        video = selected; videoName = "video"; videoSize = 0; inputError = 0; fromStart = false;
        try (Cursor c = getContentResolver().query(video, null, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                int n = c.getColumnIndex(OpenableColumns.DISPLAY_NAME), s = c.getColumnIndex(OpenableColumns.SIZE);
                if (n >= 0 && c.getString(n) != null) videoName = c.getString(n);
                if (s >= 0 && !c.isNull(s)) videoSize = c.getLong(s);
            }
        } catch (RuntimeException unavailable) { video = null; inputError = R.string.hb_stream_file_unavailable; }
        readCodecs();
    }

    /** Reads the chosen video's codecs off the main thread, so the screens that cannot decode them say so (docs/plans/2026-12-18-screens-that-cannot-play.md). */
    private void readCodecs() {
        int revision = ++codecsRevision; codecs = VideoCodecs.UNKNOWN;
        if (video == null) return;
        Uri reading = video; String name = videoName; android.content.Context app = getApplicationContext();
        new Thread(() -> {
            VideoCodecs read = VideoCodecs.read(app, reading, name);
            handler.post(() -> { if (revision != codecsRevision || isDestroyed()) return; codecs = read; show(); });
        }, "video-codecs").start();
    }

    /** What this screen certainly cannot play of the chosen video, or null. Only Cast screens are known; a Homeboard TV is unknown. */
    private ScreenCodecs.Cannot cannot(ScreenFinder.Found found) {
        if (!found.cast()) return null;
        if (selectionPlan != null && selectionPlan.refused()) return selectionPlan.cannot(this);   // an MKV that cannot be prepared reaches no Cast screen
        return ScreenCodecs.cast(finder.model(found.id), codecs);
    }

    /** "kitchen: Can't play H.265 video" for the first chosen screen that cannot play the video, before a stream starts; null otherwise. */
    private String chosenCannot() {
        for (ScreenFinder.Found found : finder.screens()) {
            if (!selected.contains(found.id)) continue;
            ScreenCodecs.Cannot no = cannot(found);
            if (no != null) return getString(R.string.hb_stream_named_reason, found.name, getString(no.words(), no.codec));
        }
        return null;
    }

    /** Starts the chosen video on the chosen screens or, while a stream runs, on the screens it has. */
    private void begin() {
        if (video == null || remote == null || checkingSelection || refusedForCast()) return;
        if (castInvolved() && !CastPlaybackRules.supported(videoName) && !CastPlaybackRules.mkv(videoName)) { inputError = R.string.hb_stream_compatible; show(); return; }
        selectionAssessment = null;
        boolean running = StreamService.state().running();
        try {
            if (!running) {
                if (selected.isEmpty()) return;
                if (chosenCannot() != null) { show(); return; }
                if (!checkGuardPassed && checkingChosen()) {   // wait for the check's answer, not for a time; the guard is for no answer at all
                    if (!waitingForCheck) { waitingForCheck = true; handler.postDelayed(checkGuard, CHECK_GUARD_MS); }
                    show(); return;
                }
                checkGuardPassed = false; waitingForCheck = false; handler.removeCallbacks(checkGuard);
                List<StreamSession.Target> targets = new ArrayList<>();
                for (String id : selected) targets.add(finder.target(id));
                remote.stage(targets);
            }
            if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED)
                requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, NOTIFICATIONS);   // the service runs without it, but its notification (and Stop) would be hidden
            startForegroundService(new Intent(this, StreamService.class).setAction(StreamService.ACTION_PLAY).setData(video)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).putExtra(StreamService.EXTRA_NAME, videoName)
                .putExtra(StreamService.EXTRA_SIZE, videoSize).putExtra(StreamService.EXTRA_FROM_START, fromStart && !running));
            fromStart = false;
        } catch (RuntimeException unavailable) {
            if (!running) remote.unstage();
            toast(R.string.hb_stream_could_not_start);
        }
        show();
    }

    void show() {
        if (target == null || isDestroyed()) return;
        StreamState now = StreamService.state();
        boolean running = now.running(), haveVideo = video != null || running;
        for (String id : new ArrayList<>(selected)) {   // the same screen may now be its Homeboard row, or its Cast row
            String same = finder.sameScreen(id);
            if (!same.equals(id) && !selected.contains(same)) { String name = selectedNames.remove(id); selected.remove(id); select(same, name); }
        }
        for (String id : new ArrayList<>(selected)) for (ScreenFinder.Found found : finder.screens()) if (found.id.equals(id)) selectedNames.put(id, found.name);
        if (waitingForCheck && !checkingChosen()) { waitingForCheck = false; handler.removeCallbacks(checkGuard); begin(); return; }
        target.setText(running ? "" : selected.isEmpty() ? getString(R.string.hb_stream_no_screen) : getString(R.string.hb_stream_ready, chosenNames()));
        show(target, target.length() > 0);
        show(destination, !running); destination.setLabel(getString(selected.isEmpty() ? R.string.hb_stream_destination : R.string.hb_stream_destinations));
        show(title, !running);   // the card says what is streaming
        show(choose, !haveVideo); show(nowCard, haveVideo); show(hint, haveVideo); show(chooseAnother, haveVideo);
        // What is shown comes from the service while it streams, so the page is right after it is left and reopened.
        String shownName = running ? now.name : videoName;
        long shownSize = running && now.size > 0 ? now.size : videoSize;
        StreamScreens.Status main = now.main();
        boolean preparing = running && !now.showing() && main != null && main.state == StreamScreens.State.PREPARING;
        StreamSource.Preparing progress = running ? now.preparing : null;   // also while a Homeboard TV already plays and a Cast screen waits
        show(prepareBar, progress != null); show(prepareWords, progress != null);
        if (progress != null) { prepareBar.setProgress(progress.percent); prepareWords.setText(StreamService.preparing(this, progress)); }
        cardHeader.setText(preparing ? R.string.hb_stream_preparing_title : running ? R.string.hb_stream_now_streaming : R.string.hb_stream_selected);
        fileName.setText(shownName);
        fileMeta.setText(!running && castInvolved() && CastPlaybackRules.mkv(shownName) ? getString(R.string.hb_stream_mkv_notice, size(shownSize))
            : running && now.sent > 0 ? getString(R.string.hb_stream_size_sent, size(shownSize), size(now.sent)) : size(shownSize));
        long stoppedAt = running || video == null ? 0 : resume.at(StreamResume.key(videoName, videoSize));
        show(resumeRow, stoppedAt > 0);
        resumeWords.setText(fromStart ? getString(R.string.hb_stream_from_start) : getString(R.string.hb_stream_resumes_at, clock(stoppedAt)));
        resumeToggle.setText(fromStart ? getString(R.string.hb_stream_resume_at, clock(stoppedAt)) : getString(R.string.hb_stream_start_over));
        start.setLabel(getString(R.string.hb_stream_start, chosenNames()));
        show(start, !running && !selected.isEmpty());
        start.setEnabled(remote != null && remote.canStart() && video != null && allReady() && !checkingSelection && !refusedForCast());
        showVtr(now); showScreens(now); keyOrder();
        status.setText(words(now, preparing)); show(status, status.length() > 0);
        if (chooser != null) chooser.update();
        if (!joining.isEmpty()) joinScanned(now);
    }

    /** Adds the TV that was scanned as soon as it has confirmed this phone; its row in the list says why when it does not. */
    private void joinScanned(StreamState now) {
        if (!now.running()) { joining = ""; return; }
        for (ScreenFinder.Found found : finder.screens()) if (found.id.equals(joining) && found.approval != ScreenApprovals.State.CHECKING) {
            String id = joining; joining = "";
            if (found.ready()) addScreen(id); else toast(approval(found.approval));
            return;
        }
    }

    /** Whether a chosen screen is a paired TV still being checked, which Play waits for. */
    private boolean checkingChosen() {
        for (ScreenFinder.Found found : finder.screens()) if (selected.contains(found.id) && found.checkingWithFallback()) return true;
        return false;
    }

    private String words(StreamState now, boolean preparing) {
        if (now.phase == StreamState.Phase.STOPPING) return getString(R.string.hb_stream_stopping);
        if (waitingForCheck) return getString(R.string.hb_stream_checking);
        if (preparing) return now.preparing != null ? "" : getString(R.string.hb_stream_preparing);   // the card shows how far it has got
        if (inputError != 0) return getString(inputError);
        if (selectionAssessment != null && (castInvolved() || selectionPlan != null && selectionPlan.refused())) return selectionAssessment;
        String cannot = now.running() ? null : chosenCannot();
        if (cannot != null) return cannot;
        if (now.phase == StreamState.Phase.ENDED) return getString(R.string.hb_stream_stopped);
        if (now.phase == StreamState.Phase.FAILED) return now.detail.isEmpty() ? getString(R.string.hb_stream_could_not_start) : now.detail;
        return "";
    }

    private String chosenNames() { return selected.size() == 1 ? selectedNames.get(selected.iterator().next()) : getString(R.string.hb_stream_count, selected.size()); }
    private boolean allReady() {
        Set<String> ready = new LinkedHashSet<>(), there = new LinkedHashSet<>();
        for (ScreenFinder.Found found : finder.screens()) { there.add(found.id); if (found.ready() && cannot(found) == null) ready.add(found.id); }
        for (String id : selected) if (!ready.contains(id) && (there.contains(id) || !finder.known(id))) return false;
        return !selected.isEmpty();
    }
    private static void show(View v, boolean visible) { v.setVisibility(visible ? View.VISIBLE : View.GONE); }

    // ---- the screens this video plays on -------------------------------------------------------------------

    private void showScreens(StreamState now) {
        show(screensCard, now.running());
        for (String id : new ArrayList<>(rows.keySet())) {
            boolean there = false;
            for (StreamScreens.Status s : now.screens) there |= s.id.equals(id);
            if (!there) screenRows.removeView(rows.remove(id));
        }
        if (!now.running()) return;
        boolean stopping = now.phase == StreamState.Phase.STOPPING;
        for (StreamScreens.Status s : now.screens) {
            ScreenRow row = rows.get(s.id);
            if (row == null) { row = new ScreenRow(s.id); rows.put(s.id, row); screenRows.addView(row); }
            row.update(s, now.screens.size() > 1, stopping);
        }
        add.setEnabled(!stopping && now.screens.size() < StreamScreens.MAX_SCREENS);
        show(change, now.screens.size() == 1); change.setEnabled(!stopping);
    }

    /**
     * The order a keyboard's Down and Up take through the page, with the transport's keys as one step. By position alone Down went past a screen's
     * slider or its Mute, and Left and Right on a slider turn it, so Mute could not be reached. Ids, because that is all a scrolling page asks
     * about. It follows the order of the layout, which is also what a screen reader reads. Made anew from what is shown now, whatever changed it:
     * a way that leads to a control that is hidden or disabled by then holds the focus where it is.
     */
    private void keyOrder() {
        List<View> all = new ArrayList<>(List.of(destination, choose, resumeToggle, start, keyPlay));
        for (ScreenRow row : rows.values()) all.addAll(List.of(row.retry, row.remove, row.loud, row.volume, row.mute));
        all.addAll(List.of(add, change, chooseAnother));
        List<View> transport = List.of(keyPlay, keyStop, keyBack, keyForward);
        for (List<View> some : List.of(all, transport)) for (View v : some) { v.setNextFocusUpId(View.NO_ID); v.setNextFocusDownId(View.NO_ID); }
        View last = null;
        for (View v : all) {
            if (v == keyPlay && !keyPlay.isEnabled()) v = keyStop;   // until a screen plays, Stop is the transport's only key
            if (!v.isEnabled() || !onPage(v)) continue;
            if (last != null) {
                for (View from : transport.contains(last) ? transport : List.of(last)) from.setNextFocusDownId(keyId(v));
                v.setNextFocusUpId(keyId(last));
            }
            last = v;
        }
    }
    /** Shown, with everything around it: a control keeps its own visibility when the card it is in is hidden. */
    private static boolean onPage(View v) {
        for (View at = v; at != null; at = at.getParent() instanceof View box ? box : null) if (at.getVisibility() != View.VISIBLE) return false;
        return true;
    }
    /** An id made for this page only, so nothing is saved under it. */
    private static int keyId(View v) {
        if (v.getId() == View.NO_ID) { v.setId(View.generateViewId()); v.setSaveEnabled(false); }
        return v.getId();
    }

    private final class ScreenRow extends LinearLayout {
        final String id; final TextView name, state, level; final SeekBar volume; final Button mute, remove, retry, loud; final LinearLayout sound;
        private boolean dragging; private StreamScreens.Status latest;
        ScreenRow(String id) {
            super(StreamActivity.this); this.id = id; setOrientation(VERTICAL); setPadding(0, 0, 0, dp(2));
            View line = new View(StreamActivity.this); line.setBackgroundColor(LINE); LayoutParams thin = new LayoutParams(-1, 1); thin.bottomMargin = dp(8); addView(line, thin);
            LinearLayout head = new LinearLayout(StreamActivity.this), words = new LinearLayout(StreamActivity.this); words.setOrientation(VERTICAL); head.setGravity(Gravity.CENTER_VERTICAL);
            name = text("", 16, true); state = text("", 14, false); name.setPadding(0, 0, 0, 0); state.setPadding(0, 0, 0, 0); words.addView(name); words.addView(state);
            retry = small(v -> tryAgain(false)); loud = small(v -> tryAgain(true)); loud.setText(R.string.hb_stream_with_sound); remove = small(v -> removeScreen(latest)); remove.setText(R.string.hb_stream_remove);
            head.addView(words, new LayoutParams(0, -2, 1)); head.addView(retry); head.addView(remove); addView(head);
            LayoutParams own = new LayoutParams(-2, -2); own.topMargin = dp(8); addView(loud, own);
            sound = new LinearLayout(StreamActivity.this); sound.setGravity(Gravity.CENTER_VERTICAL);
            volume = new SeekBar(StreamActivity.this); volume.setMax(100); level = text("", 13, false); level.setTextColor(MUTED); level.setGravity(Gravity.END);
            mute = small(v -> setVolume(latest.volumeMuted ? "unmute" : "mute", 0)); mute.setCompoundDrawablePadding(dp(6));
            sound.addView(volume, new LayoutParams(0, dp(48), 1)); sound.addView(level, new LayoutParams(dp(44), -2)); sound.addView(mute); addView(sound, new LayoutParams(-1, -2));
            volume.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override public void onProgressChanged(SeekBar bar, int value, boolean fromUser) { if (fromUser && !dragging) setVolume("set", value); else if (fromUser) level.setText(value + "%"); }
                @Override public void onStartTrackingTouch(SeekBar bar) { dragging = true; }
                @Override public void onStopTrackingTouch(SeekBar bar) { dragging = false; setVolume("set", bar.getProgress()); }
            });
        }
        void update(StreamScreens.Status s, boolean removable, boolean stopping) {
            latest = s; name.setText(s.name); state.setText(words(s));
            state.setTextColor(s.volumeFailed || s.state == StreamScreens.State.NOT_ANSWERING || s.state.over() && s.state != StreamScreens.State.ENDED ? TROUBLE : s.state.ready() ? ACCENT : MUTED);
            boolean again = s.state.over() && s.state != StreamScreens.State.ENDED, busy = s.state == StreamScreens.State.BUSY;
            show(retry, again); retry.setEnabled(!stopping);
            retry.setText(busy ? R.string.hb_stream_replace : R.string.hb_stream_retry);
            retry.setContentDescription(getString(busy ? R.string.hb_stream_replace_named : R.string.hb_stream_retry_named, s.name));
            show(loud, s.state == StreamScreens.State.CANNOT_MUTE); loud.setEnabled(!stopping);
            show(remove, removable); remove.setEnabled(!stopping); remove.setContentDescription(getString(R.string.hb_stream_remove_named, s.name));
            show(sound, s.volumeAvailable && !stopping);
            if (!s.volumeAvailable) return;
            int shown = s.volumePending && "set".equals(s.volumeAction) ? s.volumeTarget : s.volumeLevel;
            volume.setContentDescription(getString(R.string.hb_stream_volume, s.name));
            if (!dragging) { volume.setProgress(shown); level.setText(shown + "%"); }
            mute.setText(s.volumeMuted ? R.string.hb_stream_unmute : R.string.hb_stream_mute);
            mute.setTextColor(s.volumeMuted ? ACCENT : TEXT);
            mute.setContentDescription(getString(s.volumeMuted ? R.string.hb_stream_unmute_named : R.string.hb_stream_mute_named, s.name));
            mute.setCompoundDrawablesRelativeWithIntrinsicBounds(s.volumeMuted ? R.drawable.ic_stream_volume_off : R.drawable.ic_stream_volume_on, 0, 0, 0);
        }
        private void setVolume(String action, int level) {
            try { if (remote != null) remote.volume(id, action, level); } catch (RuntimeException gone) { toast(R.string.hb_stream_volume_failed); }
            show();
        }
        /** A Homeboard TV may have a newer approval than the one this stream used; a Cast screen needs none. */
        private void tryAgain(boolean withSound) {
            if (remote == null) return;
            boolean replace = latest.state == StreamScreens.State.BUSY;
            try {
                StreamSession.Target fresh = null;
                try { fresh = finder.target(id); } catch (RuntimeException notFoundNow) { /* try it as it was */ }
                if (fresh == null) remote.retry(id, replace, withSound); else remote.retry(replace ? fresh.replacing() : fresh, withSound);
            } catch (RuntimeException gone) { toast(R.string.hb_stream_could_not_start); }
            show();
        }
    }

    private void removeScreen(StreamScreens.Status s) {
        if (remote == null || s == null) return;
        try {
            remote.remove(s.id);
            if (s.state.over()) { show(); return; }   // nothing was playing there, so there is nothing to put back
            removedWords.setText(getString(R.string.hb_stream_removed, s.name)); show(removedBar, true);
            handler.removeCallbacks(hideRemoved); handler.postDelayed(hideRemoved, PUT_BACK_MS);
        } catch (RuntimeException over) { /* the stream just ended */ }
        show();
    }
    private void putBack() {
        handler.removeCallbacks(hideRemoved); hideRemoved.run();
        try { if (remote != null) remote.putBack(); } catch (RuntimeException over) { /* the stream just ended */ }
        show();
    }

    private String words(StreamScreens.Status s) {
        if (s.state == StreamScreens.State.FAILED && !s.detail.isEmpty()) return s.detail;
        int word;
        switch (s.state) {
            case PREPARING: {
                StreamSource.Preparing progress = StreamService.state().preparing;   // "Preparing video · 37 %"
                if (progress != null) return getString(R.string.hb_stream_preparing_title) + " · " + getString(R.string.hb_stream_percent, progress.percent);
                word = R.string.hb_stream_preparing_title; break;
            }
            case CONNECTING: word = R.string.hb_stream_starting; break;
            case BUFFERING: word = R.string.hb_stream_buffering; break;
            case PLAYING: word = R.string.hb_stream_playing; break;
            case PAUSED: word = R.string.hb_stream_paused; break;
            case NOT_ANSWERING: word = R.string.hb_stream_not_answering; break;
            case ENDED: word = R.string.hb_stream_ended; break;
            case BUSY: word = R.string.hb_stream_busy; break;
            case APPROVAL_EXPIRED: word = R.string.hb_stream_approval_expired; break;
            case IDENTITY_CHANGED: word = R.string.hb_stream_identity_changed; break;
            case TAKEN_OVER: word = R.string.hb_stream_taken_over; break;
            case CANNOT_MUTE: word = R.string.hb_stream_cannot_mute; break;
            default: word = R.string.hb_stream_could_not_play;
        }
        String said = getString(word);
        if (s.volumeFailed) return said + " · " + getString(R.string.hb_stream_volume_failed);
        return s.volumeAvailable && s.volumeMuted ? said + " · " + getString(R.string.hb_stream_muted) : said;
    }

    // ---- choosing screens ----------------------------------------------------------------------------------

    /** What the list of screens is for. A change takes one screen; the others take as many as are ticked. */
    private enum Choosing { START, ADD, CHANGE }
    private void chooseScreens(Choosing what) { if (chooser == null && !isFinishing()) chooser = new Chooser(what); }

    /**
     * The list of screens, to start on, to add or to change to. It keeps itself up to date while screens come and go. A Cast screen that the
     * search loses keeps its row, with its tick, its place and the focus, and says it is not answering: the search loses them all for a moment
     * when it starts over, and rows that went and came back lost the tick and changed places under a finger
     * (docs/plans/2026-12-19-stream-volume-checks.md).
     */
    private final class Chooser {
        final Choosing what; final AlertDialog dialog; final LinearLayout list = new LinearLayout(StreamActivity.this);
        private final List<Choice> rows = new ArrayList<>();
        /** Chosen before the list was opened, and not found since. */
        private final Set<String> before = new LinkedHashSet<>();
        private final TextView none = text("", 15, false);
        Chooser(Choosing what) {
            this.what = what; if (what == Choosing.START) before.addAll(selected);
            LinearLayout body = new LinearLayout(StreamActivity.this); body.setOrientation(LinearLayout.VERTICAL); body.setPadding(dp(24), dp(8), dp(24), 0);
            list.setOrientation(LinearLayout.VERTICAL); none.setText(R.string.hb_stream_searching); none.setTextColor(MUTED);
            TextView scan = text(getString(R.string.hb_stream_scan), 14, false); scan.setTextColor(MUTED);
            if (what != Choosing.START) {
                StreamScreens.Status main = StreamService.state().main();
                TextView how = text(getString(what == Choosing.ADD ? R.string.hb_stream_add_how : R.string.hb_stream_change_how, main == null ? "" : main.name), 14, false); how.setTextColor(MUTED); body.addView(how);
            }
            body.addView(list); body.addView(none); body.addView(scan);
            ScrollView scroll = new ScrollView(StreamActivity.this); scroll.addView(body);
            dialog = new AlertDialog.Builder(StreamActivity.this, android.R.style.Theme_DeviceDefault_Dialog_Alert).setTitle(what == Choosing.ADD ? R.string.hb_stream_add : what == Choosing.CHANGE ? R.string.hb_stream_change : R.string.hb_stream_destination).setView(scroll)
                .setNegativeButton(android.R.string.cancel, null).setPositiveButton(what == Choosing.ADD ? R.string.hb_stream_add_confirm : what == Choosing.CHANGE ? R.string.hb_stream_change_confirm : R.string.hb_stream_use, (d, w) -> done()).create();
            dialog.setOnDismissListener(d -> chooser = null);
            dialog.show(); update();
        }
        void update() {
            Set<String> playing = new LinkedHashSet<>(), there = new LinkedHashSet<>();
            if (what != Choosing.START) for (StreamScreens.Status s : StreamService.state().screens) playing.add(s.id);
            List<ScreenFinder.Found> screens = finder.screens();
            for (ScreenFinder.Found found : screens) there.add(found.id);
            for (Choice row : rows) row.there = false;
            for (ScreenFinder.Found found : screens) {
                Choice row = row(found, there);
                if (row == null) { row = new Choice(before.remove(found.id)); rows.add(row); list.addView(row.line); }
                row.show(found, playing.contains(found.id));
            }
            for (Choice row : new ArrayList<>(rows)) if (!row.there) {
                if (row.found.cast()) row.lost(playing.contains(row.found.id));
                else { rows.remove(row); list.removeView(row.line); }   // a Homeboard TV is here until it is forgotten
            }
            show(none, rows.isEmpty()); buttons();
        }
        /** This screen's row, which may have stood for the same TV under its other id: its Homeboard one, or its Cast one. */
        private Choice row(ScreenFinder.Found found, Set<String> there) {
            for (Choice row : rows) if (row.found.id.equals(found.id)) return row;
            if (found.tvId != null) for (Choice row : rows) if (found.tvId.equals(row.found.tvId) && !row.there && !there.contains(row.found.id)) return row;
            return null;
        }
        /** What is ticked and there now. */
        private List<ScreenFinder.Found> ticked() { List<ScreenFinder.Found> all = new ArrayList<>(); for (Choice row : rows) if (row.there && row.box.isChecked()) all.add(row.found); return all; }
        private void buttons() { Button done = dialog.getButton(AlertDialog.BUTTON_POSITIVE); if (done != null) done.setEnabled(!ticked().isEmpty()); }
        private void done() {
            List<ScreenFinder.Found> ticked = ticked(); if (ticked.isEmpty()) return;
            if (what == Choosing.ADD) { for (ScreenFinder.Found found : ticked) addScreen(found.id); return; }
            if (what == Choosing.CHANGE) { changeTo(ticked.get(0).id); return; }
            selected.clear(); selectedNames.clear(); for (ScreenFinder.Found found : ticked) select(found.id, found.name);
            inputError = 0; checkSelection(); StreamActivity.this.show();
        }

        /** One screen's row: its tick box and, for a paired TV, ⋮ with Edit this TV's dashboard and Forget this TV. */
        private final class Choice {
            final CheckBox box = new CheckBox(StreamActivity.this); final LinearLayout line = new LinearLayout(StreamActivity.this); final TextView more = text("⋮", 22, true);
            ScreenFinder.Found found; boolean there;
            Choice(boolean checked) {
                box.setMinHeight(dp(56)); box.setTextSize(16); box.setTextColor(TEXT); box.setChecked(checked);
                box.setOnCheckedChangeListener((b, on) -> {
                    if (on && what == Choosing.CHANGE) for (Choice other : rows) if (other != this) other.box.setChecked(false);
                    buttons();
                });
                line.setGravity(Gravity.CENTER_VERTICAL); line.addView(box, new LinearLayout.LayoutParams(0, -2, 1));
                more.setTextColor(MUTED); more.setGravity(Gravity.CENTER); more.setMinWidth(dp(40)); more.setMinHeight(dp(48));
                line.addView(more, new LinearLayout.LayoutParams(dp(40), dp(48)));
            }
            void show(ScreenFinder.Found now, boolean here) {
                found = now; there = true;
                boolean paired = found.paired && found.tvId != null;
                StreamActivity.show(more, paired);
                if (paired) {
                    String tvId = found.tvId, tvName = found.name;
                    more.setContentDescription(getString(R.string.hb_stream_tv_menu, tvName));
                    more.setOnClickListener(v -> tvMenu(v, tvId, tvName));
                }
                ScreenCodecs.Cannot no = here ? null : cannot(found);   // says why, and is not offered (docs/plans/2026-12-18-screens-that-cannot-play.md)
                if (no != null && box.isChecked()) box.setChecked(false);
                words(here ? getString(R.string.hb_stream_already_here) : no != null ? getString(no.words(), no.codec) : detail(StreamActivity.this, found), no != null);
                box.setEnabled(!here && no == null && (found.ready() || box.isChecked()));
            }
            /** The search does not find it now. Its tick stays for when it is back, and counts only then. */
            void lost(boolean here) { if (!here) words(getString(R.string.hb_stream_cast_reason, getString(R.string.hb_stream_not_answering)), false); }
            private void words(String second, boolean trouble) {
                SpannableString words = new SpannableString(found.name + "\n" + second);
                if (trouble) words.setSpan(new ForegroundColorSpan(TROUBLE), found.name.length() + 1, words.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                box.setText(words);
            }
        }
    }

    private void addScreen(String id) {
        if (remote == null) return;
        try { remote.join(finder.target(id)); }
        catch (RuntimeException gone) { toast(R.string.hb_stream_could_not_start); }
        show();
    }

    private void changeTo(String id) {
        StreamScreens.Status from = StreamService.state().main();
        if (remote == null || from == null) return;
        try { remote.change(from.id, finder.target(id)); } catch (RuntimeException gone) { toast(R.string.hb_stream_could_not_start); }
        show();
    }

    /**
     * A row's second line. "Cast · Available", with the Cast screen's own name after it when the row is named after a Homeboard TV at its address; or, where a known
     * Homeboard TV is at its address, why it plays through Cast (docs/plans/2026-12-19-prefer-homeboard-pairing.md, part 5).
     */
    static String detail(Context c, ScreenFinder.Found found) {
        if (!found.cast()) return c.getString(approval(found.approval));
        switch (found.why) {
            case NOT_OPEN: return c.getString(R.string.hb_stream_cast_not_open);
            case REMOVED: return c.getString(R.string.hb_stream_cast_removed);
            case SCAN: return c.getString(R.string.hb_stream_cast_scan);
            case IDENTITY_CHANGED: return c.getString(R.string.hb_stream_cast_reason, c.getString(R.string.hb_stream_identity_changed));
            default: return found.castName == null ? c.getString(R.string.hb_stream_cast_available) : c.getString(R.string.hb_stream_cast_available_as, found.castName);
        }
    }

    private static int approval(ScreenApprovals.State state) {
        switch (state) {
            case READY: return R.string.hb_stream_approved;
            case CHECKING: return R.string.hb_stream_checking;
            case EXPIRED: return R.string.hb_stream_approval_expired;
            case IDENTITY_CHANGED: return R.string.hb_stream_identity_changed;
            case REMOVED: return R.string.hb_stream_removed_on_tv;
            default: return R.string.hb_stream_not_open;
        }
    }

    /** ⋮ on a paired TV's row. */
    private void tvMenu(View anchor, String tvId, String name) {
        android.widget.PopupMenu menu = new android.widget.PopupMenu(this, anchor);
        menu.getMenu().add(0, 1, 0, R.string.hb_stream_edit_dashboard);
        menu.getMenu().add(0, 2, 1, R.string.hb_stream_forget);
        menu.setOnMenuItemClickListener(item -> { if (item.getItemId() == 1) editDashboard(tvId, name); else forget(tvId, name); return true; });
        menu.show();
    }

    /**
     * Opens the TV's dashboard editor in the browser with a session renewed for it, so there is no scan (part 4). The session travels in the
     * URL's fragment, which the page reads, clears and keeps in memory; it never reaches a server log or the browser's history.
     */
    private void editDashboard(String tvId, String name) {
        new Thread(() -> {
            String link = APPROVALS.editorLink(tvId, 10_000);
            handler.post(() -> {
                if (isDestroyed()) return;
                if (link == null) { toast(getString(R.string.hb_stream_edit_unavailable, name)); return; }
                try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(link)).addCategory(Intent.CATEGORY_BROWSABLE)); }
                catch (android.content.ActivityNotFoundException noBrowser) { toast(getString(R.string.hb_stream_edit_unavailable, name)); }
            });
        }, "editor-link").start();
    }

    /** Forget this TV: its key and record go here, and the TV is told when it can be reached (part 3). */
    private void forget(String tvId, String name) {
        new AlertDialog.Builder(this).setTitle(getString(R.string.hb_stream_forget_title, name)).setMessage(getString(R.string.hb_stream_forget_message, name))
            .setNegativeButton(android.R.string.cancel, null).setPositiveButton(R.string.hb_stream_forget, (d, w) -> {
                APPROVALS.remove(tvId);
                String id = ScreenFinder.HOMEBOARD + tvId; selected.remove(id); selectedNames.remove(id);
                show();
            }).show();
    }

    // ---- the transport -------------------------------------------------------------------------------------

    /** The scrubber's strip is as tall as a finger needs. Its time bubble is drawn above the strip, over the file's size, only while a finger drags. */
    static final int SCRUBBER_DP = 48;

    private void buildVtr() {
        vtr = new LinearLayout(this); vtr.setOrientation(LinearLayout.VERTICAL);
        scrubber = new ScrubberView(this); scrubber.setContentDescription(getString(R.string.hb_stream_scrubber));
        elapsed = line("", 13, false); remaining = line("", 13, false); remaining.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        // The time under the scrubber opens Go to a time. It is dotted-underlined, as in the mockup, and its touch area is a finger's 48 dp: the
        // row is 48 dp tall but rises 12 dp into the scrubber's strip, below its track, so the page grows by 12 dp and not 24.
        elapsed.setGravity(Gravity.CENTER_VERTICAL); elapsed.setPadding(0, 0, dp(24), 0); elapsed.setMinWidth(dp(72));
        elapsed.setPaintFlags(elapsed.getPaintFlags() | android.graphics.Paint.UNDERLINE_TEXT_FLAG);
        elapsed.setOnClickListener(v -> goToTime());
        LinearLayout times = new LinearLayout(this);
        times.addView(elapsed, new LinearLayout.LayoutParams(-2, -1)); times.addView(remaining, new LinearLayout.LayoutParams(0, -1, 1));
        LinearLayout keys = new LinearLayout(this); keys.setGravity(Gravity.CENTER_VERTICAL);
        keyStop = vtrKey(R.drawable.ic_vtr_stop, R.string.hb_stream_stop, 48, TEXT, DISC);   // a plain square: a red one reads as record on a VTR (Will, 2026-12-13)
        keyBack = vtrKey(R.drawable.ic_vtr_back, R.string.hb_stream_vtr_back, 52, TEXT, DISC);
        keyPlay = vtrKey(R.drawable.ic_vtr_play, R.string.hb_stream_vtr_play, 64, ACCENT_DARK, ACCENT);
        keyForward = vtrKey(R.drawable.ic_vtr_forward, R.string.hb_stream_vtr_forward, 52, TEXT, DISC);
        View apart = new View(this); apart.setBackgroundColor(LINE); apart.setLayoutParams(new LinearLayout.LayoutParams(1, dp(40)));   // Stop sits apart from the playback keys
        for (View v : new View[]{keyStop, spacer(), apart, spacer(), keyBack, spacer(), keyPlay, spacer(), keyForward}) keys.addView(v);
        keyStop.setOnClickListener(v -> { if (remote != null) remote.stop(); show(); });   // closes the video on its screens too
        keyBack.setOnClickListener(v -> { if (remote != null && StreamService.state().running()) remote.skip(StreamService.BACK_MS); jumped(); });
        keyForward.setOnClickListener(v -> { if (remote != null && StreamService.state().running()) remote.skip(StreamService.FORWARD_MS); jumped(); });
        keyPlay.setOnClickListener(v -> control(StreamService.state().playing() ? "pause" : "play", 0));
        scrubber.listener = new ScrubberView.Listener() {
            @Override public void onScrub(long ms) {
                scrubbing = true;
                elapsed.setText(clock(ms)); remaining.setText("\u2212" + clock(Math.max(0, StreamService.state().lengthMs - ms)));   // the target's time shows while dragging
            }
            @Override public void onSeek(long ms) { scrubbing = false; control("seek", ms); }
            @Override public void onCancel() { scrubbing = false; }
        };
        vtr.setClipChildren(false);
        vtr.addView(scrubber, new LinearLayout.LayoutParams(-1, dp(SCRUBBER_DP))); LinearLayout.LayoutParams timesLp = new LinearLayout.LayoutParams(-1, dp(48)); timesLp.topMargin = -dp(12); vtr.addView(times, timesLp); vtr.addView(keys, spaced(4));
        vtr.setVisibility(View.GONE);
    }

    private void control(String action, long positionMs) {
        try { if (remote != null) remote.control(action, positionMs); } catch (RuntimeException over) { /* the stream just ended */ }
        jumped();
    }
    /** A jump or a key was just sent: draw its target now and refresh quickly, not at the next slow tick. */
    private void jumped() { handler.removeCallbacks(refresh); handler.post(refresh); }

    /** The keys are live while a screen shows the stream; before that, or after it is closed there, they are dimmed and do nothing. Stop always works. */
    private void showVtr(StreamState now) {
        show(vtr, now.running());
        if (goTo != null) { if (now.running()) goTo.update(); else goTo.dialog.dismiss(); }
        if (!now.running()) return;
        boolean live = now.seekable() && now.phase != StreamState.Phase.STOPPING;
        for (View k : new View[]{keyBack, keyPlay, keyForward}) { k.setEnabled(live); k.setAlpha(live ? 1f : 0.4f); }
        keyStop.setEnabled(now.phase != StreamState.Phase.STOPPING);
        boolean playing = now.playing();
        keyPlay.setImageResource(playing ? R.drawable.ic_vtr_pause : R.drawable.ic_vtr_play);
        keyPlay.setContentDescription(getString(playing ? R.string.hb_stream_vtr_pause : R.string.hb_stream_vtr_play));
        long length = now.lengthMs, position = Math.min(now.positionMs, length);
        scrubber.setPlayback(position, length, live); scrubber.setPending(now.targetMs);
        if (now.seekArrivals != seenArrivals) { seenArrivals = now.seekArrivals; scrubber.arrived(); }
        if (now.seekFailures != seenFailures) { seenFailures = now.seekFailures; scrubber.failed(); failedUntil = SystemClock.uptimeMillis() + 4_000; }
        if (scrubbing) return;
        boolean couldNot = SystemClock.uptimeMillis() < failedUntil;
        elapsed.setText(length <= 0 ? "" : now.targetMs >= 0 ? clock(position) + " \u2192 " + clock(now.targetMs) : clock(position));
        boolean canGoTo = live && length > 0; elapsed.setClickable(canGoTo); elapsed.setEnabled(canGoTo);
        elapsed.setContentDescription(length <= 0 ? null : getString(R.string.hb_stream_goto_open, clock(position)));
        remaining.setText(length <= 0 || now.targetMs >= 0 ? "" : couldNot ? getString(R.string.hb_stream_jump_failed) : "\u2212" + clock(length - position));
    }

    // ---- go to a time ----------------------------------------------------------------------------------------

    private void goToTime() {
        StreamState now = StreamService.state();
        if (goTo == null && !isFinishing() && now.running() && now.seekable() && now.lengthMs > 0) goTo = new GoToSheet();
    }

    /** The screens a jump moves, as the sheet names them: one or two by name, more by count. */
    private String screenNames(List<StreamScreens.Status> screens) {
        if (screens.size() == 1) return screens.get(0).name;
        if (screens.size() == 2) return getString(R.string.hb_stream_goto_two, screens.get(0).name, screens.get(1).name);
        return getString(R.string.hb_stream_count, screens.size());
    }

    /**
     * Go to a time (plan items 8 to 10, docs/plans/2026-12-17-add-screen-while-streaming/jump-to-time.html): a sheet from the bottom with the
     * time typed so far, the screens it moves and the video's length, a keypad, and Cancel and Go. Go sends the same seek as the scrubber, so
     * every screen moves. A time past the end says how long the video is, and Go stays off.
     */
    private final class GoToSheet {
        final Dialog dialog = new Dialog(StreamActivity.this);
        final StreamGoTo typed = new StreamGoTo();
        final TextView time, where; final Button go;

        GoToSheet() {
            LinearLayout sheet = new LinearLayout(StreamActivity.this); sheet.setOrientation(LinearLayout.VERTICAL); sheet.setPadding(dp(18), dp(16), dp(18), dp(18));
            GradientDrawable shape = new GradientDrawable(); float r = dp(24); shape.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0}); shape.setColor(0xFF1A2834); shape.setStroke(dp(1), 0xFF3A4D5C);
            TextView title = text(getString(R.string.hb_stream_goto_title), 20, true); title.setPadding(0, 0, 0, dp(4)); if (Build.VERSION.SDK_INT >= 28) title.setAccessibilityHeading(true);
            time = text("", 40, true); time.setGravity(Gravity.CENTER); time.setLetterSpacing(0.04f); time.setPadding(0, dp(2), 0, 0);
            time.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
            where = text("", 13, false); where.setTextColor(MUTED); where.setGravity(Gravity.CENTER); where.setPadding(0, dp(2), 0, dp(8));
            where.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
            sheet.addView(title); sheet.addView(time); sheet.addView(where);
            String[][] rows = {{"1", "2", "3"}, {"4", "5", "6"}, {"7", "8", "9"}, {"\u232B", "0", ""}};   // the mockup's keypad: delete beside 0
            for (String[] row : rows) {
                LinearLayout line = new LinearLayout(StreamActivity.this);
                for (String key : row) {
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(52), 1); lp.setMargins(dp(4), dp(4), dp(4), dp(4));
                    if (key.isEmpty()) { line.addView(new View(StreamActivity.this), lp); continue; }
                    Button b = key(key, false);
                    if (key.equals("\u232B")) { b.setContentDescription(getString(R.string.hb_stream_goto_delete)); b.setOnClickListener(v -> { typed.delete(); update(); }); }
                    else { int digit = key.charAt(0) - '0'; b.setOnClickListener(v -> { typed.type(digit); update(); }); }
                    line.addView(b, lp);
                }
                sheet.addView(line, new LinearLayout.LayoutParams(-1, -2));
            }
            LinearLayout two = new LinearLayout(StreamActivity.this);
            Button cancel = key(getString(android.R.string.cancel), false); cancel.setTextSize(16); cancel.setOnClickListener(v -> dialog.dismiss());
            go = key(getString(R.string.hb_stream_goto_go), true); go.setTextSize(16);
            go.setOnClickListener(v -> { StreamState now = StreamService.state(); if (!typed.canGo(now.lengthMs) || !now.seekable()) return; dialog.dismiss(); control("seek", typed.positionMs()); });
            for (Button b : new Button[]{cancel, go}) { LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(48), 1); lp.setMargins(dp(4), dp(10), dp(4), 0); two.addView(b, lp); }
            sheet.addView(two, new LinearLayout.LayoutParams(-1, -2));

            ScrollView scroll = new ScrollView(StreamActivity.this); scroll.setBackground(shape); scroll.addView(sheet);   // a phone on its side is less tall than the sheet
            dialog.requestWindowFeature(Window.FEATURE_NO_TITLE); dialog.setContentView(scroll);
            Window w = dialog.getWindow();
            if (w != null) {
                w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
                w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT); w.setGravity(Gravity.BOTTOM); w.setDimAmount(0.6f);
            }
            dialog.setOnDismissListener(d -> goTo = null);
            update(); dialog.show();
        }

        /** The typed time, its untyped places dimmed; the screens and the length, or that the time is past the end; Go on only inside the video. */
        void update() {
            StreamState now = StreamService.state(); long length = now.lengthMs;
            String shown = typed.shown(); SpannableString styled = new SpannableString(shown);
            styled.setSpan(new ForegroundColorSpan(0xFF5D7280), 0, typed.untypedChars(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            time.setText(styled); time.setContentDescription(shown);
            boolean past = typed.pastTheEnd(length);
            where.setText(past ? getString(R.string.hb_stream_goto_too_long, clock(length))
                : length > 0 ? getString(R.string.hb_stream_goto_where, screenNames(now.screens), clock(length)) : screenNames(now.screens));
            where.setTextColor(past ? TROUBLE : MUTED);
            boolean on = typed.canGo(length) && now.seekable() && now.phase != StreamState.Phase.STOPPING;
            go.setEnabled(on); go.setAlpha(on ? 1f : 0.55f);
        }

        private Button key(String words, boolean primary) {
            Button b = new Button(StreamActivity.this); b.setAllCaps(false); b.setText(words); b.setTextSize(20); b.setTextColor(primary ? ACCENT_DARK : TEXT);
            if (primary) b.setTypeface(Typeface.DEFAULT_BOLD);
            b.setMinHeight(dp(48)); b.setMinimumHeight(dp(48)); b.setMinWidth(0); b.setMinimumWidth(0); b.setPadding(0, 0, 0, 0);
            GradientDrawable shape = new GradientDrawable(); shape.setCornerRadius(dp(12)); shape.setColor(primary ? ACCENT : 0xFF101A23); shape.setStroke(dp(1), primary ? ACCENT : LINE);
            b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), shape, null));
            return b;
        }
    }

    // ---- looks ---------------------------------------------------------------------------------------------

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

    static String clock(long ms) {
        long s = Math.max(0, ms) / 1000, h = s / 3600, m = s % 3600 / 60;
        return h > 0 ? String.format(java.util.Locale.ROOT, "%d:%02d:%02d", h, m, s % 60) : String.format(java.util.Locale.ROOT, "%d:%02d", m, s % 60);
    }

    private int dp(int value) { return (int) (value * getResources().getDisplayMetrics().density); }

    private TextView heading(String words) { TextView v = line(words, 12, true); v.setTextColor(MUTED); v.setAllCaps(true); v.setLetterSpacing(0.06f); return v; }
    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this); c.setOrientation(LinearLayout.VERTICAL); c.setPadding(dp(16), dp(10), dp(16), dp(12));
        GradientDrawable shape = new GradientDrawable(); shape.setCornerRadius(dp(16)); shape.setColor(0xFF16222D); shape.setStroke(dp(1), LINE); c.setBackground(shape);
        return c;
    }
    private LinearLayout.LayoutParams spaced(int top) { LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2); lp.topMargin = dp(top); return lp; }
    private Button small(View.OnClickListener action) {
        Button b = new Button(this); b.setAllCaps(false); b.setTextSize(13); b.setTextColor(TEXT); b.setMinHeight(dp(48)); b.setMinimumHeight(dp(48)); b.setMinWidth(0); b.setMinimumWidth(0); b.setPadding(dp(12), 0, dp(12), 0);
        GradientDrawable shape = new GradientDrawable(); shape.setCornerRadius(dp(12)); shape.setColor(DISC); shape.setStroke(dp(1), LINE);
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), shape, null)); b.setOnClickListener(action);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2); lp.setMarginStart(dp(8)); b.setLayoutParams(lp);
        return b;
    }
    private void toast(int message) { Toast.makeText(this, message, Toast.LENGTH_LONG).show(); }
    private void toast(String message) { Toast.makeText(this, message, Toast.LENGTH_LONG).show(); }

    /** A rounded panel around a note, so the one thing worth reading before the screen goes dark does not look like footnote text. */
    private View note(TextView inside) {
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
            setBackground(bg); setPadding((int) (14 * d), (int) (5 * d), (int) (14 * d), (int) (5 * d));
        }
    }

    /** An icon and a label centred in a rounded button: primary is the mint action, the other the dark one. Dimmed while it does nothing. */
    private final class ActionButton extends LinearLayout {
        private final TextView label;
        ActionButton(int iconRes, boolean primary) {
            super(StreamActivity.this);
            int ink = primary ? ACCENT_DARK : TEXT;
            setOrientation(HORIZONTAL); setGravity(Gravity.CENTER); setClickable(true); setFocusable(true); setMinimumHeight(dp(48)); setPadding(dp(16), 0, dp(16), 0);
            GradientDrawable shape = new GradientDrawable(); shape.setCornerRadius(dp(14)); shape.setColor(primary ? ACCENT : DISC); shape.setStroke(dp(1), primary ? ACCENT : LINE);
            GradientDrawable mask = new GradientDrawable(); mask.setCornerRadius(dp(14)); mask.setColor(Color.WHITE);
            setBackground(new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), shape, mask));
            ImageView icon = new ImageView(StreamActivity.this); icon.setImageResource(iconRes); icon.setColorFilter(ink);
            addView(icon, new LinearLayout.LayoutParams(dp(24), dp(24)));
            label = new TextView(StreamActivity.this); label.setTextColor(ink); label.setTextSize(16); label.setTypeface(Typeface.DEFAULT_BOLD); label.setGravity(Gravity.CENTER); label.setMaxLines(2);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2); lp.setMarginStart(dp(8)); addView(label, lp);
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
    /** Text that sits close to its neighbours: the lines of a card, where ten dp above and below each one pushed the page off the screen. */
    private TextView line(String value, int sp, boolean bold) { TextView v = text(value, sp, bold); v.setPadding(0, dp(3), 0, dp(3)); return v; }

}
