package com.gathin.tvhome;

import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.net.Uri;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.TextView;
import java.io.File;
import java.io.FileOutputStream;
import java.net.InetAddress;
import java.util.Map;
import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowAlertDialog;
import org.robolectric.util.ReflectionHelpers;
import static org.junit.Assert.*;

/**
 * An H.265 video and the kitchen Nest Hub Max: its row says it can't play H.265 and is not offered, in the screen list and under Add a
 * screen, in English and Thai; Project Room (a Chromecast with Google TV) and a screen of unknown model are offered; a failure names the
 * receiver's reason (docs/plans/2026-12-18-screens-that-cannot-play.md, verification steps 4 and 5). The lists are drawn as
 * build/reports/stream-page/&lt;language&gt;-&lt;device&gt;-cannot-play-&lt;list&gt;.png.
 */
@RunWith(RobolectricTestRunner.class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = 34, qualifiers = "w384dp-h790dp-420dpi")
public class StreamCannotPlayTest {
    private final StreamServiceTest.Screens screens = new StreamServiceTest.Screens();
    private StreamService service;
    @After public void close() { if (service != null) service.onDestroy(); ReflectionHelpers.setStaticField(StreamService.class, "state", StreamState.NONE); }

    /** The page with an H.265 video chosen and three Cast screens found: Project Room, kitchen and a TV of a model the table lacks. */
    private StreamActivity page() throws Exception {
        StreamActivity page = Robolectric.buildActivity(StreamActivity.class, new Intent()).create().get();
        ReflectionHelpers.setField(page, "remote", service.onBind(new Intent()));
        ReflectionHelpers.setField(page, "video", Uri.parse("content://fixture/video")); ReflectionHelpers.setField(page, "videoName", "The.Traitors.US.S05E09.mp4");
        ReflectionHelpers.setField(page, "videoSize", 1_400_000_000L);
        ReflectionHelpers.setField(page, "codecs", new VideoCodecs("video/hevc", "audio/mp4a-latm"));
        ScreenApprovals approvals = new ScreenApprovals(() -> 0, () -> 1L, Runnable::run, (address, port, id, token) -> new LocalHttp.Answer(403, "{}"));
        ScreenFinder finder = new ScreenFinder(page, approvals, () -> { });
        Map<String, InetAddress> addresses = ReflectionHelpers.getField(finder, "addresses");
        Map<String, String> names = ReflectionHelpers.getField(finder, "names"), models = ReflectionHelpers.getField(finder, "models");
        addresses.put("cast:pr", InetAddress.getByName("192.168.4.27")); names.put("cast:pr", "Project Room"); models.put("cast:pr", "Chromecast HD");
        addresses.put("cast:bed", InetAddress.getByName("192.168.4.61")); names.put("cast:bed", "Bedroom TV"); models.put("cast:bed", "Chromecast");
        addresses.put("cast:nest", InetAddress.getByName("192.168.4.39")); names.put("cast:nest", "kitchen"); models.put("cast:nest", "Google Nest Hub Max");
        ReflectionHelpers.setField(page, "finder", finder);
        ReflectionHelpers.callInstanceMethod(page, "show");
        return page;
    }

    private static View find(View root, String value) {
        if (root.getVisibility() != View.VISIBLE) return null;
        CharSequence words = root.getContentDescription() != null ? root.getContentDescription() : root instanceof TextView t ? t.getText() : null;
        if (words != null && words.toString().equals(value)) return root;
        if (root instanceof ViewGroup g) for (int i = 0; i < g.getChildCount(); i++) { View found = find(g.getChildAt(i), value); if (found != null) return found; }
        return null;
    }

