package com.gathin.tvhome;

import com.gathin.tvhome.TvCleanupFlow.State;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import org.junit.Before;
import org.junit.Test;
import static org.junit.Assert.*;

/**
 * Verification step 4 of docs/plans/2026-12-19-tv-cleanup-on-the-tv.md: the connection reaches every state in the plan's
 * diagram from fakes for Settings values, mDNS and the ADB client, including a wrong code, a forgotten key, Wireless
 * debugging off on an allowed and on a new network, and a lost reply.
 */
public class TvCleanupFlowTest {
    static final class FakeDevice implements TvCleanupFlow.Device {
        boolean supported = true, developer = true, debugging, mayWrite, helper, paired, refuseOnNewNetwork, helperRestored;
        int devOptionsOpened, aboutOpened, helperAsked;
        final List<Boolean> writes = new ArrayList<>();
        @Override public boolean wirelessDebuggingSupported() { return supported; }
        @Override public boolean developerOptions() { return developer; }
        @Override public boolean wirelessDebugging() { return debugging; }
        @Override public boolean mayWriteSecureSettings() { return mayWrite; }
        @Override public boolean setWirelessDebugging(boolean on) { writes.add(on); debugging = on; return true; }
        @Override public boolean helperRunning() { return helper; }
        @Override public void askForHelper() { helperAsked++; }
        @Override public void restoreHelper() { helperRestored = true; }
        @Override public void openDeveloperOptions() { devOptionsOpened++; }
        @Override public void openAbout() { aboutOpened++; }
        @Override public boolean paired() { return paired; }
        @Override public void setPaired(boolean p) { paired = p; }
    }

    static final class FakeKeypad implements TvCleanupFlow.Keypad {
        int shown, wrong, hidden, hints;
        Runnable menu;
        java.util.function.IntConsumer port;
        @Override public void showHint(Runnable onMenu) { hints++; menu = onMenu; }
        @Override public void askPort(java.util.function.IntConsumer typed) { port = typed; }
        @Override public void showCode() { shown++; }
        @Override public void wrongCode() { wrong++; }
        @Override public void hide() { hidden++; }
    }

    /** adbd on the TV: one right code, a key it knows or has forgotten, and commands it saw. */
    static final class FakeAdbd {
        String code = "482913";
        boolean knowsKey, closed, refuses;
        final List<String> shell = new ArrayList<>();
        TvAdb client() {
            return new TvAdb() {
                @Override public void pair(String host, int port, String typed) throws Exception {
                    if (!code.equals(typed)) throw new WrongCode(null);
                    knowsKey = true;
                }
                @Override public void connect(String host, int port) throws Exception { if (refuses) throw new java.io.IOException("refused"); if (!knowsKey) throw new NotPaired(null); }
                @Override public String shell(String command) { shell.add(command); return ""; }
                @Override public void close() { closed = true; }
            };
        }
    }

    private FakeDevice device;
    private FakeKeypad keypad;
    private FakeAdbd adbd;
    private TvCleanupFlow flow;
    private final Set<State> seen = EnumSet.noneOf(State.class);

    @Before public void setUp() {
        device = new FakeDevice(); keypad = new FakeKeypad(); adbd = new FakeAdbd();
        flow = new TvCleanupFlow(device, keypad, adbd::client, Runnable::run, Runnable::run, (s, d) -> seen.add(s));
        flow.selfPackage = "net.biohack.homeboard";
    }

    @Test public void noWirelessDebuggingIsUnsupported() {
        device.supported = false;
        flow.open();
        assertEquals(State.UNSUPPORTED, flow.state());
        assertEquals(0, device.devOptionsOpened);
    }

