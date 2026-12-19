package com.gathin.tvhome;

import android.content.Context;
import android.os.Bundle;
import androidx.mediarouter.media.MediaRouteSelector;
import androidx.mediarouter.media.MediaRouter;
import com.google.android.gms.cast.CastDevice;
import com.google.android.gms.cast.CastMediaControlIntent;
import com.google.android.gms.cast.framework.CastContext;
import java.net.InetAddress;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The screens a video can play on: Cast screens found on the network, and Homeboard TVs this phone is approved for or paired with. A TV that is
 * both appears once, named after the TV, by the table in docs/plans/2026-12-19-prefer-homeboard-pairing.md part 5: as a Homeboard TV when it
 * is connected (or a paired one is being checked), and as a Cast screen that says why otherwise. Main thread; looks for Cast screens only while
 * started.
 */
final class ScreenFinder {
    static final String HOMEBOARD = "homeboard:", CAST = "cast:";
    /** Why a Cast row stands where a Homeboard TV is known: the words after "Cast ·". */
    enum Why { AVAILABLE, NOT_OPEN, REMOVED, SCAN, IDENTITY_CHANGED }
    static final class Found {
        final String id, name; final ScreenApprovals.State approval;   // null for a Cast screen, which needs none
        /** A Cast screen named after the Homeboard TV at its address keeps its own Cast name here, when that differs; otherwise null. */
        final String castName;
        /** For a Cast row, why it is not the Homeboard TV at its address. */
        final Why why;
        /** The Homeboard TV this row stands for, by id, or null for a Cast screen with none at its address; and whether it is paired. */
        final String tvId; final boolean paired;
        /** A paired TV being checked plays here instead, through Cast, when the check has not answered within 5 s of Play; else null. */
        final String fallback;
        Found(String id, String name, ScreenApprovals.State approval) { this(id, name, approval, null); }
        Found(String id, String name, ScreenApprovals.State approval, String castName) { this(id, name, approval, castName, Why.AVAILABLE, null, false, null); }
        Found(String id, String name, ScreenApprovals.State approval, String castName, Why why, String tvId, boolean paired, String fallback) {
            this.id = id; this.name = name; this.approval = approval; this.castName = castName; this.why = why; this.tvId = tvId; this.paired = paired; this.fallback = fallback;
        }
        boolean cast() { return approval == null; }
        boolean ready() { return approval == null || approval == ScreenApprovals.State.READY || checkingWithFallback(); }
        boolean checkingWithFallback() { return approval == ScreenApprovals.State.CHECKING && fallback != null; }
    }
    private final Context context;
    private final ScreenApprovals approvals;
    private final Runnable changed;
    /** Every Cast screen found since the page opened, also one the search has lost again: {@link #addresses} has those that are there now. */
    private final Map<String, CastDevice> devices = new LinkedHashMap<>();
    private final Map<String, String> names = new LinkedHashMap<>();
    private final Map<String, InetAddress> addresses = new LinkedHashMap<>();
    /** Each Cast screen's model name, such as "Google Nest Hub Max", for {@link ScreenCodecs}. */
    private final Map<String, String> models = new LinkedHashMap<>();
    private MediaRouter router;
    private MediaRouteSelector selector;
    private MediaRouter.Callback callback;

    private final ScreenSound sound;

    ScreenFinder(Context context, ScreenApprovals approvals, Runnable changed) { this(context, approvals, changed, ScreenSound.of(context)); }
    ScreenFinder(Context context, ScreenApprovals approvals, Runnable changed, ScreenSound sound) { this.context = context; this.approvals = approvals; this.changed = changed; this.sound = sound; }

    void start() {
        if (router != null) return;
        try { CastContext.getSharedInstance(context); } catch (RuntimeException | LinkageError withoutPlayServices) { /* Homeboard TVs still work */ }
        try {
            selector = new MediaRouteSelector.Builder().addControlCategory(
                CastMediaControlIntent.categoryForCast(CastMediaControlIntent.DEFAULT_MEDIA_RECEIVER_APPLICATION_ID)).build();
            router = MediaRouter.getInstance(context);
            callback = new MediaRouter.Callback() {
                @Override public void onRouteAdded(MediaRouter r, MediaRouter.RouteInfo route) { refresh(); }
                @Override public void onRouteChanged(MediaRouter r, MediaRouter.RouteInfo route) { refresh(); }
                @Override public void onRouteRemoved(MediaRouter r, MediaRouter.RouteInfo route) { refresh(); }
            };
            router.addCallback(selector, callback, MediaRouter.CALLBACK_FLAG_PERFORM_ACTIVE_SCAN);
            refresh();
        } catch (RuntimeException | LinkageError unavailable) { router = null; selector = null; callback = null; }
    }

    void stop() {
        if (router != null && callback != null) router.removeCallback(callback);
        router = null; selector = null; callback = null;
    }

    private void refresh() {
        if (router == null) return;
        Map<String, CastDevice> now = new LinkedHashMap<>();
        for (MediaRouter.RouteInfo route : router.getRoutes()) {
            CastDevice device = device(route);
            if (device == null) continue;
            String id = CAST + device.getDeviceId();
            now.put(id, device); names.put(id, route.getName());
        }
        devices.putAll(now);
        addresses.clear(); for (Map.Entry<String, CastDevice> e : now.entrySet()) addresses.put(e.getKey(), e.getValue().getInetAddress());
        for (Map.Entry<String, CastDevice> e : now.entrySet()) { String model = e.getValue().getModelName(); if (model != null) models.put(e.getKey(), model); }
        approvals.castScreens(addresses.values());   // a paired TV that woke, came back to Homeboard or moved is renewed now
        changed.run();
    }

