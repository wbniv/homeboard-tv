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
 * The screens a video can play on: Cast screens found on the network, and Homeboard TVs this phone is approved for. A TV that is both
 * appears once, as a Homeboard TV when it is approved and as a Cast screen otherwise, named after the TV either way. Main thread; looks for Cast
 * screens only while started.
 */
final class ScreenFinder {
    static final String HOMEBOARD = "homeboard:", CAST = "cast:";
    static final class Found {
        final String id, name; final ScreenApprovals.State approval;   // null for a Cast screen, which needs none
        /** A Cast screen named after the Homeboard TV at its address keeps its own Cast name here, when that differs; otherwise null. */
        final String castName;
        Found(String id, String name, ScreenApprovals.State approval) { this(id, name, approval, null); }
        Found(String id, String name, ScreenApprovals.State approval, String castName) { this.id = id; this.name = name; this.approval = approval; this.castName = castName; }
        boolean cast() { return approval == null; }
        boolean ready() { return approval == null || approval == ScreenApprovals.State.READY; }
    }
    private final Context context;
    private final ScreenApprovals approvals;
    private final Runnable changed;
    private final Map<String, CastDevice> devices = new LinkedHashMap<>();
    private final Map<String, String> names = new LinkedHashMap<>();
    private final Map<String, InetAddress> addresses = new LinkedHashMap<>();
    /** Each Cast screen's model name, such as "Google Nest Hub Max", for {@link ScreenCodecs}. */
    private final Map<String, String> models = new LinkedHashMap<>();
    private MediaRouter router;
    private MediaRouteSelector selector;
    private MediaRouter.Callback callback;

    ScreenFinder(Context context, ScreenApprovals approvals, Runnable changed) { this.context = context; this.approvals = approvals; this.changed = changed; }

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
        devices.clear(); devices.putAll(now);
        addresses.clear(); for (Map.Entry<String, CastDevice> e : now.entrySet()) addresses.put(e.getKey(), e.getValue().getInetAddress());
        models.clear(); for (Map.Entry<String, CastDevice> e : now.entrySet()) { String model = e.getValue().getModelName(); if (model != null) models.put(e.getKey(), model); }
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

    List<Found> screens() { return merge(approvals.screens(), addresses, names); }

    /** The Cast model name of this screen; null for a Homeboard TV or a Cast screen that gave none. */
    String model(String id) { return models.get(id); }

    /**
     * One row for each real screen: where a Homeboard TV and a Cast screen share an address, the one that can play now stays, under the
     * Homeboard TV's name. A Cast screen with no Homeboard TV at its address keeps its Cast name.
     */
    static List<Found> merge(List<ScreenApprovals.Screen> homeboards, Map<String, InetAddress> cast, Map<String, String> names) {
        List<Found> result = new ArrayList<>();
        Map<String, InetAddress> rest = new LinkedHashMap<>(cast);
        Map<InetAddress, String> tvNames = new LinkedHashMap<>();
        for (ScreenApprovals.Screen tv : homeboards) {
            if (tv.state != ScreenApprovals.State.READY && rest.containsValue(tv.address)) { tvNames.putIfAbsent(tv.address, tv.name); continue; }
            rest.values().removeIf(address -> address.equals(tv.address));
            result.add(new Found(HOMEBOARD + tv.id, tv.name, tv.state));
        }
        for (Map.Entry<String, InetAddress> e : rest.entrySet()) {
            String own = names.getOrDefault(e.getKey(), "Cast"), tv = tvNames.get(e.getValue());
            result.add(tv == null ? new Found(e.getKey(), own, null) : new Found(e.getKey(), tv, null, tv.equals(own) ? null : own));
        }
        return result;
    }

    /** The screen's address and credentials for a session, or an exception when it cannot be used now. */
    StreamSession.Target target(String id) {
        if (id.startsWith(HOMEBOARD)) return approvals.target(id.substring(HOMEBOARD.length()), false);
        CastDevice device = devices.get(id);
        if (device == null) throw new IllegalStateException("The Cast screen is no longer there");
        String name = names.getOrDefault(id, "Cast");
        for (Found found : screens()) if (found.id.equals(id)) name = found.name;   // the Homeboard TV's name when one is at its address
        return StreamSession.Target.cast(device, name, false);
    }
}
