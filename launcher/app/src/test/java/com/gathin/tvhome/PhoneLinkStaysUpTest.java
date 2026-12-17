package com.gathin.tvhome;

import static org.junit.Assert.*;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.LinkAddress;
import android.net.LinkProperties;
import android.os.Looper;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.time.Duration;
import java.util.Collections;
import java.util.concurrent.CompletableFuture;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.util.ReflectionHelpers;
import org.robolectric.util.ReflectionHelpers.ClassParameter;

/**
 * The code on a TV's top row is always there while Home is on screen. The link behind it was started once, when Home resumed, so after
 * the link's 15 minute idle limit, or when the network came up after Home did, the tile said only "QR" until Home was left and opened
 * again (Will, 2026-12-17, Cast2: "there's no QR code on cast2 --- it just says QR").
 */
@RunWith(RobolectricTestRunner.class) @Config(sdk = 34, qualifiers = "w960dp-h540dp-television")
public class PhoneLinkStaysUpTest {
    public static class Home extends MainActivity { @Override protected boolean automaticNativeDashboard() { return false; } }
    private org.robolectric.android.controller.ActivityController<Home> controller;
    private Home activity;

    @Before public void layout() {
        var prefs = RuntimeEnvironment.getApplication().getSharedPreferences("widget-home", 0); prefs.edit().clear().commit();
        HomeLayout layout = new HomeLayout(); layout.widgets.clear(); layout.widgets.add(HomeLayout.GROCERY);
        layout.homePositions.put(HomeLayout.GROCERY, new HomeLayout.HomePosition(0, 0, 0));
        prefs.edit().putString("layout", layout.encode()).putBoolean("single-screen-default-v1", true).commit();
    }
    @After public void close() { if (controller != null) controller.pause().stop().destroy(); }

    private void open() { controller = Robolectric.buildActivity(Home.class).setup(); activity = controller.get(); pass(Duration.ZERO); }
    /** Runs the main thread's own timers for this long on the test clock. */
    private void pass(Duration time) { Shadows.shadowOf(Looper.getMainLooper()).idleFor(time); }
    /** The link the tile draws, or null when it draws the "QR" placeholder. */
    private String shown() { Object tile = ReflectionHelpers.getField(activity, "phoneQr"); return ReflectionHelpers.getField(tile, "link"); }

    private static void network(boolean up) throws Exception {
        ConnectivityManager cm = (ConnectivityManager) RuntimeEnvironment.getApplication().getSystemService(Context.CONNECTIVITY_SERVICE);
        LinkProperties links = new LinkProperties();
        if (up) {
            LinkAddress address = ReflectionHelpers.callConstructor(LinkAddress.class, ClassParameter.from(InetAddress.class, own()), ClassParameter.from(int.class, 24));
            ReflectionHelpers.callInstanceMethod(links, "addLinkAddress", ClassParameter.from(LinkAddress.class, address));
        }
        Shadows.shadowOf(cm).setLinkProperties(cm.getActiveNetwork(), links);
    }
    /** This machine's private address: the listener really binds to it. */
    private static InetAddress own() throws Exception {
        for (NetworkInterface each : Collections.list(NetworkInterface.getNetworkInterfaces()))
            for (InetAddress a : Collections.list(each.getInetAddresses())) if (a instanceof Inet4Address && a.isSiteLocalAddress()) return a;
        throw new AssertionError("this test needs a private IPv4 address (the build container has one)");
    }

    @Test public void anUntouchedTvStillShowsACodeAfterTheIdleLimit() throws Exception {
        network(true); open();
        String first = shown(); assertNotNull("the code shows when Home opens", first);
        pass(Duration.ofMillis(PhoneEditorSession.IDLE + 6_000));
        assertNotNull("the tile says only \"QR\" after 15 minutes", shown());
        assertNotEquals("the link restarted with a fresh invitation", first, shown());
        pass(Duration.ofMillis(3 * PhoneEditorSession.IDLE));
        assertNotNull("and it keeps restarting", shown());
    }

    @Test public void theCodeAppearsWhenTheNetworkComesUpAfterHome() throws Exception {
        network(false); open();
        assertNull("no network: no code", shown());
        android.view.View tile = ReflectionHelpers.getField(activity, "phoneQr");
        assertEquals("the tile says why, not just \"QR\"", "No network", ReflectionHelpers.getField(tile, "reason"));
        assertEquals("No network", tile.getContentDescription().toString());
        network(true); pass(Duration.ofSeconds(6));
        assertNotNull("the network is up and Home is still on screen", shown());
        assertEquals(activity.getString(R.string.hb_phone_scan), tile.getContentDescription().toString());
    }

    @Test public void doneEditingOnTheLastPhoneBringsAFreshCode() throws Exception {
        network(true); open();
        String first = shown();
        PhoneEditor editor = ReflectionHelpers.getField(activity, "phoneEditor");
        PhoneEditorSession session = ReflectionHelpers.getField(editor, "session");
        String token = session.join(session.invitation(), "Pixel");
        // The server thread's side of the call: the command itself runs on the main thread.
        CompletableFuture<JSONObject> reply = CompletableFuture.supplyAsync(() -> {
            try { return editor.command("/api/stop", new JSONObject(), token); } catch (Exception e) { throw new RuntimeException(e); }
        });
        while (!reply.isDone()) { pass(Duration.ZERO); Thread.onSpinWait(); }
        assertTrue(reply.get().getBoolean("ok"));
        pass(Duration.ofMillis(300));
        assertNotNull("the tile says only \"QR\" after Done editing", shown());
        assertNotEquals(first, shown());
    }

    @Test public void theLinkStaysDownWhileHomeIsNotOnScreen() throws Exception {
        network(true); open();
        controller.pause().stop();
        assertNull(shown());
        pass(Duration.ofMinutes(20));
        assertNull("nothing listens for phones behind another app", shown());
        controller.restart().start().resume(); pass(Duration.ZERO);
        assertNotNull(shown());
    }
}
