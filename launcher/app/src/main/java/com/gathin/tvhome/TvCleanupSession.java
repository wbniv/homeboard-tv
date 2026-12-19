package com.gathin.tvhome;

import android.content.Context;
import android.database.ContentObserver;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * One visit to TV cleanup: the connection's state machine wired to the real TV, the read-only inspection, and the
 * journal (docs/plans/2026-12-19-tv-cleanup-on-the-tv.md, steps 4 to 6). Made when the screen opens and closed when it
 * closes: no background connection is ever kept.
 */
final class TvCleanupSession {
    /** What the screens show besides the connection state. */
    enum Page { STATUS, CHOOSE, CONFIRM, PROGRESS, RESTORE }

    interface Listener { void changed(); }

    final Context context;
    final TvCleanupFlow.Device device;
    final TvCleanupFlow flow;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService worker;
    private final AdbServiceWatch watch;
    private final ContentObserver observer, developerObserver;
    private final Listener listener;
    private final List<JSONObject> profiles;
    CleanupWorkflow workflow;
    Page page = Page.STATUS;
    /** The last review (CleanupPolicy.review plus package_count), or null before the first inspection. */
    JSONObject review;
    /** Apps ticked on the choose page; nothing is ticked until the person ticks it. */
    final List<String> ticked = new ArrayList<>();
    JSONObject confirm;
    /** One app Homeboard switched off that is still off. */
    static final class Off {
        final String session, pkg;
        /** Android's own state number before Homeboard: 0 its default, 1 switched on. */
        final int before;
        Off(String session, String pkg, int before) { this.session = session; this.pkg = pkg; this.before = before; }
    }
    /** What Turn apps back on offers: checked on the TV while connected, from the journal alone before that. */
    List<Off> off = new ArrayList<>();
    /** After Check what happened: app → original, disabled or unresolved. */
    final java.util.LinkedHashMap<String, String> outcomes = new java.util.LinkedHashMap<>();
    /** A restore point that will not load: said on the screen, never hidden. */
    boolean unreadable;
    /** Turning back on, not switching off, on the progress page. */
    boolean restoring;
    private boolean checking, closeWhenDone;
    /** The last check or change stopped; the reason goes to the log, the screen offers Check again. */
    boolean failed;
    /** Per-app progress lines on the switching-off page: package → "off", "switching off", "unknown". */
    final java.util.LinkedHashMap<String, String> progress = new java.util.LinkedHashMap<>();

    TvCleanupSession(Context context, Listener listener) {
        this(context, listener, new TvCleanupDevice(context), null, null);
    }

    /** Tests pass a fake TV and ADB client, and run everything on the calling thread. */
    TvCleanupSession(Context context, Listener listener, TvCleanupFlow.Device device, TvCleanupFlow.ClientFactory clients, java.util.concurrent.Executor sameThread) {
        this.context = context.getApplicationContext();
        this.listener = listener;
        this.device = device;
        this.profiles = loadProfiles(this.context);
        this.worker = sameThread != null ? new SameThread(sameThread) : Executors.newSingleThreadExecutor();
        PairingKeypadOverlayAdapter keypad = new PairingKeypadOverlayAdapter();
        java.util.concurrent.Executor toMain = sameThread != null ? sameThread : main::post;
        // A late answer may come after the visit closed; its worker is gone by then.
        java.util.concurrent.Executor work = r -> { if (!worker.isShutdown()) worker.execute(r); };
        this.flow = new TvCleanupFlow(device, keypad, clients != null ? clients : () -> new LibAdbTvAdb(AdbIdentity.load(this.context)), work, toMain,
                (state, detail) -> {
                    // Paired over Settings: Homeboard comes back to the front by itself (its helper may start an activity).
                    if (state == TvCleanupFlow.State.PAIRED && (last == TvCleanupFlow.State.KEYPAD || last == TvCleanupFlow.State.SETTING_UP)) { pairedNow = true; backToHomeboard(); }
                    TvCleanupFlow.State before = last;
                    last = state;
                    android.util.Log.i("TvCleanup", detail.isEmpty() ? state.toString() : state + ": " + detail);
                    if (state != TvCleanupFlow.State.CONNECTED) failed = false; // an old failure says nothing about this screen
                    // After a change the caller decides: a refusal keeps its message until the person checks again.
                    if (state == TvCleanupFlow.State.CONNECTED && before != TvCleanupFlow.State.APPLYING) inspect();
                    listener.changed();
                });
        this.flow.selfPackage = this.context.getPackageName();
        keypad.flow = flow;
        this.watch = new AdbServiceWatch(this.context, new AdbServiceWatch.Listener() {
            @Override public void found(String type, String host, int port) { flow.serviceFound(type, host, port); }
            @Override public void lost(String type) { flow.serviceLost(type); }
        });
        this.observer = new ContentObserver(main) {
            @Override public void onChange(boolean selfChange) { flow.wirelessDebuggingChanged(device.wirelessDebugging()); }
        };
        this.developerObserver = new ContentObserver(main) {
            @Override public void onChange(boolean selfChange) { flow.developerOptionsChanged(device.developerOptions()); }
        };
    }

