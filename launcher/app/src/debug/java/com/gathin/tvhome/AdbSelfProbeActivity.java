package com.gathin.tvhome;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.Log;
import android.view.KeyEvent;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.File;
import java.net.ConnectException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.Collections;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Step 3 of docs/plans/2026-12-19-tv-cleanup-on-the-tv.md, the gate: Homeboard pairs with its own TV's adbd through the
 * keypad, connects, runs {@code id} and reports. Debug only.
 *
 * <p>Flow: watch mDNS for this TV's own pairing and connect services, open Developer options with a hint, show the
 * keypad when the pairing service appears, pair, come back to the front, connect, run {@code id} through
 * {@link CleanupCommands}, then forget the key here. Forgetting it on the TV is done in Settings → Wireless debugging →
 * Paired devices → "Homeboard" → Forget. With no mDNS answer the keypad asks for the port instead.
 *
 * <p>Evidence: the screen, logcat tag HB_ADB_PROBE and files/adb-self-probe.json in the app's external files. The
 * pairing code and the key are never written anywhere.
 */
public class AdbSelfProbeActivity extends Activity {
    private static final String TAG = "HB_ADB_PROBE";
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final JSONObject result = new JSONObject();
    private final JSONArray steps = new JSONArray();
    private TextView log;
    private AdbServiceWatch watch;
    private String pairHost, connectHost;
    private int pairPort, connectPort;
    private boolean pairing, paired, done;
    private TvAdb adb;
    private boolean started, helperAdded;
    private String helperBefore;
    private int switchBefore;
    private Runnable previousListener;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (getIntent().getBooleanExtra("open_settings_only", false)) {
            // The e2e's last step: Developer options, to forget "Homeboard" under Paired devices.
            startActivity(new android.content.Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS));
            super.finish();
            return;
        }
        log = new TextView(this);
        log.setTextSize(20); log.setTextColor(Color.WHITE); log.setBackgroundColor(Color.rgb(0x10, 0x1c, 0x22));
        log.setPadding(48, 36, 48, 36);
        ScrollView scroll = new ScrollView(this); scroll.addView(log); setContentView(scroll);
        note("Homeboard ADB self-probe · " + version());
        note("Wireless debugging (adb_wifi_enabled) = " + Settings.Global.getInt(getContentResolver(), "adb_wifi_enabled", -1)
                + " · Developer options = " + Settings.Global.getInt(getContentResolver(), Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, -1));
        if (HomeKeyService.pairingOverlay() != null) { note("Home button helper bound: keypad available"); proceed(); return; }
        if (!HomeButton.mayWrite(this)) { finish("fail", "Home button helper is off and WRITE_SECURE_SETTINGS is not granted"); return; }
        // As the real setup does: the helper goes on for pairing only, and off again afterwards.
        String raw = HomeButton.rawList(this), mine = HomeButton.component(this);
        helperBefore = raw; switchBefore = HomeButton.enabledSwitch(this);
        previousListener = HomeKeyService.stateListener;
        HomeKeyService.stateListener = () -> { if (!started && HomeKeyService.pairingOverlay() != null) { note("Home button helper bound after Homeboard turned it on"); proceed(); } };
        android.provider.Settings.Secure.putString(getContentResolver(), android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, AccessibilityList.with(raw, mine));
        android.provider.Settings.Secure.putInt(getContentResolver(), android.provider.Settings.Secure.ACCESSIBILITY_ENABLED, 1);
        helperAdded = true;
        note("Home button helper was off: Homeboard turned it on for pairing");
    }

    private void proceed() {
        if (started) return;
        started = true;
        PairingKeypadOverlay overlay = HomeKeyService.pairingOverlay();
        if (overlay == null) { finish("fail", "Home button helper did not bind"); return; }
        watch = new AdbServiceWatch(this, new AdbServiceWatch.Listener() {
            @Override public void found(String type, String host, int port) {
                note("mDNS " + type + " at own address " + host + ":" + port);
                if (AdbServiceWatch.PAIRING.equals(type)) { pairHost = host; pairPort = port; if (!paired) askCode(); }
                else { connectHost = host; connectPort = port; if (paired && adb == null) connect(); }
            }
            @Override public void lost(String type) {
                note("mDNS lost " + type);
                // The pairing screen closed: its code is gone, so is the keypad; the hint shows until it opens again.
                if (AdbServiceWatch.PAIRING.equals(type) && !paired && !pairing && overlay.keypadShowing())
                    overlay.showHint(getString(R.string.hb_pair_hint_choose), () -> askPort(true));
            }
        });
        watch.start();
        note("Opening Developer options: choose Wireless debugging → Pair device with pairing code");
        overlay.showHint(getString(R.string.hb_pair_hint_choose), () -> askPort(true));
        try {
            startActivity(new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (RuntimeException e) { note("Developer options did not open: " + e); }
    }

    /** Remote: Menu on this screen asks for a port on the keypad when mDNS has not answered. */
    @Override public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_MENU && !paired) { askPort(true); return true; }
        if (keyCode == KeyEvent.KEYCODE_MENU && paired && adb == null) { askPort(false); return true; }
        return super.onKeyDown(keyCode, event);
    }

    private void askPort(boolean forPairing) {
        PairingKeypadOverlay overlay = HomeKeyService.pairingOverlay();
        if (overlay == null) return;
        overlay.showKeypad(PairingKeypad.Field.PORT, getString(R.string.hb_pair_keypad_port), new PairingKeypadOverlay.Listener() {
            @Override public void entered(String value) {
                overlay.hide();
                int port = Integer.parseInt(value);
                note("port typed on the keypad: " + port);
                if (forPairing) { pairHost = "127.0.0.1"; pairPort = port; askCode(); }
                else { connectHost = "127.0.0.1"; connectPort = port; connect(); }
            }
            @Override public void cancelled() { note("port keypad closed with Back"); }
        });
    }

    private void askCode() {
        PairingKeypadOverlay overlay = HomeKeyService.pairingOverlay();
        if (overlay == null || pairing || overlay.keypadShowing()) return;
        note("keypad shown over the pairing screen");
        overlay.showKeypad(PairingKeypad.Field.CODE, getString(R.string.hb_pair_keypad_title), new PairingKeypadOverlay.Listener() {
            @Override public void entered(String code) { pair(overlay, code); }
            @Override public void cancelled() { note("code keypad closed with Back"); }
        });
    }

    private void pair(PairingKeypadOverlay overlay, String code) {
        pairing = true;
        String host = pairHost; int port = pairPort;
        worker.execute(() -> {
            String outcome;
            try {
                TvAdb client = new LibAdbTvAdb(AdbIdentity.load(this));
                try { client.pair("127.0.0.1", port, code); outcome = "paired on 127.0.0.1:" + port; }
                catch (ConnectException loopbackRefused) { client.pair(host, port, code); outcome = "paired on " + host + ":" + port + " (loopback refused)"; }
                client.close();
                String done = outcome;
                main.post(() -> { pairing = false; paired = true; overlay.hide(); note(done); front(); if (connectPort > 0) connect(); else note("waiting for mDNS _adb-tls-connect._tcp; MENU types the port"); });
            } catch (TvAdb.WrongCode wrong) {
                main.post(() -> { pairing = false; note("wrong code: Android shows a new one · " + chain(wrong)); overlay.status(getString(R.string.hb_pair_wrong_code), true); });
            } catch (Throwable e) {
                String why = chain(e);
                main.post(() -> { pairing = false; overlay.hide(); front(); finish("fail", "pairing failed: " + why); });
            }
        });
    }

    private void connect() {
        String host = connectHost; int port = connectPort;
        note("connecting to " + host + ":" + port + " (then 127.0.0.1 if refused)");
        worker.execute(() -> {
            try {
                TvAdb client = new LibAdbTvAdb(AdbIdentity.load(this));
                String used = "127.0.0.1";
                try { client.connect(used, port); }
                catch (ConnectException loopbackRefused) { used = host; client.connect(host, port); }
                adb = client;
                String id = new CleanupCommands(client, Collections.emptySet()).run(CleanupCommands.Command.IDENTITY).trim();
                client.close();
                String where = used;
                main.post(() -> {
                    note("connected on " + where + ":" + port);
                    note("id → " + id);
                    try { result.put("id", id); } catch (Exception ignored) { }
                    AdbIdentity.forget(new File(getNoBackupFilesDir(), AdbIdentity.DIRECTORY));
                    note("key forgotten here; forget \"" + LibAdbTvAdb.DEVICE_NAME + "\" in Settings → Wireless debugging → Paired devices");
                    finish(id.startsWith("uid=2000(shell)") ? "pass" : "fail", id.startsWith("uid=2000(shell)") ? "uid=2000(shell)" : "unexpected id");
                });
            } catch (Throwable e) {
                String why = chain(e);
                main.post(() -> finish("fail", "connect or id failed: " + why));
            }
        });
    }

    private void front() {
        startActivity(new Intent(this, AdbSelfProbeActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT));
    }

    /** The exception and its causes, one line, for the screen (no key material is in any of them). */
    static String chain(Throwable t) {
        StringBuilder b = new StringBuilder();
        for (Throwable c = t; c != null && b.length() < 600; c = c.getCause()) {
            if (b.length() > 0) b.append(" ← ");
            b.append(c.getClass().getSimpleName()).append(": ").append(c.getMessage());
        }
        return b.toString();
    }

    private void note(String line) {
        SimpleDateFormat f = new SimpleDateFormat("HH:mm:ss", Locale.ROOT); f.setTimeZone(TimeZone.getTimeZone("UTC"));
        String stamped = f.format(new Date()) + "Z " + line;
        Log.i(TAG, stamped);
        steps.put(stamped);
        if (log != null) log.append(stamped + "\n");
    }

    private void finish(String status, String detail) {
        if (done) return;
        done = true;
        note("RESULT: " + status.toUpperCase(Locale.ROOT) + " · " + detail);
        try {
            result.put("status", status).put("detail", detail).put("steps", steps).put("version", version());
            Files.write(new File(getExternalFilesDir(null), "adb-self-probe.json").toPath(), result.toString(2).getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) { Log.w(TAG, "could not save the result: " + e); }
        if (watch != null) watch.stop();
        PairingKeypadOverlay overlay = HomeKeyService.pairingOverlay();
        if (overlay != null) overlay.hide();
        if (helperAdded) {
            HomeKeyService.stateListener = previousListener;
            android.provider.Settings.Secure.putString(getContentResolver(), android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, helperBefore == null ? "" : helperBefore);
            if (switchBefore == 0) android.provider.Settings.Secure.putInt(getContentResolver(), android.provider.Settings.Secure.ACCESSIBILITY_ENABLED, 0);
            helperAdded = false;
            note("Home button helper turned off again, as found");
        }
    }

    private String version() {
        try { return getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (Exception e) { return "?"; }
    }

    @Override protected void onDestroy() {
        if (watch != null) watch.stop();
        worker.shutdownNow();
        super.onDestroy();
    }
}
