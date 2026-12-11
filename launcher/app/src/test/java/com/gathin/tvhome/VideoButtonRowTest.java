package com.gathin.tvhome;

import static org.junit.Assert.*;

import android.content.Intent;
import android.net.Uri;
import android.view.View;
import android.widget.Button;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.util.ReflectionHelpers;

/**
 * The overlay's text buttons collapse to icons when the labelled row does not fit, measured, not by device type
 * (docs/plans/2026-12-11-video-vlc-parity-extras.md). Native graphics, because legacy Robolectric measures all text as 0.
 */
@RunWith(RobolectricTestRunner.class) @Config(sdk = 34, qualifiers = "w1280dp-h720dp") @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class VideoButtonRowTest {
    private FakePlayback fake;

    @Before public void setUp() {
        RuntimeEnvironment.getApplication().deleteDatabase("videos.db");
        fake = new FakePlayback();
        VideoPlayerActivity.engineFactory = context -> fake;
    }
    @After public void tearDown() { VideoPlayerActivity.engineFactory = VideoEngine::new; }

    private VideoPlayerActivity.ButtonRow rowAt(VideoPlayerActivity a, int width) {
        View decor = a.getWindow().getDecorView();
        decor.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(720, View.MeasureSpec.EXACTLY));
        decor.layout(0, 0, width, 720);
        return ReflectionHelpers.getField(a, "buttons");
    }

    private static Button tracks(VideoPlayerActivity.ButtonRow row) {
        for (int i = 0; i < row.getChildCount(); i++)
            if (row.getChildAt(i) instanceof Button b && "Audio and subtitles".contentEquals(b.getContentDescription())) return b;
        throw new AssertionError("no Audio and subtitles button");
    }

    @Test public void aWideScreenShowsLabelsAndANarrowOneIcons() {
        VideoPlayerActivity a = Robolectric.buildActivity(VideoPlayerActivity.class, new Intent(Intent.ACTION_VIEW, Uri.parse("https://example.org/a.mp4")))
                .create().start().resume().visible().get();
        ReflectionHelpers.callInstanceMethod(a, "showOverlay", ReflectionHelpers.ClassParameter.from(boolean.class, false));   // a GONE row is never measured
        VideoPlayerActivity.ButtonRow row = rowAt(a, 1280);
        assertFalse(row.compact());
        assertEquals("Audio and subtitles", tracks(row).getText().toString());

        row = rowAt(a, 480);
        assertTrue(row.compact());
        assertEquals("🎧", tracks(row).getText().toString());
        assertEquals("Audio and subtitles", tracks(row).getContentDescription().toString());   // the name stays for the focus label

        row = rowAt(a, 1280);
        assertFalse(row.compact());                                                                // and it comes back
        assertEquals("Audio and subtitles", tracks(row).getText().toString());
    }
}
