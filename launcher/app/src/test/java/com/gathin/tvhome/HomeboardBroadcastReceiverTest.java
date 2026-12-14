package com.gathin.tvhome;

import static org.junit.Assert.*;

import java.io.IOException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class) @Config(sdk = 34)
public class HomeboardBroadcastReceiverTest {
    private static final class Tv implements HomeboardBroadcastReceiver.Transport {
        volatile String active = "";
        volatile String id = "tv", approval = "approved";
        volatile String acceptedUrl = "";
        volatile long positionMs, lengthMs = 90_000;
        volatile int volume = 50, beforeMute = 50;
        volatile boolean busy, playing = true, raceOnLoad, raceIdentityOnLoad, failStop, revoked;
        final CountDownLatch seekEntered = new CountDownLatch(1), seekDone = new CountDownLatch(1);
        CountDownLatch blockSeek;
        final AtomicInteger loads = new AtomicInteger(), stops = new AtomicInteger();
        final AtomicInteger playerStatusRequests = new AtomicInteger();

        @Override public LocalHttp.Answer post(String path, String body) throws IOException {
            try {
                JSONObject request = new JSONObject(body);
                if (path.equals("/api/status")) return ok(new JSONObject().put("tvId", id).put("status", approval));
                if (revoked) return new LocalHttp.Answer(403, "{}");
                if (path.equals("/api/video-status")) { playerStatusRequests.incrementAndGet(); return ok(new JSONObject().put("active", busy || !active.isEmpty())
                    .put("instanceId", busy ? "other" : active).put("ready", true).put("playing", playing)
                    .put("positionMs", positionMs).put("lengthMs", lengthMs)); }
                if (path.equals("/api/video-play-conditional")) {
                    if (raceIdentityOnLoad) id = "new-device";
                    if (!request.optString("tvId").equals(id)) return new LocalHttp.Answer(412, "{}");
                    if (raceOnLoad) active = "other";
                    if (!request.optString("expectedInstanceId").equals(busy ? "other" : active)) return new LocalHttp.Answer(409, "{}");
                    loads.incrementAndGet(); acceptedUrl = request.optString("url"); active = "ours"; return ok(new JSONObject().put("instanceId", active));
                }
                if (!request.optString("instanceId").equals(active)) return new LocalHttp.Answer(409, "{}");
                String action = request.optString("action");
                if (path.equals("/api/video-volume-conditional")) {
                    if (action.equals("set")) volume = request.optInt("level");
                    else if (action.equals("mute")) { if (volume > 0) beforeMute = volume; volume = 0; }
                    else if (action.equals("unmute")) volume = beforeMute;
                    return ok(new JSONObject().put("available", true).put("level", volume).put("muted", volume == 0));
                }
                if (action.equals("seek")) {
                    seekEntered.countDown();
                    if (blockSeek != null && !blockSeek.await(5, TimeUnit.SECONDS)) throw new IOException("seek timed out");
                    positionMs = request.optLong("positionMs"); seekDone.countDown();
                } else if (action.equals("stop")) {
                    if (failStop) return new LocalHttp.Answer(503, "{}");
                    stops.incrementAndGet(); active = "";
                }
                return ok(new JSONObject());
            } catch (Exception failure) { throw new IOException(failure); }
        }
        private static LocalHttp.Answer ok(JSONObject body) { return new LocalHttp.Answer(200, body.toString()); }
    }

    @Test public void busyScreenIsNotLoadedWithoutApproval() throws Exception {
        Tv tv = new Tv(); tv.busy = true;
        CountDownLatch failed = new CountDownLatch(1), released = new CountDownLatch(1);
        HomeboardBroadcastReceiver receiver = new HomeboardBroadcastReceiver(tv, "tv", "http://127.0.0.1/video", false, released::countDown);
        receiver.start((state, detail) -> { if (state == StreamBroadcast.State.BUSY) failed.countDown(); });
        assertTrue(failed.await(3, TimeUnit.SECONDS));
        assertTrue(released.await(3, TimeUnit.SECONDS));
        assertEquals(0, tv.loads.get());
        assertEquals(0, tv.stops.get());
    }

