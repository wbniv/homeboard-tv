package com.gathin.tvhome;

import android.util.Log;
import java.util.Iterator;
import org.json.JSONObject;

/**
 * Debug builds only (src/release has the same class, empty): the one app TV cleanup may switch off although it did not come
 * with the TV, made for the rehearsal on a test TV (dev/tv-cleanup-e2e.cjs), and what an inspection writes to the log.
 */
final class CleanupRehearsalApp {
    static final String NAME = "org.example.rehearsal";
    private static final String TAG = "TvCleanupApps";
    /** Set by CleanupMeasureActivity: the next inspection also runs {@link #MEASURE}, once. */
    static volatile boolean measure;

    /** Read-only, fixed, and only here: what the first review of a TV's own apps needs to know about that TV. */
    private static final String[][] MEASURE = {
            {"setup-package", "cmd overlay lookup android android:string/config_deviceProvisioningPackage", ".*"},
            {"memory", "cat /proc/meminfo", "(MemTotal|MemAvailable|MemFree|SwapTotal|SwapFree).*"},
            {"processes", "dumpsys meminfo", "\\s*[0-9,]+K: .*|Total .*|\\s*(Free|Used|Lost) RAM.*"},
            {"storage", "df -k /data", ".*"},
            {"services", "dumpsys activity services", "\\s*\\* ServiceRecord.*|.*ConnectionRecord.*"},
            {"providers", "dumpsys activity providers", "\\s*\\* ContentProviderRecord.*|\\s*->.*"},
    };

    static void inspected(JSONObject snapshot, TvAdb adb) throws Exception {
        JSONObject packages = snapshot.getJSONObject("packages");
        for (Iterator<String> i = packages.keys(); i.hasNext(); ) {
            String name = i.next();
            JSONObject item = packages.getJSONObject(name);
            String why = CleanupPolicy.noWayBack(name, item, packages.optJSONObject("android"));
            Log.i(TAG, name + " v" + item.optString("version") + " enabled=" + item.optInt("enabled") + " roles=" + item.optJSONArray("roles")
                    + " tv=" + item.opt("came_with_tv") + " signed=" + item.optJSONArray("signatures") + " " + (why.isEmpty() ? "SETTINGS-ENABLE" : why));
        }
        Log.i(TAG, "setup app named by Android: \"" + CleanupInventory.setupPackage() + "\"");
        if (!measure) return;
        measure = false;
        for (String[] one : MEASURE) {
            for (String line : adb.shell(one[1]).split("\\r?\\n")) if (!line.trim().isEmpty() && line.matches(one[2])) Log.i("TvCleanupMeasure", one[0] + "| " + line.trim());
        }
        Log.i("TvCleanupMeasure", "done");
    }

    private CleanupRehearsalApp() { }
}
