package com.gathin.tvhome;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.database.ContentObserver;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.widget.TextView;

/**
 * Debug only: what dev/tv-cleanup-e2e.cjs cannot do with a remote (docs/plans/2026-12-19-tv-cleanup-on-the-tv.md,
 * verification steps 7 and 8).
 * <ul>
 * <li>{@code cut=after|before}: the next app change is really sent (or not), and the connection then really closes before
 *     its reply, once.</li>
 * <li>{@code watch=true}: the person switches Wireless debugging off in Settings, which also ends the test's own remote.
 *     This opens the real TV cleanup screens then, as the person would, and afterwards puts Wireless debugging back on,
 *     because the test TV needs it: Homeboard leaves it off, as it found it.</li>
 * <li>{@code open=app|developer}: Android's own page for the rehearsal app, or Developer options.</li>
 * <li>no extra: shows what happened and why TV cleanup last stopped, for the test to read off the screen.</li>
 * </ul>
 */
public class CleanupRehearsalActivity extends Activity {
    private static final StringBuilder events = new StringBuilder();
    private static ContentObserver observer;

    private static void note(String what) { events.append(what).append('\n'); android.util.Log.i("TvCleanup", "rehearsal: " + what); }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        String cut = getIntent().getStringExtra("cut");
        if (cut != null) {
            CleanupCommands.cut = "after".equals(cut) ? CleanupCommands.Cut.AFTER : CleanupCommands.Cut.BEFORE;
            note("armed: cut " + cut);
        }
        // The coordinator opens only Homeboard's own screens, so Android's pages are opened from here, as Settings would.
        String open = getIntent().getStringExtra("open");
        if (open != null) {
            startActivity("app".equals(open)
                    ? new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:org.example.rehearsal"))
                    : new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS));
            finish();
            return;
        }
        // Extras come from the test as text.
        if (getIntent().getExtras() != null && "true".equals(String.valueOf(getIntent().getExtras().get("watch")))) watch(getApplicationContext());
        TextView text = new TextView(this);
        text.setTextSize(22); text.setTextColor(0xffffffff); text.setPadding(80, 60, 80, 60);
        text.setText("Cleanup rehearsal\n" + events + "Wireless debugging now: " + (new TvCleanupDevice(this).wirelessDebugging() ? "on" : "off") + "\n\nLog\n" + log());
        setContentView(text);
    }

    /** Why TV cleanup last stopped: this app's own log lines, which the screens leave out. */
    private static String log() {
        try (java.io.InputStream in = new ProcessBuilder("logcat", "-d", "-v", "time", "-t", "12", "-s", "TvCleanup:*").redirectErrorStream(true).start().getInputStream()) {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] b = new byte[4096];
            for (int n; (n = in.read(b)) != -1; ) out.write(b, 0, n);
            return out.toString("UTF-8");
        } catch (java.io.IOException none) { return "(" + none.getMessage() + ")"; }
    }

    private static void watch(Context app) {
        TvCleanupDevice device = new TvCleanupDevice(app);
        device.askForHelper();   // an accessibility service may open a screen from the background
        if (observer != null) app.getContentResolver().unregisterContentObserver(observer);
        int[] off = {0};
        boolean[] on = {device.wirelessDebugging()};
        observer = new ContentObserver(new Handler(Looper.getMainLooper())) {
            @Override public void onChange(boolean self) {
                boolean now = device.wirelessDebugging();
                if (now == on[0]) return;
                on[0] = now;
                note("Wireless debugging went " + (now ? "on" : "off"));
                if (now) return;
                if (off[0]++ == 0) {
                    HomeKeyService helper = HomeKeyService.running;
                    note("opening TV cleanup" + (helper == null ? " without the helper" : ""));
                    (helper != null ? helper : app).startActivity(new Intent(app, CleanupReopenActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                } else {
                    device.setWirelessDebugging(true);   // the test TV's own state
                    device.restoreHelper();
                    note("the rehearsal put it back on");
                }
            }
        };
        app.getContentResolver().registerContentObserver(Settings.Global.getUriFor(TvCleanupDevice.ADB_WIFI), false, observer);
        note("watching Wireless debugging");
    }
}