    @Test public void takeoverBetweenStatusAndLoadIsNotReplaced() throws Exception {
        Tv tv = new Tv(); tv.raceOnLoad = true;
        CountDownLatch failed = new CountDownLatch(1), released = new CountDownLatch(1);
        HomeboardBroadcastReceiver receiver = new HomeboardBroadcastReceiver(tv, "tv", "http://127.0.0.1/video", false, released::countDown);
        receiver.start((state, detail) -> { if (state == StreamBroadcast.State.TAKEN_OVER) failed.countDown(); });
        assertTrue(failed.await(3, TimeUnit.SECONDS));
        assertTrue(released.await(3, TimeUnit.SECONDS));
        assertEquals("other", tv.active);
        assertEquals(0, tv.loads.get());
        assertEquals(0, tv.stops.get());
    }

    @Test public void changedIdentityCannotReceiveTheFileOrPlaybackCommand() throws Exception {
        Tv tv = new Tv(); tv.id = "different-screen";
        CountDownLatch changed = new CountDownLatch(1), released = new CountDownLatch(1);
        HomeboardBroadcastReceiver receiver = new HomeboardBroadcastReceiver(tv, "expected-screen", "http://127.0.0.1/video", false, released::countDown);
        receiver.start((state, detail) -> { if (state == StreamBroadcast.State.IDENTITY_CHANGED) changed.countDown(); });
        assertTrue(changed.await(3, TimeUnit.SECONDS)); assertTrue(released.await(3, TimeUnit.SECONDS));
        assertEquals(0, tv.playerStatusRequests.get()); assertEquals(0, tv.loads.get()); assertEquals(0, tv.stops.get());
    }

    @Test public void identityProbeRunsBeforeAnyAuthenticatedRequest() throws Exception {
        AtomicInteger authenticated = new AtomicInteger();
        HomeboardBroadcastReceiver.Transport transport = new HomeboardBroadcastReceiver.Transport() {
            public LocalHttp.Answer probe() { return new LocalHttp.Answer(200, "{\"tvId\":\"different\"}"); }
            public LocalHttp.Answer post(String path, String body) { authenticated.incrementAndGet(); return new LocalHttp.Answer(200, "{}"); }
        };
        CountDownLatch changed = new CountDownLatch(1), released = new CountDownLatch(1);
        HomeboardBroadcastReceiver receiver = new HomeboardBroadcastReceiver(transport, "expected", "http://127.0.0.1/video", false, released::countDown);
        receiver.start((state, detail) -> { if (state == StreamBroadcast.State.IDENTITY_CHANGED) changed.countDown(); });
        assertTrue(changed.await(3, TimeUnit.SECONDS)); assertTrue(released.await(3, TimeUnit.SECONDS));
        assertEquals(0, authenticated.get());
    }

    @Test public void expiredPhoneServiceIsReportedBeforeAuthenticatedRequests() throws Exception {
        AtomicInteger authenticated = new AtomicInteger();
        HomeboardBroadcastReceiver.Transport transport = new HomeboardBroadcastReceiver.Transport() {
            public LocalHttp.Answer probe() { return new LocalHttp.Answer(403, "{}"); }
            public LocalHttp.Answer post(String path, String body) { authenticated.incrementAndGet(); return new LocalHttp.Answer(200, "{}"); }
        };
        CountDownLatch expired = new CountDownLatch(1), released = new CountDownLatch(1);
        HomeboardBroadcastReceiver receiver = new HomeboardBroadcastReceiver(transport, "expected", "http://127.0.0.1/video", false, released::countDown);
        receiver.start((state, detail) -> { if (state == StreamBroadcast.State.APPROVAL_EXPIRED) expired.countDown(); });
        assertTrue(expired.await(3, TimeUnit.SECONDS)); assertTrue(released.await(3, TimeUnit.SECONDS));
        assertEquals(0, authenticated.get());
    }

