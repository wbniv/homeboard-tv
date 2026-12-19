package com.gathin.tvhome;

import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.SeekBar;
import android.widget.TextView;
import java.net.InetAddress;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowAlertDialog;
import org.robolectric.shadows.ShadowInstrumentation;
import org.robolectric.util.ReflectionHelpers;
import static org.junit.Assert.*;

/**
 * The stream page without touch: a keyboard's arrows and Enter, and a screen reader, reach each screen's volume and Mute
 * (docs/plans/2026-12-19-stream-volume-checks.md). The page is laid out at a Pixel's size, because focus moves by position.
 */
@RunWith(RobolectricTestRunner.class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = 34, qualifiers = "w384dp-h790dp-420dpi")
public class StreamKeysTest {
    private static final int UP = KeyEvent.KEYCODE_DPAD_UP, DOWN = KeyEvent.KEYCODE_DPAD_DOWN, LEFT = KeyEvent.KEYCODE_DPAD_LEFT, RIGHT = KeyEvent.KEYCODE_DPAD_RIGHT, OK = KeyEvent.KEYCODE_DPAD_CENTER;
    private final StreamServiceTest.Screens screens = new StreamServiceTest.Screens();
    private StreamService service; private StreamActivity page; private ActivityController<StreamActivity> opened; private ScreenFinder finder; private ScreenApprovals approvals;

    @Before public void open() throws Exception {
        service = Robolectric.buildService(StreamService.class).create().get();
        ShadowInstrumentation.getInstrumentation().setInTouchMode(false);   // keys move a focus only outside touch mode; a page without a window counts as in it
        opened = Robolectric.buildActivity(StreamActivity.class, new Intent()).setup(); page = opened.get();
        assertFalse("the page takes keys", page.getWindow().getDecorView().isInTouchMode());
        ReflectionHelpers.setField(page, "remote", service.onBind(new Intent()));
        ReflectionHelpers.setField(page, "video", Uri.parse("content://fixture/video")); ReflectionHelpers.setField(page, "videoName", "film.mp4"); ReflectionHelpers.setField(page, "videoSize", 21_000_000L);
        approvals = new ScreenApprovals(() -> 0, () -> 1L, Runnable::run, (address, port, id, token) -> new LocalHttp.Answer(403, "{}"));
        finder = new ScreenFinder(page, approvals, () -> { });
        Map<String, InetAddress> addresses = ReflectionHelpers.getField(finder, "addresses"); Map<String, String> names = ReflectionHelpers.getField(finder, "names");
        for (String name : new String[]{"Project Room", "kitchen", "Bedroom TV"}) { addresses.put("cast:" + name, InetAddress.getByName("127.0.0.1")); names.put("cast:" + name, name); }
        ReflectionHelpers.setField(page, "finder", finder); show();
    }
    @After public void close() { service.onDestroy(); ReflectionHelpers.setStaticField(StreamService.class, "state", StreamState.NONE); }