    /** An ExecutorService over a plain Executor, for tests. */
    private static final class SameThread extends java.util.concurrent.AbstractExecutorService {
        private final java.util.concurrent.Executor run;
        SameThread(java.util.concurrent.Executor run) { this.run = run; }
        @Override public void execute(Runnable r) { run.execute(r); }
        @Override public void shutdown() { }
        @Override public List<Runnable> shutdownNow() { return new ArrayList<>(); }
        @Override public boolean isShutdown() { return false; }
        @Override public boolean isTerminated() { return false; }
        @Override public boolean awaitTermination(long t, java.util.concurrent.TimeUnit u) { return true; }
    }

    /** The reviewed profiles that ship in the APK (assets/cleanup-profiles, built from cleanup/profiles/*.json). */
    static List<JSONObject> loadProfiles(Context context) {
        List<JSONObject> out = new ArrayList<>();
        try {
            String[] names = context.getAssets().list("cleanup-profiles");
            if (names == null) return out;
            for (String n : names) {
                if (!n.endsWith(".json")) continue;
                try (InputStream in = context.getAssets().open("cleanup-profiles/" + n)) {
                    java.io.ByteArrayOutputStream b = new java.io.ByteArrayOutputStream();
                    byte[] buf = new byte[8192];
                    for (int r; (r = in.read(buf)) != -1; ) b.write(buf, 0, r);
                    out.add(new JSONObject(new String(b.toByteArray(), StandardCharsets.UTF_8)));
                }
            }
        } catch (Exception unreadable) { /* no profiles: every TV is report-only */ }
        return out;
    }

    private TvCleanupFlow.State last;
    private Runnable previousStateListener;

    private void backToHomeboard() {
        android.content.Intent home = new android.content.Intent(context, MainActivity.class)
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK | android.content.Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
        HomeKeyService helper = HomeKeyService.running;
        try { (helper != null ? helper : context).startActivity(home); } catch (RuntimeException refused) { /* the person presses Home */ }
    }

    void open() {
        offFromJournal();
        context.getContentResolver().registerContentObserver(Settings.Global.getUriFor(TvCleanupDevice.ADB_WIFI), false, observer);
        context.getContentResolver().registerContentObserver(Settings.Global.getUriFor(Settings.Global.DEVELOPMENT_SETTINGS_ENABLED), false, developerObserver);
        watch.start();
        Runnable before = previousStateListener = HomeKeyService.stateListener;
        HomeKeyService.stateListener = () -> { flow.helperBound(); if (before != null) before.run(); };
        flow.open();
    }

    /** The person is on an Android screen that setup opened: Homeboard waits there for the code. */
    boolean settingUp() { return flow.state() == TvCleanupFlow.State.SETTING_UP || flow.state() == TvCleanupFlow.State.KEYPAD; }

    /** Homeboard is no longer in front: no background connection. Returns false when the visit is over. */
    boolean hidden() {
        if (settingUp()) return true;
        if (flow.state() != TvCleanupFlow.State.ASK_PERSON) return false;
        flow.leave();   // waiting for the person in Settings; looks again when Homeboard is back
        return true;
    }

