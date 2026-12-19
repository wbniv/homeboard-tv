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
import org.robolectric.Shadows;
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
    private StreamService service; private StreamActivity page;

    @Before public void open() throws Exception {
        service = Robolectric.buildService(StreamService.class).create().get();
        ShadowInstrumentation.getInstrumentation().setInTouchMode(false);   // keys move a focus only outside touch mode; a page without a window counts as in it
        page = Robolectric.buildActivity(StreamActivity.class, new Intent()).create().visible().get();
        assertFalse("the page takes keys", page.getWindow().getDecorView().isInTouchMode());
        ReflectionHelpers.setField(page, "remote", service.onBind(new Intent()));
        ReflectionHelpers.setField(page, "video", Uri.parse("content://fixture/video")); ReflectionHelpers.setField(page, "videoName", "film.mp4"); ReflectionHelpers.setField(page, "videoSize", 21_000_000L);
        ScreenFinder finder = new ScreenFinder(page, new ScreenApprovals(() -> 0, () -> 1L, Runnable::run, (address, port, id, token) -> new LocalHttp.Answer(403, "{}")), () -> { });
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