    @Test public void networkIdentityProbeDoesNotSendTheApprovalToken() throws Exception {
        java.util.concurrent.atomic.AtomicReference<String> sessionHeader = new java.util.concurrent.atomic.AtomicReference<>();
        CountDownLatch changed = new CountDownLatch(1), released = new CountDownLatch(1);
        try (java.net.ServerSocket server = new java.net.ServerSocket(0, 1, java.net.InetAddress.getByName("127.0.0.1"))) {
            Thread peer = new Thread(() -> {
                try (java.net.Socket socket = server.accept()) {
                    java.io.BufferedReader input = new java.io.BufferedReader(new java.io.InputStreamReader(socket.getInputStream(), java.nio.charset.StandardCharsets.ISO_8859_1));
                    for (String line; (line = input.readLine()) != null && !line.isEmpty();) {
                        if (line.toLowerCase(java.util.Locale.ROOT).startsWith("x-homeboard-session:")) sessionHeader.set(line.substring(line.indexOf(':') + 1).trim());
                    }
                    byte[] body = "{\"tvId\":\"different\",\"status\":\"expired\"}".getBytes(java.nio.charset.StandardCharsets.UTF_8);
                    socket.getOutputStream().write(("HTTP/1.1 200 OK\r\nContent-Length: " + body.length + "\r\nConnection: close\r\n\r\n").getBytes(java.nio.charset.StandardCharsets.US_ASCII));
                    socket.getOutputStream().write(body); socket.getOutputStream().flush();
                } catch (IOException ignored) { }
            });
            peer.setDaemon(true); peer.start();
            HomeboardBroadcastReceiver receiver = new HomeboardBroadcastReceiver("127.0.0.1", server.getLocalPort(), "private-token", "expected",
                "http://127.0.0.1/video", false, released::countDown, () -> { });
            receiver.start((state, detail) -> { if (state == StreamBroadcast.State.IDENTITY_CHANGED) changed.countDown(); });
            assertTrue(changed.await(3, TimeUnit.SECONDS)); assertTrue(released.await(3, TimeUnit.SECONDS));
            peer.join(3_000); assertEquals("", sessionHeader.get());
        }
    }

    @Test public void expiredApprovalCannotReceiveTheFileOrPlaybackCommand() throws Exception {
        Tv tv = new Tv(); tv.approval = "expired";
        CountDownLatch expired = new CountDownLatch(1), released = new CountDownLatch(1);
        HomeboardBroadcastReceiver receiver = new HomeboardBroadcastReceiver(tv, "tv", "http://127.0.0.1/video", false, released::countDown);
        receiver.start((state, detail) -> { if (state == StreamBroadcast.State.APPROVAL_EXPIRED) expired.countDown(); });
        assertTrue(expired.await(3, TimeUnit.SECONDS)); assertTrue(released.await(3, TimeUnit.SECONDS));
        assertEquals(0, tv.playerStatusRequests.get()); assertEquals(0, tv.loads.get()); assertEquals(0, tv.stops.get());
    }

    @Test public void identityChangeBetweenCheckAndLoadIsRejected() throws Exception {
        Tv tv = new Tv(); tv.raceIdentityOnLoad = true;
        CountDownLatch changed = new CountDownLatch(1), released = new CountDownLatch(1);
        HomeboardBroadcastReceiver receiver = new HomeboardBroadcastReceiver(tv, "tv", "http://127.0.0.1/video", false, released::countDown);
        receiver.start((state, detail) -> { if (state == StreamBroadcast.State.IDENTITY_CHANGED) changed.countDown(); });
        assertTrue(changed.await(3, TimeUnit.SECONDS)); assertTrue(released.await(3, TimeUnit.SECONDS));
        assertEquals(0, tv.loads.get()); assertEquals(0, tv.stops.get());
    }

