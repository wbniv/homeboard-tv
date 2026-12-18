package com.gathin.tvhome;

import static org.junit.Assert.*;

import android.net.Uri;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/** Play on the TV from the paired-phone page, through the real phone server: links, slices, resume and the player hand-off. */
@RunWith(RobolectricTestRunner.class) @Config(sdk = 34)
public class PhoneVideosTest {
    @Rule public TemporaryFolder temp = new TemporaryFolder();
    private final List<Uri> played = Collections.synchronizedList(new ArrayList<>());
    private final List<String> receiving = Collections.synchronizedList(new ArrayList<>());
    private final CountDownLatch playedLatch = new CountDownLatch(1), threePlays = new CountDownLatch(3);
    private PhoneEditorSession session;
    private PhoneEditorServer server;
    private PhoneVideos videos;
    private String token;
    private Runnable afterPlay = () -> { };
    private boolean attachOnPlay;
    private long startedAt = -2;
    private boolean startedMuted;
    private final AtomicLong sessionClock = new AtomicLong();
    private final FakePlayer player = new FakePlayer();
    private int volumeLevel = 50;
    private boolean volumeMuted;

    /** A stand-in for the open player screen. */
    private static final class FakePlayer implements NowPlaying.Player {
        boolean playing = true, stopped;
        long position = 12_000;
        int volume = 70, savedVolume = 70;
        public String title() { return "holiday.mp4"; }
        public long positionMs() { return position; }
        public long lengthMs() { return 60_000; }
        public boolean playing() { return playing; }
        public void play() { playing = true; }
        public void pause() { playing = false; }
        public void stop() { stopped = true; }
        public void seekTo(long ms) { position = ms; }
        public void skipBy(long deltaMs) { position += deltaMs; }
        long shownStep;
        public void showSkip(long deltaMs) { shownStep = deltaMs; }
        public int volume() { return volume; }
        public boolean setVolume(int level) { if (volume > 0) savedVolume = volume; volume = level; return true; }
        public int unmuteVolume() { return savedVolume; }
    }

    @Before public void setUp() throws Exception {
        File root = temp.newFolder("sent-videos");
        SentVideoStore store = new SentVideoStore(root, new AtomicLong(5_000_000)::get, new SentVideoStore.Space() {
            public long allocatable() { return SentVideoStore.RESERVE + 1_000_000; }
            public void allocate(long bytes) { }
        });
        videos = new PhoneVideos(store, new PhoneVideos.Screen() {
            public void play(Uri uri, String instanceId) { if (attachOnPlay) NowPlaying.attach(player, instanceId); played.add(uri); afterPlay.run(); playedLatch.countDown(); threePlays.countDown(); }
            public boolean reserve(String expectedId, String instanceId, java.util.function.BooleanSupplier authorized) { return NowPlaying.reserve(expectedId, instanceId, authorized); }
            public void playReserved(Uri uri, String instanceId, long startMs, boolean muted) { startedAt = startMs; startedMuted = muted; if (NowPlaying.claimReservation(instanceId)) play(uri, instanceId); }
            public void receiving(String name, int percent) { receiving.add(name == null ? "-" : name + " " + percent); }
            public JSONObject nowPlaying(String action) throws Exception { return NowPlaying.apply(action); }
            public JSONObject nowPlaying(String action, long value) throws Exception { return NowPlaying.apply(action, value); }
            public JSONObject nowPlaying(String action, long value, long shownStep) throws Exception { return NowPlaying.apply(action, value, shownStep); }
            public JSONObject nowPlaying(String action, long value, long shownStep, String expectedId) throws Exception { return NowPlaying.apply(action, value, shownStep, expectedId); }
            public JSONObject volume(String action, int level) throws Exception {
                if (action.equals("set")) volumeLevel = level;
                if (action.equals("mute")) volumeMuted = true;
                if (action.equals("unmute")) volumeMuted = false;
                return new JSONObject().put("available", true).put("level", volumeLevel).put("muted", volumeMuted);
            }
            public JSONObject volume(String action, int level, String expectedId) throws Exception {
                return expectedId == null ? volume(action, level) : NowPlaying.volume(action, level, expectedId);
            }
        });
        session = new PhoneEditorSession(sessionClock::get);
        server = new PhoneEditorServer("127.0.0.1", 0, new PhoneEditorServer.Host() {
            public JSONObject command(String path, JSONObject body, String credential) throws Exception { return videos.command(path, body, server::afterResponse, () -> session.authorized(credential, false)); }
            public JSONObject upload(String id, String range, long length, InputStream in, String credential) throws Exception { return videos.upload(id, range, length, in); }
            public void pairing(String request, String code) { }
            public String id() { return "test-tv"; }
        }, session, Map.of("/", "Editor".getBytes(StandardCharsets.UTF_8)));
        server.open();
        token = session.request("");
        session.approve(token, true);
    }

