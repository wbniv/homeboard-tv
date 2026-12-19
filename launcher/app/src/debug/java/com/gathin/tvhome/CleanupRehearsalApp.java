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

    static void inspected(JSONObject snapshot) throws Exception {
        JSONObject packages = snapshot.getJSONObject("packages");
        for (Iterator<String> i = packages.keys(); i.hasNext(); ) {
            String name = i.next();
            JSONObject item = packages.getJSONObject(name);
            String why = CleanupPolicy.noWayBack(name, item, packages.optJSONObject("android"));
            Log.i(TAG, name + " v" + item.optString("version") + " enabled=" + item.optInt("enabled") + " roles=" + item.optJSONArray("roles")
                    + " tv=" + item.opt("came_with_tv") + " signed=" + item.optJSONArray("signatures") + " " + (why.isEmpty() ? "SETTINGS-ENABLE" : why));
        }
        Log.i(TAG, "setup app named by Android: \"" + CleanupInventory.setupPackage() + "\"");
    }

    private CleanupRehearsalApp() { }
}
