package com.gathin.tvhome;

import java.util.concurrent.Executor;

/**
 * The states of TV cleanup's connection to its own TV, as the plan's state diagram draws them
 * (docs/plans/2026-12-19-tv-cleanup-on-the-tv.md, "The states", step 4). Everything it touches comes in through
 * interfaces, so a test drives every state from fakes; {@link TvCleanupDevice} is the real one.
 *
 * <p>Nothing waits a guessed time. Homeboard learns that Wireless debugging is on, off, or refused on this network from
 * Settings.Global changes and mDNS, and that the code is wrong from the pairing reply.
 */
final class TvCleanupFlow {
    enum State { UNSUPPORTED, NOT_PAIRED, SETTING_UP, KEYPAD, PAIRED, CONNECTED, DEBUGGING_OFF, ASK_PERSON, APPLYING, UNKNOWN }

    /** The TV's settings and screens, as Homeboard reads and opens them. */
    interface Device {
        /** Android 11 or newer, with the Wireless debugging setting: Android 10 and older have no pairing. */
        boolean wirelessDebuggingSupported();
        boolean developerOptions();
        boolean wirelessDebugging();
        /** Homeboard holds WRITE_SECURE_SETTINGS (granted at the first connection). */
        boolean mayWriteSecureSettings();
        /** Writes adb_wifi_enabled; false when refused. */
        boolean setWirelessDebugging(boolean on);
        /** The Home button helper is bound, so the keypad can show. */
        boolean helperRunning();
        /** Homeboard turns its helper on for pairing (only with WRITE_SECURE_SETTINGS) or opens Accessibility. */
        void askForHelper();
        /** Puts the helper back as it was before pairing. */
        void restoreHelper();
        void openDeveloperOptions();
        /** Settings → About, where the build number turns Developer options on when its own page refuses. */
        void openAbout();
        /** Homeboard has paired before and kept its key. */
        boolean paired();
        void setPaired(boolean paired);
    }

    /** The keypad over Settings. */
    interface Keypad {
        void showCode();
        /** One line over Android's screen saying what to choose; Menu runs onMenu (the port, when mDNS shows nothing). */
        void showHint(Runnable onMenu);
        /** The port from Android's screen, typed when mDNS shows nothing. */
        void askPort(java.util.function.IntConsumer typed);
        void wrongCode();
        void hide();
    }

    /** Where the screens learn the state changed; main thread. */
    interface Listener { void changed(State state, String detail); }

    private final Device device;
    private final Keypad keypad;
    private final ClientFactory clients;
    private final Executor worker, main;
    private final Listener listener;
    private State state;
    private String detail = "";
    private String pairHost, connectHost;
    private int pairPort, connectPort;
    /** Wireless debugging was off when this session began: it goes off again when the session ends. */
    private boolean wasOff;
    /** Homeboard switched Wireless debugging on and waits for Android to start it (or refuse it). */
    private boolean switching;
    private TvAdb adb;
    /** A code is on its way to the TV. Android ends its pairing service before the reply is handled (Cast1), so a lost
     *  service means nothing until the reply says how it went. */
    private boolean pairing;
    /** A connection is being made: a repeated mDNS answer must not start a second one. */
    private boolean connecting;
    /** Counts visits: an answer that arrives after the screens closed must not open a connection or change a setting. */
    private int visit;
    /** Homeboard shows TV cleanup, or an Android screen that its setup opened: only then may a connection be made. */
    private boolean visiting;

    interface ClientFactory { TvAdb create() throws Exception; }

    TvCleanupFlow(Device device, Keypad keypad, ClientFactory clients, Executor worker, Executor main, Listener listener) {
        this.device = device;
        this.keypad = keypad;
        this.clients = clients;
        this.worker = worker;
        this.main = main;
        this.listener = listener;
    }

    State state() { return state; }
    /** Wireless debugging was off when the visit began, so Homeboard switches it off again on leaving. */
    boolean leavesDebuggingOff() { return wasOff; }
    String detail() { return detail; }
    /** The open connection while CONNECTED or APPLYING; null otherwise. */
    TvAdb connection() { return state == State.CONNECTED || state == State.APPLYING ? adb : null; }

    private void go(State next, String why) {
        state = next;
        detail = why == null ? "" : why;
        listener.changed(state, detail);
    }

    /** The TV cleanup screen opened. */
    void open() {
        visiting = true;
        if (!device.wirelessDebuggingSupported()) { go(State.UNSUPPORTED, ""); return; }
        wasOff = !device.wirelessDebugging();
        if (!device.paired()) { go(State.NOT_PAIRED, ""); return; }
        go(State.PAIRED, "");
        connectOrSwitchOn();
    }

    /** Back on Homeboard after an Android screen: looks again, and still remembers how the visit found the setting. */
    void resume() {
        boolean found = wasOff;
        open();
        wasOff = found;
    }

