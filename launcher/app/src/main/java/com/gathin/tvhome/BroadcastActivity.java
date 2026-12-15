package com.gathin.tvhome;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;
import androidx.mediarouter.media.MediaRouteSelector;
import androidx.mediarouter.media.MediaRouter;
import com.google.android.gms.cast.CastDevice;
import com.google.android.gms.cast.CastMediaControlIntent;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Phone controls for independently approved Homeboard screens. */
public class BroadcastActivity extends Activity {
    private static final int PICK_VIDEO = 51;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Set<String> selected = new LinkedHashSet<>();
    private BroadcastApprovals approvals = StreamActivity.broadcastApprovals();
    private final Map<String, ChoiceRow> choices = new LinkedHashMap<>();
    private final Map<String, CastChoiceRow> castChoices = new LinkedHashMap<>();
    private final Map<String, CastDevice> castDevices = new LinkedHashMap<>();
    private final Map<String, String> castNames = new LinkedHashMap<>();
    private final Map<String, PlayerRow> players = new LinkedHashMap<>();
    private final Runnable refresh = new Runnable() {
        public void run() { render(); handler.postDelayed(this, 1000); }
    };
    private final ServiceConnection connection = new ServiceConnection() {
        @Override public void onServiceConnected(ComponentName name, IBinder service) { binder = (StreamService.BroadcastBinder) service; render(); }
        @Override public void onServiceDisconnected(ComponentName name) { binder = null; render(); }
    };
    private StreamService.BroadcastBinder binder;
    private MediaRouter mediaRouter;
    private MediaRouteSelector castSelector;
    private MediaRouter.Callback castCallback;
    private boolean bound, waiting, scrubbing, wasPending;
    private String referenceId = "";
    private Uri video;
    private String videoName = "";
    private LinearLayout choosePanel, activePanel, choiceRows, playerRows;
    private TextView file, feedback, reference, timeline;
    private Button playSelected, chooseVideo, playPause, back, forward, add, stop;
    private ScrubberView scrubber;

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        video = saved == null ? getIntent().getData() : saved.getParcelable("video");
        videoName = saved == null ? getIntent().getStringExtra(StreamService.EXTRA_NAME) : saved.getString("name", "");
        if (videoName == null) videoName = "";
        if (saved != null) {
            ArrayList<String> ids = saved.getStringArrayList("selected");
            if (ids != null) selected.addAll(ids);
            waiting = saved.getBoolean("waiting");
            referenceId = saved.getString("referenceId", "");
        }
        build();
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out); out.putParcelable("video", video); out.putString("name", videoName);
        out.putStringArrayList("selected", new ArrayList<>(selected)); out.putBoolean("waiting", waiting);
        out.putString("referenceId", referenceId);
    }
    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != PICK_VIDEO || result != RESULT_OK || data == null || data.getData() == null) return;
        Uri chosen = data.getData(); String name = "video";
        try (android.database.Cursor cursor = getContentResolver().query(chosen, null, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int index = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME);
                if (index >= 0 && cursor.getString(index) != null) name = cursor.getString(index);
            }
            video = chosen; videoName = name;
        } catch (RuntimeException unavailable) { video = null; toast(R.string.hb_stream_file_unavailable); }
        render();
    }
    @Override protected void onStart() {
        super.onStart(); beginCastDiscovery(); bound = bindService(new Intent(this, StreamService.class), connection, Context.BIND_AUTO_CREATE);
    }
    @Override protected void onResume() { super.onResume(); handler.post(refresh); }
    @Override protected void onPause() { handler.removeCallbacks(refresh); super.onPause(); }
    @Override protected void onStop() {
        if (mediaRouter != null && castCallback != null) mediaRouter.removeCallback(castCallback);
        mediaRouter = null; castCallback = null; castSelector = null; castDevices.clear();
        if (bound) { unbindService(connection); bound = false; binder = null; }
        super.onStop();
    }

    private void beginCastDiscovery() {
        try {
            mediaRouter = MediaRouter.getInstance(this);
            castSelector = new MediaRouteSelector.Builder().addControlCategory(
                CastMediaControlIntent.categoryForCast(CastMediaControlIntent.DEFAULT_MEDIA_RECEIVER_APPLICATION_ID)).build();
            castCallback = new MediaRouter.Callback() {
                @Override public void onRouteAdded(MediaRouter router, MediaRouter.RouteInfo route) { updateCastRoute(route); }
                @Override public void onRouteChanged(MediaRouter router, MediaRouter.RouteInfo route) { if (castDevice(route) == null) removeCastRoute(route); else updateCastRoute(route); }
                @Override public void onRouteRemoved(MediaRouter router, MediaRouter.RouteInfo route) { removeCastRoute(route); }
            };
            mediaRouter.addCallback(castSelector, castCallback, MediaRouter.CALLBACK_FLAG_PERFORM_ACTIVE_SCAN);
            for (MediaRouter.RouteInfo route : mediaRouter.getRoutes()) updateCastRoute(route);
        } catch (RuntimeException | LinkageError unavailable) {
            mediaRouter = null; castSelector = null; castCallback = null;
        }
    }

    private CastDevice castDevice(MediaRouter.RouteInfo route) {
        if (route == null || !route.isEnabled() || castSelector == null || !route.matchesSelector(castSelector)) return null;
        return readCastDevice(route);
    }

    private CastDevice readCastDevice(MediaRouter.RouteInfo route) {
        if (route == null) return null;
        android.os.Bundle extras = route.getExtras();
        if (extras == null) return null;
        try {
            CastDevice device = CastDevice.getFromBundle(extras);
            return device == null || device.getInetAddress() == null || !device.getInetAddress().isSiteLocalAddress() ? null : device;
        } catch (RuntimeException unavailable) { return null; }
    }

    private void removeCastRoute(MediaRouter.RouteInfo route) {
        CastDevice device = readCastDevice(route);
        if (device != null && device.getDeviceId() != null) {
            String id = "cast:" + device.getDeviceId(); castDevices.remove(id); updateCastChoice(id); render();
        }
    }

    private void updateCastRoute(MediaRouter.RouteInfo route) {
        CastDevice device = castDevice(route);
        if (device == null || device.getDeviceId() == null || route.getName() == null) return;
        String id = "cast:" + device.getDeviceId(); castDevices.put(id, device); castNames.put(id, route.getName());
        updateCastChoice(id); render();
    }

    private void updateCastChoice(String id) {
        if (choiceRows == null || !castNames.containsKey(id) && !selected.contains(id)) return;
        CastChoiceRow row = castChoices.get(id);
        if (row == null) { row = new CastChoiceRow(id); castChoices.put(id, row); choiceRows.addView(row.container); }
        row.update();
    }

    private int dp(int n) { return (int) (n * getResources().getDisplayMetrics().density); }
    private TextView text(int sp) { TextView view = new TextView(this); view.setTextSize(sp); view.setPadding(0, dp(8), 0, dp(8)); return view; }
    private Button button(int label, Runnable action) {
        Button view = new Button(this); view.setText(label); view.setMinHeight(dp(48)); view.setOnClickListener(v -> action.run()); return view;
    }
    private void build() {
        LinearLayout root = new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL); root.setPadding(dp(20), dp(24), dp(20), dp(24));
        TextView title = text(22); title.setText(R.string.hb_group_title); root.addView(title);
        file = text(17); root.addView(file); feedback = text(15); root.addView(feedback);
        choosePanel = new LinearLayout(this); choosePanel.setOrientation(LinearLayout.VERTICAL);
        TextView explain = text(15); explain.setText(R.string.hb_group_explain); choosePanel.addView(explain);
        chooseVideo = button(R.string.hb_stream_choose, () -> {
            Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("video/*");
            startActivityForResult(pick, PICK_VIDEO);
        });
        choosePanel.addView(chooseVideo);
        choiceRows = new LinearLayout(this); choiceRows.setOrientation(LinearLayout.VERTICAL); choosePanel.addView(choiceRows);
        playSelected = button(R.string.hb_group_play_one, this::startSelected); choosePanel.addView(playSelected);
        root.addView(choosePanel);
        activePanel = new LinearLayout(this); activePanel.setOrientation(LinearLayout.VERTICAL);
        playerRows = new LinearLayout(this); playerRows.setOrientation(LinearLayout.VERTICAL); activePanel.addView(playerRows);
        reference = text(15); activePanel.addView(reference);
        scrubber = new ScrubberView(this); scrubber.setContentDescription(getString(R.string.hb_stream_scrubber));
        scrubber.listener = new ScrubberView.Listener() {
            public void onScrub(long ms) { scrubbing = true; timeline.setText(StreamActivity.clock(ms)); }
            public void onSeek(long ms) { scrubbing = false; groupControl("seek", ms); }
            public void onCancel() { scrubbing = false; }
        };
        activePanel.addView(scrubber, new LinearLayout.LayoutParams(-1, dp(90)));
        timeline = text(14); activePanel.addView(timeline);
        LinearLayout transport = new LinearLayout(this);
        back = button(R.string.hb_stream_vtr_back, () -> skip(-10_000));
        playPause = button(R.string.hb_stream_vtr_pause, this::togglePlayback);
        forward = button(R.string.hb_stream_vtr_forward, () -> skip(30_000));
        for (Button b : new Button[]{back, playPause, forward}) transport.addView(b, new LinearLayout.LayoutParams(0, -2, 1));
        activePanel.addView(transport);
        add = button(R.string.hb_group_add, this::chooseAdditional); activePanel.addView(add);
        stop = button(R.string.hb_group_stop, () -> { if (binder != null) binder.stop(); }); activePanel.addView(stop);
        root.addView(activePanel);
        ScrollView scroll = new ScrollView(this); scroll.addView(root); setContentView(scroll);
    }

    private void render() {
        if (isFinishing() || isDestroyed() || choosePanel == null) return;
        boolean active = binder != null && binder.isBroadcast();
        if (active) waiting = false;
        else if (waiting && binder != null && binder.canStart() && StreamService.state.equals("failed")) waiting = false;
        choosePanel.setVisibility(active ? View.GONE : View.VISIBLE); activePanel.setVisibility(active ? View.VISIBLE : View.GONE);
        file.setText(active ? StreamService.currentName : video == null ? getString(R.string.hb_stream_choose) : videoName);
        if (active) renderActive(); else renderChoices();
    }

    private void renderChoices() {
        List<BroadcastApprovals.Screen> screens = approvals.screens();
        Set<String> seen = new LinkedHashSet<>();
        for (BroadcastApprovals.Screen screen : screens) {
            seen.add(screen.id);
            ChoiceRow row = choices.get(screen.id);
            if (row == null) { row = new ChoiceRow(screen.id); choices.put(screen.id, row); choiceRows.addView(row.container); }
            row.update(screen);
        }
        for (String id : new ArrayList<>(choices.keySet())) if (!seen.contains(id)) { choiceRows.removeView(choices.remove(id).container); selected.remove(id); }
        for (String id : castNames.keySet()) updateCastChoice(id);
        boolean ready = !selected.isEmpty();
        for (String id : selected) {
            if (id.startsWith("cast:")) { if (!castDevices.containsKey(id)) ready = false; }
            else {
                BroadcastApprovals.Screen found = null;
                for (BroadcastApprovals.Screen screen : screens) if (screen.id.equals(id)) { found = screen; break; }
                if (found == null || found.state != BroadcastApprovals.State.READY) ready = false;
            }
        }
        playSelected.setText(selected.size() == 1 ? getString(R.string.hb_group_play_one) : getString(R.string.hb_group_play, selected.size()));
        chooseVideo.setText(video == null ? R.string.hb_stream_choose : R.string.hb_stream_choose_another);
        playSelected.setEnabled(ready && video != null && binder != null && binder.canStart() && !waiting);
        if (screens.isEmpty() && castNames.isEmpty()) feedback.setText(R.string.hb_group_none);
        else if (waiting) feedback.setText(R.string.hb_stream_starting);
        else if (binder != null && !binder.canStart()) feedback.setText(R.string.hb_group_busy_stream);
        else if (StreamService.state.equals("failed")) feedback.setText(StreamService.detail.isEmpty() ? getString(R.string.hb_group_could_not_start) : StreamService.detail);
        else if (StreamService.state.equals("ended")) feedback.setText(R.string.hb_stream_stopped);
        else feedback.setText("");
    }

    private final class CastChoiceRow {
        final String id; final LinearLayout container; final CheckBox check; boolean updating;
        CastChoiceRow(String id) {
            this.id = id; container = new LinearLayout(BroadcastActivity.this); container.setOrientation(LinearLayout.HORIZONTAL);
            check = new CheckBox(BroadcastActivity.this); check.setMinHeight(dp(56)); container.addView(check);
            check.setOnCheckedChangeListener((button, checked) -> {
                if (updating) return;
                if (checked) selected.add(id); else selected.remove(id);
                renderChoices();
            });
        }
        void update() {
            updating = true;
            String name = castNames.getOrDefault(id, id.substring("cast:".length()));
            check.setText(name + "\n" + getString(castDevices.containsKey(id) ? R.string.hb_group_cast_available : R.string.hb_group_cast_unavailable));
            check.setChecked(selected.contains(id)); check.setEnabled(selected.contains(id) || (castDevices.containsKey(id) && selected.size() < StreamBroadcast.MAX_SCREENS));
            updating = false;
        }
    }

    private final class ChoiceRow {
        final String id; final LinearLayout container; final CheckBox check; final Button forget; boolean updating;
        ChoiceRow(String id) {
            this.id = id; container = new LinearLayout(BroadcastActivity.this); container.setOrientation(LinearLayout.HORIZONTAL);
            check = new CheckBox(BroadcastActivity.this); check.setMinHeight(dp(56));
            container.addView(check, new LinearLayout.LayoutParams(0, -2, 1));
            forget = button(R.string.hb_group_forget, () -> new AlertDialog.Builder(BroadcastActivity.this)
                .setMessage(R.string.hb_group_forget_message).setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.hb_group_forget, (d, w) -> { approvals.remove(id); selected.remove(id); renderChoices(); }).show());
            container.addView(forget);
            check.setOnCheckedChangeListener((button, checked) -> {
                if (updating) return;
                if (checked) selected.add(id); else selected.remove(id);
                renderChoices();
            });
        }
        void update(BroadcastApprovals.Screen screen) {
            updating = true; check.setText(screen.name + "\n" + approvalText(screen.state));
            forget.setContentDescription(getString(R.string.hb_group_forget_named, screen.name));
            check.setChecked(selected.contains(id)); check.setEnabled(selected.contains(id) || (screen.state == BroadcastApprovals.State.READY && selected.size() < StreamBroadcast.MAX_SCREENS)); updating = false;
        }
    }

    private String approvalText(BroadcastApprovals.State state) {
        switch (state) {
            case READY: return getString(R.string.hb_group_ready);
            case CHECKING: return getString(R.string.hb_group_checking);
            case EXPIRED: return getString(R.string.hb_group_expired);
            case IDENTITY_CHANGED: return getString(R.string.hb_group_changed);
            default: return getString(R.string.hb_group_unreachable);
        }
    }

    private void startSelected() {
        if (binder == null || video == null || selected.isEmpty()) return;
        try {
            List<StreamBroadcastRuntime.Target> targets = new ArrayList<>();
            for (String id : selected) targets.add(target(id, false));
            binder.stage(targets);
            if (android.os.Build.VERSION.SDK_INT >= 33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED)
                requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, 42);
            Intent intent = new Intent(this, StreamService.class).setAction(StreamService.ACTION_BROADCAST_PREPARE).setData(video)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).putExtra(StreamService.EXTRA_NAME, videoName);
            try { startForegroundService(intent); waiting = true; }
            catch (RuntimeException failure) { binder.unstage(); throw failure; }
        } catch (RuntimeException unavailable) { toast(R.string.hb_group_could_not_start); }
        render();
    }

    private void renderActive() {
        List<StreamBroadcast.Status> statuses = binder.statuses();
        Set<String> seen = new LinkedHashSet<>();
        boolean playing = false, ready = false, seekFailed = false;
        long pendingTarget = -1;
        StreamBroadcast.Status previousReference = null;
        for (StreamBroadcast.Status status : statuses) {
            seen.add(status.id); playing |= status.state == StreamBroadcast.State.PLAYING;
            ready |= status.state == StreamBroadcast.State.PLAYING || status.state == StreamBroadcast.State.PAUSED;
            if (status.id.equals(referenceId)) previousReference = status;
            if (status.id.equals(referenceId) && (status.seekState == StreamBroadcast.SeekState.QUEUED || status.seekState == StreamBroadcast.SeekState.DISPATCHED)) pendingTarget = status.seekTargetMs;
            if (status.id.equals(referenceId) && (status.seekState == StreamBroadcast.SeekState.UNCONFIRMED || status.seekState == StreamBroadcast.SeekState.EXPIRED || status.seekState == StreamBroadcast.SeekState.FAILED)) seekFailed = true;
            PlayerRow row = players.get(status.id);
            if (row == null) { row = new PlayerRow(status.id); players.put(status.id, row); playerRows.addView(row); }
            row.update(status);
        }
        for (String id : new ArrayList<>(players.keySet())) if (!seen.contains(id)) playerRows.removeView(players.remove(id));
        boolean stopping = binder.isStopping();
        feedback.setText(stopping ? getString(R.string.hb_group_stopping) : "");
        playPause.setText(playing ? R.string.hb_stream_vtr_pause : R.string.hb_stream_vtr_play);
        playPause.setEnabled(ready && !stopping); add.setEnabled(!stopping && statuses.size() < StreamBroadcast.MAX_SCREENS); stop.setEnabled(!stopping);
        StreamBroadcast.Reference current = binder.reference();
        if (current != null) referenceId = current.id;
        if (pendingTarget >= 0) { scrubber.setPending(pendingTarget); wasPending = true; }
        else if (wasPending) { scrubber.setPending(-1); if (seekFailed) scrubber.failed(); else scrubber.arrived(); wasPending = false; }
        boolean oldPosition = current == null && pendingTarget >= 0 && previousReference != null && previousReference.positionMs >= 0
            && previousReference.lengthMs > 0 && (previousReference.state == StreamBroadcast.State.PLAYING || previousReference.state == StreamBroadcast.State.PAUSED);
        reference.setText(current != null ? getString(R.string.hb_group_reference, current.name)
            : oldPosition ? getString(R.string.hb_group_last_reference, previousReference.name) : getString(R.string.hb_group_position_unavailable));
        if (current != null) {
            if (!scrubbing) timeline.setText(StreamActivity.clock(current.positionMs) + " / " + StreamActivity.clock(current.lengthMs));
            scrubber.setPlayback(current.positionMs, current.lengthMs, !stopping);
        } else if (oldPosition) {
            if (!scrubbing) timeline.setText(StreamActivity.clock(previousReference.positionMs) + " / " + StreamActivity.clock(previousReference.lengthMs));
            scrubber.setPlayback(previousReference.positionMs, previousReference.lengthMs, !stopping);
        } else { if (!scrubbing) timeline.setText(""); scrubber.setPlayback(0, 0, false); }
        back.setEnabled(current != null && !stopping); forward.setEnabled(current != null && !stopping);
    }

    private void togglePlayback() {
        if (binder == null || !binder.isBroadcast()) return;
        boolean playing = false;
        for (StreamBroadcast.Status status : binder.statuses()) playing |= status.state == StreamBroadcast.State.PLAYING;
        groupControl(playing ? "pause" : "play", 0);
    }
    private void skip(long delta) {
        if (binder == null) return;
        StreamBroadcast.Reference current = binder.reference();
        if (current == null) return;
        groupControl("seek", Math.max(0, Math.min(Math.max(0, current.lengthMs - 1_000), current.positionMs + delta)));
    }
    private void groupControl(String action, long position) {
        try { if (binder != null) binder.control(action, position); } catch (RuntimeException unavailable) { toast(R.string.hb_group_could_not_start); }
        render();
    }

    private void chooseAdditional() {
        if (binder == null || !binder.isBroadcast() || binder.isStopping()) return;
        Set<String> present = new LinkedHashSet<>(); for (StreamBroadcast.Status status : binder.statuses()) present.add(status.id);
        List<String> ids = new ArrayList<>(); List<String> names = new ArrayList<>();
        for (BroadcastApprovals.Screen screen : approvals.screens())
            if (screen.state == BroadcastApprovals.State.READY && !present.contains("homeboard:" + screen.id)) { ids.add(screen.id); names.add(screen.name); }
        for (Map.Entry<String, CastDevice> entry : castDevices.entrySet()) if (!present.contains(entry.getKey())) { ids.add(entry.getKey()); names.add(castNames.get(entry.getKey())); }
        if (names.isEmpty()) { new AlertDialog.Builder(this).setTitle(R.string.hb_group_add_title).setMessage(R.string.hb_group_explain).setPositiveButton(android.R.string.ok, null).show(); return; }
        String[] labels = names.toArray(new String[0]);
        new AlertDialog.Builder(this).setTitle(R.string.hb_group_add_title).setItems(labels, (dialog, which) -> addScreen(ids.get(which), false, false))
            .setNegativeButton(android.R.string.cancel, null).show();
    }

    private void addScreen(String id, boolean replace, boolean removeOld) {
        if (binder == null || !binder.isBroadcast() || binder.isStopping()) return;
        StreamBroadcast.Reference current = binder.reference();
        String targetId = id.startsWith("cast:") || id.startsWith("homeboard:") ? id : "homeboard:" + id;
        boolean othersPlaying = false;
        for (StreamBroadcast.Status s : binder.statuses()) if (!s.id.equals(targetId)
                && (s.state == StreamBroadcast.State.PLAYING || s.state == StreamBroadcast.State.PAUSED || s.state == StreamBroadcast.State.BUFFERING || s.state == StreamBroadcast.State.CONNECTING)) othersPlaying = true;
        Runnable start = () -> {
            try {
                StreamBroadcastRuntime.Target target = target(id, replace);
                if (removeOld) binder.retry(target, current != null);
                else if (current == null) binder.add(target); else binder.addAtReference(target);
                render();
            } catch (RuntimeException unavailable) { toast(R.string.hb_group_could_not_start); }
        };
        if (current == null && othersPlaying) new AlertDialog.Builder(this).setMessage(R.string.hb_group_no_position)
            .setNegativeButton(android.R.string.cancel, null).setPositiveButton(R.string.hb_group_beginning, (d, w) -> start.run()).show();
        else start.run();
    }

    private StreamBroadcastRuntime.Target target(String id, boolean replace) {
        if (id.startsWith("cast:")) {
            CastDevice device = castDevices.get(id);
            if (device == null) throw new IllegalStateException("Cast screen is no longer available");
            return StreamBroadcastRuntime.Target.cast(device, castNames.getOrDefault(id, id.substring("cast:".length())), replace);
        }
        String approvalId = id.startsWith("homeboard:") ? id.substring("homeboard:".length()) : id;
        return approvals.target(approvalId, replace);
    }

    private final class PlayerRow extends LinearLayout {
        final String id; final TextView title, status, volumeLabel, volumeMessage; final SeekBar volume; final Button mute, remove, retry;
        boolean dragging; StreamBroadcast.Status latest;
        PlayerRow(String id) {
            super(BroadcastActivity.this); this.id = id; setOrientation(VERTICAL); setPadding(0, dp(8), 0, dp(8));
            title = text(17); status = text(14); addView(title); addView(status);
            volumeLabel = text(14); volume = new SeekBar(BroadcastActivity.this); volume.setMax(100); volumeMessage = text(14);
            mute = button(R.string.hb_stream_mute, () -> { if (latest != null) setVolume(latest.volumeMuted ? "unmute" : "mute", 0); });
            mute.setCompoundDrawablePadding(dp(8)); mute.setCompoundDrawableTintList(mute.getTextColors());
            addView(volumeLabel); addView(volume); addView(mute); addView(volumeMessage);
            volume.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                public void onProgressChanged(SeekBar bar, int value, boolean fromUser) { if (fromUser && !dragging) setVolume("set", value); }
                public void onStartTrackingTouch(SeekBar bar) { dragging = true; }
                public void onStopTrackingTouch(SeekBar bar) { dragging = false; setVolume("set", bar.getProgress()); }
            });
            LinearLayout actions = new LinearLayout(BroadcastActivity.this);
            remove = button(R.string.hb_group_remove, this::confirmRemove); retry = button(R.string.hb_group_retry, this::retry);
            actions.addView(remove); actions.addView(retry); addView(actions);
        }
        void update(StreamBroadcast.Status value) {
            latest = value; title.setText(value.name); status.setText(statusText(value));
            boolean showVolume = value.volumeAvailable && binder != null && !binder.isStopping();
            for (View v : new View[]{volumeLabel, volume, mute, volumeMessage}) v.setVisibility(showVolume ? VISIBLE : GONE);
            if (showVolume) {
                int shown = value.volumePending && "set".equals(value.volumeAction) ? value.volumeTarget : value.volumeLevel;
                volumeLabel.setText(getString(value.playbackVolume ? R.string.hb_stream_playback_volume_value : R.string.hb_stream_volume_value, value.name, shown));
                volume.setContentDescription(getString(value.playbackVolume ? R.string.hb_stream_playback_volume : R.string.hb_stream_volume, value.name));
                if (!dragging) volume.setProgress(shown);
                mute.setText(value.volumeMuted ? R.string.hb_stream_unmute : R.string.hb_stream_mute);
                mute.setContentDescription(getString(value.volumeMuted ? R.string.hb_group_unmute_named : R.string.hb_group_mute_named, value.name));
                mute.setCompoundDrawablesRelativeWithIntrinsicBounds(value.volumeMuted ? R.drawable.ic_stream_volume_off : R.drawable.ic_stream_volume_on, 0, 0, 0);
                volumeMessage.setText(value.volumeFailed ? getString(R.string.hb_stream_volume_failed) : value.volumePending ? getString(R.string.hb_stream_volume_changing) : "");
            }
            boolean retryable = value.state == StreamBroadcast.State.FAILED || value.state == StreamBroadcast.State.BUSY || value.state == StreamBroadcast.State.TAKEN_OVER
                || value.state == StreamBroadcast.State.APPROVAL_EXPIRED || value.state == StreamBroadcast.State.IDENTITY_CHANGED;
            retry.setVisibility(retryable ? VISIBLE : GONE); retry.setText(value.state == StreamBroadcast.State.BUSY ? R.string.hb_group_replace : R.string.hb_group_retry);
            remove.setContentDescription(getString(R.string.hb_group_remove_named, value.name));
            retry.setContentDescription(getString(value.state == StreamBroadcast.State.BUSY ? R.string.hb_group_replace_named : R.string.hb_group_retry_named, value.name));
            remove.setEnabled(binder != null && !binder.isStopping()); retry.setEnabled(binder != null && !binder.isStopping());
        }
        String deviceId() { return id; }
        void setVolume(String action, int level) { try { if (binder != null) binder.volume(id, action, level); } catch (RuntimeException unavailable) { toast(R.string.hb_stream_volume_failed); } render(); }
        void confirmRemove() {
            new AlertDialog.Builder(BroadcastActivity.this).setTitle(getString(R.string.hb_group_remove_title, latest.name)).setMessage(R.string.hb_group_remove_message)
                .setNegativeButton(android.R.string.cancel, null).setPositiveButton(R.string.hb_group_remove, (d, w) -> { if (binder != null) binder.remove(id); render(); }).show();
        }
        void retry() {
            if (latest == null) return;
            if (latest.state == StreamBroadcast.State.BUSY) new AlertDialog.Builder(BroadcastActivity.this)
                .setTitle(getString(R.string.hb_group_replace_title, latest.name)).setMessage(R.string.hb_group_replace_message)
                .setNegativeButton(android.R.string.cancel, null).setPositiveButton(R.string.hb_group_replace, (d, w) -> addScreen(deviceId(), true, true)).show();
            else addScreen(deviceId(), false, true);
        }
    }

    private String statusText(StreamBroadcast.Status status) {
        int label;
        switch (status.state) {
            case CONNECTING: label = R.string.hb_group_connecting; break;
            case BUFFERING: label = R.string.hb_group_buffering; break;
            case PLAYING: label = R.string.hb_group_playing; break;
            case PAUSED: label = R.string.hb_group_paused; break;
            case ENDED: label = R.string.hb_group_ended; break;
            case BUSY: label = R.string.hb_group_busy; break;
            case APPROVAL_EXPIRED: label = R.string.hb_group_expired; break;
            case IDENTITY_CHANGED: label = R.string.hb_group_changed; break;
            case TAKEN_OVER: label = R.string.hb_group_taken; break;
            default: label = R.string.hb_group_failed;
        }
        String result = getString(label);
        if (status.state == StreamBroadcast.State.FAILED && status.id.startsWith("cast:")
                && status.detail != null && !status.detail.isEmpty()) result = status.detail;
        if (status.seekState == StreamBroadcast.SeekState.QUEUED || status.seekState == StreamBroadcast.SeekState.DISPATCHED) result += " · " + getString(R.string.hb_group_jump_pending);
        else if (status.seekState == StreamBroadcast.SeekState.UNCONFIRMED || status.seekState == StreamBroadcast.SeekState.EXPIRED || status.seekState == StreamBroadcast.SeekState.FAILED) result += " · " + getString(R.string.hb_group_jump_failed);
        return result;
    }
    private void toast(int message) { Toast.makeText(this, message, Toast.LENGTH_LONG).show(); }
}