    @Test public void approvalRevokedDuringPlaybackReportsExpiry() throws Exception {
        Tv tv = new Tv();
        CountDownLatch playing = new CountDownLatch(1), expired = new CountDownLatch(1), released = new CountDownLatch(1);
        HomeboardBroadcastReceiver receiver = new HomeboardBroadcastReceiver(tv, "tv", "http://127.0.0.1/video", false, released::countDown);
        receiver.start((state, detail) -> {
            if (state == StreamBroadcast.State.PLAYING) playing.countDown();
            if (state == StreamBroadcast.State.APPROVAL_EXPIRED) expired.countDown();
        });
        assertTrue(playing.await(3, TimeUnit.SECONDS)); tv.revoked = true;
        assertTrue(expired.await(4, TimeUnit.SECONDS)); assertTrue(released.await(4, TimeUnit.SECONDS));
    }

    @Test public void rejectedConditionalStopIsReportedAsUnconfirmed() throws Exception {
        Tv tv = new Tv(); tv.failStop = true;
        CountDownLatch playing = new CountDownLatch(1), released = new CountDownLatch(1);
        AtomicInteger unconfirmed = new AtomicInteger();
        HomeboardBroadcastReceiver receiver = new HomeboardBroadcastReceiver(tv, "tv", "http://127.0.0.1/video", false, released::countDown, unconfirmed::incrementAndGet);
        receiver.start((state, detail) -> { if (state == StreamBroadcast.State.PLAYING) playing.countDown(); });
        assertTrue(playing.await(3, TimeUnit.SECONDS));
        receiver.stop(); assertTrue(released.await(3, TimeUnit.SECONDS));
        assertEquals(1, unconfirmed.get()); assertEquals("ours", tv.active);
    }

    @Test public void slowScreenDoesNotBlockTheOtherAndStopIsConditional() throws Exception {
        Tv slow = new Tv(), fast = new Tv(); slow.blockSeek = new CountDownLatch(1);
        CountDownLatch released = new CountDownLatch(2);
        HomeboardBroadcastReceiver a = new HomeboardBroadcastReceiver(slow, "tv", "http://127.0.0.1/a", false, released::countDown);
        HomeboardBroadcastReceiver b = new HomeboardBroadcastReceiver(fast, "tv", "http://127.0.0.1/b", false, released::countDown);
        StreamBroadcast group = new StreamBroadcast();
        group.add("slow", "Slow", a); group.add("fast", "Fast", b);
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
        while (group.statuses().stream().anyMatch(s -> s.state != StreamBroadcast.State.PLAYING) && System.nanoTime() < deadline) Thread.sleep(10);
        assertTrue(group.statuses().stream().allMatch(s -> s.state == StreamBroadcast.State.PLAYING));
        group.control("seek", 10_000);
        assertTrue(slow.seekEntered.await(3, TimeUnit.SECONDS));
        assertTrue("other screen progresses while first is blocked", fast.seekDone.await(3, TimeUnit.SECONDS));
        fast.active = "replacement";
        group.close(); slow.blockSeek.countDown();
        assertTrue(released.await(5, TimeUnit.SECONDS));
        assertEquals(1, slow.stops.get());
        assertEquals("replacement is not stopped", 0, fast.stops.get());
    }