    /** Homeboard is in front again and shows this visit. */
    void shown() {
        if (settingUp()) flow.backInFront();
        else if (flow.state() == TvCleanupFlow.State.PAIRED && device.paired() && !pairedNow) flow.resume();
        pairedNow = false;
    }
    private boolean pairedNow;

    /** Ends the visit; a change under way finishes its one app first, checked, and starts no other. */
    void finish() {
        if (flow.state() == TvCleanupFlow.State.APPLYING) { closeWhenDone = true; workflow.stop.set(true); }
        else close();
    }

    void close() {
        try { context.getContentResolver().unregisterContentObserver(observer); context.getContentResolver().unregisterContentObserver(developerObserver); } catch (RuntimeException ignored) { }
        watch.stop();
        flow.leave();
        HomeKeyService.stateListener = previousStateListener;
        worker.shutdown();
    }

    private File journalDir(boolean deviceProtected) {
        Context c = deviceProtected ? context.createDeviceProtectedStorageContext() : context;
        return new File(c.getFilesDir(), deviceProtected ? "cleanup-recovery-copy" : "cleanup-sessions");
    }

    /** Read-only inspection, then the review; the journal's sessions too. Worker thread, then the screen. */
    void inspect() {
        TvAdb adb = flow.connection();
        if (adb == null) return;
        worker.execute(() -> {
            try {
                // Only the profile that matches this exact TV may name an app; finding it takes read-only commands alone.
                Set<String> allowed = new HashSet<>();
                JSONObject tv = new CleanupInventory(new CleanupCommands(adb, Collections.emptySet()), profiles, System::currentTimeMillis).identity();
                for (JSONObject p : profiles) {
                    if (!CleanupPolicy.profileMatches(p, tv)) continue;
                    JSONArray entries = p.optJSONArray("packages");
                    for (int i = 0; entries != null && i < entries.length(); i++) allowed.add(entries.optJSONObject(i).optString("package"));
                }
                File primary = journalDir(false), mirror = journalDir(true);
                // The journal's own apps may always be turned back on, profile or not.
                for (String id : CleanupJournal.sessions(primary)) {
                    try {
                        JSONObject items = new CleanupJournal(primary, mirror, id).load().getJSONObject("items");
                        for (Iterator<String> i = items.keys(); i.hasNext(); ) allowed.add(i.next());
                    } catch (Exception unreadable) { /* listed as needing attention */ }
                }
                CleanupCommands commands = new CleanupCommands(adb, allowed, context.getPackageName());
                CleanupWorkflow w = new CleanupWorkflow(primary, mirror, profiles,
                        new CleanupInventory(commands, profiles, System::currentTimeMillis), System::currentTimeMillis);
                JSONObject r = w.inspect();
                List<Off> still = new ArrayList<>();
                java.util.LinkedHashMap<String, String> what = new java.util.LinkedHashMap<>();
                boolean bad = false;
                for (JSONObject one : w.sessions()) {
                    JSONObject items = one.optJSONObject("items");
                    if (items == null) { bad = true; continue; }
                    if ("restored".equals(one.optString("status"))) continue;
                    JSONObject now;
                    try { now = w.where(one.getString("session")); } catch (CleanupPolicy.Refused otherBuild) { bad = true; continue; }
                    for (Iterator<String> i = items.keys(); i.hasNext(); ) {
                        String pkg = i.next();
                        JSONObject item = items.getJSONObject(pkg);
                        String state = now.optString(pkg);
                        if (CleanupJournal.unanswered(item)) what.put(pkg, state);
                        if ("disabled".equals(state) && !"pending".equals(item.optString("phase")) && !"restored".equals(item.optString("phase")))
                            still.add(new Off(one.getString("session"), pkg, item.getInt("before")));
                    }
                    w.settle(one.getString("session"), now);
                }
                boolean damaged = bad;
                CleanupRehearsalApp.inspected(w.lastInspection(), adb);   // does nothing in a release
                main.post(() -> {
                    workflow = w; review = r; off = still; unreadable = damaged; failed = false;
                    android.util.Log.i("TvCleanup", "inspected: " + r.optJSONArray("candidates").length() + " offered, " + still.size() + " off");
                    outcomes.clear();
                    if (checking) outcomes.putAll(what);
                    checking = false;
                    listener.changed();
                });
            } catch (Exception e) {
                String why = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
                main.post(() -> { stopped(why); listener.changed(); });
            }
        });
    }