    @After public void tearDown() { server.stop(); NowPlaying.detach(player); }

    @Test public void playerVolumeMutesAndRestoresItsPreviousLevel() throws Exception {
        assertFalse(NowPlaying.volume("get", -1).getBoolean("available"));
        NowPlaying.attach(player);
        assertEquals(70, NowPlaying.volume("get", -1).getInt("level"));
        assertEquals(35, NowPlaying.volume("set", 35).getInt("level"));
        assertTrue(NowPlaying.volume("mute", -1).getBoolean("muted"));
        assertEquals(35, NowPlaying.volume("unmute", -1).getInt("level"));
    }

    @Test public void volumeRequiresApprovalAndRejectsInvalidCommands() throws Exception {
        assertEquals(50, post("/api/video-volume", new JSONObject().put("action", "get")).body.getInt("level"));
        assertEquals(25, post("/api/video-volume", new JSONObject().put("action", "set").put("level", 25)).body.getInt("level"));
        assertTrue(post("/api/video-volume", new JSONObject().put("action", "mute")).body.getBoolean("muted"));
        assertFalse(post("/api/video-volume", new JSONObject().put("action", "unmute")).body.getBoolean("muted"));
        assertEquals(422, post("/api/video-volume", new JSONObject().put("action", "set").put("level", 101)).status);
        assertEquals(422, post("/api/video-volume", new JSONObject().put("action", "other")).status);
        token = "wrong";
        assertEquals(403, post("/api/video-volume", new JSONObject().put("action", "set").put("level", 100)).status);
        assertEquals(25, volumeLevel);
    }

    /** Status line and body of one request, read to the end of the connection as a browser would. */
    private static final class Reply {
        final int status; final JSONObject body;
        Reply(int status, JSONObject body) { this.status = status; this.body = body; }
    }

    private Reply request(String method, String path, String contentType, byte[] body, String... headers) throws Exception {
        String host = server.url().substring("http://".length());
        StringBuilder head = new StringBuilder(method + " " + path + " HTTP/1.1\r\nHost: " + host + "\r\nOrigin: " + server.url()
            + "\r\nX-Homeboard-Session: " + token + "\r\nContent-Type: " + contentType + "\r\nContent-Length: " + body.length + "\r\n");
        for (String h : headers) head.append(h).append("\r\n");
        head.append("\r\n");
        try (Socket socket = new Socket("127.0.0.1", server.getListeningPort())) {
            socket.setSoTimeout(5000);
            OutputStream out = socket.getOutputStream();
            out.write(head.toString().getBytes(StandardCharsets.ISO_8859_1)); out.write(body); out.flush();
            ByteArrayOutputStream all = new ByteArrayOutputStream();
            InputStream in = socket.getInputStream(); byte[] buf = new byte[4096]; int n;
            while ((n = in.read(buf)) > 0) all.write(buf, 0, n);
            String text = all.toString("UTF-8");
            int status = Integer.parseInt(text.substring(9, 12));
            String json = text.substring(text.indexOf("\r\n\r\n") + 4);
            return new Reply(status, json.isEmpty() ? new JSONObject() : new JSONObject(json));
        }
    }

    private Reply post(String path, JSONObject body) throws Exception {
        return request("POST", path, "application/json", body.toString().getBytes(StandardCharsets.UTF_8));
    }

    private Reply slice(String id, byte[] all, int from, int to) throws Exception {
        byte[] part = java.util.Arrays.copyOfRange(all, from, to);
        return request("PUT", PhoneEditorServer.UPLOAD + id, "application/octet-stream", part,
            "Content-Range: bytes " + from + "-" + (to - 1) + "/" + all.length);
    }

