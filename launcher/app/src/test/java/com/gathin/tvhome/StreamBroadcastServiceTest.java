package com.gathin.tvhome;

import android.content.Intent;
import android.os.Looper;
import java.net.InetAddress;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.util.ReflectionHelpers;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk = 34)
public class StreamBroadcastServiceTest {
    @Test public void stopTimeoutReportsUnconfirmedAndIgnoresLateCleanup() throws Exception {
        StreamService service = Robolectric.buildService(StreamService.class).create().get();
        CountDownLatch ready = new CountDownLatch(1), stopped = new CountDownLatch(1);
        StreamBroadcastRuntime.Release[] release = new StreamBroadcastRuntime.Release[1];
        InetAddress address = InetAddress.getByName("127.0.0.1");
        StreamBroadcastRuntime runtime = new StreamBroadcastRuntime(() -> new StreamFileServer.Source() {
            public long size() { return 1; }
            public String mime() { return "video/mp4"; }
            public int read(long position, byte[] buffer, int offset, int length) { return -1; }
            public void close() { }
        }, address, "video", System::currentTimeMillis, (target, url, done) -> new StreamBroadcast.Receiver() {
            public void start(StreamBroadcast.Observer observer) { ready.countDown(); }
            public void control(String action, long position) { }
            public void stop() { release[0] = done; stopped.countDown(); }
        });
        try {
            runtime.add(new StreamBroadcastRuntime.Target("one", "one", "One", address, 1, "approval", false));
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            ReflectionHelpers.setField(service, "broadcast", runtime); StreamService.state = "starting";
            service.onStartCommand(new Intent(service, StreamService.class).setAction(StreamService.ACTION_STOP), 0, 1);
            assertTrue(stopped.await(5, TimeUnit.SECONDS));
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(31));
            assertEquals("failed", StreamService.state);
            assertEquals(service.getString(R.string.hb_broadcast_stop_unconfirmed), StreamService.detail);
            release[0].run(); Shadows.shadowOf(Looper.getMainLooper()).idle();
            assertEquals("failed", StreamService.state);
        } finally { if (release[0] != null) release[0].run(); service.onDestroy(); StreamService.state = ""; StreamService.detail = ""; }
    }

    @Test public void destroyedServiceStopsOwnedReceiversAndDoesNotClaimRecovery() throws Exception {
        StreamService service = Robolectric.buildService(StreamService.class).create().get();
        CountDownLatch ready = new CountDownLatch(1), stopped = new CountDownLatch(1);
        InetAddress address = InetAddress.getByName("127.0.0.1");
        StreamBroadcastRuntime runtime = new StreamBroadcastRuntime(() -> new StreamFileServer.Source() {
            public long size() { return 1; }
            public String mime() { return "video/mp4"; }
            public int read(long position, byte[] buffer, int offset, int length) { return -1; }
            public void close() { }
        }, address, "video", System::currentTimeMillis, (target, url, done) -> new StreamBroadcast.Receiver() {
            public void start(StreamBroadcast.Observer observer) { ready.countDown(); }
            public void control(String action, long position) { }
            public void stop() { done.run(); stopped.countDown(); }
        });
        runtime.add(new StreamBroadcastRuntime.Target("one", "one", "One", address, 1, "approval", false));
        assertTrue(ready.await(5, TimeUnit.SECONDS));
        ReflectionHelpers.setField(service, "broadcast", runtime);
        try {
            service.onDestroy();
            assertTrue(stopped.await(5, TimeUnit.SECONDS));
            assertEquals("failed", StreamService.state);
            assertEquals(service.getString(R.string.hb_broadcast_stop_unconfirmed), StreamService.detail);
            assertNull(ReflectionHelpers.getField(service, "broadcast"));
        } finally { StreamService.state = ""; StreamService.detail = ""; }
    }

    @Test public void stopKeepsServiceUntilReceiverReleasesAndReportsUnconfirmedStop() throws Exception {
        StreamService service = Robolectric.buildService(StreamService.class).create().get();
        CountDownLatch ready = new CountDownLatch(1), stopped = new CountDownLatch(1);
        StreamBroadcastRuntime.Release[] release = new StreamBroadcastRuntime.Release[1];
        InetAddress address = InetAddress.getByName("127.0.0.1");
        StreamBroadcastRuntime runtime = new StreamBroadcastRuntime(() -> new StreamFileServer.Source() {
            public long size() { return 1; }
            public String mime() { return "video/mp4"; }
            public int read(long position, byte[] buffer, int offset, int length) { return -1; }
            public void close() { }
        }, address, "video", System::currentTimeMillis, (target, url, done) -> new StreamBroadcast.Receiver() {
            public void start(StreamBroadcast.Observer observer) { ready.countDown(); }
            public void control(String action, long position) { }
            public void stop() { release[0] = done; stopped.countDown(); }
        });
        try {
            runtime.add(new StreamBroadcastRuntime.Target("one", "one", "One", address, 1, "approval", false));
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            ReflectionHelpers.setField(service, "broadcast", runtime); StreamService.state = "starting";
            service.onStartCommand(new Intent(service, StreamService.class).setAction(StreamService.ACTION_STOP), 0, 1);
            assertTrue(stopped.await(5, TimeUnit.SECONDS));
            assertEquals("starting", StreamService.state);
            assertTrue((Boolean) ReflectionHelpers.getField(service, "broadcastStopping"));
            release[0].unconfirmed(); release[0].run();
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            assertEquals("failed", StreamService.state);
            assertEquals(service.getString(R.string.hb_broadcast_stop_unconfirmed), StreamService.detail);
            assertNull(ReflectionHelpers.getField(service, "broadcast"));
        } finally { service.onDestroy(); StreamService.state = ""; StreamService.detail = ""; }
    }
}