    @Test public void firstSetupThroughTheKeypadWithAWrongCodeFirst() {
        device.debugging = true;
        flow.open();
        assertEquals(State.NOT_PAIRED, flow.state());
        flow.setUp();
        assertEquals(State.SETTING_UP, flow.state());
        assertEquals(1, device.helperAsked);
        assertEquals("Accessibility is in front: nothing opens over it", 0, device.devOptionsOpened);
        flow.serviceFound(AdbServiceWatch.PAIRING, "192.168.1.61", 37415);
        assertEquals("no keypad without the helper", State.SETTING_UP, flow.state());
        device.helper = true;
        flow.helperBound();
        assertEquals(State.KEYPAD, flow.state());
        flow.codeEntered("111111");
        assertEquals(State.KEYPAD, flow.state());
        assertEquals(1, keypad.wrong);
        flow.keypadBack();
        assertEquals(State.SETTING_UP, flow.state());
        assertEquals("the guidance line is back", 1, keypad.hints);
        flow.serviceFound(AdbServiceWatch.PAIRING, "192.168.1.61", 41001);
        flow.codeEntered("482913");
        assertEquals("paired, waiting for the connect service", State.PAIRED, flow.state());
        assertTrue(device.paired);
        flow.serviceFound(AdbServiceWatch.CONNECT, "192.168.1.61", 41873);
        assertEquals(State.CONNECTED, flow.state());
        assertEquals("the one self-grant, through CleanupCommands", List.of("pm grant net.biohack.homeboard android.permission.WRITE_SECURE_SETTINGS"), adbd.shell);
        assertTrue(device.helperRestored);
    }

    /** Home pressed with the keypad up, then Set up again: on Cast1 the button did nothing (0.1.367). */
    @Test public void setUpWorksAgainAfterHomeWasPressedOnTheKeypad() {
        device.helper = true;
        flow.open(); flow.setUp();
        flow.serviceFound(AdbServiceWatch.PAIRING, "192.168.1.61", 37021);
        assertEquals(State.KEYPAD, flow.state());
        flow.backInFront();
        assertEquals(State.SETTING_UP, flow.state());
        assertTrue(keypad.hidden > 0);
        int opened = device.devOptionsOpened, shown = keypad.shown;
        flow.setUp();
        assertEquals(opened + 1, device.devOptionsOpened);
        assertEquals("the pairing screen is still open: its keypad shows again", State.KEYPAD, flow.state());
        assertEquals(shown + 1, keypad.shown);
        flow.serviceLost(AdbServiceWatch.PAIRING);
        assertEquals("and goes when that screen closes", State.SETTING_UP, flow.state());
    }

    @Test public void thePairingScreenClosingTakesTheKeypadAway() {
        device.debugging = true; device.helper = true;
        flow.open(); flow.setUp();
        flow.serviceFound(AdbServiceWatch.PAIRING, "192.168.1.61", 37415);
        assertEquals(State.KEYPAD, flow.state());
        flow.serviceLost(AdbServiceWatch.PAIRING);
        assertEquals(State.SETTING_UP, flow.state());
        assertEquals("the guidance line replaces the keypad", 2, keypad.hints);
        flow.codeEntered("482913");
        assertFalse("no code goes anywhere once the screen closed", device.paired);
    }

    /** A flow whose worker runs only when told, so a test can put an event between a request and its reply. */
    private List<Runnable> deferredFlow(List<State> order) {
        List<Runnable> work = new ArrayList<>();
        flow = new TvCleanupFlow(device, keypad, adbd::client, work::add, Runnable::run, (s, d) -> order.add(s));
        flow.selfPackage = "net.biohack.homeboard";
        return work;
    }

    /** Cast1, 2026-12-19: the pairing service's mDNS record goes away before the successful reply is handled. */
    @Test public void aPairingServiceThatEndsBeforeItsReplyStillPairs() {
        List<State> order = new ArrayList<>();
        List<Runnable> work = deferredFlow(order);
        device.debugging = true; device.helper = true;
        flow.open(); flow.setUp();
        flow.serviceFound(AdbServiceWatch.PAIRING, "192.168.1.61", 41077);
        flow.codeEntered("482913");
        flow.serviceLost(AdbServiceWatch.PAIRING);
        assertEquals("the reply decides, not the lost service", State.KEYPAD, flow.state());
        work.remove(0).run();
        assertTrue(device.paired);
        assertEquals(List.of(State.NOT_PAIRED, State.SETTING_UP, State.KEYPAD, State.PAIRED), order);
    }