    @Test public void aFileArrivesInSlicesThenPlaysOnlyAfterTheAnswerReachedThePhone() throws Exception {
        byte[] video = new byte[300_000]; new java.util.Random(4).nextBytes(video);
        Reply start = post("/api/video-upload/start", new JSONObject().put("name", "holiday.mp4").put("size", video.length).put("lastModified", 7));
        assertEquals(200, start.status); assertTrue(start.body.getBoolean("fits"));
        String id = start.body.getString("uploadId");
        assertEquals(409, post("/api/video-play", new JSONObject().put("uploadId", id)).status);
        assertEquals(100_000, slice(id, video, 0, 100_000).body.getLong("offset"));
        Reply done = slice(id, video, 100_000, 300_000);
        assertTrue(done.body.getBoolean("complete"));
        assertEquals(List.of("holiday.mp4 33", "-"), receiving);

        // Starting the player pauses Home, which stops the server; the phone must still get its answer.
        afterPlay = server::stop;
        Reply play = post("/api/video-play", new JSONObject().put("uploadId", id));
        assertEquals(200, play.status); assertTrue(play.body.getBoolean("ok"));
        assertTrue(playedLatch.await(5, TimeUnit.SECONDS));
        Uri uri = played.get(0);
        assertEquals("file", uri.getScheme()); assertEquals("holiday.mp4", uri.getLastPathSegment());
        assertArrayEquals(video, Files.readAllBytes(new File(uri.getPath()).toPath()));
    }

    @Test public void aSliceFromTheWrongPlaceAnswersTheOffsetToContinueFrom() throws Exception {
        byte[] video = new byte[1000];
        String id = post("/api/video-upload/start", new JSONObject().put("name", "a.mkv").put("size", 1000)).body.getString("uploadId");
        slice(id, video, 0, 400);
        Reply wrong = slice(id, video, 600, 1000);
        assertEquals(409, wrong.status); assertEquals(400, wrong.body.getLong("offset")); assertEquals("videoOffset", wrong.body.getString("field"));
        assertEquals(400, post("/api/video-upload/status", new JSONObject().put("uploadId", id)).body.getLong("offset"));
        assertEquals(400, post("/api/video-upload/start", new JSONObject().put("name", "a.mkv").put("size", 1000)).body.getLong("offset"));
        assertEquals(404, slice("unknown", video, 400, 1000).status);
    }

    @Test public void slicesNeedTheSessionTheOriginARangeAndABoundedRawBody() throws Exception {
        byte[] video = new byte[100];
        String id = post("/api/video-upload/start", new JSONObject().put("name", "b.mp4").put("size", 100)).body.getString("uploadId");
        assertEquals(403, request("PUT", PhoneEditorServer.UPLOAD + id, "application/json", video, "Content-Range: bytes 0-99/100").status);
        assertEquals(400, request("PUT", PhoneEditorServer.UPLOAD + id, "application/octet-stream", video).status);
        assertEquals(400, request("PUT", PhoneEditorServer.UPLOAD + id, "application/octet-stream", video, "Content-Range: bytes 0-99/101").status);
        // Lengths past 2 GB parse as numbers and are refused as too large, not as a crash.
        assertEquals(413, raw("PUT " + PhoneEditorServer.UPLOAD + id, "application/octet-stream", "Content-Length: 3000000000"));
        assertEquals(400, raw("PUT " + PhoneEditorServer.UPLOAD + id, "application/octet-stream", "Transfer-Encoding: chunked"));
        String good = token;
        token = "wrong";
        assertEquals(403, slice(id, video, 0, 100).status);
        token = good;
        session.close();
        assertEquals(403, slice(id, video, 0, 100).status);
    }

    /** Headers only, for lengths and encodings a real body could not carry. */
    private int raw(String requestLine, String contentType, String extra) throws Exception {
        String host = server.url().substring("http://".length());
        String head = requestLine + " HTTP/1.1\r\nHost: " + host + "\r\nOrigin: " + server.url() + "\r\nX-Homeboard-Session: " + token
            + "\r\nContent-Type: " + contentType + "\r\nContent-Range: bytes 0-99/100\r\n" + extra + "\r\n\r\n";
        try (Socket socket = new Socket("127.0.0.1", server.getListeningPort())) {
            socket.setSoTimeout(5000);
            socket.getOutputStream().write(head.getBytes(StandardCharsets.ISO_8859_1));
            byte[] status = new byte[12]; int read = 0;
            while (read < 12) { int n = socket.getInputStream().read(status, read, 12 - read); if (n < 0) break; read += n; }
            return Integer.parseInt(new String(status, 9, 3, StandardCharsets.ISO_8859_1));
        }
    }

