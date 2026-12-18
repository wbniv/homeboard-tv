package com.gathin.tvhome;

import android.content.Context;
import android.os.Bundle;
import com.google.android.gms.cast.ApplicationMetadata;
import com.google.android.gms.cast.Cast;
import com.google.android.gms.cast.CastDevice;
import com.google.android.gms.cast.CastMediaControlIntent;
import com.google.android.gms.cast.LaunchOptions;
import com.google.android.gms.common.ConnectionResult;
import com.google.android.gms.common.api.GoogleApiClient;
import java.util.function.Consumer;

/**
 * The connection to one Cast screen. Google's managed Cast session handles one screen at a time, so each screen gets the older direct
 * connection, which Google marks as deprecated; this is the only file that touches it, and the one to replace if it goes away
 * (docs/plans/2026-12-17-add-screen-while-streaming.md, Risks). Main thread.
 */
@SuppressWarnings("deprecation")
final class CastLink implements CastScreen.Link, GoogleApiClient.ConnectionCallbacks, GoogleApiClient.OnConnectionFailedListener {
    private static final String MEDIA = "urn:x-cast:com.google.cast.media";
    private final GoogleApiClient client;
    private CastScreen.Events events;

    CastLink(Context context, CastDevice device) {
        Cast.CastOptions options = Cast.CastOptions.builder(device, new Cast.Listener() {
            @Override public void onVolumeChanged() { if (events != null) events.volumeChanged(); }
            @Override public void onApplicationDisconnected(int statusCode) { if (events != null) events.appClosed(); }
        }).build();
        client = new GoogleApiClient.Builder(context.getApplicationContext()).addApi(Cast.API, options)
            .addConnectionCallbacks(this).addOnConnectionFailedListener(this).build();
    }

    @Override public void connect(CastScreen.Events events) { this.events = events; if (!client.isConnected() && !client.isConnecting()) client.connect(); }
    @Override public boolean connected() { return client.isConnected(); }
    @Override public void disconnect() { events = null; try { if (client.isConnected() || client.isConnecting()) client.disconnect(); } catch (RuntimeException ignored) { } }

    @Override public void onConnected(Bundle hint) { if (events != null) events.connected(hint != null && hint.getBoolean(Cast.EXTRA_APP_NO_LONGER_RUNNING)); }
    /** The client reconnects by itself and calls {@link #onConnected} again. */
    @Override public void onConnectionSuspended(int cause) { }
    @Override public void onConnectionFailed(ConnectionResult result) { if (events != null) events.connectionFailed(); }

    @Override public String openApp() {
        ApplicationMetadata app = Cast.CastApi.getApplicationMetadata(client);
        return app == null || app.getApplicationId() == null ? "" : app.getApplicationId();
    }
    @Override public void launch(Consumer<String> session) {
        Cast.CastApi.launchApplication(client, CastMediaControlIntent.DEFAULT_MEDIA_RECEIVER_APPLICATION_ID, new LaunchOptions.Builder().setRelaunchIfRunning(false).build())
            .setResultCallback(result -> session.accept(result.getStatus().isSuccess() && result.getSessionId() != null ? result.getSessionId() : ""));
    }
    @Override public void join(String session, Consumer<String> joined) {
        Cast.CastApi.joinApplication(client, CastMediaControlIntent.DEFAULT_MEDIA_RECEIVER_APPLICATION_ID, session)
            .setResultCallback(result -> joined.accept(result.getStatus().isSuccess() && result.getSessionId() != null ? result.getSessionId() : ""));
    }
    @Override public void closeApp(String session, Consumer<Boolean> closed) {
        Cast.CastApi.stopApplication(client, session).setResultCallback(result -> closed.accept(result.isSuccess()));
    }
    @Override public boolean openChannel() {
        try { Cast.CastApi.setMessageReceivedCallbacks(client, MEDIA, (from, namespace, message) -> { if (events != null && MEDIA.equals(namespace)) events.message(message); }); return true; }
        catch (Exception unavailable) { return false; }
    }
    @Override public void send(String message, Consumer<Boolean> delivered) {
        Cast.CastApi.sendMessage(client, MEDIA, message).setResultCallback(result -> delivered.accept(result.getStatus().isSuccess()));
    }
    @Override public int volume() { return Math.max(0, Math.min(100, (int) Math.round(Cast.CastApi.getVolume(client) * 100))); }
    @Override public boolean muted() { return Cast.CastApi.isMute(client); }
    @Override public void setVolume(int level) throws Exception { Cast.CastApi.setVolume(client, level / 100.0); }
    @Override public void setMuted(boolean muted) throws Exception { Cast.CastApi.setMute(client, muted); }
}