    @Test public void aWrongCodeAfterItsScreenClosedWaitsForTheNextScreen() {
        List<Runnable> work = deferredFlow(new ArrayList<>());
        device.debugging = true; device.helper = true;
        flow.open(); flow.setUp();
        flow.serviceFound(AdbServiceWatch.PAIRING, "192.168.1.61", 41077);
        flow.codeEntered("111111");
        flow.serviceLost(AdbServiceWatch.PAIRING);
        work.remove(0).run();
        assertEquals(State.SETTING_UP, flow.state());
        assertEquals(2, keypad.hints);
        flow.serviceFound(AdbServiceWatch.PAIRING, "192.168.1.61", 41078);
        assertEquals(State.KEYPAD, flow.state());
    }

    @Test public void setupOpensOneScreenAtATimeInThePlansOrder() {
        device.developer = false;
        flow.open(); flow.setUp();
        assertEquals(1, device.devOptionsOpened); assertEquals(0, device.helperAsked);
        flow.setUp();
        assertEquals("the page refused: About, for the build number", 1, device.aboutOpened);
        assertEquals(TvCleanupFlow.ABOUT, flow.detail());
        device.developer = true;
        flow.developerOptionsChanged(true);
        assertEquals("then the helper", 1, device.helperAsked); assertEquals(1, device.devOptionsOpened);
        assertEquals("", flow.detail());
        device.helper = true;
        flow.helperBound();
        assertEquals("then Wireless debugging, with the guidance line", 2, device.devOptionsOpened);
        assertEquals(1, keypad.hints);
    }

    @Test public void withoutMdnsBothPortsAreTyped() {
        device.debugging = true; device.helper = true;
        flow.open(); flow.setUp();
        keypad.menu.run();
        keypad.port.accept(41077);
        assertEquals(State.KEYPAD, flow.state());
        flow.codeEntered("482913");
        assertTrue(device.paired);
        keypad.port.accept(39443);
        assertEquals(State.CONNECTED, flow.state());
    }

    @Test public void oneCodeAndOneConnectionAtATime() {
        List<Runnable> work = deferredFlow(new ArrayList<>());
        device.debugging = true; device.helper = true;
        flow.open(); flow.setUp();
        flow.serviceFound(AdbServiceWatch.PAIRING, "192.168.1.61", 41077);
        flow.codeEntered("482913"); flow.codeEntered("482913");
        assertEquals("a second OK sends nothing", 1, work.size());
        work.remove(0).run();
        flow.serviceFound(AdbServiceWatch.CONNECT, "192.168.1.61", 39443);
        flow.serviceFound(AdbServiceWatch.CONNECT, "192.168.1.61", 39443);
        assertEquals("a repeated announcement starts no second connection", 1, work.size());
        work.remove(0).run();
        assertEquals(State.CONNECTED, flow.state());
    }

    @Test public void offOnAnAllowedNetworkHomeboardSwitchesItOnWithNoNewCode() {
        device.paired = true; adbd.knowsKey = true; device.mayWrite = true; device.debugging = false;
        flow.open();
        assertEquals(State.DEBUGGING_OFF, flow.state());
        assertEquals(List.of(true), device.writes);
        flow.wirelessDebuggingChanged(true);
        flow.serviceFound(AdbServiceWatch.CONNECT, "192.168.1.61", 40000);
        assertEquals(State.CONNECTED, flow.state());
        assertTrue("no grant: Homeboard already holds it", adbd.shell.isEmpty());
        flow.leave();
        assertEquals("left as found: it was off", List.of(true, false), device.writes);
        assertEquals(State.PAIRED, flow.state());
        assertTrue(adbd.closed);
    }

