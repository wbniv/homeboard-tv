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
        volatile boolean busy, playing = true, raceOnLoad;
        final CountDownLatch seekEntered = new CountDownLatch(1), seekDone = new CountDownLatch(1);
        CountDownLatch blockSeek;
        final AtomicInteger loads = new AtomicInteger(), stops = new AtomicInteger();

        @Override public LocalHttp.Answer post(String path, String body) throws IOException {
            try {
                JSONObject request = new JSONObject(body);
                if (path.equals("/api/video-status")) return ok(new JSONObject().put("active", busy || !active.isEmpty())
                    .put("instanceId", busy ? "other" : active).put("ready", true).put("playing", playing));
                if (path.equals("/api/video-play-conditional")) {
                    if (raceOnLoad) active = "other";
                    if (!request.optString("expectedInstanceId").equals(busy ? "other" : active)) return new LocalHttp.Answer(409, "{}");
                    loads.incrementAndGet(); active = "ours"; return ok(new JSONObject().put("instanceId", active));
                }
                if (!request.optString("instanceId").equals(active)) return new LocalHttp.Answer(409, "{}");
                String action = request.optString("action");
                if (action.equals("seek")) {
                    seekEntered.countDown();
                    if (blockSeek != null && !blockSeek.await(5, TimeUnit.SECONDS)) throw new IOException("seek timed out");
                    seekDone.countDown();
                } else if (action.equals("stop")) { stops.incrementAndGet(); active = ""; }
                return ok(new JSONObject());
            } catch (Exception failure) { throw new IOException(failure); }
        }
        private static LocalHttp.Answer ok(JSONObject body) { return new LocalHttp.Answer(200, body.toString()); }
    }

    @Test public void busyScreenIsNotLoadedWithoutApproval() throws Exception {
        Tv tv = new Tv(); tv.busy = true;
        CountDownLatch failed = new CountDownLatch(1), released = new CountDownLatch(1);
        HomeboardBroadcastReceiver receiver = new HomeboardBroadcastReceiver(tv, "http://127.0.0.1/video", false, released::countDown);
        receiver.start((state, detail) -> { if (state == StreamBroadcast.State.FAILED) failed.countDown(); });
        assertTrue(failed.await(3, TimeUnit.SECONDS));
        assertTrue(released.await(3, TimeUnit.SECONDS));
        assertEquals(0, tv.loads.get());
        assertEquals(0, tv.stops.get());
    }

    @Test public void takeoverBetweenStatusAndLoadIsNotReplaced() throws Exception {
        Tv tv = new Tv(); tv.raceOnLoad = true;
        CountDownLatch failed = new CountDownLatch(1), released = new CountDownLatch(1);
        HomeboardBroadcastReceiver receiver = new HomeboardBroadcastReceiver(tv, "http://127.0.0.1/video", false, released::countDown);
        receiver.start((state, detail) -> { if (state == StreamBroadcast.State.FAILED) failed.countDown(); });
        assertTrue(failed.await(3, TimeUnit.SECONDS));
        assertTrue(released.await(3, TimeUnit.SECONDS));
        assertEquals("other", tv.active);
        assertEquals(0, tv.loads.get());
        assertEquals(0, tv.stops.get());
    }

    @Test public void slowScreenDoesNotBlockTheOtherAndStopIsConditional() throws Exception {
        Tv slow = new Tv(), fast = new Tv(); slow.blockSeek = new CountDownLatch(1);
        CountDownLatch released = new CountDownLatch(2);
        HomeboardBroadcastReceiver a = new HomeboardBroadcastReceiver(slow, "http://127.0.0.1/a", false, released::countDown);
        HomeboardBroadcastReceiver b = new HomeboardBroadcastReceiver(fast, "http://127.0.0.1/b", false, released::countDown);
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
}