    private void show() { ReflectionHelpers.callInstanceMethod(page, "show"); Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ZERO); }
    private View root() { return page.getWindow().getDecorView(); }
    private void layOut(View root) {
        int w = page.getResources().getDisplayMetrics().widthPixels, h = page.getResources().getDisplayMetrics().heightPixels;
        boolean whole = root == root();
        root.measure(View.MeasureSpec.makeMeasureSpec(w, whole ? View.MeasureSpec.EXACTLY : View.MeasureSpec.AT_MOST), View.MeasureSpec.makeMeasureSpec(h, whole ? View.MeasureSpec.EXACTLY : View.MeasureSpec.AT_MOST));
        root.layout(0, 0, root.getMeasuredWidth(), root.getMeasuredHeight());
    }
    private static String name(View v) {
        if (v == null) return "nothing";
        CharSequence words = v.getContentDescription() != null ? v.getContentDescription() : v instanceof TextView t ? t.getText() : v.getClass().getSimpleName();
        return words.toString().split("\n")[0];
    }
    /** One key press, as ViewRootImpl handles it: the focused view first, then a move of the focus, and the first arrow only shows the focus. */
    private void press(View root, int key) {
        layOut(root);
        View focused = root.findFocus();
        if (focused == null) { root.restoreDefaultFocus(); return; }
        boolean used = root.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, key)); root.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, key));
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ZERO);
        if (used || key == OK) return;
        int way = key == UP ? View.FOCUS_UP : key == DOWN ? View.FOCUS_DOWN : key == LEFT ? View.FOCUS_LEFT : View.FOCUS_RIGHT;
        View next = focused.focusSearch(way);
        if (next != null && next != focused) next.requestFocus(way);
    }
    private final List<String> path = new ArrayList<>();
    private String press(View root, int key, String shown) { press(root, key); String at = name(root.findFocus()); path.add(shown + " " + at); return at; }
    /** Presses one arrow until that control has the focus, and fails with the way it went. */
    private View reach(View root, int key, String control) {
        String shown = key == UP ? "↑" : key == DOWN ? "↓" : key == LEFT ? "←" : "→";
        for (int i = 0; i < 25; i++) { if (name(root.findFocus()).equals(control)) return root.findFocus(); press(root, key, shown); }
        throw new AssertionError(control + " is not reached: " + String.join(", ", path));
    }

    @Test public void aScreenIsChosenAndTheVideoStartedWithKeysOnly() {
        reach(root(), DOWN, page.getString(R.string.hb_stream_destination)); press(root(), OK);
        AlertDialog list = ShadowAlertDialog.getLatestAlertDialog(); View dialog = list.getWindow().getDecorView();
        CheckBox kitchen = (CheckBox) reach(dialog, DOWN, "kitchen"); press(dialog, OK, "OK");
        assertTrue("OK ticks it", kitchen.isChecked());
        for (int i = 0; i < 6 && !(dialog.findFocus() instanceof Button b && !(b instanceof CheckBox)); i++) press(dialog, DOWN, "↓");
        reach(dialog, RIGHT, page.getString(R.string.hb_stream_use)); press(dialog, OK, "OK");
        assertFalse(list.isShowing());
        reach(root(), DOWN, page.getString(R.string.hb_stream_start, "kitchen"));
        System.out.println("keys, choose and start: " + String.join(", ", path));
    }
    @Test public void downPassesEveryControlOfOneScreenInOrder() throws Exception { order("kitchen"); }
    @Test public void downPassesEveryControlOfTwoScreensInOrder() throws Exception { order("kitchen", "Bedroom TV"); }
    @Test @Config(qualifiers = "+th") public void theOrderIsTheSameInThai() throws Exception {
        assertEquals("ปิดเสียง", page.getString(R.string.hb_stream_mute)); order("kitchen", "Bedroom TV");
    }
    /** A page taller than the screen moves the focus itself, by the ids only (ScrollView.arrowScroll). */
    @Test @Config(qualifiers = "w384dp-h360dp-420dpi") public void theOrderIsTheSameWhenThePageScrolls() throws Exception { order("kitchen", "Bedroom TV"); }

    /** Down from the transport to the last button and Up again; a screen reader goes by the layout, which has the same order and nothing overrides it. */
    private void order(String... names) throws Exception {
        StreamServiceTest.running(service, screens, names); show(); layOut(root());
        List<String> expected = new ArrayList<>();
        for (String screen : names) {
            if (names.length > 1) expected.add(page.getString(R.string.hb_stream_remove_named, screen));
            expected.add(page.getString(R.string.hb_stream_volume, screen)); expected.add(page.getString(R.string.hb_stream_mute_named, screen));
        }
        expected.add(page.getString(R.string.hb_stream_add)); if (names.length == 1) expected.add(page.getString(R.string.hb_stream_change)); expected.add(page.getString(R.string.hb_stream_choose_another));
        String transport = page.getString(R.string.hb_stream_vtr_pause);
        assertTrue(find(root(), transport).requestFocus());
        List<String> down = new ArrayList<>(); for (int i = 0; i < expected.size(); i++) down.add(press(root(), DOWN, "↓"));
        assertEquals(expected, down);
        List<String> up = new ArrayList<>(); for (int i = 0; i < expected.size(); i++) up.add(press(root(), UP, "↑"));
        List<String> back = new ArrayList<>(expected); back.remove(back.size() - 1); java.util.Collections.reverse(back); back.add(transport);
        assertEquals(back, up);
        List<String> read = new ArrayList<>();
        for (String control : expected) { View v = find(root(), control); assertEquals(control, View.NO_ID, v.getAccessibilityTraversalBefore()); assertEquals(control, View.NO_ID, v.getAccessibilityTraversalAfter()); }
        inLayout(root(), expected, read); assertEquals("a screen reader's order", expected, read);
        System.out.println("keys, " + names.length + " screen(s): " + String.join(", ", path));
    }
    private static View find(View v, String name) {
        if (v.getVisibility() != View.VISIBLE) return null;
        if (v.isFocusable() && name(v).equals(name)) return v;
        if (v instanceof ViewGroup g) for (int i = 0; i < g.getChildCount(); i++) { View found = find(g.getChildAt(i), name); if (found != null) return found; }
        return null;
    }
    private static void inLayout(View v, List<String> wanted, List<String> read) {
        if (v.getVisibility() != View.VISIBLE) return;
        if (v.isFocusable() && wanted.contains(name(v))) read.add(name(v));
        if (v instanceof ViewGroup g) for (int i = 0; i < g.getChildCount(); i++) inLayout(g.getChildAt(i), wanted, read);
    }

    @Test public void leftAndRightTurnTheSliderAndOkOnMuteMutesAndUnmutes() throws Exception {
        StreamServiceTest.running(service, screens, "kitchen", "Bedroom TV"); show(); layOut(root());
        for (String screen : new String[]{"kitchen", "Bedroom TV"}) {
            SeekBar slider = (SeekBar) find(root(), page.getString(R.string.hb_stream_volume, screen)); assertTrue(slider.requestFocus()); assertEquals(50, slider.getProgress());
            press(root(), LEFT); press(root(), LEFT); press(root(), RIGHT);
            assertEquals("one press is one step of 5", List.of("set=45", "set=40", "set=45"), screens.get(screen).commands);
            assertEquals("and the slider keeps the focus", slider, root().findFocus());
            assertEquals(page.getString(R.string.hb_stream_mute_named, screen), press(root(), DOWN, "↓"));
            press(root(), OK); assertEquals("mute=0", screens.get(screen).commands.get(3)); assertEquals(page.getString(R.string.hb_stream_unmute_named, screen), name(root().findFocus()));
            press(root(), OK); assertEquals("unmute=0", screens.get(screen).commands.get(4));
        }
    }
    @Test public void theOrderFollowsTheScreensThatAreLeft() throws Exception {
        StreamServiceTest.running(service, screens, "kitchen", "Bedroom TV"); show(); layOut(root());
        find(root(), page.getString(R.string.hb_stream_remove_named, "kitchen")).performClick(); show(); layOut(root());
        assertTrue(find(root(), page.getString(R.string.hb_stream_vtr_pause)).requestFocus());
        assertEquals(page.getString(R.string.hb_stream_volume, "Bedroom TV"), press(root(), DOWN, "↓")); assertEquals(page.getString(R.string.hb_stream_mute_named, "Bedroom TV"), press(root(), DOWN, "↓"));
        assertEquals(page.getString(R.string.hb_stream_add), press(root(), DOWN, "↓")); assertEquals(page.getString(R.string.hb_stream_change), press(root(), DOWN, "↓"));
    }
    // ---- the order follows what the page shows now -----------------------------------------------------------

    private StreamSession streaming(String... names) throws Exception {
        java.util.Set<String> selected = ReflectionHelpers.getField(page, "selected"); Map<String, String> chosen = ReflectionHelpers.getField(page, "selectedNames");
        for (String name : names) { selected.add("cast:" + name); chosen.put("cast:" + name, name); }   // as chosen before Play: they stay chosen after Stop
        StreamSession session = StreamServiceTest.running(service, screens, names); show(); layOut(root()); return session;
    }
    private void now(String screen, StreamScreens.State state) { screens.get(screen).observer.update(state, ""); settled(); }
    /** The service looks at its screens, an end that this brings is taken in, and the page draws what is true then, as it does every second. */
    private void settled() { StreamServiceTest.look(service); Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ZERO); show(); layOut(root()); }
    private String s(int id, Object... with) { return page.getString(id, with); }
    private View key(String control) { View v = find(root(), control); if (v == null) { List<String> all = new ArrayList<>(); controls(root(), all); fail(control + " is not shown, only " + all); } return v; }
    private static void controls(View v, List<String> all) {
        if (v.getVisibility() != View.VISIBLE) return;
        if (v.isFocusable()) all.add(name(v));
        if (v instanceof ViewGroup g) for (int i = 0; i < g.getChildCount(); i++) controls(g.getChildAt(i), all);
    }
    /** From the first of these controls Down goes to the last, and Up goes back: nothing is passed over, and nothing holds the focus. */
    private void walks(String state, String... controls) {
        layOut(root()); assertTrue(state, key(controls[0]).requestFocus());
        List<String> down = new ArrayList<>(List.of(controls[0])), up = new ArrayList<>(List.of(controls[controls.length - 1]));
        for (int i = 1; i < controls.length; i++) down.add(press(root(), DOWN, "↓"));
        assertEquals(state + ", down", List.of(controls), down);
        for (int i = 1; i < controls.length; i++) up.add(press(root(), UP, "↑"));
        java.util.Collections.reverse(up); assertEquals(state + ", up", List.of(controls), up);
    }
    private String volume(String screen) { return s(R.string.hb_stream_volume, screen); }
    private String mute(String screen) { return s(R.string.hb_stream_mute_named, screen); }
    private String remove(String screen) { return s(R.string.hb_stream_remove_named, screen); }
    private void walksStopped(String state) {
        walks(state, s(R.string.hb_stream_destinations), s(R.string.hb_stream_start_over), s(R.string.hb_stream_start, "kitchen"), s(R.string.hb_stream_choose_another));
    }

    /**
     * Pixel and kitchen Nest, 2026-12-19, 0.1.365: after Stop the focus was on "Choose another video" and Up did not leave it. While a stream is
     * stopping that is the only control left, so the focus goes there; its way up was then Stop, which is hidden once the stream has ended.
     */
    @Test public void afterStopUpLeadsBackToStream() throws Exception {
        String another = s(R.string.hb_stream_choose_another);
        stopping(); assertEquals("while it is stopping", another, name(root().findFocus()));
        closed(); assertEquals("after it stopped", another, name(root().findFocus()));
        assertEquals(s(R.string.hb_stream_start, "kitchen"), press(root(), UP, "↑"));
        walksStopped("stopped");
    }
    /** On a page that scrolls the focus goes to the page itself; Down leads to Stream from there, and Up from the last button. */
    @Test @Config(qualifiers = "w384dp-h360dp-420dpi") public void afterStopUpLeadsBackToStreamWhenThePageScrolls() throws Exception {
        String stream = s(R.string.hb_stream_start, "kitchen");
        stopping(); closed(); reach(root(), DOWN, stream);
        stopping(); key(s(R.string.hb_stream_choose_another)).requestFocus(); closed();
        assertEquals(stream, press(root(), UP, "↑")); walksStopped("stopped");
    }
    /** Stop, pressed with a key, while the screen takes a moment to close. */
    private void stopping() throws Exception {
        new StreamResume(page).note(StreamResume.key("film.mp4", 21_000_000L), 258_000, 1_320_000, true);   // stopped part-way, as it was there
        streaming("kitchen"); screens.get("kitchen").holdStop = true;
        key(s(R.string.hb_stream_stop)).requestFocus(); press(root(), OK); settled();
        assertEquals(StreamState.Phase.STOPPING, StreamService.state().phase);
    }
    private void closed() { screens.get("kitchen").release.run(); settled(); assertFalse(StreamService.state().running()); }

    @Test public void theOrderFollowsEveryChangeOfTheStream() throws Exception {
        String pause = s(R.string.hb_stream_vtr_pause), play = s(R.string.hb_stream_vtr_play), add = s(R.string.hb_stream_add), change = s(R.string.hb_stream_change), another = s(R.string.hb_stream_choose_another);
        StreamSession session = streaming("kitchen");
        walks("started", pause, volume("kitchen"), mute("kitchen"), add, change, another);
        now("kitchen", StreamScreens.State.PAUSED);
        walks("paused", play, volume("kitchen"), mute("kitchen"), add, change, another);
        now("kitchen", StreamScreens.State.PLAYING);
        session.add(StreamServiceTest.target("Bedroom TV", "Bedroom TV"));
        long end = System.nanoTime() + 5_000_000_000L;
        while (session.statuses().stream().anyMatch(one -> !one.volumeAvailable)) { assertTrue(System.nanoTime() < end); Thread.onSpinWait(); }
        settled();
        walks("a screen added", pause, remove("kitchen"), volume("kitchen"), mute("kitchen"), remove("Bedroom TV"), volume("Bedroom TV"), mute("Bedroom TV"), add, another);
        now("kitchen", StreamScreens.State.FAILED);
        walks("an error on one", pause, s(R.string.hb_stream_retry_named, "kitchen"), remove("kitchen"), remove("Bedroom TV"), volume("Bedroom TV"), mute("Bedroom TV"), add, another);
        key(remove("kitchen")).performClick(); settled();
        walks("a screen removed", pause, volume("Bedroom TV"), mute("Bedroom TV"), add, change, another);
    }
    /** Every screen gone wrong, and then the stream itself given up: the way back is the same as after Stop. */
    @Test public void theOrderIsRightAfterAnErrorAndAfterTheVideoEnded() throws Exception {
        new StreamResume(page).note(StreamResume.key("film.mp4", 21_000_000L), 258_000, 1_320_000, true);
        for (StreamScreens.State over : new StreamScreens.State[]{StreamScreens.State.FAILED, StreamScreens.State.CANNOT_MUTE, StreamScreens.State.ENDED}) {
            streaming("kitchen"); key(mute("kitchen")).requestFocus(); now("kitchen", over);
            if (over != StreamScreens.State.ENDED) {   // the page offers to try again
                List<String> shown = new ArrayList<>(List.of(s(R.string.hb_stream_stop), s(R.string.hb_stream_retry_named, "kitchen")));
                if (over == StreamScreens.State.CANNOT_MUTE) shown.add(s(R.string.hb_stream_with_sound));
                shown.addAll(List.of(s(R.string.hb_stream_add), s(R.string.hb_stream_change), s(R.string.hb_stream_choose_another)));
                walks("only " + over, shown.toArray(new String[0]));
                key(s(R.string.hb_stream_stop)).performClick(); settled();
            }
            assertFalse(over + "", StreamService.state().running()); walksStopped("after " + over);
        }
    }
    /** Nothing streams yet: no screen, and then one, chosen. */
    @Test public void theOrderIsRightBeforeAnythingStreams() {
        walks("no screen chosen", s(R.string.hb_stream_destination), s(R.string.hb_stream_choose_another));
        java.util.Set<String> selected = ReflectionHelpers.getField(page, "selected"); Map<String, String> chosen = ReflectionHelpers.getField(page, "selectedNames");
        selected.add("cast:kitchen"); chosen.put("cast:kitchen", "kitchen"); show();
        walks("one chosen", s(R.string.hb_stream_destinations), s(R.string.hb_stream_start, "kitchen"), s(R.string.hb_stream_choose_another));
    }
    // ---- a list that is open, or a page in use, when something else happens -----------------------------------

    /** What the network search has found; a search that starts over finds nothing for a moment, and then the same screens in any order. */
    private void found(String... names) throws Exception {
        Map<String, InetAddress> addresses = ReflectionHelpers.getField(finder, "addresses"); addresses.clear();
        for (String name : names) addresses.put("cast:" + name, InetAddress.getByName("Bedroom TV".equals(name) ? "192.168.4.61" : "Project Room".equals(name) ? "192.168.4.62" : "192.168.4.63"));
        show();
    }
    private View open(int button) {
        key(s(button)).requestFocus(); press(root(), OK); AlertDialog list = ShadowAlertDialog.getLatestAlertDialog(); assertTrue(list.isShowing());
        View dialog = list.getWindow().getDecorView(); layOut(dialog); return dialog;
    }
    private static void boxes(View v, List<String> all) {
        if (v instanceof CheckBox box) all.add((box.isChecked() ? "[x] " : "[ ] ") + box.getText().toString().replace("\n", ": "));
        if (v instanceof ViewGroup g) for (int i = 0; i < g.getChildCount(); i++) boxes(g.getChildAt(i), all);
    }
    private static List<String> boxes(View dialog) { List<String> all = new ArrayList<>(); boxes(dialog, all); return all; }
    private Button use(View dialog, int words) { return (Button) find(dialog, s(words)); }

    /**
     * Pixel, 2026-12-19, 0.1.368: 11 s after kitchen was ticked, the search lost every Cast screen for a tenth of a second. They came back
     * without the tick and in another order, with the focus somewhere else.
     */
    @Test public void aTickItsPlaceAndTheFocusOutlastASearchThatStartsOver() throws Exception {
        approvals.offer("tv", "Bedroom TV", "http://192.168.4.61:8765", "an-approval-that-expired-00000000");
        found("kitchen", "Bedroom TV", "Project Room");
        View dialog = open(R.string.hb_stream_destination); reach(dialog, DOWN, "kitchen"); press(dialog, OK);
        List<String> before = boxes(dialog); assertEquals("[x] kitchen: Cast · Available", before.get(0)); assertEquals(before.toString(), 3, before.size());
        found();
        assertEquals("a screen that is not found now says so, and the TV it knows stays one row",
            List.of("[x] kitchen: Cast · Not answering", "[ ] Bedroom TV: Approval expired. Scan the QR code on its top row again.", "[ ] Project Room: Cast · Not answering"), boxes(dialog));
        assertFalse("nothing that is there is ticked", use(dialog, R.string.hb_stream_use).isEnabled());
        assertEquals("kitchen", name(dialog.findFocus()));
        found("Project Room", "Bedroom TV", "kitchen");
        assertEquals(before, boxes(dialog)); assertEquals("kitchen", name(dialog.findFocus()));
        Button use = use(dialog, R.string.hb_stream_use); assertTrue(use.isEnabled()); use.performClick(); Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ZERO); show();
        assertNotNull(key(s(R.string.hb_stream_start, "kitchen")));
    }
    /** Use takes what is ticked and there: never a screen that has gone, and a change is to one screen only. */
    @Test public void useTakesOnlyTickedScreensThatAreThere() throws Exception {
        found("kitchen", "Bedroom TV", "Project Room");
        View dialog = open(R.string.hb_stream_destination);
        for (String name : new String[]{"kitchen", "Bedroom TV"}) ((CheckBox) find(dialog, name)).setChecked(true);
        found("Bedroom TV", "Project Room"); use(dialog, R.string.hb_stream_use).performClick(); Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ZERO);
        assertEquals(java.util.Set.of("cast:Bedroom TV"), ReflectionHelpers.getField(page, "selected"));

        found("kitchen", "Bedroom TV", "Project Room"); StreamServiceTest.running(service, screens, "elsewhere"); show(); layOut(root());
        dialog = open(R.string.hb_stream_change); ((CheckBox) find(dialog, "kitchen")).setChecked(true);
        found("Bedroom TV", "Project Room"); ((CheckBox) find(dialog, "Bedroom TV")).setChecked(true); found("kitchen", "Bedroom TV", "Project Room");
        assertEquals(List.of("[ ] kitchen: Cast · Available", "[x] Bedroom TV: Cast · Available", "[ ] Project Room: Cast · Available"), boxes(dialog));
    }
    /** A chosen screen stays chosen, and Stream keeps the focus, while the search starts over. */
    @Test public void theChosenScreenAndTheFocusOutlastASearchThatStartsOver() throws Exception {
        java.util.Set<String> selected = ReflectionHelpers.getField(page, "selected"); Map<String, String> chosen = ReflectionHelpers.getField(page, "selectedNames");
        selected.add("cast:kitchen"); chosen.put("cast:kitchen", "kitchen"); found("kitchen", "Project Room"); layOut(root());
        String stream = s(R.string.hb_stream_start, "kitchen"); View start = key(stream); assertTrue(start.isEnabled()); assertTrue(start.requestFocus());
        found(); layOut(root()); assertTrue("Stream works for that moment too", start.isEnabled()); assertEquals(stream, name(root().findFocus()));
        found("Project Room", "kitchen"); layOut(root());
        assertTrue(start.isEnabled()); assertEquals(stream, name(root().findFocus())); walks("after it", s(R.string.hb_stream_destinations), stream, s(R.string.hb_stream_choose_another));
        selected.clear(); chosen.clear(); selected.add("cast:never found"); chosen.put("cast:never found", "never found"); show();
        assertFalse("a screen that was never found", start.isEnabled());
    }

    private void turn(boolean landscape) {
        android.content.res.Configuration turned = new android.content.res.Configuration(page.getResources().getConfiguration());
        turned.orientation = landscape ? android.content.res.Configuration.ORIENTATION_LANDSCAPE : android.content.res.Configuration.ORIENTATION_PORTRAIT;
        turned.screenWidthDp = landscape ? 790 : 384; turned.screenHeightDp = landscape ? 384 : 790;
        opened.configurationChange(turned);   // makes the page anew unless the manifest says that it stays, as Android does
        RuntimeEnvironment.setQualifiers(landscape ? "w790dp-h384dp-land-420dpi" : "w384dp-h790dp-port-420dpi"); Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ZERO);
    }
    /** The same run: turning the phone closed the list, and what was ticked in it was lost. */
    @Test public void turningThePhoneKeepsTheOpenListItsTicksAndTheFocus() throws Exception {
        found("kitchen", "Project Room");
        View dialog = open(R.string.hb_stream_destination); AlertDialog list = ShadowAlertDialog.getLatestAlertDialog(); reach(dialog, DOWN, "kitchen"); press(dialog, OK); List<String> before = boxes(dialog);
        for (boolean landscape : new boolean[]{true, false}) {
            turn(landscape); assertTrue("the list stays open", list.isShowing()); layOut(dialog);
            assertEquals(before, boxes(dialog)); assertEquals("kitchen", name(dialog.findFocus()));
        }
        use(dialog, R.string.hb_stream_use).performClick(); Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ZERO); show();
        assertNotNull(key(s(R.string.hb_stream_start, "kitchen")));
    }
    @Test public void turningThePhoneKeepsARunningStreamAndTheFocus() throws Exception {
        streaming("kitchen"); key(volume("kitchen")).requestFocus(); press(root(), LEFT); assertEquals(List.of("set=45"), screens.get("kitchen").commands);
        for (boolean landscape : new boolean[]{true, false}) {
            turn(landscape); assertSame("the same page", page, opened.get()); show(); layOut(root());
            assertEquals(volume("kitchen"), name(root().findFocus())); assertTrue(StreamService.state().running()); assertEquals("nothing is sent", 1, screens.get("kitchen").commands.size());
        }
        press(root(), LEFT); assertEquals(List.of("set=45", "set=40"), screens.get("kitchen").commands);
    }
    /** Go to a time keeps what was typed. A turned phone is less tall than the sheet, so Go is scrolled to. */
    @Test public void turningThePhoneKeepsTheTypedTimeAndGoCanBeReached() throws Exception {
        streaming("kitchen"); ReflectionHelpers.callInstanceMethod(page, "goToTime"); android.app.Dialog sheet = org.robolectric.shadows.ShadowDialog.getLatestDialog();
        Object goTo = ReflectionHelpers.getField(page, "goTo"); StreamGoTo typed = ReflectionHelpers.getField(goTo, "typed"); typed.type(4); typed.type(5); ReflectionHelpers.callInstanceMethod(goTo, "update");
        turn(true); assertTrue("the sheet stays open", sheet.isShowing()); assertEquals("0:00:45", ((TextView) ReflectionHelpers.getField(goTo, "time")).getText().toString());
        View root = sheet.getWindow().getDecorView(); layOut(root); Button go = ReflectionHelpers.getField(goTo, "go");
        go.requestRectangleOnScreen(new android.graphics.Rect(0, 0, go.getWidth(), go.getHeight()), true);
        android.graphics.Rect seen = new android.graphics.Rect(); go.getDrawingRect(seen); ((ViewGroup) root).offsetDescendantRectToMyCoords(go, seen);
        assertTrue("Go is at " + seen.bottom + " of " + page.getResources().getDisplayMetrics().heightPixels, seen.bottom <= page.getResources().getDisplayMetrics().heightPixels);
        assertTrue(go.isEnabled()); go.performClick(); Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ZERO);
        assertEquals(List.of("seek:45000"), screens.get("kitchen").commands);
    }
    /** When Android does make the page anew (a new language or text size, or the app was put away): the choices made before Play stay. */
    @Test public void aPageMadeAnewKeepsTheScreensTheVideoAndStartOver() {
        new StreamResume(page).note(StreamResume.key("video", 0), 258_000, 1_320_000, true);
        ReflectionHelpers.callInstanceMethod(page, "select", ReflectionHelpers.ClassParameter.from(String.class, "cast:kitchen"), ReflectionHelpers.ClassParameter.from(String.class, "kitchen"));
        ReflectionHelpers.setField(page, "videoName", "video"); ReflectionHelpers.setField(page, "videoSize", 0L); show(); layOut(root());
        key(s(R.string.hb_stream_start_over)).performClick(); String fromStart = s(R.string.hb_stream_resume_at, "4:18"); assertNotNull(key(fromStart));
        opened.recreate(); page = opened.get(); layOut(root());
        assertEquals(Uri.parse("content://fixture/video"), ReflectionHelpers.getField(page, "video")); assertNotNull(key(s(R.string.hb_stream_start, "kitchen"))); assertNotNull(key(fromStart));
    }
    /** The plan's "accessible down/up": TalkBack's volume-key gesture on the slider sends these two actions. */
    @Test public void aScreenReaderTurnsAScreenDownAndUp() throws Exception {
        StreamServiceTest.running(service, screens, "kitchen"); show(); layOut(root());
        SeekBar slider = (SeekBar) find(root(), page.getString(R.string.hb_stream_volume, "kitchen")); slider.setProgress(50);
        assertTrue(slider.performAccessibilityAction(AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD, null));
        assertTrue(screens.get("kitchen").commands.toString(), screens.get("kitchen").commands.contains("set=45"));
        slider.setProgress(50); assertTrue(slider.performAccessibilityAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD, null));
        assertTrue(screens.get("kitchen").commands.toString(), screens.get("kitchen").commands.contains("set=55"));
    }
}