    private void stopped(String why) { failed = true; android.util.Log.w("TvCleanup", "stopped: " + why); }

    /** An app's name for the screens: the reviewed profile's, then the TV's own, then the package. */
    String label(String pkg) {
        for (JSONObject p : profiles) {
            JSONArray entries = p.optJSONArray("packages");
            for (int i = 0; entries != null && i < entries.length(); i++)
                if (pkg.equals(entries.optJSONObject(i).optString("package"))) return entries.optJSONObject(i).optString("label", pkg);
        }
        for (JSONObject item : candidates()) if (pkg.equals(item.optString("package"))) return item.optString("label", pkg);
        try {
            android.content.pm.PackageManager pm = context.getPackageManager();
            return pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString();
        } catch (android.content.pm.PackageManager.NameNotFoundException unknown) { return pkg; }
    }

    List<JSONObject> candidates() {
        List<JSONObject> out = new ArrayList<>();
        JSONArray c = review == null ? null : review.optJSONArray("candidates");
        for (int i = 0; c != null && i < c.length(); i++) out.add(c.optJSONObject(i));
        return out;
    }

    /** The row that keeps focus across a redraw (the app just ticked). */
    String focusKey;

    void toggle(String pkg) { if (!ticked.remove(pkg)) ticked.add(pkg); focusKey = pkg; listener.changed(); }

    /** Redraw after a page change the screens made. */
    void changed() { listener.changed(); }

    /** Review N apps: saves the restore point twice and checks it before anything can change. */
    void prepare() {
        List<String> chosen = new ArrayList<>(ticked);
        worker.execute(() -> {
            try {
                JSONObject c = workflow.prepare(chosen);
                main.post(() -> { confirm = c; page = Page.CONFIRM; failed = false; listener.changed(); });
            } catch (Exception e) { String why = String.valueOf(e.getMessage()); main.post(() -> { stopped(why); listener.changed(); }); }
        });
    }

    /** Switch off: one app at a time, each checked. A lost reply ends in Check what happened. */
    void apply() {
        JSONObject c = confirm;
        if (c == null) return;
        progress.clear();
        JSONArray selected = c.optJSONArray("selected");
        for (int i = 0; selected != null && i < selected.length(); i++) progress.put(selected.optString(i), "waiting");
        restoring = false;
        page = Page.PROGRESS;
        flow.applying();
        workflow.stop.set(false);
        listener.changed();
        worker.execute(() -> {
            try {
                JSONObject result = workflow.apply(c.getString("token"), c.getString("confirmation"));
                JSONObject items = result.getJSONObject("record").getJSONObject("items");
                main.post(() -> {
                    for (Iterator<String> i = items.keys(); i.hasNext(); ) { String n = i.next(); progress.put(n, items.optJSONObject(n).optString("phase")); }
                    confirm = null; done();
                });
            } catch (Exception e) { interrupted(e, c.optString("session")); }
        });
    }

    /** Turn apps back on: one, or every app still off. Each is checked; a lost reply ends in Check what happened too. */
    void restore(List<Off> chosen) {
        if (chosen.isEmpty()) return;
        List<Off> apps = new ArrayList<>(chosen);
        progress.clear();
        for (Off one : apps) progress.put(one.pkg, "waiting");
        restoring = true;
        page = Page.PROGRESS;
        flow.applying();
        workflow.stop.set(false);
        listener.changed();
        worker.execute(() -> {
            String at = null;
            try {
                for (Off one : apps) {
                    if (workflow.stop.get()) break;
                    at = one.session;
                    workflow.restore(one.session, Collections.singletonList(one.pkg));
                    main.post(() -> { progress.put(one.pkg, "restored"); listener.changed(); });
                }
                main.post(this::done);
            } catch (Exception e) { interrupted(e, at); }
        });
    }

