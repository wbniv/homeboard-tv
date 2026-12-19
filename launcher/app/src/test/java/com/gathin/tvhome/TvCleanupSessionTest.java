package com.gathin.tvhome;

import android.content.Context;
import android.os.Looper;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.json.JSONObject;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

/**
 * A whole visit against a simulated TV that answers the exact commands {@link CleanupCommands} sends, as a real TV prints
 * them: switch off and back on, a connection cut before and after the change, the way back through Settings, and leaving
 * (docs/plans/2026-12-19-tv-cleanup-on-the-tv.md, verification steps 4 and 8 without a TV).
 */
@RunWith(RobolectricTestRunner.class) @Config(sdk = 34)
public class TvCleanupSessionTest {
    private static final String APP = "org.example.rehearsal";

    /** Packages and their enabled state; the process list changes at every look, as it does on a TV. */
    static final class ShellTv {
        final Map<String, Integer> enabled = new LinkedHashMap<>();
        final List<String> changes = new ArrayList<>();
        final JSONObject match;
        String cut = "";
        int looks, connections;
        boolean closed;

        ShellTv(JSONObject match) {
            this.match = match;
            enabled.put("android", 0);   // on every TV, and the only name without a dot: the check stopped on it (Cast1)
            enabled.put("net.biohack.homeboard.debug", 0); enabled.put("com.example.streaming", 0); enabled.put(APP, 0);
        }

        private String dump() {
            StringBuilder b = new StringBuilder("Packages:\n");
            int uid = 10049;
            for (Map.Entry<String, Integer> e : enabled.entrySet())
                b.append("  Package [").append(e.getKey()).append("] (1a2b3c):\n    appId=").append(uid++).append("\n    versionCode=1 minSdk=26 targetSdk=34\n")
                        .append("    User 0: ceDataInode=1 installed=true hidden=false suspended=false stopped=false enabled=").append(e.getValue()).append(" instant=false\n")
                        .append("    flags=[ ").append(e.getKey().equals(APP) ? "" : "SYSTEM ").append("HAS_CODE ALLOW_CLEAR_USER_DATA ]\n")
                        .append("    signatures=PackageSignatures{77fe21 version:3, signatures:[").append(e.getKey().equals("android") ? "1a2b3c4d" : "5e6f7a8b").append("], past signatures:[]}\n");
            return b + "\nHidden system packages:\n  Package [com.example.streaming] (9f):\n    appId=10051\n    versionCode=1 minSdk=26\n    User 0: installed=true enabled=0\n";
        }

        TvAdb client() {
            connections++;
            return new TvAdb() {
                boolean gone;
                @Override public void pair(String host, int port, String code) { }
                @Override public void connect(String host, int port) { }
                @Override public void close() { gone = true; closed = true; }
                @Override public String shell(String c) throws Exception {
                    if (gone) throw new IOException("closed");
                    if (c.equals("pm list features")) return "feature:android.software.leanback\n";
                    if (c.equals("getprop ro.serialno")) return "example\n";
                    if (c.startsWith("getprop ro.product.")) { String k = c.substring(19); return match.getString(k.equals("name") ? "product" : k) + "\n"; }
                    if (c.equals("getprop ro.build.fingerprint")) return match.getString("fingerprint") + "\n";
                    if (c.equals("am get-current-user")) return "0\n";
                    if (c.equals("pm list packages --user 0")) return "package:" + String.join("\npackage:", enabled.keySet()) + "\n";
                    if (c.equals("dumpsys package packages")) return dump();
                    if (c.startsWith("cmd package ")) return "net.biohack.homeboard.debug/com.gathin.tvhome.MainActivity\n";
                    if (c.startsWith("ps ")) return "UID NAME\n0 init\n10050 net.biohack.homeboard.debug\n" + (looks++ % 2 == 0 ? "10051 com.example.streaming\n" : "");
                    if (c.startsWith("pm ") && c.endsWith(" --user 0 " + APP)) {
                        if (cut.equals("before")) { cut = ""; gone = true; throw new IOException("cut before"); }
                        changes.add(c);
                        enabled.put(APP, c.startsWith("pm disable-user") ? 3 : c.startsWith("pm enable") ? 1 : 0);
                        if (cut.equals("after")) { cut = ""; gone = true; throw new IOException("cut after"); }
                        return "Package " + APP + " new state: changed\n";
                    }
                    throw new AssertionError("unexpected command: " + c);
                }
            };
        }
    }

