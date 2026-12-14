package com.gathin.tvhome;

import android.app.Activity;
import android.app.AlertDialog;
import android.widget.ArrayAdapter;
import androidx.mediarouter.media.MediaRouteSelector;
import androidx.mediarouter.media.MediaRouter;
import com.google.android.gms.cast.CastMediaControlIntent;
import com.google.android.gms.cast.framework.CastContext;
import com.google.android.gms.cast.framework.CastSession;
import java.util.ArrayList;
import java.util.List;

/** Discovery lasts only while the chooser is open; the Cast SDK owns route sessions. */
final class CastDestinations {
    interface Choice { void homeboard(); void cast(String name, String deviceId); }
    static CastSession session(Activity activity) {
        try { return CastContext.getSharedInstance(activity).getSessionManager().getCurrentCastSession(); }
        catch (RuntimeException | LinkageError unavailable) { return null; }
    }
    static void choose(Activity activity, String pairedName, Choice choice) {
        final MediaRouter router;
        try { CastContext.getSharedInstance(activity); router = MediaRouter.getInstance(activity); }
        catch (RuntimeException | LinkageError unavailable) {
            new AlertDialog.Builder(activity).setMessage(R.string.hb_stream_cast_unavailable).setPositiveButton(android.R.string.ok, null).show(); return;
        }
        MediaRouteSelector selector = new MediaRouteSelector.Builder()
            .addControlCategory(CastMediaControlIntent.categoryForCast(CastMediaControlIntent.DEFAULT_MEDIA_RECEIVER_APPLICATION_ID)).build();
        List<MediaRouter.RouteInfo> routes = new ArrayList<>();
        ArrayAdapter<String> labels = new ArrayAdapter<>(activity, android.R.layout.simple_list_item_1);
        Runnable refresh = () -> {
            routes.clear(); labels.clear();
            if (pairedName != null && !pairedName.isEmpty()) labels.add(pairedName);
            for (MediaRouter.RouteInfo r : router.getRoutes()) if (r.isEnabled() && r.matchesSelector(selector)) { routes.add(r); labels.add(r.getName()); }
            if (routes.isEmpty()) labels.add(activity.getString(R.string.hb_stream_searching));
        };
        MediaRouter.Callback callback = new MediaRouter.Callback() {
            @Override public void onRouteAdded(MediaRouter r, MediaRouter.RouteInfo route) { refresh.run(); }
            @Override public void onRouteRemoved(MediaRouter r, MediaRouter.RouteInfo route) { refresh.run(); }
            @Override public void onRouteChanged(MediaRouter r, MediaRouter.RouteInfo route) { refresh.run(); }
        };
        refresh.run();
        AlertDialog dialog = new AlertDialog.Builder(activity).setTitle(R.string.hb_stream_destination)
            .setAdapter(labels, (d, which) -> {
                int offset = pairedName != null && !pairedName.isEmpty() ? 1 : 0;
                if (offset == 1 && which == 0) { choice.homeboard(); return; }
                int index = which - offset;
                if (index >= 0 && index < routes.size()) {
                    MediaRouter.RouteInfo route = routes.get(index);
                    android.os.Bundle extras = route.getExtras();
                    com.google.android.gms.cast.CastDevice device = extras == null ? null : com.google.android.gms.cast.CastDevice.getFromBundle(extras);
                    if (device != null) { router.selectRoute(route); choice.cast(route.getName(), device.getDeviceId()); }
                }
            }).setNegativeButton(android.R.string.cancel, null).create();
        dialog.setOnDismissListener(d -> router.removeCallback(callback));
        router.addCallback(selector, callback, MediaRouter.CALLBACK_FLAG_PERFORM_ACTIVE_SCAN);
        dialog.show();
    }
}
