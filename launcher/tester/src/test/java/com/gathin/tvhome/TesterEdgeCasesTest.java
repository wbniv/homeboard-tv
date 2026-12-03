package com.gathin.tvhome;

import static org.junit.Assert.*;
import static org.robolectric.util.ReflectionHelpers.ClassParameter.from;

import android.app.Presentation;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import android.hardware.display.DeviceProductInfo;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.view.Surface;
import android.os.Looper;
import android.view.Display;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;
import org.robolectric.annotation.RealObject;
import org.robolectric.shadow.api.Shadow;
import org.robolectric.shadows.ShadowDisplayManager;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowDisplay;
import org.robolectric.shadows.ShadowWindowManagerGlobal;
import org.robolectric.util.ReflectionHelpers;

/** Framework fixtures only: these modes/strings are never packaged in the tester APK. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "land-xhdpi", shadows = {TesterEdgeCasesTest.TestDisplay.class,
        TesterEdgeCasesTest.FaultDisplayManager.class, TesterEdgeCasesTest.FaultPresentation.class})
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class TesterEdgeCasesTest {
    private ActivityController<Native4kViewProbeActivity> controller;
    private Native4kViewProbeActivity activity;
    private static Display.Mode current;
    private static Display.Mode[] modes;
    private static DeviceProductInfo product;
    private static String displayName;
    private enum Fault { NONE, NULL_DISPLAY, ALLOCATION_REJECTED, ALLOCATION_OOM, SHOW_REJECTED, SHOW_OOM }
    private static Fault fault;

    @Implements(DisplayManager.class)
    public static class FaultDisplayManager extends ShadowDisplayManager {
        @RealObject private DisplayManager manager;
        @Implementation protected VirtualDisplay createVirtualDisplay(String name, int width, int height,
                int density, Surface surface, int flags) {
            if (fault == Fault.NULL_DISPLAY) return null;
            if (fault == Fault.ALLOCATION_REJECTED) throw new SecurityException("Fixture allocation refusal");
            if (fault == Fault.ALLOCATION_OOM) throw new OutOfMemoryError("Fixture allocation failure");
            return Shadow.directlyOn(manager, DisplayManager.class, "createVirtualDisplay",
                    from(String.class, name), from(int.class, width), from(int.class, height),
                    from(int.class, density), from(Surface.class, surface), from(int.class, flags));
        }
    }
    @Implements(Presentation.class)
    public static class FaultPresentation extends ShadowDialog {
        @Implementation protected void show() {
            if (fault == Fault.SHOW_REJECTED) throw new IllegalStateException("Fixture presentation refusal");
            if (fault == Fault.SHOW_OOM) throw new OutOfMemoryError("Fixture presentation failure");
            super.show();
        }
    }

    @Implements(Display.class)
    public static class TestDisplay extends ShadowDisplay {
        @Implementation protected Display.Mode getMode() { return current; }
        @Implementation protected Display.Mode[] getSupportedModes() { return modes.clone(); }
        @Implementation protected DeviceProductInfo getDeviceProductInfo() { return product; }
        @Implementation protected String getName() { return displayName; }
    }
    private static Display.Mode mode(int id, int w, int h, float rate) {
        return ReflectionHelpers.callConstructor(Display.Mode.class,
                from(int.class, id), from(int.class, w), from(int.class, h), from(float.class, rate));
    }
    @Before public void start() {
        fault = Fault.NONE;
        current = mode(1, 1920, 1080, 60f);
        modes = new Display.Mode[]{current, mode(2, 1920, 1080, 59.94006f)};
        product = null; displayName = "Fixture display";
        ReflectionHelpers.callStaticMethod(ShadowWindowManagerGlobal.class, "setInTouchMode", from(boolean.class, false));
        controller = Robolectric.buildActivity(Native4kViewProbeActivity.class).setup();
        activity = controller.get();
        surface(1920, 1080);
    }
    @After public void stop() { if (controller != null) controller.pause().stop().destroy(); }
    private <T> T field(String name) { return ReflectionHelpers.getField(activity, name); }
    private void surface(int w, int h) {
        android.view.SurfaceView surface = field("testSurface");
        activity.surfaceChanged(surface.getHolder(), 1, w, h);
        layout(w, h);
    }
    private void layout(int w, int h) {
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        Presentation presentation = field("presentation");
        assertNotNull("Presentation must exist", presentation);
        View decor = presentation.getWindow().getDecorView();
        decor.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        decor.layout(0, 0, w, h);
        Object viewRoot = ReflectionHelpers.callInstanceMethod(decor, "getViewRootImpl");
        if (viewRoot != null) ReflectionHelpers.callInstanceMethod(viewRoot, "ensureTouchMode", from(boolean.class, false));
        Shadows.shadowOf(Looper.getMainLooper()).idle();
    }
    private List<TextView> texts() {
        List<TextView> result = new ArrayList<>();
        Presentation presentation = field("presentation");
        collect(presentation.getWindow().getDecorView(), result);
        return result;
    }
    private void collect(View view, List<TextView> result) {
        if (view instanceof TextView) result.add((TextView) view);
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) collect(group.getChildAt(i), result);
        }
    }
    private TextView text(String exact) {
        for (TextView view : texts()) if (exact.contentEquals(view.getText())) return view;
        throw new AssertionError("Missing text: " + exact);
    }
    private String allText() {
        StringBuilder value = new StringBuilder();
        for (TextView view : texts()) value.append(view.getText()).append('\n');
        return value.toString();
    }
    private void click(String label) { ((Button) text(label)).performClick(); layout(1920, 1080); }
    private void key(int code) {
        activity.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, code));
        activity.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, code));
        layout(1920, 1080);
    }
    private void refresh() {
        DisplayManager.DisplayListener listener = field("displayListener");
        listener.onDisplayChanged(0);
        if (field("presentation") != null) layout(1920, 1080);
    }
    private void overflowModes() {
        modes = new Display.Mode[36];
        modes[0] = current;
        for (int i = 1; i < modes.length; i++) modes[i] = mode(100 + i, 3000 + i, 1700 + i, 75.123f + i);
        refresh();
    }
    @Test public void liveRateChangeUpdatesMainDetailsAndExactWithoutLosingPage() {
        current = modes[1]; refresh();
        assertTrue(allText().contains("59.94 Hz"));
        boolean marker = false;
        for (TextView view : texts()) if ("●".contentEquals(view.getText())) {
            assertTrue(view.getContentDescription().toString().contains("59.94 Hz, current"));
            marker = true;
        }
        assertTrue("Updated current-mode marker missing", marker);
        click("Display details");
        current = modes[0]; refresh();
        assertTrue(allText().contains("id=1 · 1920 × 1080 · 60.00 Hz"));
        click("Exact API output");
        current = modes[1]; refresh();
        assertTrue(allText().contains("getMode(): id=2"));
        assertEquals("EXACT", field("page").toString());
    }
    @Test public void surfaceLossRestoresEachInformationPageAndItsNavigation() {
        for (String label : new String[]{"Display details", "Exact API output"}) {
            click(label);
            String before = field("page").toString();
            android.view.SurfaceView surface = field("testSurface");
            activity.surfaceDestroyed(surface.getHolder());
            surface(1920, 1080);
            assertEquals(before, field("page").toString());
        }
        key(KeyEvent.KEYCODE_BACK); assertEquals("DETAILS", field("page").toString());
        key(KeyEvent.KEYCODE_BACK); assertEquals("TESTER", field("page").toString());
        assertTrue("Button focus: " + text("Display details").isFocusable() + ", touch=" + text("Display details").isInTouchMode(), text("Display details").hasFocus());
    }
    @Test public void changedResolutionRecreatesSurfaceAndRetainsTheInformationPage() {
        click("Display details");
        current = mode(3, 3840, 2160, 24f);
        modes = new Display.Mode[]{current}; refresh();
        surface(3840, 2160);
        assertEquals("DETAILS", field("page").toString());
        assertTrue(allText().contains("3840 × 2160"));
        key(KeyEvent.KEYCODE_BACK);
        assertEquals("TESTER", field("page").toString());
    }
    @Test public void overflowingMatrixScrollsToLastExactSizeAndKeepsStripesOnScreen() {
        overflowModes();
        ScrollView scroll = field("modeScroll");
        assertTrue("Fixture must overflow", scroll.canScrollVertically(1));
        View last = text("3001 × 1701");
        scroll.setSmoothScrollingEnabled(false);
        scroll.fullScroll(View.FOCUS_DOWN); layout(1920, 1080);
        saveFrame("overflow-matrix-bottom");
        assertTrue(scroll.getScrollY() > 0);
        assertFalse(scroll.canScrollVertically(1));
        assertTrue(last.getHeight() > 0);
        key(KeyEvent.KEYCODE_DPAD_DOWN);
        assertTrue("Button focus: " + text("Display details").isFocusable() + ", touch=" + text("Display details").isInTouchMode(), text("Display details").hasFocus());
        for (View view : children()) if (view.getClass().getSimpleName().equals("PixelLines")) {
            int[] location = new int[2]; view.getLocationOnScreen(location);
            assertTrue(location[1] >= 0); assertTrue(location[1] + view.getHeight() <= 1080);
            assertEquals(450, view.getHeight()); return;
        }
        fail("Original stripe view missing");
    }
    private List<View> children() {
        List<View> result = new ArrayList<>();
        Presentation presentation = field("presentation");
        walk(presentation.getWindow().getDecorView(), result); return result;
    }
    private void walk(View v, List<View> result) {
        result.add(v);
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++)
            walk(((ViewGroup) v).getChildAt(i), result);
    }
    @SuppressWarnings({"unchecked", "rawtypes"})
    @Test public void longProductAndModeArraysRemainCompleteAndScrollable() throws Exception {
        String longName = "Fixture product " + "very-long-identity-".repeat(50);
        Class<?> dateType = Class.forName("android.hardware.display.DeviceProductInfo$ManufactureDate");
        product = ReflectionHelpers.callConstructor(DeviceProductInfo.class,
                from(String.class, longName), from(String.class, "FIX"), from(String.class, longName),
                from(Integer.class, 2026), from((Class) dateType, null), from(int.class, 1));
        displayName = longName;
        float[] alternatives = new float[80];
        for (int i = 0; i < alternatives.length; i++) alternatives[i] = 45.123f + i;
        ReflectionHelpers.setField(current, "mAlternativeRefreshRates", alternatives);
        overflowModes(); click("Display details");
        assertTrue(allText().contains(longName));
        assertTrue(allText().contains(Float.toString(alternatives[79])));
        assertOnScreen(text("Exact API output"));
        assertOnScreen(text("Back to tester"));
        saveFrame("long-details-top");
        ScrollView scroll = field("modeScroll");
        assertTrue(scroll.canScrollVertically(1));
        scroll.setSmoothScrollingEnabled(false);
        scroll.fullScroll(View.FOCUS_DOWN); layout(1920, 1080);
        assertFalse(scroll.canScrollVertically(1));
        key(KeyEvent.KEYCODE_DPAD_DOWN); click("Exact API output");
        assertTrue(allText().contains(longName));
        assertTrue(allText().contains("3035"));
        assertOnScreen(text("Back to display details"));
        saveFrame("long-exact-output");
    }
    @Test public void displayRefreshKeepsOverflowScrollPositionAndFocus() {
        overflowModes();
        ScrollView scroll = field("modeScroll");
        scroll.scrollTo(0, 160); scroll.requestFocus();
        refresh();
        ScrollView after = field("modeScroll");
        assertEquals(160, after.getScrollY());
        assertTrue("Scroll focus=" + after.isFocusable() + ", touch=" + after.isInTouchMode(), after.hasFocus());
    }
    private void saveFrame(String name) {
        File output = new File("build/reports/tester-edgecases", name + ".png");
        assertTrue(output.getParentFile().isDirectory() || output.getParentFile().mkdirs());
        Bitmap bitmap = Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888);
        Presentation presentation = field("presentation");
        presentation.getWindow().getDecorView().draw(new Canvas(bitmap));
        try (FileOutputStream stream = new FileOutputStream(output)) {
            assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream));
        } catch (IOException error) { throw new AssertionError(error); }
        finally { bitmap.recycle(); }
    }
    private void assertOnScreen(View view) {
        int[] location = new int[2]; view.getLocationOnScreen(location);
        assertTrue("Control above screen", location[1] >= 0);
        assertTrue("Control below screen", location[1] + view.getHeight() <= 1080);
        assertTrue("Control outside horizontal bounds", location[0] >= 0 && location[0] + view.getWidth() <= 1920);
        assertTrue("Control has no visible size", view.getHeight() > 0 && view.getWidth() > 0);
    }
    @Test public void emptySupportedModesAndMissingProductStayExplicit() {
        modes = new Display.Mode[0]; refresh();
        for (TextView view : texts()) assertFalse("Empty API list must not create mode marks",
                "●".contentEquals(view.getText()) || "✓".contentEquals(view.getText()));
        click("Display details");
        assertEquals("null", text("null").getText().toString());
        assertTrue(allText().contains("[]"));
        click("Exact API output");
        assertTrue(allText().contains("getSupportedModes()\n[]"));
        assertTrue(allText().contains("getDeviceProductInfo()\nnull"));
    }
    @Test public void manyOddRatesRemainReadableInOtherCellAndExactOutput() {
        modes = new Display.Mode[80];
        for (int i = 0; i < modes.length; i++) modes[i] = mode(200 + i, 1920, 1080, 70.123f + i);
        current = modes[79]; refresh();
        ScrollView scroll = field("modeScroll");
        assertTrue("Tall Other Hz cell must scroll", scroll.canScrollVertically(1));
        assertTrue(allText().contains("● 149.123"));
        scroll.setSmoothScrollingEnabled(false);
        scroll.fullScroll(View.FOCUS_DOWN); layout(1920, 1080);
        assertFalse(scroll.canScrollVertically(1));
        assertOnScreen(text("Display details"));
        click("Display details");
        assertTrue(allText().contains("149.123"));
        click("Exact API output");
        assertTrue(allText().contains("id=279"));
    }

    @Test public void activityRecreationRestoresDetailsAndExactOutput() {
        for (String label : new String[]{"Display details", "Exact API output"}) {
            click(label);
            String previousPage = field("page").toString();
            controller.recreate();
            activity = controller.get();
            surface(1920, 1080);
            assertEquals(previousPage, field("page").toString());
        }
        key(KeyEvent.KEYCODE_BACK); assertEquals("DETAILS", field("page").toString());
        key(KeyEvent.KEYCODE_BACK); assertEquals("TESTER", field("page").toString());
    }

    @Test public void ignoredUhdPreferenceDoesNotClaimActualUhdOutput() {
        Display.Mode hd = current;
        Display.Mode uhd = mode(3, 3840, 2160, 60f);
        modes = new Display.Mode[]{hd, uhd};
        controller.recreate(); activity = controller.get(); surface(1920, 1080);
        assertEquals(3, activity.getWindow().getAttributes().preferredDisplayModeId);
        assertEquals(hd, current);
        assertTrue(allText().contains("Current: id=1 · 1920 × 1080"));
        assertTrue(allText().contains("Requested: id=3 · 3840 × 2160"));
        assertTrue(allText().contains("Surface: 1920 × 1080"));
        click("Display details");
        current = uhd; refresh(); surface(3840, 2160);
        assertEquals("DETAILS", field("page").toString());
        assertTrue(allText().contains("id=3 · 3840 × 2160"));
    }
    private void failAndRecover(Fault injected) {
        click("Display details");
        VirtualDisplay previous = field("virtualDisplay");
        android.view.SurfaceView surface = field("testSurface");
        activity.surfaceDestroyed(surface.getHolder());
        fault = injected;
        activity.surfaceChanged(surface.getHolder(), 1, 1920, 1080);
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        assertNull(field("presentation"));
        assertNull(field("virtualDisplay"));
        assertFalse("Previous display leaked", previous.getDisplay().isValid());
        DisplayManager manager = (DisplayManager) activity.getSystemService(android.content.Context.DISPLAY_SERVICE);
        assertEquals("Failed allocation/presentation left a virtual display", 1, manager.getDisplays().length);
        List<TextView> failure = new ArrayList<>();
        collect(activity.getWindow().getDecorView(), failure);
        assertTrue(failure.stream().anyMatch(view -> view.getText().toString().contains(
                "Could not create the full-resolution test surface")));
        fault = Fault.NONE;
        controller.recreate(); activity = controller.get(); surface(1920, 1080);
        assertEquals("DETAILS", field("page").toString());
        assertEquals(2, manager.getDisplays().length);
        assertOnScreen(text("Back to tester"));
    }
    @Test public void nullAllocationReleasesResourcesAndRecovers() { failAndRecover(Fault.NULL_DISPLAY); }
    @Test public void rejectedAllocationReleasesResourcesAndRecovers() { failAndRecover(Fault.ALLOCATION_REJECTED); }
    @Test public void outOfMemoryAllocationReleasesResourcesAndRecovers() { failAndRecover(Fault.ALLOCATION_OOM); }
    @Test public void failedPresentationReleasesAllocatedDisplayAndRecovers() { failAndRecover(Fault.SHOW_REJECTED); }
    @Test public void outOfMemoryPresentationReleasesAllocatedDisplayAndRecovers() { failAndRecover(Fault.SHOW_OOM); }
    @Test public void repeatedSurfaceAndActivityRecreationLeavesNoDisplaysAfterExit() {
        DisplayManager manager = (DisplayManager) activity.getSystemService(android.content.Context.DISPLAY_SERVICE);
        for (int i = 0; i < 3; i++) {
            android.view.SurfaceView surface = field("testSurface");
            activity.surfaceDestroyed(surface.getHolder());
            surface(1920, 1080);
            assertEquals(2, manager.getDisplays().length);
            controller.recreate(); activity = controller.get(); surface(1920, 1080);
            assertEquals(2, manager.getDisplays().length);
        }
        controller.pause().stop().destroy(); controller = null;
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        assertEquals(1, manager.getDisplays().length);
    }

    @Test public void allocationFailureStillAllowsBackToExit() {
        android.view.SurfaceView surface = field("testSurface");
        activity.surfaceDestroyed(surface.getHolder());
        fault = Fault.NULL_DISPLAY;
        activity.surfaceChanged(surface.getHolder(), 1, 1920, 1080);
        activity.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK));
        activity.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BACK));
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        assertTrue("Failure screen must allow Back to exit", activity.isFinishing());
        assertNull(field("virtualDisplay"));
    }

}
