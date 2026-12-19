package com.gathin.tvhome;

import android.content.Context;
import android.net.nsd.NsdManager;
import android.net.nsd.NsdServiceInfo;
import android.os.Handler;
import android.os.Looper;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/**
 * Watches mDNS for this TV's own Wireless debugging services: {@code _adb-tls-pairing._tcp} while the pairing screen is
 * open, {@code _adb-tls-connect._tcp} while Wireless debugging is on (docs/plans/2026-12-19-tv-cleanup-on-the-tv.md).
 * Only services at one of this TV's own addresses count; another TV's or a computer's are ignored. Ports change each
 * time Wireless debugging starts, so the newest one seen is the one reported. Callbacks run on the main thread.
 */
final class AdbServiceWatch {
    static final String PAIRING = "_adb-tls-pairing._tcp", CONNECT = "_adb-tls-connect._tcp";

    interface Listener {
        /** type is PAIRING or CONNECT; host is the address it was advertised at, one of this TV's. */
        void found(String type, String host, int port);
        void lost(String type);
    }

    private final NsdManager nsd;
    private final Listener listener;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ArrayDeque<NsdServiceInfo> toResolve = new ArrayDeque<>();
    private boolean resolving, stopped;
    private final NsdManager.DiscoveryListener pairing = discovery(PAIRING), connect = discovery(CONNECT);

    AdbServiceWatch(Context context, Listener listener) {
        this.nsd = context.getSystemService(NsdManager.class);
        this.listener = listener;
    }

    void start() {
        nsd.discoverServices(PAIRING, NsdManager.PROTOCOL_DNS_SD, pairing);
        nsd.discoverServices(CONNECT, NsdManager.PROTOCOL_DNS_SD, connect);
    }

    void stop() {
        stopped = true;
        for (NsdManager.DiscoveryListener l : new NsdManager.DiscoveryListener[]{pairing, connect}) {
            try { nsd.stopServiceDiscovery(l); } catch (RuntimeException notStarted) { /* never started */ }
        }
    }

    /** This TV's own addresses, loopback included. */
    static Set<String> ownAddresses() {
        Set<String> out = new HashSet<>();
        try {
            for (NetworkInterface n : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                for (InetAddress a : Collections.list(n.getInetAddresses())) out.add(strip(a.getHostAddress()));
            }
        } catch (Exception none) { /* no interfaces: nothing is ours */ }
        return out;
    }

    private static String strip(String host) {
        int zone = host == null ? -1 : host.indexOf('%');
        return zone < 0 ? host : host.substring(0, zone);
    }

    static String type(String serviceType) {
        String t = serviceType == null ? "" : serviceType.replaceAll("^\\.|\\.$", "");
        return t.startsWith(PAIRING) ? PAIRING : t.startsWith(CONNECT) ? CONNECT : null;
    }

    private NsdManager.DiscoveryListener discovery(String wanted) {
        return new NsdManager.DiscoveryListener() {
            @Override public void onStartDiscoveryFailed(String t, int error) { }
            @Override public void onStopDiscoveryFailed(String t, int error) { }
            @Override public void onDiscoveryStarted(String t) { }
            @Override public void onDiscoveryStopped(String t) { }
            @Override public void onServiceFound(NsdServiceInfo info) {
                if (info.getServiceType() == null || info.getServiceType().isEmpty()) info.setServiceType(wanted);
                main.post(() -> { toResolve.add(info); next(); });
            }
            @Override public void onServiceLost(NsdServiceInfo info) { main.post(() -> { if (!stopped) listener.lost(wanted); }); }
        };
    }

    /** NsdManager resolves one service at a time before Android 14's new callbacks, so they queue. Main thread. */
    @SuppressWarnings("deprecation")
    private void next() {
        if (resolving || stopped || toResolve.isEmpty()) return;
        resolving = true;
        NsdServiceInfo info = toResolve.poll();
        nsd.resolveService(info, new NsdManager.ResolveListener() {
            @Override public void onResolveFailed(NsdServiceInfo s, int error) { main.post(() -> { resolving = false; next(); }); }
            @Override public void onServiceResolved(NsdServiceInfo s) {
                main.post(() -> {
                    resolving = false;
                    String host = s.getHost() == null ? null : strip(s.getHost().getHostAddress());
                    String t = type(s.getServiceType());
                    if (t == null) t = type(info.getServiceType());
                    if (!stopped && host != null && t != null && ownAddresses().contains(host)) listener.found(t, host, s.getPort());
                    next();
                });
            }
        });
    }
}
