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
import java.util.List;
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
 * The stream page for an MKV with Dolby audio, the plan's mockups 2 and 3 (docs/plans/2026-12-19-mkv-dolby-audio.md, verification steps 2
 * and 3), in English and Thai, at 384 x 790 dp (the Pixel 8 Pro) and 390 x 763 dp (an iPhone 12's size): the conversion's progress while a
 * Homeboard TV already plays, and a phone without a Dolby decoder, whose Cast screens say why and are not offered. Drawn as
 * build/reports/stream-page/&lt;language&gt;-&lt;device&gt;-dolby-&lt;state&gt;.png.
 */
@RunWith(RobolectricTestRunner.class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = 34, qualifiers = "w384dp-h790dp-420dpi")
public class StreamDolbyAudioPageTest {
    private StreamService service;
    @After public void close() { if (service != null) service.onDestroy(); ReflectionHelpers.setStaticField(StreamService.class, "state", StreamState.NONE); }

    private static final String FILM = "Night Train (2019) 1080p.mkv";

    private static StreamScreens.Status status(String id, String name, StreamScreens.State state) {
        return new StreamScreens.Status(id, name, state, "", StreamScreens.SeekState.NONE, -1, "", 0, 0, 0, false, -1, false, false, false, false, "", -1);
    }

    /** An x264 + E-AC-3 film's plan, on a phone with or without Dolby's decoder. */
    private static MkvPlan plan(boolean decoder) {
        MatroskaTracks.Summary tracks = new MatroskaTracks.Summary();
        tracks.video = 1; tracks.audio = 1; tracks.videoCodec = MkvPlan.AVC; tracks.audioCodec = MkvPlan.EAC3;
        return MkvPlan.of(tracks, mime -> decoder);
    }

    private StreamActivity page(MkvPlan plan) throws Exception {
        StreamActivity page = Robolectric.buildActivity(StreamActivity.class, new Intent()).create().get();
        ReflectionHelpers.setField(page, "remote", service.onBind(new Intent()));
        ReflectionHelpers.setField(page, "video", Uri.parse("content://fixture/video")); ReflectionHelpers.setField(page, "videoName", FILM);
        ReflectionHelpers.setField(page, "videoSize", 4_600_000_000L);
        ReflectionHelpers.setField(page, "codecs", new VideoCodecs("video/avc", "audio/eac3"));
        ReflectionHelpers.setField(page, "selectionPlan", plan); ReflectionHelpers.setField(page, "selectionAssessment", plan.label(page));
        ScreenApprovals approvals = new ScreenApprovals(() -> 0, () -> 1L, Runnable::run, (address, port, id, token) -> new LocalHttp.Answer(403, "{}"));
        ScreenFinder finder = new ScreenFinder(page, approvals, () -> { });
        Map<String, InetAddress> addresses = ReflectionHelpers.getField(finder, "addresses");
        Map<String, String> names = ReflectionHelpers.getField(finder, "names"), models = ReflectionHelpers.getField(finder, "models");
        addresses.put("cast:nest", InetAddress.getByName("192.168.4.39")); names.put("cast:nest", "kitchen"); models.put("cast:nest", "Google Nest Hub Max");
        addresses.put("cast:pr", InetAddress.getByName("192.168.4.27")); names.put("cast:pr", "Project Room"); models.put("cast:pr", "Chromecast HD");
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

    /** Measures {@code root} at the screen's width; it must fit the screen's height. Draws it. */
    private static void fits(StreamActivity page, View root, boolean exactWidth, String name) throws Exception {
        float d = page.getResources().getDisplayMetrics().density;
        int w = page.getResources().getDisplayMetrics().widthPixels, h = page.getResources().getDisplayMetrics().heightPixels;
        root.measure(View.MeasureSpec.makeMeasureSpec(w, exactWidth ? View.MeasureSpec.EXACTLY : View.MeasureSpec.AT_MOST), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        int needs = Math.round(root.getMeasuredHeight() / d);
        System.out.println(name + ": needs " + needs + " dp of " + Math.round(h / d));
        assertTrue(name + ": needs " + needs + " dp of " + Math.round(h / d), root.getMeasuredHeight() <= h);
        root.layout(0, 0, root.getMeasuredWidth(), root.getMeasuredHeight());
        Bitmap shot = Bitmap.createBitmap(root.getMeasuredWidth(), root.getMeasuredHeight(), Bitmap.Config.ARGB_8888); root.draw(new Canvas(shot));
        File out = new File("build/reports/stream-page"); out.mkdirs();
        try (FileOutputStream png = new FileOutputStream(new File(out, name + ".png"))) { shot.compress(Bitmap.CompressFormat.PNG, 100, png); }
    }

    /** Mockup 2: the kitchen waits for the conversion with a percentage and the time left, while Bedroom TV already plays. */
    private void preparing(String device) throws Exception {
        for (String language : new String[]{"en", "th"}) {
            RuntimeEnvironment.setQualifiers("+" + language);
            service = Robolectric.buildService(StreamService.class).create().get();
            ReflectionHelpers.setStaticField(StreamService.class, "state", new StreamState(StreamState.Phase.LIVE, FILM, "", 4_600_000_000L, 0,
                List.of(status("homeboard:b", "Bedroom TV", StreamScreens.State.PLAYING), status("cast:nest", "kitchen", StreamScreens.State.PREPARING)),
                0, 7_620_000, -1, 0, 0, new StreamSource.Preparing(true, 37, 180_000)));
            StreamActivity page = page(plan(true));
            ReflectionHelpers.setField(page, "selectionAssessment", null); ReflectionHelpers.callInstanceMethod(page, "show");   // as begin() leaves it
            View content = page.getWindow().getDecorView();
            String words = StreamService.preparing(page, new StreamSource.Preparing(true, 37, 180_000));
            assertEquals(language.equals("th") ? "กำลังแปลงเสียง Dolby เป็นสเตอริโอ · 37% · เหลืออีกราว 3\u00a0นาที"
                : "Converting the Dolby audio to stereo · 37\u00a0% · about 3\u00a0min left", words);
            assertNotNull(language + ": the card says how far", find(content, words));
            String row = page.getString(R.string.hb_stream_preparing_title) + " · " + page.getString(R.string.hb_stream_percent, 37);
            assertNotNull(language + ": the kitchen's row says how far", find(content, row));
            View column = ((ViewGroup) ((ViewGroup) ((ViewGroup) page.findViewById(android.R.id.content)).getChildAt(0)).getChildAt(0)).getChildAt(0);
            fits(page, column, true, language + "-" + device + "-dolby-preparing");
            service.onDestroy(); service = null; ReflectionHelpers.setStaticField(StreamService.class, "state", StreamState.NONE);
        }
    }

    /** Mockup 3: a phone without a Dolby decoder. The page says so; the kitchen says why and cannot be ticked; Start stays off for it. */
    private void noDecoder(String device) throws Exception {
        for (String language : new String[]{"en", "th"}) {
            RuntimeEnvironment.setQualifiers("+" + language);
            service = Robolectric.buildService(StreamService.class).create().get();
            StreamActivity page = page(plan(false));
            find(page.getWindow().getDecorView(), page.getString(R.string.hb_stream_destination)).performClick();
            AlertDialog list = ShadowAlertDialog.getLatestAlertDialog();
            View root = list.getWindow().getDecorView();
            String cannot = page.getString(R.string.hb_stream_cannot_play_codec_audio, "Dolby Digital Plus");
            assertEquals(language.equals("th") ? "เล่นเสียง Dolby Digital Plus ไม่ได้" : "Can’t play Dolby Digital Plus audio", cannot);
            for (String cast : new String[]{"kitchen", "Project Room"}) {
                CheckBox box = (CheckBox) find(root, cast + "\n" + cannot);
                assertNotNull(language + ": " + cast + " says why", box); assertFalse(language + ": " + cast + " is not offered", box.isEnabled());
            }
            fits(page, root, false, language + "-" + device + "-dolby-no-decoder-list");
            list.dismiss();
            ReflectionHelpers.callInstanceMethod(page, "select", ReflectionHelpers.ClassParameter.from(String.class, "cast:nest"), ReflectionHelpers.ClassParameter.from(String.class, "kitchen"));
            ReflectionHelpers.callInstanceMethod(page, "show");
            assertNotNull(language + ": the page says the phone cannot", find(page.getWindow().getDecorView(), page.getString(R.string.hb_folder_no_dolby_decoder)));
            View start = ReflectionHelpers.getField(page, "start"); assertFalse(language + ": Start stays off for the kitchen", start.isEnabled());
            service.onDestroy(); service = null;
        }
    }

    @Test public void theConversionsProgressFitsThePhone() throws Exception { preparing("phone"); }
    @Test @Config(sdk = 34, qualifiers = "w390dp-h763dp-xxhdpi") public void theConversionsProgressFitsAnIPhone12() throws Exception { preparing("iphone12"); }
    @Test public void aPhoneWithoutADolbyDecoderSaysSoAndFits() throws Exception { noDecoder("phone"); }
    @Test @Config(sdk = 34, qualifiers = "w390dp-h763dp-xxhdpi") public void aPhoneWithoutADolbyDecoderFitsAnIPhone12() throws Exception { noDecoder("iphone12"); }
}