    private Context context;
    private TvCleanupFlowTest.FakeDevice device;
    private ShellTv tv;

    @Before public void setUp() throws Exception {
        context = RuntimeEnvironment.getApplication();
        List<JSONObject> profiles = TvCleanupSession.loadProfiles(context);
        assertEquals("the debug build's only profile is the rehearsal's", 1, profiles.size());
        tv = new ShellTv(profiles.get(0).getJSONObject("match"));
        device = new TvCleanupFlowTest.FakeDevice(); device.paired = true; device.debugging = true; device.mayWrite = true;
    }

    private static void idle() { Shadows.shadowOf(Looper.getMainLooper()).idle(); }

    private TvCleanupSession visit() {
        TvCleanupSession s = new TvCleanupSession(context, () -> { }, device, tv::client, Runnable::run);
        s.flow.open();
        s.flow.serviceFound(AdbServiceWatch.CONNECT, "192.168.1.61", 39443); idle();
        assertEquals(TvCleanupFlow.State.CONNECTED, s.flow.state());
        assertFalse("the inspection passed", s.failed);
        return s;
    }

    private void switchOff(TvCleanupSession s) {
        int was = tv.enabled.get(APP);
        s.ticked.clear();   // as Choose apps does
        s.toggle(APP); s.prepare(); idle();
        assertEquals(TvCleanupSession.Page.CONFIRM, s.page);
        assertEquals("nothing is changed before the person confirms", was, (int) tv.enabled.get(APP));
        s.apply(); idle();
    }

    @Test public void offAndBackOnWithTheExactOriginalState() {
        for (int before : new int[]{0, 1}) {
            tv.enabled.put(APP, before); tv.changes.clear();
            TvCleanupSession s = visit();
            assertEquals(1, s.candidates().size());
            assertTrue("nothing to turn back on yet", s.off.isEmpty());
            switchOff(s);
            assertEquals(3, (int) tv.enabled.get(APP));
            assertEquals(TvCleanupFlow.State.CONNECTED, s.flow.state());
            assertEquals(1, s.off.size());
            assertEquals(before, s.off.get(0).before);
            s.close();
            TvCleanupSession later = visit();
            assertEquals("a later visit still offers it", 1, later.off.size());
            later.restore(later.off); idle();
            assertEquals(before, (int) tv.enabled.get(APP));
            assertTrue(later.off.isEmpty());
            assertEquals(List.of("pm disable-user --user 0 " + APP, (before == 0 ? "pm default-state" : "pm enable") + " --user 0 " + APP), tv.changes);
            later.close();
        }
    }

    @Test public void backingOutAtTheConfirmationLeavesNothingToTurnBackOn() {
        TvCleanupSession s = visit();
        s.toggle(APP); s.prepare(); idle(); s.close();
        assertTrue(visit().off.isEmpty());
        assertTrue(tv.changes.isEmpty());
    }

    @Test public void aCutAfterTheChangeIsCheckedAndReportedOff() {
        TvCleanupSession s = visit();
        tv.cut = "after";
        switchOff(s);
        assertEquals(TvCleanupFlow.State.UNKNOWN, s.flow.state());
        s.checkWhatHappened(); idle();
        assertEquals(Map.of(APP, "disabled"), s.outcomes);
        assertEquals("never sent again", 1, tv.changes.size());
        assertEquals(1, s.off.size());
        tv.cut = "after";
        s.restore(s.off); idle();
        assertEquals("a cut while turning back on is checked too", TvCleanupFlow.State.UNKNOWN, s.flow.state());
        s.checkWhatHappened(); idle();
        assertEquals(Map.of(APP, "original"), s.outcomes);
        assertTrue(s.off.isEmpty());
        assertEquals(0, (int) tv.enabled.get(APP));
    }