    /** Check again: a fresh connection, because the old one may be the thing that failed. */
    void reconnect() {
        if (state != State.CONNECTED && state != State.ASK_PERSON) return;
        closeQuietly();
        go(State.PAIRED, "");
        connectOrSwitchOn();
    }

    /** Homeboard is in front again during setup: its line over Android's screens goes. */
    void backInFront() {
        if (pairing) return;   // the reply decides
        keypad.hide();
        if (state == State.KEYPAD) go(State.SETTING_UP, "");
    }

    /** Developer options was off and Homeboard has opened its page once: still off next time means the page refused. */
    private boolean developerPageTried;

    /** Set up, and Set up again after coming back: Homeboard opens the screen for the first thing still missing. */
    void setUp() {
        if (state != State.NOT_PAIRED && state != State.SETTING_UP && state != State.KEYPAD || pairing) return;
        go(State.SETTING_UP, "");
        nextScreen();
    }

    /** One Android screen at a time, in the plan's order; each waits for the person, never for a guessed time. */
    private void nextScreen() {
        if (!device.developerOptions()) {
            if (developerPageTried) { go(State.SETTING_UP, ABOUT); device.openAbout(); }
            else { developerPageTried = true; device.openDeveloperOptions(); }
            return;
        }
        if (!device.helperRunning()) { device.askForHelper(); return; }
        hint();
        device.openDeveloperOptions();
        // The pairing screen may still be open from before: it was announced already, so nothing more would show the keypad.
        if (pairPort > 0) { go(State.KEYPAD, ""); keypad.showCode(); }
    }

    /** {@link #detail} while the person turns Developer options on from About. */
    static final String ABOUT = "about";

    private void hint() { keypad.showHint(() -> { if (state == State.SETTING_UP) keypad.askPort(this::pairingPortTyped); }); }

    /** mDNS showed nothing: the port from the pairing screen, then its code. */
    private void pairingPortTyped(int port) {
        if (state != State.SETTING_UP) return;
        pairHost = "127.0.0.1"; pairPort = port;
        go(State.KEYPAD, ""); keypad.showCode();
    }

    /** Settings.Global development_settings_enabled changed: setup goes on to the next screen. */
    void developerOptionsChanged(boolean on) {
        if (on && state == State.SETTING_UP) { go(State.SETTING_UP, ""); nextScreen(); }
    }

    /** mDNS: a service at this TV's own address. */
    void serviceFound(String type, String host, int port) {
        if (AdbServiceWatch.PAIRING.equals(type)) {
            pairHost = host; pairPort = port;
            if (state == State.SETTING_UP && device.helperRunning()) { go(State.KEYPAD, ""); keypad.showCode(); }
        } else if (AdbServiceWatch.CONNECT.equals(type)) {
            connectHost = host; connectPort = port;
            if (visiting && (state == State.PAIRED || state == State.DEBUGGING_OFF || state == State.ASK_PERSON)) connect();
        }
    }

    /** mDNS: a service went away. The pairing screen closed, so its code is gone: the keypad goes, setup waits again. */
    void serviceLost(String type) {
        if (AdbServiceWatch.PAIRING.equals(type)) {
            pairPort = 0;
            if (state == State.KEYPAD && !pairing) { go(State.SETTING_UP, ""); hint(); }
        } else if (AdbServiceWatch.CONNECT.equals(type)) {
            connectPort = 0;
        }
    }

    /** The helper bound after Homeboard asked for it: a pairing screen already open gets its keypad. */
    void helperBound() {
        if (state != State.SETTING_UP) return;
        if (pairPort > 0) { go(State.KEYPAD, ""); keypad.showCode(); }
        else nextScreen();
    }

    /** Back on the keypad. */
    void keypadBack() { if (state == State.KEYPAD) { go(State.SETTING_UP, ""); hint(); } }

    /** The 6 digits typed on the keypad. Never kept and never logged. */
    void codeEntered(String code) {
        if (state != State.KEYPAD || pairing) return;
        pairing = true;
        int now = visit;
        String host = pairHost; int port = pairPort;
        worker.execute(() -> {
            try {
                TvAdb client = clients.create();
                try { client.pair("127.0.0.1", port, code); }
                catch (java.net.ConnectException loopback) { client.pair(host, port, code); }
                client.close();
                main.execute(() -> {
                    pairing = false;
                    keypad.hide();
                    device.setPaired(true);
                    if (now != visit) return;   // the screens closed while the TV answered; the pairing holds for next time
                    // mDNS showed neither port: the connection's port is on the Wireless debugging page still in front.
                    if (connectPort == 0 && "127.0.0.1".equals(host)) {
                        keypad.askPort(typed -> { connectHost = "127.0.0.1"; connectPort = typed; keypad.hide(); go(State.PAIRED, ""); connectOrSwitchOn(); });
                        return;
                    }
                    go(State.PAIRED, "");
                    connectOrSwitchOn();
                });
            } catch (TvAdb.WrongCode wrong) {
                main.execute(() -> {
                    pairing = false;
                    if (now != visit) return;
                    // The pairing screen closed on the wrong code: setup waits for it to open again with a new one.
                    if (pairPort == 0) { go(State.SETTING_UP, "wrong code"); hint(); }
                    else { keypad.wrongCode(); go(State.KEYPAD, "wrong code"); }
                });
            } catch (Exception e) {
                main.execute(() -> { pairing = false; if (now != visit) return; go(State.SETTING_UP, "pairing failed: " + why(e)); hint(); });
            }
        });
    }

