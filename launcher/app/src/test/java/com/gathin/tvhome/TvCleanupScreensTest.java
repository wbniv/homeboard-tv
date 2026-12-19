package com.gathin.tvhome;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;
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
import org.robolectric.util.ReflectionHelpers;
import static org.junit.Assert.*;

/**
 * Verification step 6 of docs/plans/2026-12-19-tv-cleanup-on-the-tv.md: every TV cleanup screen in the mockups renders
 * from the real code in English and Thai at 1920 × 1080 and fits, and the remote alone reaches every button. Screens are
 * drawn as build/reports/cleanup/&lt;language&gt;-&lt;screen&gt;.png.
 */
@RunWith(RobolectricTestRunner.class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = 34, qualifiers = "w960dp-h540dp-television-xhdpi")
public class TvCleanupScreensTest {
    public static class Home extends MainActivity { @Override protected boolean automaticNativeDashboard() { return false; } }

    private ActivityController<Home> controller;
    private Home activity;
    private TvCleanupFlowTest.FakeDevice device;
    private TvCleanupFlowTest.FakeAdbd adbd;
    private TvCleanupSession session;

    @Before public void open() {
        // A TV is never in touch mode, and only then do Homeboard's buttons take focus; Robolectric starts in it.
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().setInTouchMode(false);
        RuntimeEnvironment.getApplication().getSharedPreferences("widget-home", 0).edit().clear().putBoolean("single-screen-default-v1", true).commit();
        controller = Robolectric.buildActivity(Home.class).setup(); activity = controller.get(); idle();
        device = new TvCleanupFlowTest.FakeDevice(); adbd = new TvCleanupFlowTest.FakeAdbd();
        session = new TvCleanupSession(activity, () -> {
            if (ReflectionHelpers.getField(activity, "cleanupSession") != null && (boolean) ReflectionHelpers.callInstanceMethod(activity, "cleanupShowing"))
                ReflectionHelpers.callInstanceMethod(activity, "drawCleanupInstructions");
        }, device, adbd::client, Runnable::run);
        ReflectionHelpers.setField(activity, "cleanupSession", session);
    }

    @After public void close() { if (controller != null) controller.pause().stop().destroy(); }

    private static void idle() { Shadows.shadowOf(Looper.getMainLooper()).idle(); }

    private void show() {
        ReflectionHelpers.callInstanceMethod(activity, "homeSettings"); idle();
        // As choosing the entry does: a menu action opened from a menu returns to it with Back.
        ReflectionHelpers.setField(activity, "invokingMenuAction", true);
        try { ReflectionHelpers.callInstanceMethod(activity, "cleanupInstructions"); }
        finally { ReflectionHelpers.setField(activity, "invokingMenuAction", false); }
        idle();
    }

    private void redraw() { ReflectionHelpers.callInstanceMethod(activity, "drawCleanupInstructions"); idle(); }

    private View overlay() { return (View) ReflectionHelpers.getField(activity, "overlay"); }