    @Test public void tooBigAnswersHowMuchFitsAndAnotherSendIsBusy() throws Exception {
        Reply big = post("/api/video-upload/start", new JSONObject().put("name", "film.mkv").put("size", 2_000_000));
        assertEquals(200, big.status); assertFalse(big.body.getBoolean("fits")); assertEquals(1_000_000, big.body.getLong("maxBytes"));
        String id = post("/api/video-upload/start", new JSONObject().put("name", "one.mp4").put("size", 10)).body.getString("uploadId");
        Reply busy = post("/api/video-upload/start", new JSONObject().put("name", "two.mp4").put("size", 10));
        assertEquals(409, busy.status); assertEquals("videoBusy", busy.body.getString("field"));
        assertEquals(200, post("/api/video-upload/cancel", new JSONObject().put("uploadId", id)).status);
        assertEquals(200, post("/api/video-upload/start", new JSONObject().put("name", "two.mp4").put("size", 10)).status);
    }

    @Test public void aLinkPlaysAfterTheAnswerAndBadLinksSayWhy() throws Exception {
        Reply ok = post("/api/video-play", new JSONObject().put("url", "  https://example.invalid/clip.mkv "));
        assertEquals(200, ok.status);
        assertTrue(playedLatch.await(5, TimeUnit.SECONDS));
        assertEquals("https://example.invalid/clip.mkv", played.get(0).toString());
        AtomicReference<String> field = new AtomicReference<>();
        for (String[] c : new String[][] {{"", "videoUrlEmpty"}, {"file:///sdcard/x.mp4", "videoUrlScheme"}, {"magnet:?xt=urn:btih:abc", "videoUrlScheme"},
                {"javascript:alert(1)", "videoUrlScheme"}, {"http://user:secret@nas.local/x.mkv", "videoUrlPassword"},
                {"https://www.youtube.com/watch?v=abc", "videoUrlPage"}, {"https://youtu.be/abc", "videoUrlPage"}, {"not a url", "videoUrlScheme"}}) {
            Reply bad = post("/api/video-play", new JSONObject().put("url", c[0]));
            field.set(bad.body.optString("field"));
            assertEquals(c[0], 422, bad.status); assertEquals(c[0], c[1], field.get());
        }
        assertEquals(1, played.size());
    }

    /** Will, 2026-12-11: "disconnected after playing once". Playing must not end the phone's session; a second send works. */
    @Test public void aSendAfterAPlayWorksBecausePlayingKeepsTheSession() throws Exception {
        byte[] first = new byte[5000], second = new byte[7000];
        String a = post("/api/video-upload/start", new JSONObject().put("name", "one.mp4").put("size", first.length)).body.getString("uploadId");
        slice(a, first, 0, first.length);
        assertEquals(200, post("/api/video-play", new JSONObject().put("uploadId", a)).status);
        assertTrue(playedLatch.await(5, TimeUnit.SECONDS));
        assertTrue("the player starting must not end the session", session.authorized(token, false));
        assertEquals(200, post("/api/video-play", new JSONObject().put("url", "http://192.168.1.5/two.mkv")).status);
        String b = post("/api/video-upload/start", new JSONObject().put("name", "two.mp4").put("size", second.length)).body.getString("uploadId");
        assertTrue(slice(b, second, 0, second.length).body.getBoolean("complete"));
        assertEquals(200, post("/api/video-play", new JSONObject().put("uploadId", b)).status);
        assertTrue("the third play runs after its answer", threePlays.await(5, TimeUnit.SECONDS));
        assertEquals("two.mp4", played.get(2).getLastPathSegment());
    }

