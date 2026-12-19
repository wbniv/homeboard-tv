package com.gathin.tvhome;

import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.provider.Settings;
import java.io.File;

/**
 * {@link TvCleanupFlow.Device} on the real TV: Settings.Global for Developer options and Wireless debugging, the Home
 * button helper for the keypad, and Android's own screens (docs/plans/2026-12-19-tv-cleanup-on-the-tv.md, step 4).
 * Homeboard never turns Developer options on and never changes the 7-day limit.
 */
final class TvCleanupDevice implements TvCleanupFlow.Device {
    static final String ADB_WIFI = "adb_wifi_enabled";
    private static final String PREFS = "tv-cleanup", PAIRED = "paired", HELPER_ADDED = "helper-added", SWITCH_BEFORE = "switch-before";
    private final Context context;

    TvCleanupDevice(Context context) { this.context = context.getApplicationContext(); }

    private SharedPreferences prefs() { return context.getSharedPreferences(PREFS, 0); }
    private ContentResolver cr() { return context.getContentResolver(); }

    @Override public boolean wirelessDebuggingSupported() { return Build.VERSION.SDK_INT >= 30; }

    @Override public boolean developerOptions() {
        return Settings.Global.getInt(cr(), Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) == 1;
    }

    @Override public boolean wirelessDebugging() { return Settings.Global.getInt(cr(), ADB_WIFI, 0) == 1; }

    @Override public boolean mayWriteSecureSettings() { return HomeButton.mayWrite(context); }

    @Override public boolean setWirelessDebugging(boolean on) {
        try { return Settings.Global.putInt(cr(), ADB_WIFI, on ? 1 : 0); } catch (RuntimeException refused) { return false; }
    }

    @Override public boolean helperRunning() { return HomeKeyService.pairingOverlay() != null; }

    /** With WRITE_SECURE_SETTINGS Homeboard turns its helper on itself; before the first connection it opens Accessibility. */
    @Override public void askForHelper() {
        if (mayWriteSecureSettings()) {
            String raw = HomeButton.rawList(context), mine = HomeButton.component(context);
            if (AccessibilityList.contains(raw, mine)) return;
            try {
                int before = HomeButton.enabledSwitch(context);
                if (Settings.Secure.putString(cr(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, AccessibilityList.with(raw, mine))) {
                    Settings.Secure.putInt(cr(), Settings.Secure.ACCESSIBILITY_ENABLED, 1);
                    prefs().edit().putBoolean(HELPER_ADDED, true).putInt(SWITCH_BEFORE, before).apply();
                    return;
                }
            } catch (RuntimeException refused) { /* fall through to the screen */ }
        }
        pairingTurnedOnByPerson = true;
        open(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
    }

    /** Off again after pairing, unless Home settings → Home button keeps it on; one the household had on stays on. */
    @Override public void restoreHelper() {
        SharedPreferences p = prefs();
        boolean ours = p.getBoolean(HELPER_ADDED, false) || pairingTurnedOnByPerson;
        pairingTurnedOnByPerson = false;
        if (!ours || HomeButton.wanted(context) || !mayWriteSecureSettings()) { p.edit().remove(HELPER_ADDED).remove(SWITCH_BEFORE).apply(); return; }
        String rest = AccessibilityList.without(HomeButton.rawList(context), HomeButton.component(context));
        try {
            Settings.Secure.putString(cr(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, rest);
            if (rest.isEmpty() && p.getInt(SWITCH_BEFORE, -1) == 0) Settings.Secure.putInt(cr(), Settings.Secure.ACCESSIBILITY_ENABLED, 0);
        } catch (RuntimeException refused) { /* left on; harmless, it only filters keys */ }
        p.edit().remove(HELPER_ADDED).remove(SWITCH_BEFORE).apply();
    }

    /** Set when setup found the helper off and sent the person to Accessibility for it. */
    boolean pairingTurnedOnByPerson;

    @Override public void openDeveloperOptions() { open(new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)); }

    @Override public void openAbout() { open(new Intent(Settings.ACTION_DEVICE_INFO_SETTINGS)); }

    void openAppSettings(String pkg) {
        open(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.fromParts("package", pkg, null)));
    }

    private void open(Intent intent) {
        try { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
        catch (RuntimeException unavailable) { /* the screen says what to open by hand */ }
    }

    @Override public boolean paired() {
        return prefs().getBoolean(PAIRED, false) && new File(new File(context.getNoBackupFilesDir(), AdbIdentity.DIRECTORY), "key.sealed").isFile();
    }

    @Override public void setPaired(boolean paired) { prefs().edit().putBoolean(PAIRED, paired).apply(); }
}
