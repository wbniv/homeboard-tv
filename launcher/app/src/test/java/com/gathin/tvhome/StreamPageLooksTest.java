package com.gathin.tvhome;

import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.net.Uri;
import android.view.View;
import android.view.ViewGroup;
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

/** Draws the stream page the size it has on a phone, for a person to look at (build/reports/stream-page), and checks no button loses its words. */
@RunWith(RobolectricTestRunner.class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = 34, qualifiers = "w412dp-h915dp-xxhdpi")
public class StreamPageLooksTest {
    private final StreamServiceTest.Screens screens = new StreamServiceTest.Screens();
    private StreamService service;
    @After public void close() { if (service != null) service.onDestroy(); ReflectionHelpers.setStaticField(StreamService.class, "state", StreamState.NONE); }

    private StreamActivity page() {
        StreamActivity page = Robolectric.buildActivity(StreamActivity.class, new Intent()).create().get();
        ReflectionHelpers.setField(page, "remote", service.onBind(new Intent()));
        ReflectionHelpers.setField(page, "video", Uri.parse("content://fixture/video")); ReflectionHelpers.setField(page, "videoName", "The.Traitors.US.S05E09.1080p.mp4"); ReflectionHelpers.setField(page, "videoSize", 2_400_000_000L);
        ReflectionHelpers.callInstanceMethod(page, "show"); return page;
    }
    private void draw(StreamActivity page, String name) throws Exception {
        View content = ((ViewGroup) page.findViewById(android.R.id.content)).getChildAt(0);
        int w = page.getResources().getDisplayMetrics().widthPixels, h = page.getResources().getDisplayMetrics().heightPixels;
        content.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)); content.layout(0, 0, w, h);
        whole(content, name);
        Bitmap shot = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); content.draw(new Canvas(shot));
        File out = new File("build/reports/stream-page"); out.mkdirs();
        try (FileOutputStream png = new FileOutputStream(new File(out, name + ".png"))) { shot.compress(Bitmap.CompressFormat.PNG, 100, png); }
    }
    /** Every button shows all its words on at most two lines. */
    private static void whole(View v, String page) {
        if (v.getVisibility() != View.VISIBLE) return;
        if (v instanceof android.widget.Button b && b.getLayout() != null) {
            assertTrue(page + ": \"" + b.getText() + "\" takes " + b.getLineCount() + " lines", b.getLineCount() <= 2);
            assertTrue(page + ": \"" + b.getText() + "\" is cut off", b.getLayout().getHeight() <= b.getHeight());
        }
        if (v instanceof ViewGroup g) for (int i = 0; i < g.getChildCount(); i++) whole(g.getChildAt(i), page);
    }

    /**
     * The page has 384 x 790 dp on Will's phone: a Pixel 8 Pro's 1008 x 2244 px at 420 dpi, less the status bar and the gesture bar. With one
     * screen or two, and a name that takes two lines, nothing is below the fold (Will, 2026-12-18: "how does this not all fit on one screen?").
     * The pages drawn below are 915 dp tall, which is why they never showed it.
     */
    @Test @Config(sdk = 34, qualifiers = "w384dp-h790dp-420dpi") public void oneOrTwoScreensFitThePhoneWithoutScrolling() throws Exception { fits("phone", 790); }

    /**
     * A screen the size of an iPhone 12's (Will, 2026-12-18: "check size on iPhone 12, too"): 390 x 844 points at 3x, less the 47 at the top and
     * the 34 at the bottom that its notch and home bar take. The app runs on Android only, so this is about the size, shorter than the Pixel's.
     */
    @Test @Config(sdk = 34, qualifiers = "w390dp-h763dp-xxhdpi") public void oneOrTwoScreensFitAScreenTheSizeOfAnIPhone12() throws Exception { fits("iphone12", 763); }

    /**
     * The list of screens after a restart: two remembered TVs, one with a Cast screen at its address, and a lone Cast screen
     * (docs/plans/2026-12-18-stream-screens-remembered.md, verification step 5).
     */
    @Test @Config(sdk = 34, qualifiers = "w384dp-h790dp-420dpi") public void rememberedTvsAndCastScreensFitThePhone() throws Exception { chooserFits("phone", 790); }
    @Test @Config(sdk = 34, qualifiers = "w390dp-h763dp-xxhdpi") public void rememberedTvsAndCastScreensFitAnIPhone12() throws Exception { chooserFits("iphone12", 763); }

    /**
     * The four phone states in the pairing plan's mockups (docs/plans/2026-12-19-prefer-homeboard-pairing.md, verification step 7): paired with
     * Homeboard open; paired but the TV asleep; removed on the TV; a new phone. Drawn as build/reports/stream-page/&lt;language&gt;-&lt;device&gt;-paired-N.png.
     */
    @Test @Config(sdk = 34, qualifiers = "w384dp-h790dp-420dpi") public void pairedStatesFitThePhone() throws Exception { pairedFits("phone", 790); }
    @Test @Config(sdk = 34, qualifiers = "w390dp-h763dp-xxhdpi") public void pairedStatesFitAnIPhone12() throws Exception { pairedFits("iphone12", 763); }

    private static final InetAddress CAST1 = address(61), CAST2 = address(27), KITCHEN = address(39);
    private static InetAddress address(int host) { try { return InetAddress.getByAddress(new byte[]{(byte) 192, (byte) 168, 4, (byte) host}); } catch (Exception e) { throw new AssertionError(e); } }

    private void pairedFits(String device, int heightDp) throws Exception {
        for (String language : new String[]{"en", "th"}) {
            RuntimeEnvironment.setQualifiers("+" + language);
            try (PairingTestTv cast1 = new PairingTestTv("c1"); PairingTestTv cast2 = new PairingTestTv("c2")) {
                PairingKeys.Software keys = new PairingKeys.Software();
                java.util.concurrent.atomic.AtomicReference<String> kept = new java.util.concurrent.atomic.AtomicReference<>("");
                ScreenApprovals.Store store = new ScreenApprovals.Store() { @Override public String load() { return kept.get(); } @Override public void save(String json) { kept.set(json); } };
                java.util.concurrent.atomic.AtomicBoolean awake = new java.util.concurrent.atomic.AtomicBoolean(true);
                ScreenApprovals.Net net = (a, port, path, token, json) -> {
                    if (!awake.get()) throw new java.net.ConnectException("refused");
                    return (a.equals(CAST1) ? cast1 : cast2).net(a).post(a, port, path, token, json);
                };
                ScreenApprovals.Check check = (a, port, id, token) -> net.post(a, port, "/api/status", token, "{}");
                ScreenApprovals scanning = new ScreenApprovals(() -> 0, () -> 1L, Runnable::run, check, net, keys);
                scanning.remember(store);
                scanning.offer("c1", "Cast1", "http://192.168.4.61:" + cast1.port(), cast1.scan("Pixel 8"));
                scanning.offer("c2", "Cast2", "http://192.168.4.27:" + cast2.port(), cast2.scan("Pixel 8"));
                String[][][] states = {
                    {{"Cast2", "hb_stream_approved"}, {"Cast1", "hb_stream_approved"}, {"kitchen", "hb_stream_cast_available"}},
                    {{"Cast2", "hb_stream_cast_not_open"}, {"Cast1", "hb_stream_not_open"}, {"kitchen", "hb_stream_cast_available"}},
                    {{"Cast2", "hb_stream_cast_removed"}, {"kitchen", "hb_stream_cast_available"}},
                    {{"Project Room", "hb_stream_cast_available"}, {"kitchen", "hb_stream_cast_available"}},
                };
                for (int n = 1; n <= 4; n++) {
                    if (n == 2) awake.set(false);
                    if (n == 3) { awake.set(true); scanning.remove("c1"); cast2.phones.removeAll(); }
                    ScreenApprovals approvals = new ScreenApprovals(() -> 0, () -> 1L, Runnable::run, check, net, keys);
                    approvals.remember(n == 4 ? new ScreenApprovals.Store() { @Override public String load() { return ""; } @Override public void save(String json) { } } : store);
                    service = Robolectric.buildService(StreamService.class).create().get();
                    StreamActivity page = page();
                    ScreenFinder finder = new ScreenFinder(page, approvals, () -> { });
                    Map<String, InetAddress> addresses = ReflectionHelpers.getField(finder, "addresses"); Map<String, String> names = ReflectionHelpers.getField(finder, "names");
                    addresses.put("cast:pr", CAST2); names.put("cast:pr", "Project Room");
                    addresses.put("cast:nest", KITCHEN); names.put("cast:nest", "kitchen");
                    ReflectionHelpers.setField(page, "finder", finder);
                    find(page.getWindow().getDecorView(), page.getString(R.string.hb_stream_destination)).performClick();
                    AlertDialog list = ShadowAlertDialog.getLatestAlertDialog();
                    View root = list.getWindow().getDecorView();
                    for (String[] row : states[n - 1]) {
                        String words = row[0] + "\n" + page.getString(page.getResources().getIdentifier(row[1], "string", page.getPackageName()));
                        assertNotNull(language + " state " + n + ": " + words, find(root, words));
                    }
                    View menu = find(root, page.getString(R.string.hb_stream_tv_menu, "Cast2"));
                    assertEquals(language + " state " + n + ": ⋮ only on a paired TV", n <= 2, menu != null);
                    float d = page.getResources().getDisplayMetrics().density;
                    int w = page.getResources().getDisplayMetrics().widthPixels, h = page.getResources().getDisplayMetrics().heightPixels;
                    root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.AT_MOST), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
                    int needs = Math.round(root.getMeasuredHeight() / d);
                    System.out.println("paired screens, " + device + ", " + language + ", state " + n + ": needs " + needs + " dp of " + heightDp);
                    assertTrue(device + ", " + language + ", state " + n + ": the list needs " + needs + " dp of the screen's " + heightDp, root.getMeasuredHeight() <= h);
                    root.layout(0, 0, root.getMeasuredWidth(), root.getMeasuredHeight());
                    Bitmap shot = Bitmap.createBitmap(root.getMeasuredWidth(), root.getMeasuredHeight(), Bitmap.Config.ARGB_8888); root.draw(new Canvas(shot));
                    File out = new File("build/reports/stream-page"); out.mkdirs();
                    try (FileOutputStream png = new FileOutputStream(new File(out, language + "-" + device + "-paired-" + n + ".png"))) { shot.compress(Bitmap.CompressFormat.PNG, 100, png); }
                    list.dismiss(); service.onDestroy();
                }
            }
        }
    }

    /** The visible view whose description or text is exactly these words. */
    private static View find(View root, String value) {
        if (root.getVisibility() != View.VISIBLE) return null;
        CharSequence words = root.getContentDescription() != null ? root.getContentDescription() : root instanceof TextView t ? t.getText() : null;
        if (words != null && words.toString().equals(value)) return root;
        if (root instanceof ViewGroup g) for (int i = 0; i < g.getChildCount(); i++) { View found = find(g.getChildAt(i), value); if (found != null) return found; }
        return null;
    }

    private void chooserFits(String device, int heightDp) throws Exception {
        for (String language : new String[]{"en", "th"}) {
            RuntimeEnvironment.setQualifiers("+" + language);
            service = Robolectric.buildService(StreamService.class).create().get();
            StreamActivity page = page();
            ScreenApprovals approvals = new ScreenApprovals(() -> 0, () -> 1L, Runnable::run, (address, port, id, token) -> new LocalHttp.Answer(403, "{}"));
            String json = "[{\"id\":\"c1\",\"name\":\"Cast1\",\"address\":\"192.168.4.61\",\"port\":8080,\"approved\":1},"
                + "{\"id\":\"c2\",\"name\":\"Cast2\",\"address\":\"192.168.4.27\",\"port\":8080,\"approved\":2}]";
            approvals.remember(new ScreenApprovals.Store() { @Override public String load() { return json; } @Override public void save(String saved) { } });
            ScreenFinder finder = new ScreenFinder(page, approvals, () -> { });
            Map<String, InetAddress> addresses = ReflectionHelpers.getField(finder, "addresses"); Map<String, String> names = ReflectionHelpers.getField(finder, "names");
            addresses.put("cast:pr", InetAddress.getByName("192.168.4.27")); names.put("cast:pr", "Project Room");
            addresses.put("cast:nest", InetAddress.getByName("192.168.4.39")); names.put("cast:nest", "kitchen");
            ReflectionHelpers.setField(page, "finder", finder);
            find(page.getWindow().getDecorView(), page.getString(R.string.hb_stream_destination)).performClick();
            AlertDialog list = ShadowAlertDialog.getLatestAlertDialog();
            View root = list.getWindow().getDecorView();
            assertNotNull(language + ": Cast2 is named after the TV", find(root, "Cast2\n" + page.getString(R.string.hb_stream_cast_scan)));
            assertNotNull(language + ": Cast1 says why it cannot be used", find(root, "Cast1\n" + page.getString(R.string.hb_stream_approval_expired)));
            assertNotNull(language + ": a lone Cast screen keeps its name", find(root, "kitchen\n" + page.getString(R.string.hb_stream_cast_available)));
            float d = page.getResources().getDisplayMetrics().density;
            int w = page.getResources().getDisplayMetrics().widthPixels, h = page.getResources().getDisplayMetrics().heightPixels;
            root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.AT_MOST), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
            int needs = Math.round(root.getMeasuredHeight() / d);
            System.out.println("screen list, " + device + ", " + language + ", 2 remembered TVs and 2 Cast screens: needs " + needs + " dp of " + heightDp);
            assertTrue(device + ", " + language + ": the list needs " + needs + " dp of the screen's " + heightDp, root.getMeasuredHeight() <= h);
            root.layout(0, 0, root.getMeasuredWidth(), root.getMeasuredHeight());
            Bitmap shot = Bitmap.createBitmap(root.getMeasuredWidth(), root.getMeasuredHeight(), Bitmap.Config.ARGB_8888); root.draw(new Canvas(shot));
            File out = new File("build/reports/stream-page"); out.mkdirs();
            try (FileOutputStream png = new FileOutputStream(new File(out, language + "-" + device + "-remembered.png"))) { shot.compress(Bitmap.CompressFormat.PNG, 100, png); }
            list.dismiss(); service.onDestroy();
        }
    }

    private void fits(String device, int heightDp) throws Exception {
        for (String language : new String[]{"en", "th"}) {
            RuntimeEnvironment.setQualifiers("+" + language);
            for (String[] names : new String[][]{{"Project Room"}, {"Project Room", "Bedroom TV"}}) {
                service = Robolectric.buildService(StreamService.class).create().get();
                StreamServiceTest.running(service, screens, names);
                StreamActivity page = page();
                ((TextView) ReflectionHelpers.getField(page, "fileName")).setText("Survivor.S51E13.480p.x264-mSD[EZTVx.to].mkv");
                draw(page, language + "-" + device + "-" + names.length);
                float d = page.getResources().getDisplayMetrics().density;
                int w = page.getResources().getDisplayMetrics().widthPixels, h = page.getResources().getDisplayMetrics().heightPixels;
                View column = ((ViewGroup) ((ViewGroup) ((ViewGroup) page.findViewById(android.R.id.content)).getChildAt(0)).getChildAt(0)).getChildAt(0);
                column.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
                int needs = Math.round(column.getMeasuredHeight() / d);
                System.out.println("stream page, " + device + ", " + language + ", " + names.length + " screen(s): needs " + needs + " dp of " + heightDp);
                assertEquals("the page is as tall as the screen", heightDp, Math.round(h / d));
                assertTrue(device + ", " + language + ", " + names.length + " screen(s): the page needs " + needs + " dp of the screen's " + heightDp, column.getMeasuredHeight() <= h);
                if (names.length == 2) sheet(page, language + "-" + device + "-goto", heightDp);
                service.onDestroy();
            }
        }
    }

    /**
     * Go to a time's sheet fits under the same page, with 1:31:07 typed into a 45:25 video so the longer "only ... long" line shows, and is drawn
     * over the dimmed page as build/reports/stream-page/&lt;language&gt;-&lt;device&gt;-goto.png.
     */
    private void sheet(StreamActivity page, String name, int heightDp) throws Exception {
        ReflectionHelpers.callInstanceMethod(page, "goToTime");
        android.app.Dialog dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog(); assertTrue(name + ": the sheet opens", dialog.isShowing());
        Object open = ReflectionHelpers.getField(page, "goTo"); StreamGoTo typed = ReflectionHelpers.getField(open, "typed");
        for (int d : new int[]{1, 3, 1, 0, 7}) typed.type(d);
        long was = StreamService.state().lengthMs; ReflectionHelpers.setField(StreamService.state(), "lengthMs", 2_725_000L);
        ReflectionHelpers.callInstanceMethod(open, "update");
        View sheet = ((ViewGroup) dialog.findViewById(android.R.id.content)).getChildAt(0);
        float d = page.getResources().getDisplayMetrics().density;
        int w = page.getResources().getDisplayMetrics().widthPixels, h = page.getResources().getDisplayMetrics().heightPixels;
        sheet.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        int sh = sheet.getMeasuredHeight(); sheet.layout(0, 0, w, sh); whole(sheet, name);
        System.out.println("go to a time, " + name + ": needs " + Math.round(sh / d) + " dp of " + heightDp);
        assertTrue(name + ": the sheet needs " + Math.round(sh / d) + " dp of the screen's " + heightDp, sh <= h);
        View content = ((ViewGroup) page.findViewById(android.R.id.content)).getChildAt(0);
        content.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)); content.layout(0, 0, w, h);
        Bitmap shot = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); Canvas canvas = new Canvas(shot);
        content.draw(canvas); canvas.drawColor(0x99000000); canvas.translate(0, h - sh); sheet.draw(canvas);
        File out = new File("build/reports/stream-page"); out.mkdirs();
        try (FileOutputStream png = new FileOutputStream(new File(out, name + ".png"))) { shot.compress(Bitmap.CompressFormat.PNG, 100, png); }
        ReflectionHelpers.setField(StreamService.state(), "lengthMs", was); dialog.dismiss();
    }

    @Test public void drawn() throws Exception {
        for (String language : new String[]{"en", "th"}) {
            RuntimeEnvironment.setQualifiers("+" + language);
            service = Robolectric.buildService(StreamService.class).create().get();
            draw(page(), language + "-1-before");
            new StreamResume(RuntimeEnvironment.getApplication()).note(StreamResume.key("The.Traitors.US.S05E09.1080p.mp4", 2_400_000_000L), 5_147_000, 7_703_000, true);
            StreamActivity again = page(); ReflectionHelpers.callInstanceMethod(again, "select", ReflectionHelpers.ClassParameter.from(String.class, "homeboard:a"), ReflectionHelpers.ClassParameter.from(String.class, "Project Room"));
            ReflectionHelpers.callInstanceMethod(again, "show"); draw(again, language + "-1-continue");
            new StreamResume(RuntimeEnvironment.getApplication()).forget(StreamResume.key("The.Traitors.US.S05E09.1080p.mp4", 2_400_000_000L));
            StreamServiceTest.running(service, screens, "Project Room"); draw(page(), language + "-2-one-screen");
            service.onDestroy(); service = Robolectric.buildService(StreamService.class).create().get();
            StreamSession session = StreamServiceTest.running(service, screens, "Project Room", "Bedroom TV", "Kitchen display");
            session.volume("Bedroom TV", "mute", 0); screens.get("Kitchen display").observer.update(StreamScreens.State.BUSY, ""); StreamServiceTest.look(service);
            draw(page(), language + "-3-three-screens");
            screens.get("Bedroom TV").observer.update(StreamScreens.State.CANNOT_MUTE, ""); StreamServiceTest.look(service); StreamActivity page = page();
            ReflectionHelpers.callInstanceMethod(page, "removeScreen", ReflectionHelpers.ClassParameter.from(StreamScreens.Status.class, StreamService.state().screens.get(0)));
            draw(page, language + "-4-removed");
            service.onDestroy();
        }
    }
}