    /** Settings.Global adb_wifi_enabled changed: Android started it, or switched it off (Wi‑Fi change, reboot, new network). */
    void wirelessDebuggingChanged(boolean on) {
        if (on) { switching = false; return; }
        if (switching) {
            // Homeboard switched it on and Android switched it straight back: a network not marked "Always allow".
            switching = false;
            if (state == State.DEBUGGING_OFF || state == State.PAIRED) go(State.ASK_PERSON, "new network");
            return;
        }
        if (state == State.CONNECTED) {
            closeQuietly();
            go(State.DEBUGGING_OFF, "");
            connectOrSwitchOn();
        }
    }

    private void connectOrSwitchOn() {
        if (device.wirelessDebugging()) { if (connectPort > 0) connect(); return; }
        if (device.mayWriteSecureSettings() && device.developerOptions() && device.setWirelessDebugging(true)) {
            switching = true;
            if (state != State.DEBUGGING_OFF) go(State.DEBUGGING_OFF, "");
            return;
        }
        go(State.ASK_PERSON, device.developerOptions() ? "switch on" : "developer options off");
    }

    private void connect() {
        if (connecting) return;
        connecting = true;
        int now = visit;
        String host = connectHost; int port = connectPort;
        worker.execute(() -> {
            try {
                TvAdb client = clients.create();
                try { client.connect("127.0.0.1", port); }
                catch (java.net.ConnectException loopback) { client.connect(host, port); }
                boolean grant = !device.mayWriteSecureSettings();
                if (grant) new CleanupCommands(client, java.util.Collections.emptySet(), selfPackage).run(CleanupCommands.Command.GRANT_SELF);
                main.execute(() -> {
                    if (now != visit) { worker.execute(client::close); return; }
                    connecting = false;
                    adb = client;
                    device.restoreHelper();
                    go(State.CONNECTED, "");
                });
            } catch (TvAdb.NotPaired forgotten) {
                main.execute(() -> { device.setPaired(false); if (now != visit) return; connecting = false; go(State.NOT_PAIRED, "forgotten"); });
            } catch (Exception e) {
                main.execute(() -> { if (now != visit) return; connecting = false; go(State.ASK_PERSON, "could not connect: " + why(e)); });
            }
        });
    }

    /** What went wrong and what caused it, for the log; no exception here carries the code or the key. */
    private static String why(Throwable e) {
        StringBuilder out = new StringBuilder();
        for (Throwable t = e; t != null && out.length() < 400; t = t.getCause())
            out.append(out.length() == 0 ? "" : " < ").append(t.getClass().getSimpleName()).append(t.getMessage() == null ? "" : " (" + t.getMessage() + ")");
        return out.toString();
    }

    /** This app's package, for its one self-grant; set by the real wiring, null in tests that never grant. */
    String selfPackage;

    /** A change to the TV's apps starts; {@link #applied} or {@link #lost} ends it. */
    void applying() { if (state == State.CONNECTED) go(State.APPLYING, ""); }
    void applied() { if (state == State.APPLYING) go(State.CONNECTED, ""); }
    /** The connection dropped mid-change: the result is checked, never retried blindly. */
    void lost() { if (state == State.APPLYING) { closeQuietly(); go(State.UNKNOWN, ""); } }
    /** Check what happened: reconnect, then the journal checks. */
    void checkWhatHappened() { if (state == State.UNKNOWN) { go(State.PAIRED, ""); connectOrSwitchOn(); } }

    /** The cleanup screens closed: no background connection, and Wireless debugging left as found. */
    void leave() {
        visit++;
        visiting = false;
        connecting = false;
        switching = false;
        closeQuietly();
        if (wasOff && device.wirelessDebugging() && device.mayWriteSecureSettings()) device.setWirelessDebugging(false);
        keypad.hide();
        device.restoreHelper(); // setup left half way: the helper Homeboard turned on goes off too
        if (state != State.UNSUPPORTED && state != State.NOT_PAIRED) go(device.paired() ? State.PAIRED : State.NOT_PAIRED, "");
    }

    private void closeQuietly() {
        TvAdb a = adb;
        adb = null;
        if (a != null) worker.execute(a::close);
    }
}
