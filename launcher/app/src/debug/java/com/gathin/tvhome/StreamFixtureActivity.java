package com.gathin.tvhome;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;

/** Opens the real stream page with a packaged video already chosen, for coordinator tests. */
public final class StreamFixtureActivity extends StreamActivity {
    @Override protected void onCreate(Bundle state) {
        if (state == null) setIntent(new Intent(Intent.ACTION_SEND).setData(Uri.parse("android.resource://" + getPackageName() + "/raw/stream_fixture")));
        super.onCreate(state);
        videoName = "Stream fixture.mp4"; show();
    }
}