    private void done() {
        flow.applied(); page = Page.STATUS;
        if (closeWhenDone) { close(); return; }
        inspect(); listener.changed();
    }

    /** A change stopped. Only when its command was sent and no result came back is the outcome unknown; a refusal
     *  before that changed nothing. Worker thread. */
    private void interrupted(Exception e, String session) {
        String why = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
        boolean unknown;
        try { unknown = session != null && workflow.unanswered(session); } catch (Exception unreadable) { unknown = true; }
        boolean check = unknown;
        main.post(() -> {
            confirm = null; page = Page.STATUS;
            if (check) flow.lost(); else flow.applied();
            stopped(why);
            if (closeWhenDone) close(); else listener.changed();
        });
    }

    /** Check what happened: reconnect; the inspection after it says where each app is. Nothing is sent again. */
    void checkWhatHappened() { checking = true; flow.checkWhatHappened(); }

    /** Check again: a new connection, then the inspection. */
    void checkAgain() { page = Page.STATUS; flow.reconnect(); }

    /** The way back without a connection: the app's own page in Android's Settings, where Enable is. */
    void openInSettings(String pkg) { if (device instanceof TvCleanupDevice) ((TvCleanupDevice) device).openAppSettings(pkg); }

    /** Before any connection: what the journal says Homeboard switched off. */
    private void offFromJournal() {
        worker.execute(() -> {
            List<Off> found = new ArrayList<>();
            File primary = journalDir(false), mirror = journalDir(true);
            for (String id : CleanupJournal.sessions(primary)) {
                try {
                    JSONObject items = new CleanupJournal(primary, mirror, id).load().getJSONObject("items");
                    for (Iterator<String> i = items.keys(); i.hasNext(); ) {
                        String pkg = i.next();
                        JSONObject item = items.getJSONObject(pkg);
                        String phase = item.optString("phase");
                        if (!"pending".equals(phase) && !"restored".equals(phase)) found.add(new Off(id, pkg, item.getInt("before")));
                    }
                } catch (Exception bad) { /* the next inspection says so */ }
            }
            main.post(() -> { if (review == null) { off = found; listener.changed(); } });
        });
    }

    /** The keypad over Settings, through the Home button helper. */
    final class PairingKeypadOverlayAdapter implements TvCleanupFlow.Keypad {
        TvCleanupFlow flow;
        @Override public void showCode() {
            PairingKeypadOverlay o = HomeKeyService.pairingOverlay();
            if (o == null) return;
            o.showKeypad(PairingKeypad.Field.CODE, context.getString(R.string.hb_pair_keypad_title), new PairingKeypadOverlay.Listener() {
                @Override public void entered(String value) { flow.codeEntered(value); }
                @Override public void cancelled() { flow.keypadBack(); }
            });
        }
        @Override public void showHint(Runnable onMenu) {
            PairingKeypadOverlay o = HomeKeyService.pairingOverlay();
            if (o != null) o.showHint(context.getString(R.string.hb_pair_hint_choose), onMenu);
        }
        @Override public void askPort(java.util.function.IntConsumer typed) {
            PairingKeypadOverlay o = HomeKeyService.pairingOverlay();
            if (o == null) return;
            o.showKeypad(PairingKeypad.Field.PORT, context.getString(R.string.hb_pair_keypad_port), new PairingKeypadOverlay.Listener() {
                @Override public void entered(String value) { typed.accept(Integer.parseInt(value)); }
                @Override public void cancelled() { }
            });
        }
        @Override public void wrongCode() {
            PairingKeypadOverlay o = HomeKeyService.pairingOverlay();
            if (o != null) o.status(context.getString(R.string.hb_pair_wrong_code), true);
        }
        @Override public void hide() {
            PairingKeypadOverlay o = HomeKeyService.pairingOverlay();
            if (o != null) o.hide();
        }
    }

}