    @Test public void nowPlayingReadsAndControlsThePlayer() throws Exception {
        assertFalse(post("/api/video-status", new JSONObject()).body.getBoolean("active"));
        NowPlaying.attach(player);
        JSONObject status = post("/api/video-status", new JSONObject()).body;
        assertTrue(status.getBoolean("active")); assertEquals("holiday.mp4", status.getString("title"));
        assertEquals(12_000, status.getLong("positionMs")); assertEquals(60_000, status.getLong("lengthMs")); assertTrue(status.getBoolean("playing"));
        assertFalse(post("/api/video-control", new JSONObject().put("action", "pause")).body.getBoolean("playing"));
        assertTrue(post("/api/video-control", new JSONObject().put("action", "play")).body.getBoolean("playing"));
        assertEquals(422, post("/api/video-control", new JSONObject().put("action", "delete")).status);
        assertEquals(422, post("/api/video-control-conditional", new JSONObject().put("action", "pause")).status);
        assertEquals(422, post("/api/video-volume-conditional", new JSONObject().put("action", "mute")).status);
        assertEquals(30_000, post("/api/video-control", new JSONObject().put("action", "seek").put("positionMs", 30_000)).body.getLong("positionMs"));
        assertEquals(20_000, post("/api/video-control", new JSONObject().put("action", "skip").put("deltaMs", -10_000)).body.getLong("positionMs"));
        assertEquals("a seek needs a position", 422, post("/api/video-control", new JSONObject().put("action", "seek")).status);
        assertEquals("a negative position is refused", 422, post("/api/video-control", new JSONObject().put("action", "seek").put("positionMs", -5)).status);
        assertEquals("a skip needs a step", 422, post("/api/video-control", new JSONObject().put("action", "skip")).status);
        assertEquals("a step of more than an hour is refused", 422, post("/api/video-control", new JSONObject().put("action", "skip").put("deltaMs", 7_200_000)).status);
        assertEquals("a refused request moved nothing", 20_000, player.position);
        post("/api/video-control", new JSONObject().put("action", "seek").put("positionMs", 50_000).put("skipMs", 30_000));
        assertEquals(50_000, player.position);assertEquals("a seek that stands for a skip shows its step", 30_000, player.shownStep);
        player.shownStep = 0;post("/api/video-control", new JSONObject().put("action", "seek").put("positionMs", 10_000));
        assertEquals("a plain scrub shows no mark", 0, player.shownStep);
        assertEquals(422, post("/api/video-control", new JSONObject().put("action", "seek").put("positionMs", 1).put("skipMs", 9_000_000)).status);
        assertFalse(post("/api/video-control", new JSONObject().put("action", "stop")).body.getBoolean("active"));
        assertTrue(player.stopped);
        assertFalse(post("/api/video-status", new JSONObject()).body.getBoolean("active"));
    }

    @Test public void stalePlaybackCannotControlSameTitleReplacement() throws Exception {
        String firstToken = token;
        String first = post("/api/video-play", new JSONObject().put("url", "http://192.168.1.5/holiday.mp4")).body.getString("instanceId");
        sessionClock.addAndGet(PhoneEditorSession.REQUEST_GAP);
        token = session.request("", "Second phone");
        assertTrue(session.approve(token, true));
        String secondToken = token;
        String second = post("/api/video-play", new JSONObject().put("url", "http://192.168.1.5/holiday.mp4")).body.getString("instanceId");
        assertNotEquals(first, second);
        NowPlaying.attach(player, second);
        assertEquals(second, post("/api/video-status", new JSONObject()).body.getString("instanceId"));
        token = firstToken;
        assertEquals(409, post("/api/video-control", new JSONObject().put("action", "stop").put("instanceId", first)).status);
        assertFalse(player.stopped);
        assertEquals(409, post("/api/video-volume", new JSONObject().put("action", "mute").put("instanceId", first)).status);
        assertEquals(70, player.volume);
        assertEquals(409, post("/api/video-control", new JSONObject().put("action", "seek").put("positionMs", 40000).put("instanceId", first)).status);
        assertEquals(12000, player.position);
        token = secondToken;
        assertEquals(200, post("/api/video-control", new JSONObject().put("action", "pause").put("instanceId", second)).status);
        assertFalse(player.playing);
        assertEquals(200, post("/api/video-control", new JSONObject().put("action", "stop").put("instanceId", second)).status);
        assertTrue(player.stopped);
        assertEquals(409, post("/api/video-control", new JSONObject().put("action", "play").put("instanceId", second)).status);
    }