    private static void collect(View v, List<TextView> texts, List<View> focusable) {
        if (v.getVisibility() != View.VISIBLE) return;
        if (v instanceof TextView) texts.add((TextView) v);
        if (v.isFocusable()) focusable.add(v);
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) collect(((ViewGroup) v).getChildAt(i), texts, focusable);
    }

    /** Lays the screen out at 1920 × 1080, saves it, and checks it fits and every button is reachable with the remote. */
    private String capture(String language, String name) throws Exception {
        View root = overlay();
        root.measure(View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, 1920, 1080);
        Bitmap bitmap = Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        canvas.drawColor(0xff16252b);
        root.draw(canvas);
        File dir = new File("build/reports/cleanup"); dir.mkdirs();
        try (FileOutputStream out = new FileOutputStream(new File(dir, language + "-" + name + ".png"))) { bitmap.compress(Bitmap.CompressFormat.PNG, 100, out); }

        List<TextView> texts = new ArrayList<>(); List<View> focusable = new ArrayList<>();
        collect(root, texts, focusable);
        StringBuilder all = new StringBuilder();
        int[] at = new int[2];
        for (TextView t : texts) {
            all.append(t.getText()).append('\n');
            t.getLocationInWindow(at);
            Rect r = new Rect(at[0], at[1], t.getWidth(), t.getHeight());
            assertTrue(language + "-" + name + ": \"" + t.getText() + "\" is drawn off the screen " + r, r.x >= 0 && r.y >= 0 && r.x + r.w <= 1920 && r.y + r.h <= 1080);
            if (t.getLayout() != null && t.getEllipsize() == null)
                assertTrue(language + "-" + name + ": \"" + t.getText() + "\" is cut off", t.getLayout().getHeight() <= t.getHeight() - t.getPaddingTop() - t.getPaddingBottom() + 1);
        }
        assertFalse(language + "-" + name + ": nothing to press", focusable.isEmpty());
        // The remote alone: from the first focused button, Down and Right reach every other one.
        View focused = root.findFocus();
        assertNotNull(language + "-" + name + ": nothing has focus", focused);
        java.util.Set<View> reached = new java.util.HashSet<>();
        java.util.ArrayDeque<View> todo = new java.util.ArrayDeque<>(); todo.add(focused);
        while (!todo.isEmpty()) {
            View v = todo.poll();
            if (!reached.add(v)) continue;
            for (int way : new int[]{View.FOCUS_DOWN, View.FOCUS_UP, View.FOCUS_RIGHT, View.FOCUS_LEFT}) {
                View next = android.view.FocusFinder.getInstance().findNextFocus((ViewGroup) root, v, way);
                if (next != null) todo.add(next);
            }
        }
        assertTrue(language + "-" + name + ": the remote cannot reach every button", reached.containsAll(focusable));
        return all.toString();
    }

    private static final class Rect {
        final int x, y, w, h;
        Rect(int x, int y, int w, int h) { this.x = x; this.y = y; this.w = w; this.h = h; }
        @Override public String toString() { return x + "," + y + " " + w + "×" + h; }
    }

    private void connectedWith(JSONObject review) throws Exception {
        device.paired = true; device.debugging = false; device.mayWrite = true; adbd.knowsKey = true;
        session.flow.open();
        session.flow.wirelessDebuggingChanged(true);
        session.flow.serviceFound(AdbServiceWatch.CONNECT, "192.168.1.61", 39443);
        assertEquals(TvCleanupFlow.State.CONNECTED, session.flow.state());
        idle(); // the fake TV answers nothing, so its own inspection stops; the screens get this review instead
        session.review = review;
        session.failed = false;
    }

    static JSONObject review(boolean profile) throws Exception {
        JSONObject device = new JSONObject().put("id", "example").put("manufacturer", "Google").put("model", "Chromecast HD")
                .put("product", "boreal").put("board", "boreal").put("fingerprint", "google/boreal/boreal:14/UTTK.250729.004/14148339:user/release-keys");
        JSONArray candidates = new JSONArray();
        if (profile) {
            candidates.put(new JSONObject().put("package", "com.example.promotions").put("label", "Promotions row").put("reason", "Ads on the home screen"));
            candidates.put(new JSONObject().put("package", "com.example.suggestions").put("label", "Suggested apps").put("reason", "Recommends apps to install"));
            candidates.put(new JSONObject().put("package", "com.example.trailers").put("label", "Trailer previews").put("reason", "Plays trailers on the home screen"));
        }
        return new JSONObject().put("status", profile ? "review" : "scan-only").put("device", device).put("candidates", candidates).put("kept", new JSONArray());
    }

    private void everyScreen(String language) throws Exception {
        android.content.Context c = activity;
        device.supported = false;
        session.flow.open(); show();
        assertTrue(capture(language, "unsupported").contains(c.getString(R.string.hb_cleanup_unsupported_title)));

        device.supported = true; device.debugging = true;
        session.flow.open(); redraw();
        String notPaired = capture(language, "not-paired");
        assertTrue(notPaired.contains(c.getString(R.string.hb_cleanup_set_up)));
        assertTrue(notPaired.contains(c.getString(R.string.hb_cleanup_nothing_changes)));

        device.developer = false;
        session.flow.setUp(); redraw();
        assertTrue(capture(language, "setting-up-developer").contains(c.getString(R.string.hb_cleanup_turn_developer_on)));
        session.flow.setUp(); redraw();
        assertTrue(capture(language, "setting-up-about").contains(c.getString(R.string.hb_cleanup_about_build)));
        device.developer = true;
        session.flow.developerOptionsChanged(true); redraw();
        assertTrue(capture(language, "setting-up-helper").contains(c.getString(R.string.hb_cleanup_turn_helper_on, c.getString(R.string.home_key_name))));
        boolean could = device.mayWrite;
        device.mayWrite = true; redraw();   // pairing again: Homeboard turns its helper on itself, so it asks nobody to
        String again = capture(language, "setting-up-again");
        assertFalse(again, again.contains(c.getString(R.string.hb_cleanup_turn_helper_on, c.getString(R.string.home_key_name))));
        assertTrue(again, again.contains(c.getString(R.string.hb_cleanup_setting_up)));
        device.mayWrite = could;
        device.helper = true;
        session.flow.helperBound(); redraw();
        assertTrue(capture(language, "setting-up").contains(c.getString(R.string.hb_cleanup_setting_up)));

        device.paired = true; device.mayWrite = true; device.debugging = false;
        session.flow.open();
        device.debugging = false;
        session.flow.wirelessDebuggingChanged(false);   // a new network: Android switched it straight back off
        redraw();
        assertTrue(capture(language, "off-new-network").contains(c.getString(R.string.hb_cleanup_off_new_network)));

        device.developer = false; device.debugging = false; device.writes.clear();
        session.flow.open(); redraw();
        assertTrue(capture(language, "off-developer-options").contains(c.getString(R.string.hb_cleanup_off_developer)));
        assertTrue("Homeboard never turns Developer options on", device.writes.isEmpty());
        device.developer = true;

        connectedWith(review(true)); redraw();
        String report = capture(language, "connected");
        assertTrue(report.contains(c.getString(R.string.hb_cleanup_reviewed_many, 3)));
        assertTrue(report.contains(c.getString(R.string.hb_cleanup_left_off)));
        assertTrue("the build as Settings → About shows it", report.contains("UTTK.250729.004") && !report.contains("release-keys"));
        assertFalse(report.contains(c.getString(R.string.hb_cleanup_stopped)));
        session.failed = true; redraw();
        assertTrue(capture(language, "stopped").contains(c.getString(R.string.hb_cleanup_check_again)));
        // The first check itself stopped (Cast1, 0.1.367): the screen said "Connecting" and "stopped" at once.
        JSONObject known = session.review;
        session.review = null; redraw();
        String stopped = capture(language, "first-check-stopped");
        assertTrue(stopped.contains(c.getString(R.string.hb_cleanup_stopped)));
        assertFalse(stopped.contains(c.getString(R.string.hb_cleanup_connecting)) || stopped.contains(c.getString(R.string.hb_cleanup_checking)));
        session.failed = false; redraw();
        assertTrue(capture(language, "checking").contains(c.getString(R.string.hb_cleanup_checking)));
        session.review = known;

        session.page = TvCleanupSession.Page.CHOOSE; redraw();
        session.toggle("com.example.promotions"); session.toggle("com.example.trailers");
        String choose = capture(language, "choose");
        assertTrue(choose.contains(c.getString(R.string.hb_cleanup_review_many, 2)));
        assertTrue(choose.contains(c.getString(R.string.hb_cleanup_always_kept)));
        assertTrue("focus stays on the app just ticked", ((TextView) overlay().findFocus()).getText().toString().contains("Trailer previews"));

        session.confirm = new JSONObject().put("status", "confirm").put("token", "t").put("confirmation", "c")
                .put("selected", new JSONArray().put("com.example.promotions").put("com.example.trailers"));
        session.page = TvCleanupSession.Page.CONFIRM; redraw();
        assertTrue(capture(language, "confirm").contains(c.getString(R.string.hb_cleanup_confirm_body)));

        session.page = TvCleanupSession.Page.PROGRESS;
        session.progress.clear();
        session.progress.put("com.example.promotions", "changed"); session.progress.put("com.example.trailers", "intent");
        redraw();
        String progress = capture(language, "switching-off");
        assertTrue(progress.contains(c.getString(R.string.hb_cleanup_stop_after)));
        assertTrue(progress.contains(c.getString(R.string.hb_cleanup_phase_off)));

        session.restoring = true; session.progress.put("com.example.promotions", "restored"); session.progress.put("com.example.trailers", "waiting"); redraw();
        assertTrue(capture(language, "turning-back-on").contains(c.getString(R.string.hb_cleanup_turning_on)));

        session.off = new ArrayList<>(List.of(new TvCleanupSession.Off("s1", "com.example.promotions", 0), new TvCleanupSession.Off("s1", "com.example.trailers", 1)));
        session.page = TvCleanupSession.Page.RESTORE; redraw();
        String restore = capture(language, "turn-back-on");
        assertTrue(restore.contains(c.getString(R.string.hb_cleanup_turn_all_on)));
        assertTrue("apps by name, not package", restore.contains("Promotions row") && !restore.contains("com.example"));
        assertTrue(restore.contains(c.getString(R.string.hb_cleanup_was_default)));

        // Apps Android's Settings could not switch back on are left alone, and the report says so by name.
        session.page = TvCleanupSession.Page.STATUS;
        JSONObject kept = review(true);
        kept.getJSONArray("kept").put(new JSONObject().put("package", "com.example.shop").put("label", "TV shop").put("reason", CleanupPolicy.WAY_BACK_PLATFORM_KEY))
                .put(new JSONObject().put("package", "com.example.gone").put("label", "Old game").put("reason", "Not installed for user 0"));
        session.review = kept; redraw();
        String one = capture(language, "left-alone");
        assertTrue(one.contains(c.getString(R.string.hb_cleanup_no_way_back_one, "TV shop")));
        assertFalse("only for this reason", one.contains("Old game"));
        kept.getJSONArray("kept").put(new JSONObject().put("package", "com.example.mine").put("label", "My app").put("reason", CleanupPolicy.WAY_BACK_INSTALLED))
                .put(new JSONObject().put("package", "com.example.odd").put("label", "Odd app").put("reason", CleanupPolicy.WAY_BACK_UNREADABLE));
        redraw();
        assertTrue(capture(language, "left-alone-many").contains(c.getString(R.string.hb_cleanup_no_way_back_many, "TV shop · My app · Odd app")));
        session.review = review(true);

        // The last reviewed app was just switched off: Cast1 said "Nothing was changed" (0.1.371).
        session.page = TvCleanupSession.Page.STATUS;
        JSONObject before = session.review;
        session.review = review(true).put("candidates", new JSONArray()); redraw();
        String allOff = capture(language, "all-off");
        assertTrue(allOff.contains(c.getString(R.string.hb_cleanup_now_off_many, 2)));
        assertFalse(allOff.contains(c.getString(R.string.hb_cleanup_nothing_recommended)));
        session.review = before;

        session.page = TvCleanupSession.Page.STATUS; session.review = review(false); session.off = new ArrayList<>(); redraw();
        assertTrue(capture(language, "no-profile").contains(c.getString(R.string.hb_cleanup_no_profile)));

        session.flow.applying(); session.flow.lost(); redraw();
        String lost = capture(language, "connection-lost");
        assertFalse(lost.contains(c.getString(R.string.hb_cleanup_stopped)));
        assertTrue(lost.contains(c.getString(R.string.hb_cleanup_check)));

        connectedWith(review(true));
        session.outcomes.put("com.example.promotions", "disabled"); session.outcomes.put("com.example.trailers", "original");
        session.off = new ArrayList<>(List.of(new TvCleanupSession.Off("s1", "com.example.promotions", 0))); session.unreadable = true; redraw();
        String checked = capture(language, "checked");
        assertTrue(checked.contains(c.getString(R.string.hb_cleanup_outcome_off, "Promotions row")));
        assertTrue(checked.contains(c.getString(R.string.hb_cleanup_outcome_on, "Trailer previews")));
        assertTrue(checked.contains(c.getString(R.string.hb_cleanup_unreadable)));
        session.outcomes.clear(); session.unreadable = false;

        // No connection: each app Homeboard switched off opens its own page in Settings.
        device.debugging = false; device.developer = false; session.flow.open(); redraw();
        assertTrue(capture(language, "by-hand").contains(c.getString(R.string.hb_cleanup_open_in_settings, "Promotions row")));
        device.debugging = true; adbd.refuses = true; session.flow.open(); redraw();
        assertEquals(TvCleanupFlow.State.ASK_PERSON, session.flow.state());
        assertTrue(capture(language, "cannot-connect").contains(c.getString(R.string.hb_cleanup_cannot_connect)));
    }

    /** Android Settings covers Homeboard and the menus close with the pause; the visit comes back by itself. */
    /** Homeboard deletes every Android widget on its host that its layout does not mention, and these screens may have another layout. */
    @Test public void theTestScreensNeverUseTheHouseholdsWidgetHost() {
        for (Class<? extends MainActivity> screen : List.of(CleanupInfoProbeActivity.class, CleanupMeasureActivity.class, CleanupReopenActivity.class))
            assertNotEquals(screen.getSimpleName(), AndroidWidgetHostController.HOST_ID, org.robolectric.Robolectric.buildActivity(screen).get().androidWidgetHostId());
    }

    @Test public void theVisitReturnsAfterAnAndroidScreenAndEndsWhenHomeboardIsLeft() throws Exception {
        device.debugging = true; device.helper = true;
        session.flow.open(); show();
        session.flow.setUp();
        controller.pause().stop(); idle();
        assertNotNull("setup waits in Android's screens", ReflectionHelpers.getField(activity, "cleanupSession"));
        session.flow.serviceFound(AdbServiceWatch.CONNECT, "192.168.1.61", 39443);
        session.flow.serviceFound(AdbServiceWatch.PAIRING, "192.168.1.61", 37021);
        session.flow.codeEntered("482913");
        assertEquals(TvCleanupFlow.State.CONNECTED, session.flow.state());
        controller.newIntent(new android.content.Intent()).start().resume(); idle();
        assertTrue("paired: TV cleanup shows again", (boolean) ReflectionHelpers.callInstanceMethod(activity, "cleanupShowing"));
        assertNotNull(overlay());
        back();
        assertEquals("Back goes to Home settings, as when opened from there", activity.getString(R.string.hb_home_settings),
                ReflectionHelpers.getField(ReflectionHelpers.getField(activity, "activeMenu"), "title"));
    }

    @Test public void theHomeButtonOrAnotherAppEndsAConnectedVisit() throws Exception {
        connectedWith(review(true)); show();
        controller.pause().newIntent(new android.content.Intent()).resume(); idle();   // Home, with Homeboard in front
        assertNull(ReflectionHelpers.getField(activity, "cleanupSession"));
        assertTrue(adbd.closed);
    }

    /** Robolectric has no network service discovery; here it finds nothing. */
    @org.robolectric.annotation.Implements(android.net.nsd.NsdManager.class)
    public static class FindsNothing {
        @org.robolectric.annotation.Implementation protected void discoverServices(String type, int protocol, android.net.nsd.NsdManager.DiscoveryListener l) { }
        @org.robolectric.annotation.Implementation protected void stopServiceDiscovery(android.net.nsd.NsdManager.DiscoveryListener l) { }
    }

    /** The real way in, with Homeboard's own session on the TV's own settings: on Cast1 this crashed, because opening the
     *  session redrew the page inside its first drawing (0.1.366, 2026-12-19). */
    @Test @Config(shadows = FindsNothing.class) public void choosingTheEntryOpensANewVisit() throws Exception {
        ReflectionHelpers.setField(activity, "cleanupSession", null);
        show();
        assertNotNull(ReflectionHelpers.getField(activity, "cleanupSession"));
        List<TextView> texts = new ArrayList<>();
        collect(overlay(), texts, new ArrayList<>());
        assertEquals("drawn once", 1, texts.stream().filter(t -> t.getText().toString().equals(activity.getString(R.string.hb_cleanup_setup_intro))).count());
        assertNotNull("a button has focus", overlay().findFocus());
        back();
        assertNull(ReflectionHelpers.getField(activity, "cleanupSession"));
    }

    @Test public void anotherAppEndsAConnectedVisit() throws Exception {
        connectedWith(review(true)); show();
        controller.pause().stop(); idle();
        assertNull(ReflectionHelpers.getField(activity, "cleanupSession"));
        assertTrue("no background connection", adbd.closed);
        assertEquals("left as found: it was off", Boolean.FALSE, device.writes.get(device.writes.size() - 1));
    }

    @Test public void everyScreenInEnglish() throws Exception { everyScreen("en"); }

    @Test @Config(qualifiers = "th-w960dp-h540dp-television-xhdpi") public void everyScreenInThai() throws Exception { everyScreen("th"); }

    @Test public void remoteBackStepsOutOfAListThenLeavesAndPutsWirelessDebuggingBack() throws Exception {
        connectedWith(review(true)); show();
        session.page = TvCleanupSession.Page.CHOOSE; redraw();
        back();
        assertEquals("Back from the list returns to the report", TvCleanupSession.Page.STATUS, session.page);
        assertNotNull(ReflectionHelpers.getField(activity, "cleanupSession"));
        back();
        assertNull("Back again leaves TV cleanup: no background connection", ReflectionHelpers.getField(activity, "cleanupSession"));
        assertTrue(adbd.closed);
        assertEquals("left as found: it was off", Boolean.FALSE, device.writes.get(device.writes.size() - 1));
    }

    /** On Cast1 Down from the list landed on Back, because a wide row's middle is above it (0.1.370). */
    @Test public void downFromTheLastAppGoesToReview() throws Exception {
        connectedWith(review(true)); show();
        session.page = TvCleanupSession.Page.CHOOSE;
        session.ticked.add(session.candidates().get(0).getString("package")); redraw();
        capture("en", "chosen");
        View root = overlay();
        for (int i = 0; i < session.candidates().size(); i++) {
            View focused = root.findFocus();
            View next = android.view.FocusFinder.getInstance().findNextFocus((ViewGroup) root, focused, View.FOCUS_DOWN);
            assertNotNull(next); next.requestFocus();
        }
        assertEquals(activity.getString(R.string.hb_cleanup_review_one), String.valueOf(((TextView) root.findFocus()).getText()));
    }

    private void back() {
        activity.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK));
        activity.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BACK)); idle();
    }
}
