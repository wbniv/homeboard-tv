package com.gathin.tvhome;

import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.TextView;
import java.net.InetAddress;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowAlertDialog;
import org.robolectric.util.ReflectionHelpers;
import org.robolectric.util.ReflectionHelpers.ClassParameter;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk = 34)
public class BroadcastActivityTest {
    private static BroadcastApprovals approvals() {
        BroadcastApprovals result = new BroadcastApprovals(SystemClock::elapsedRealtime, Runnable::run,
            (address, port, id, token) -> new LocalHttp.Answer(200, new JSONObject().put("tvId", id).put("status", "approved").put("remaining", 60_000).toString()));
        result.offer("a", "Kitchen", "http://192.168.1.2:8080", "secret-a");
        result.offer("b", "Bedroom", "http://192.168.1.3:8080", "secret-b");
        return result;
    }
    private static View find(View root, String value, boolean description) {
        CharSequence text = description ? root.getContentDescription() : root instanceof TextView ? ((TextView) root).getText() : null;
        if (text != null && text.toString().contains(value)) return root;
        if (root instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) root).getChildCount(); i++) {
            View found = find(((ViewGroup) root).getChildAt(i), value, description); if (found != null) return found;
        }
        return null;
    }
    private static void render(BroadcastActivity activity) { ReflectionHelpers.callInstanceMethod(activity, "render"); }

    @Test public void chooseScreensBeforeOrAfterSelectingAFileWithoutSavingCredentials() {
        StreamService service = Robolectric.buildService(StreamService.class).create().get();
        BroadcastActivity activity = Robolectric.buildActivity(BroadcastActivity.class, new Intent()).create().get();
        try {
            ReflectionHelpers.setField(activity, "approvals", approvals());
            ReflectionHelpers.setField(activity, "binder", service.onBind(new Intent()));
            render(activity);
            View root = activity.getWindow().getDecorView();
            CheckBox kitchen = (CheckBox) find(root, "Kitchen", false), bedroom = (CheckBox) find(root, "Bedroom", false);
            assertNotNull(kitchen); assertNotNull(bedroom);
            kitchen.performClick(); bedroom.performClick();
            Button play = ReflectionHelpers.getField(activity, "playSelected");
            assertFalse("a file is still required", play.isEnabled());
            ReflectionHelpers.setField(activity, "video", Uri.parse("content://fixture/video")); render(activity);
            assertTrue(play.isEnabled()); assertEquals("Play on 2 screens", play.getText().toString());
            Bundle saved = new Bundle(); ReflectionHelpers.callInstanceMethod(activity, "onSaveInstanceState", ClassParameter.from(Bundle.class, saved));
            assertEquals(2, saved.getStringArrayList("selected").size());
            assertFalse(saved.toString().contains("secret-a"));
        } finally { service.onDestroy(); }
    }

    private static final class Receiver implements StreamBroadcast.Receiver {
        final Runnable release; final CountDownLatch ready; final CopyOnWriteArrayList<String> controls = new CopyOnWriteArrayList<>();
        StreamBroadcast.Observer observer; volatile int volumeCalls, stops;
        Receiver(Runnable release, CountDownLatch ready) { this.release = release; this.ready = ready; }
        public void start(StreamBroadcast.Observer observer) {
            this.observer = observer; observer.update(StreamBroadcast.State.PLAYING, ""); observer.position(10_000, 90_000);
            observer.volume(true, 50, false, 0, false); ready.countDown();
        }
        public void control(String action, long position) { controls.add(action); }
        public void volume(String action, int level, long generation) { volumeCalls++; observer.volume(true, 0, true, generation, false); }
        public void stop() { stops++; release.run(); }
    }

    @Test public void groupControlsAndRemoveAffectOnlyTheChosenScreen() throws Exception {
        StreamService service = Robolectric.buildService(StreamService.class).create().get();
        InetAddress address = InetAddress.getByName("127.0.0.1"); CountDownLatch ready = new CountDownLatch(2);
        Map<String, Receiver> receivers = new ConcurrentHashMap<>();
        StreamBroadcastRuntime runtime = new StreamBroadcastRuntime(() -> new StreamFileServer.Source() {
            public long size() { return 1; } public String mime() { return "video/mp4"; }
            public int read(long position, byte[] buffer, int offset, int length) { return -1; } public void close() { }
        }, address, "video", SystemClock::elapsedRealtime, (target, url, release) -> {
            Receiver receiver = new Receiver(release, ready); receivers.put(target.id, receiver); return receiver;
        });
        BroadcastActivity activity = Robolectric.buildActivity(BroadcastActivity.class, new Intent()).create().get();
        try {
            runtime.add(new StreamBroadcastRuntime.Target("homeboard:a", "a", "Kitchen", address, 1, "secret-a", false));
            runtime.add(new StreamBroadcastRuntime.Target("homeboard:b", "b", "Bedroom", address, 1, "secret-b", false));
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            ReflectionHelpers.setField(service, "broadcast", runtime); StreamService.broadcasting = true; StreamService.currentName = "video.mp4";
            ReflectionHelpers.setField(activity, "approvals", approvals());
            ReflectionHelpers.setField(activity, "binder", service.onBind(new Intent())); render(activity);
            View root = activity.getWindow().getDecorView();
            Button mute = (Button) find(root, "Mute Kitchen", true);
            assertNotNull(mute); assertNotNull(mute.getCompoundDrawablesRelative()[0]); mute.performClick();
            assertEquals(1, receivers.get("homeboard:a").volumeCalls); assertEquals(0, receivers.get("homeboard:b").volumeCalls);
            Button pause = ReflectionHelpers.getField(activity, "playPause"); pause.performClick();
            assertTrue(receivers.get("homeboard:a").controls.contains("pause")); assertTrue(receivers.get("homeboard:b").controls.contains("pause"));
            View remove = find(root, "Remove Kitchen", true); assertNotNull(remove); remove.performClick();
            AlertDialog dialog = ShadowAlertDialog.getLatestAlertDialog(); assertNotNull(dialog);
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
            while (receivers.get("homeboard:a").stops == 0 && System.nanoTime() < deadline) Thread.sleep(5);
            assertEquals(1, receivers.get("homeboard:a").stops); assertEquals(0, receivers.get("homeboard:b").stops);
            assertEquals(1, runtime.statuses().size());
        } finally { service.onDestroy(); StreamService.broadcasting = false; StreamService.state = ""; StreamService.detail = ""; }
    }
}