    @Test public void offOnANewNetworkAsksThePerson() {
        device.paired = true; adbd.knowsKey = true; device.mayWrite = true;
        flow.open();
        assertEquals(State.DEBUGGING_OFF, flow.state());
        flow.wirelessDebuggingChanged(false);   // Android switched it straight back off
        assertEquals(State.ASK_PERSON, flow.state());
        assertEquals("new network", flow.detail());
        device.debugging = true;
        flow.wirelessDebuggingChanged(true);
        flow.serviceFound(AdbServiceWatch.CONNECT, "192.168.1.61", 40001);
        assertEquals("the person turned it on; no new code", State.CONNECTED, flow.state());
    }

    @Test public void developerOptionsOffAsksThePersonAndHomeboardNeverTurnsItOn() {
        device.paired = true; device.mayWrite = true; device.developer = false;
        flow.open();
        assertEquals(State.ASK_PERSON, flow.state());
        assertTrue(device.writes.isEmpty());
    }

    @Test public void aForgottenKeyGoesBackToNotPaired() {
        device.paired = true; device.debugging = true; adbd.knowsKey = false;
        flow.open();
        flow.serviceFound(AdbServiceWatch.CONNECT, "192.168.1.61", 40002);
        assertEquals(State.NOT_PAIRED, flow.state());
        assertFalse(device.paired);
    }

    @Test public void aLostReplyMidChangeIsCheckedNeverRetried() {
        device.paired = true; device.debugging = true; adbd.knowsKey = true; device.mayWrite = true;
        flow.open();
        flow.serviceFound(AdbServiceWatch.CONNECT, "192.168.1.61", 40003);
        flow.applying();
        assertEquals(State.APPLYING, flow.state());
        flow.lost();
        assertEquals(State.UNKNOWN, flow.state());
        assertNull(flow.connection());
        flow.checkWhatHappened();
        assertEquals(State.CONNECTED, flow.state());
        flow.applying(); flow.applied();
        assertEquals(State.CONNECTED, flow.state());
        device.debugging = false;
        flow.wirelessDebuggingChanged(false);   // switched off later, from Settings: Homeboard switches it back on
        assertEquals(State.DEBUGGING_OFF, flow.state());
        assertEquals(List.of(true), device.writes);
    }

    @Test public void anAnswerAfterLeavingOpensNothing() {
        device.paired = true; device.debugging = true; adbd.knowsKey = true; device.mayWrite = true;
        List<Runnable> work = new ArrayList<>();
        flow = new TvCleanupFlow(device, keypad, adbd::client, work::add, Runnable::run, (s, d) -> seen.add(s));
        flow.open();
        flow.serviceFound(AdbServiceWatch.CONNECT, "192.168.1.61", 39443);
        flow.leave();
        while (!work.isEmpty()) work.remove(0).run();
        assertEquals(State.PAIRED, flow.state());
        assertTrue("the late connection is closed", adbd.closed);
        assertNull(flow.connection());
        flow.serviceFound(AdbServiceWatch.CONNECT, "192.168.1.61", 39444);
        assertTrue("and none is made after leaving", work.isEmpty());
    }

    @Test public void everyStateInTheDiagramIsReached() {
        noWirelessDebuggingIsUnsupported(); setUp();
        Set<State> all = EnumSet.noneOf(State.class);
        all.addAll(seen);
        for (Runnable path : new Runnable[]{this::firstSetupThroughTheKeypadWithAWrongCodeFirst, this::offOnANewNetworkAsksThePerson,
                this::aLostReplyMidChangeIsCheckedNeverRetried, () -> { device.supported = false; flow.open(); }}) {
            setUp(); path.run(); all.addAll(seen);
        }
        assertEquals(EnumSet.allOf(State.class), all);
    }
}