    @Test public void aHomeboardScreenUsesTheAuthenticatedPhoneApi() throws Exception {
        attachOnPlay = true;
        CountDownLatch playing = new CountDownLatch(1), released = new CountDownLatch(1);
        HomeboardScreen receiver = new HomeboardScreen(new StreamSession.Target("test-tv", "test-tv", "TV", java.net.InetAddress.getByName("127.0.0.1"), server.getListeningPort(), token, false),
            "http://127.0.0.1:9999/test.mp4", new StreamSession.Release() { public void run() { released.countDown(); } public void unconfirmed() { } });
        receiver.start((state, detail) -> { if (state == StreamScreens.State.PLAYING) playing.countDown(); });
        assertTrue(playing.await(5, TimeUnit.SECONDS));
        receiver.stop();
        assertTrue(released.await(5, TimeUnit.SECONDS));
        assertTrue("the conditional stop reaches the player", player.stopped);
    }

    @Test public void aConditionalLoadRequiresMatchingTvIdentity() throws Exception {
        JSONObject request = new JSONObject().put("url", "http://127.0.0.1:9999/test.mp4").put("expectedInstanceId", "");
        assertEquals(412, post("/api/video-play-conditional", request).status);
        request.put("tvId", "other-tv");
        assertEquals(412, post("/api/video-play-conditional", request).status);
        assertTrue(played.isEmpty());
    }

    @Test public void aJoiningScreenIsToldWhereToStartAndToBeSilent() throws Exception {
        JSONObject load = new JSONObject().put("url", "http://192.168.1.5/a.mp4").put("expectedInstanceId", "");
        videos.command("/api/video-play-conditional", load, Runnable::run, () -> true); assertEquals("the player's own choice", -1, startedAt); assertFalse(startedMuted);
        NowPlaying.cancelReservation(""); 
        assertThrows(PhoneConfiguration.Invalid.class, () -> videos.command("/api/video-play-conditional", new JSONObject(load.toString()).put("positionMs", -5), Runnable::run, () -> true));
        videos.command("/api/video-play-conditional", load.put("positionMs", 754_000).put("muted", true), Runnable::run, () -> true); assertEquals(754_000, startedAt); assertTrue(startedMuted);
    }

    @Test public void deferredConditionalLoadCannotReplaceANewerPlayer() throws Exception {
        NowPlaying.attach(player, "old");
        JSONObject load = new JSONObject().put("url", "http://192.168.1.5/a.mp4").put("expectedInstanceId", "old");
        AtomicReference<Runnable> deferred = new AtomicReference<>();
        String reserved = videos.command("/api/video-play-conditional", load, deferred::set, () -> true).getString("instanceId");
        assertThrows(PhoneEditorServer.Rejected.class, () -> videos.command("/api/video-play-conditional", load, step -> { }, () -> true));
        FakePlayer replacement = new FakePlayer();
        NowPlaying.attach(replacement, "replacement");
        deferred.get().run();
        assertEquals("replacement", NowPlaying.apply(null).getString("instanceId"));
        assertFalse(NowPlaying.hasReservation(reserved));
        assertTrue(played.isEmpty());
        NowPlaying.detach(replacement);
    }

    @Test public void readingWhatPlaysDoesNotKeepAnIdlePhoneAttachedButActionsDo() throws Exception {
        NowPlaying.attach(player);
        sessionClock.addAndGet(PhoneEditorSession.IDLE - 1000);
        assertEquals(200, post("/api/video-status", new JSONObject()).status); // a poll: no new activity
        sessionClock.addAndGet(999);
        assertEquals(200, post("/api/video-control", new JSONObject().put("action", "pause")).status); // an action: activity
        sessionClock.addAndGet(PhoneEditorSession.IDLE - 1);
        assertEquals(200, post("/api/video-status", new JSONObject()).status);
        sessionClock.addAndGet(1);
        assertEquals("15 min after the last action the session ends, however often the page polls",
            403, post("/api/video-status", new JSONObject()).status);
        assertEquals(403, post("/api/video-upload/start", new JSONObject().put("name", "x.mp4").put("size", 10)).status);
    }

    @Test public void urlRulesAcceptStreamsTheEngineOpens() {
        for (String url : List.of("http://192.168.1.5:8000/a.mp4", "https://cdn.example/live/master.m3u8", "rtsp://cam.local/stream", "ftp://nas.local/films/a.avi"))
            assertEquals(url, PhoneVideos.checkUrl(url));
        assertThrows(PhoneConfiguration.Invalid.class, () -> PhoneVideos.checkUrl("http://x/" + "a".repeat(2050)));
    }
}