    private CastDevice device(MediaRouter.RouteInfo route) {
        if (!route.isEnabled() || !route.matchesSelector(selector) || route.getName() == null) return null;
        Bundle extras = route.getExtras();
        if (extras == null) return null;
        try {
            CastDevice device = CastDevice.getFromBundle(extras);
            return device == null || device.getDeviceId() == null || device.getInetAddress() == null || !device.getInetAddress().isSiteLocalAddress() ? null : device;
        } catch (RuntimeException unreadable) { return null; }
    }

    List<Found> screens() {
        List<ScreenApprovals.Screen> tvs = approvals.screens();
        // Connected means the TV at this address proved who it is; an address alone may have passed to another device.
        for (ScreenApprovals.Screen tv : tvs) if (tv.state == ScreenApprovals.State.READY)
            for (Map.Entry<String, InetAddress> cast : addresses.entrySet()) if (cast.getValue().equals(tv.address)) sound.same(cast.getKey(), HOMEBOARD + tv.id);
        return merge(tvs, addresses, names);
    }

    /**
     * Whether this Cast screen was found, now or before. The search loses every screen for a moment when it starts over, so a screen that was
     * chosen can still be streamed to; one that has really gone then says so on its row.
     */
    boolean known(String id) { return id.startsWith(CAST) && names.containsKey(id); }

    /** The Cast model name of this screen; null for a Homeboard TV or a Cast screen that gave none. */
    String model(String id) { return models.get(id); }

    /**
     * One row for each real screen: where a Homeboard TV and a Cast screen share an address, the one that can play now stays, under the
     * Homeboard TV's name. A Cast screen with no Homeboard TV at its address keeps its Cast name. The table is part 5 of
     * docs/plans/2026-12-19-prefer-homeboard-pairing.md: connected plays in Homeboard; a paired TV being checked is a Homeboard row that falls
     * back to its Cast screen; not open, removed, never paired and a different TV leave the Cast row, which says why.
     */
    static List<Found> merge(List<ScreenApprovals.Screen> homeboards, Map<String, InetAddress> cast, Map<String, String> names) {
        List<Found> result = new ArrayList<>();
        Map<String, InetAddress> rest = new LinkedHashMap<>(cast);
        Map<InetAddress, ScreenApprovals.Screen> tvs = new LinkedHashMap<>();
        for (ScreenApprovals.Screen tv : homeboards) {
            String castThere = null;
            for (Map.Entry<String, InetAddress> e : rest.entrySet()) if (e.getValue().equals(tv.address)) { castThere = e.getKey(); break; }
            boolean checkingPaired = tv.state == ScreenApprovals.State.CHECKING && tv.paired;
            if (tv.state != ScreenApprovals.State.READY && !checkingPaired && castThere != null) { tvs.putIfAbsent(tv.address, tv); continue; }
            rest.values().removeIf(address -> address.equals(tv.address));
            result.add(new Found(HOMEBOARD + tv.id, tv.name, tv.state, null, null, tv.id, tv.paired, checkingPaired ? castThere : null));
        }
        for (Map.Entry<String, InetAddress> e : rest.entrySet()) {
            String own = names.getOrDefault(e.getKey(), "Cast");
            ScreenApprovals.Screen tv = tvs.get(e.getValue());
            result.add(tv == null ? new Found(e.getKey(), own, null)
                : new Found(e.getKey(), tv.name, null, tv.name.equals(own) ? null : own, why(tv), tv.id, tv.paired, null));
        }
        return result;
    }

    private static Why why(ScreenApprovals.Screen tv) {
        switch (tv.state) {
            case NOT_OPEN: return Why.NOT_OPEN;
            case REMOVED: return Why.REMOVED;
            case EXPIRED: return Why.SCAN;
            case IDENTITY_CHANGED: return Why.IDENTITY_CHANGED;
            default: return Why.AVAILABLE;   // a scan being checked
        }
    }

    /**
     * The row that now stands for the same screen as {@code id}, which may have been chosen as the Homeboard TV and is now its Cast screen,
     * or the other way round; {@code id} itself when nothing else is at its address.
     */
    String sameScreen(String id) {
        InetAddress at = addresses.get(id);
        if (id.startsWith(HOMEBOARD)) for (ScreenApprovals.Screen tv : approvals.screens()) if ((HOMEBOARD + tv.id).equals(id)) at = tv.address;
        if (at == null) return id;
        List<Found> rows = screens();
        for (Found row : rows) if (row.id.equals(id)) return id;
        for (Found row : rows) {
            InetAddress there = addresses.get(row.id);
            if (row.id.startsWith(HOMEBOARD)) for (ScreenApprovals.Screen tv : approvals.screens()) if ((HOMEBOARD + tv.id).equals(row.id)) there = tv.address;
            if (at.equals(there)) return row.id;
        }
        return id;
    }

    /** The screen's address and credentials for a session, or an exception when it cannot be used now. */
    StreamSession.Target target(String id) {
        if (id.startsWith(HOMEBOARD)) {
            try { return approvals.target(id.substring(HOMEBOARD.length()), false); }
            catch (IllegalStateException notConnected) {   // a paired TV whose check has not answered plays through its Cast screen
                for (Found found : screens()) if (found.id.equals(id) && found.fallback != null && devices.containsKey(found.fallback))
                    return StreamSession.Target.cast(devices.get(found.fallback), found.name, false);
                throw notConnected;
            }
        }
        CastDevice device = devices.get(id);
        if (device == null) throw new IllegalStateException("The Cast screen was never found");
        String name = names.getOrDefault(id, "Cast");
        for (Found found : screens()) if (found.id.equals(id)) name = found.name;   // the Homeboard TV's name when one is at its address
        return StreamSession.Target.cast(device, name, false);
    }
}