    @Test public void aCutBeforeTheChangeIsCheckedAndReportedOn() {
        TvCleanupSession s = visit();
        tv.cut = "before";
        switchOff(s);
        assertEquals(TvCleanupFlow.State.UNKNOWN, s.flow.state());
        s.checkWhatHappened(); idle();
        assertEquals(Map.of(APP, "original"), s.outcomes);
        assertTrue(tv.changes.isEmpty());
        assertTrue(s.off.isEmpty());
        switchOff(s);
        assertEquals("and can be done again, by the person", 3, (int) tv.enabled.get(APP));
    }

    @Test public void theRehearsalsCutHappensOnceAndOnlyToASwitchOff() {
        TvCleanupSession s = visit();
        CleanupCommands.cut = CleanupCommands.Cut.AFTER;
        switchOff(s);
        assertNull(CleanupCommands.cut);
        assertEquals(TvCleanupFlow.State.UNKNOWN, s.flow.state());
        assertEquals("the change was really sent", 3, (int) tv.enabled.get(APP));
        s.checkWhatHappened(); idle();
        CleanupCommands.cut = CleanupCommands.Cut.BEFORE;
        s.restore(s.off); idle();
        assertEquals("turning on is not cut", 0, (int) tv.enabled.get(APP));
        switchOff(s);
        assertEquals("nothing was sent", 0, (int) tv.enabled.get(APP));
        s.checkWhatHappened(); idle();
        assertEquals(Map.of(APP, "original"), s.outcomes);
    }

    @Test public void turnedOnInSettingsIsNoLongerOffered() {
        TvCleanupSession s = visit();
        switchOff(s); s.close();
        tv.enabled.put(APP, 1);   // Settings → Apps → Enable, where the app was on by default before
        TvCleanupSession later = visit();
        assertTrue(later.off.isEmpty());
        assertEquals(1, tv.changes.size());
    }

    @Test public void aRefusalBeforeAnyChangeIsNotALostConnection() {
        TvCleanupSession s = visit();
        s.toggle(APP); s.prepare(); idle();
        tv.enabled.put("com.example.streaming", 3);   // something else changed meanwhile
        s.apply(); idle();
        assertEquals(TvCleanupFlow.State.CONNECTED, s.flow.state());
        assertTrue(s.failed);
        assertTrue(tv.changes.isEmpty());
        int before = tv.connections;
        s.checkAgain(); idle();
        assertFalse(s.failed);
        assertEquals("Check again makes a new connection", before + 1, tv.connections);
    }

    @Test public void awayInSettingsMakesNoConnectionUntilHomeboardIsBack() {
        device.debugging = false; device.developer = false;
        TvCleanupSession s = new TvCleanupSession(context, () -> { }, device, tv::client, Runnable::run);
        s.flow.open();
        assertEquals(TvCleanupFlow.State.ASK_PERSON, s.flow.state());
        assertTrue("the visit waits", s.hidden());
        device.developer = true; device.debugging = true;
        s.flow.wirelessDebuggingChanged(true);
        s.flow.serviceFound(AdbServiceWatch.CONNECT, "192.168.1.61", 39443); idle();
        assertEquals(0, tv.connections);
        s.shown(); idle();
        assertEquals(TvCleanupFlow.State.CONNECTED, s.flow.state());
        assertFalse("connected and left: the visit is over", s.hidden());
        s.finish();
        assertTrue(tv.closed);
        assertEquals("left as found: it was off", Boolean.FALSE, device.writes.get(device.writes.size() - 1));
    }
}
