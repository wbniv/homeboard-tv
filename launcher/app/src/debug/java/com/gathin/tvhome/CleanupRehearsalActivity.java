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
 *     The real TV cleanup screens open then, as the person would open them, and what Homeboard does goes to a file as it
 *     happens, because the test's next session closes Homeboard. Homeboard leaves Wireless debugging on at that point,
 *     as the test TV needs it.</li>
 * <li>{@code open=app|developer|accessibility}: Android's own page for the rehearsal app (or {@code app=PACKAGE}), Developer options, or Accessibility.</li>
 * <li>no extra: shows what happened and why TV cleanup last stopped, for the test to read off the screen.</li>
 * </ul>
 */
public class CleanupRehearsalActivity extends Activity {
    private static ContentObserver observer;
    private static java.io.File record;

    /** Outlives this process; only this app can read it. */
    private static synchronized void write(String line) {
        try (java.io.FileWriter out = new java.io.FileWriter(record, true)) { out.write(line + "\n"); }
        catch (java.io.IOException e) { android.util.Log.w("TvCleanup", "no record", e); }
    }

    private static void note(String what) { write("rehearsal: " + what); }

    private static String read() {
        try { return new String(java.nio.file.Files.readAllBytes(record.toPath()), java.nio.charset.StandardCharsets.UTF_8); }
        catch (java.io.IOException none) { return ""; }
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        record = new java.io.File(getNoBackupFilesDir(), "cleanup-rehearsal.txt");
        String cut = getIntent().getStringExtra("cut");
        if (cut != null) {
            CleanupCommands.cut = "after".equals(cut) ? CleanupCommands.Cut.AFTER : CleanupCommands.Cut.BEFORE;
            note("armed: cut " + cut);
        }
        // The coordinator opens only Homeboard's own screens, so Android's pages are opened from here, as Settings would.
        String open = getIntent().getStringExtra("open");
        if (open != null) {
            startActivity("app".equals(open)
                    ? new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:" + (getIntent().getStringExtra("app") == null ? CleanupRehearsalApp.NAME : getIntent().getStringExtra("app"))))
                    : new Intent("accessibility".equals(open) ? Settings.ACTION_ACCESSIBILITY_SETTINGS : Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS));
            finish();
            return;
        }
        // Extras come from the test as text.
        if (getIntent().getExtras() != null && "true".equals(String.valueOf(getIntent().getExtras().get("watch")))) watch(getApplicationContext());
        TextView text = new TextView(this);
        text.setTextSize(13); text.setTextColor(0xffffffff); text.setPadding(80, 60, 80, 60);
        text.setText("Cleanup rehearsal\n" + read() + "Wireless debugging now: " + (new TvCleanupDevice(this).wirelessDebugging() ? "on" : "off") + "\n\nLog\n" + log());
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
        record.delete();
        TvCleanupDevice device = new TvCleanupDevice(app);
        device.askForHelper();   // an accessibility service may open a screen from the background
        if (observer != null) app.getContentResolver().unregisterContentObserver(observer);
        boolean[] on = {device.wirelessDebugging()};
        observer = new ContentObserver(new Handler(Looper.getMainLooper())) {
            @Override public void onChange(boolean self) {
                boolean now = device.wirelessDebugging();
                if (now == on[0]) return;
                on[0] = now;
                note("Wireless debugging went " + (now ? "on" : "off"));
                if (now) return;
                HomeKeyService helper = HomeKeyService.running;
                note("opening TV cleanup" + (helper == null ? " without the helper" : ""));
                follow();
                (helper != null ? helper : app).startActivity(new Intent(app, CleanupReopenActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            }
        };
        app.getContentResolver().registerContentObserver(Settings.Global.getUriFor(TvCleanupDevice.ADB_WIFI), false, observer);
        note("watching Wireless debugging");
    }

    /** Copies Homeboard's own log lines as they come. */
    private static void follow() {
        Thread reader = new Thread(() -> {
            try (java.io.BufferedReader in = new java.io.BufferedReader(new java.io.InputStreamReader(
                    new ProcessBuilder("logcat", "-v", "time", "-T", "1", "-s", "TvCleanup:*").redirectErrorStream(true).start().getInputStream()))) {
                for (String line; (line = in.readLine()) != null; ) if (line.contains("TvCleanup")) write(line.replaceFirst("./TvCleanup.*?: ", " "));
            } catch (java.io.IOException e) { note("log: " + e.getMessage()); }
        }, "cleanup-rehearsal");
        reader.setDaemon(true);
        reader.start();
    }
}
