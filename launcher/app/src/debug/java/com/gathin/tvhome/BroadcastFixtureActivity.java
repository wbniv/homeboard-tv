package com.gathin.tvhome;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;

/** Starts the real group screen directly with a packaged fixture for coordinator tests. */
public final class BroadcastFixtureActivity extends BroadcastActivity {
    @Override protected void onCreate(Bundle state) {
        if (state == null) {
            Intent launch = new Intent(getIntent());
            launch.setData(Uri.parse("android.resource://" + getPackageName() + "/raw/broadcast_fixture"));
            setIntent(launch);
        }
        super.onCreate(state);
    }
}