    @Test public void runtimeLoadsSeparatePlayableEndpointsAndRemovesOnlyOneScreen() throws Exception {
        Tv one = new Tv(), two = new Tv(); one.id = "one"; two.id = "two";
        AtomicInteger closes = new AtomicInteger();
        java.net.InetAddress loopback = java.net.InetAddress.getByName("127.0.0.1");
        StreamBroadcastRuntime.Sources sources = () -> new StreamFileServer.Source() {
            public long size() { return 3; }
            public String mime() { return "video/mp4"; }
            public int read(long position, byte[] buffer, int offset, int length) {
                byte[] data = { 1, 2, 3 }; int n = (int) Math.min(length, data.length - position);
                if (n <= 0) return -1;
                System.arraycopy(data, (int) position, buffer, offset, n); return n;
            }
            public void close() { closes.incrementAndGet(); }
        };
        try (StreamBroadcastRuntime runtime = new StreamBroadcastRuntime(sources, loopback, "video.mp4", System::currentTimeMillis,
            (target, url, release) -> new HomeboardBroadcastReceiver(target.id.equals("one") ? one : two, target.deviceId, url, false, release))) {
            runtime.add(new StreamBroadcastRuntime.Target("one", "one", "One", loopback, 1, "one-approval", false));
            runtime.add(new StreamBroadcastRuntime.Target("two", "two", "Two", loopback, 1, "two-approval", false));
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
            while (runtime.statuses().stream().anyMatch(s -> s.state != StreamBroadcast.State.PLAYING) && System.nanoTime() < deadline) Thread.sleep(10);
            assertTrue(runtime.statuses().stream().allMatch(s -> s.state == StreamBroadcast.State.PLAYING));
            while (runtime.reference() == null && System.nanoTime() < deadline) Thread.sleep(10);
            assertNotNull(runtime.reference());
            while (!runtime.statuses().get(1).volumeAvailable && System.nanoTime() < deadline) Thread.sleep(10);
            assertTrue(runtime.statuses().get(1).volumeAvailable);
            runtime.volume("two", "set", 25);
            deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
            while ((runtime.statuses().get(1).volumePending || runtime.statuses().get(1).volumeLevel != 25) && System.nanoTime() < deadline) Thread.sleep(10);
            assertEquals(25, two.volume); assertEquals(50, one.volume);
            assertEquals(25, runtime.statuses().get(1).volumeLevel);
            runtime.volume("two", "mute", 0);
            deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
            while ((!runtime.statuses().get(1).volumeMuted || runtime.statuses().get(1).volumePending) && System.nanoTime() < deadline) Thread.sleep(10);
            assertTrue(runtime.statuses().get(1).volumeMuted); assertEquals(50, one.volume);
            runtime.volume("two", "unmute", 0);
            deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
            while ((runtime.statuses().get(1).volumeMuted || runtime.statuses().get(1).volumePending) && System.nanoTime() < deadline) Thread.sleep(10);
            assertEquals(25, runtime.statuses().get(1).volumeLevel); assertEquals(50, one.volume);
            assertNotEquals(one.acceptedUrl, two.acceptedUrl);
            try (java.io.InputStream input = new java.net.URL(one.acceptedUrl).openStream()) { assertArrayEquals(new byte[] {1, 2, 3}, input.readAllBytes()); }
            try (java.io.InputStream input = new java.net.URL(two.acceptedUrl).openStream()) { assertArrayEquals(new byte[] {1, 2, 3}, input.readAllBytes()); }
            runtime.remove("one");
            deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
            while (one.stops.get() == 0 && System.nanoTime() < deadline) Thread.sleep(10);
            assertEquals(1, one.stops.get()); assertEquals("ours", two.active);
            runtime.control("seek", 10_000);
            assertTrue(two.seekDone.await(3, TimeUnit.SECONDS));
            two.playing = false;
            deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
            while (runtime.statuses().get(0).seekState != StreamBroadcast.SeekState.ARRIVED && System.nanoTime() < deadline) Thread.sleep(10);
            assertEquals(StreamBroadcast.SeekState.ARRIVED, runtime.statuses().get(0).seekState);
        }
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (closes.get() < 2 && System.nanoTime() < deadline) Thread.sleep(10);
        assertEquals(2, closes.get()); assertEquals(1, two.stops.get());
    }
}