    /** The list opened by this button: kitchen marked and not offered, the others offered; it fits the screen. */
    private void list(StreamActivity page, int button, String language, String device, String what) throws Exception {
        find(page.getWindow().getDecorView(), page.getString(button)).performClick();
        AlertDialog list = ShadowAlertDialog.getLatestAlertDialog();
        View root = list.getWindow().getDecorView();
        String cannot = page.getString(R.string.hb_stream_cannot_play_codec_video, "H.265");
        CheckBox kitchen = (CheckBox) find(root, "kitchen\n" + cannot);
        assertNotNull(language + ", " + what + ": the kitchen says why", kitchen);
        assertFalse(language + ", " + what + ": the kitchen is not offered", kitchen.isEnabled());
        CheckBox pr = (CheckBox) find(root, "Project Room\n" + page.getString(R.string.hb_stream_cast_available));
        CheckBox bed = (CheckBox) find(root, "Bedroom TV\n" + page.getString(R.string.hb_stream_cast_available));
        if (what.equals("add")) assertNull("Project Room plays it already", pr);
        else { assertNotNull(language + ": Project Room is offered", pr); assertTrue(pr.isEnabled()); }
        assertNotNull(language + ", " + what + ": a model nobody knows is offered", bed); assertTrue(bed.isEnabled());
        if (language.equals("th")) assertEquals("เล่นวิดีโอ H.265 ไม่ได้", cannot); else assertEquals("Can’t play H.265 video", cannot);
        float d = page.getResources().getDisplayMetrics().density;
        int w = page.getResources().getDisplayMetrics().widthPixels, h = page.getResources().getDisplayMetrics().heightPixels;
        root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.AT_MOST), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        System.out.println("cannot play, " + what + ", " + device + ", " + language + ": needs " + Math.round(root.getMeasuredHeight() / d) + " dp of " + Math.round(h / d));
        assertTrue(device + ", " + language + ", " + what + ": the list fits", root.getMeasuredHeight() <= h);
        root.layout(0, 0, root.getMeasuredWidth(), root.getMeasuredHeight());
        Bitmap shot = Bitmap.createBitmap(root.getMeasuredWidth(), root.getMeasuredHeight(), Bitmap.Config.ARGB_8888); root.draw(new Canvas(shot));
        File out = new File("build/reports/stream-page"); out.mkdirs();
        try (FileOutputStream png = new FileOutputStream(new File(out, language + "-" + device + "-cannot-play-" + what + ".png"))) { shot.compress(Bitmap.CompressFormat.PNG, 100, png); }
        list.dismiss();
    }

    private void everywhere(String device) throws Exception {
        for (String language : new String[]{"en", "th"}) {
            RuntimeEnvironment.setQualifiers("+" + language);
            service = Robolectric.buildService(StreamService.class).create().get();
            list(page(), R.string.hb_stream_destination, language, device, "choose");
            StreamServiceTest.running(service, screens, "cast:pr");
            list(page(), R.string.hb_stream_add, language, device, "add");
            service.onDestroy(); ReflectionHelpers.setStaticField(StreamService.class, "state", StreamState.NONE);
        }
    }

    @Test public void theKitchenSaysWhyAndIsNotOffered() throws Exception { everywhere("phone"); }
    @Test @Config(sdk = 34, qualifiers = "w390dp-h763dp-xxhdpi") public void theListsFitAScreenTheSizeOfAnIPhone12() throws Exception { everywhere("iphone12"); }

    /** A screen chosen before the video was cannot start it: the page says which and why, and Start stays off. */
    @Test public void aChosenScreenThatCannotPlayKeepsStartOff() throws Exception {
        service = Robolectric.buildService(StreamService.class).create().get();
        StreamActivity page = page();
        ReflectionHelpers.callInstanceMethod(page, "select", ReflectionHelpers.ClassParameter.from(String.class, "cast:nest"), ReflectionHelpers.ClassParameter.from(String.class, "kitchen"));
        ReflectionHelpers.callInstanceMethod(page, "show");
        String why = page.getString(R.string.hb_stream_named_reason, "kitchen", page.getString(R.string.hb_stream_cannot_play_codec_video, "H.265"));
        assertEquals("kitchen: Can’t play H.265 video", why);
        assertNotNull("the page says which and why", find(page.getWindow().getDecorView(), why));
        View start = ReflectionHelpers.getField(page, "start"); assertFalse("Start stays off", start.isEnabled());
        ReflectionHelpers.setField(page, "codecs", new VideoCodecs("video/avc", "audio/mp4a-latm"));
        ReflectionHelpers.callInstanceMethod(page, "show");
        assertNull("an H.264 video it can play", find(page.getWindow().getDecorView(), why));
    }

    /** A screen that still fails names the receiver's reason in its row (plan part 4). */
    @Test public void aFailureNamesItsReason() throws Exception {
        for (String language : new String[]{"en", "th"}) {
            RuntimeEnvironment.setQualifiers("+" + language);
            service = Robolectric.buildService(StreamService.class).create().get();
            StreamServiceTest.running(service, screens, "Project Room", "Bedroom TV");
            StreamActivity page = page();
            String reason = page.getString(ScreenCodecs.failure(com.google.android.gms.cast.MediaError.DetailedErrorCode.MEDIA_DECODE));
            screens.get("Bedroom TV").observer.update(StreamScreens.State.FAILED, reason); StreamServiceTest.look(service);
            ReflectionHelpers.callInstanceMethod(page, "show");
            assertNotNull(language + ": the row names the reason", find(page.getWindow().getDecorView(), reason));
            service.onDestroy(); ReflectionHelpers.setStaticField(StreamService.class, "state", StreamState.NONE);
        }
    }
}
