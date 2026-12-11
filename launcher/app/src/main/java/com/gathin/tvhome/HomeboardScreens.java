package com.gathin.tvhome;

import android.app.Activity;
import android.app.Application;
import android.os.Bundle;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Whether any Homeboard screen (Home, the video player, …) is in front, counted from activity starts and stops.
 *
 * <p>The paired-phone listener lives while one is (docs/plans/2026-12-11-play-from-phone.md, Decision 2 reversed): the
 * player starting from the phone must not end the phone's session, but Homeboard leaving the screen must. Listeners run
 * on the main thread when the last Homeboard screen stops.
 */
final class HomeboardScreens {
    private static final HomeboardScreens INSTANCE = new HomeboardScreens();
    private static boolean registered;
    private int started;
    private final Set<Runnable> hidden = new LinkedHashSet<>();

    HomeboardScreens() { }

    /** The process-wide counter. Call from Home's {@code onCreate}, before its first start, so Home itself is counted. */
    static HomeboardScreens get(Application app) {
        synchronized (HomeboardScreens.class) {
            if (!registered) {
                registered = true;
                app.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
                    public void onActivityStarted(Activity a) { INSTANCE.started(); }
                    public void onActivityStopped(Activity a) { INSTANCE.stopped(); }
                    public void onActivityCreated(Activity a, Bundle b) { }
                    public void onActivityResumed(Activity a) { }
                    public void onActivityPaused(Activity a) { }
                    public void onActivitySaveInstanceState(Activity a, Bundle b) { }
                    public void onActivityDestroyed(Activity a) { }
                });
            }
        }
        return INSTANCE;
    }

    synchronized void started() { started++; }

    void stopped() {
        List<Runnable> run;
        synchronized (this) {
            if (started > 0) started--;
            if (started > 0) return;
            run = new ArrayList<>(hidden);
        }
        for (Runnable r : run) r.run();
    }

    synchronized boolean visible() { return started > 0; }

    /** {@code action} runs each time the last Homeboard screen stops, until {@link #forget}. */
    synchronized void whenHidden(Runnable action) { hidden.add(action); }

    synchronized void forget(Runnable action) { hidden.remove(action); }
}
