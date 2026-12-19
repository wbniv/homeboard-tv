package com.gathin.tvhome;

import android.os.Looper;
import android.os.SystemClock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import org.robolectric.Shadows;
import static org.junit.Assert.*;

/** {@link ScreenContractTest} on a Cast screen, and what only a Cast screen has: receiver apps, sessions and a connection that drops. */
public class CastScreenContractTest extends ScreenContractTest {
    @Override Rig rig() { return new Cast(); }
    @Override long clock() { return SystemClock.elapsedRealtime(); }
    private Cast cast() { return (Cast) screen; }

    private static final class Cast implements Rig, CastScreen.Link {
        private final List<String> commands = new ArrayList<>();
        /** What the screen was told about its apps and the connection, in order. */
        private final List<String> calls = new ArrayList<>();
        private boolean closeAnswers = true;
        private CastScreen.Events events;
        private boolean silent, connected, playing, channel, muted, videoVolume = true, heard, stuck;
        private String app = "", content = "", idle = "";
        private long session, position;
        private int level = 80, looks, sessions, deviceLevel = 50, loudest = -1; private boolean deviceMuted;

        public StreamScreens.Receiver receiver(String video, boolean replaceApproved, String replaces, StreamSession.Joining joining, Runnable released) {
            return new CastScreen(this, video, replaceApproved || !replaces.isEmpty(), joining, code -> code == 0 ? "cannot play" : "cannot play " + code, released, () -> { });
        }
        public void turn() { Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50)); }
        public void pass(long ms) { Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms)); }
        public void silent(boolean value) { silent = value; }
        public void somebodyElsePlays() { app = "YOUTUBE"; content = "theirs"; if (events != null) events.appClosed(); }
        public void videoEnds() { idle = "FINISHED"; }
        public void position(long ms) { position = ms; }
        public String playing() { return content; }
        public List<String> commands() { return commands; }
        public int looks() { return looks; }
        public int volume() { return videoVolume ? level : deviceLevel; }
        public boolean muted() { return videoVolume ? muted : deviceMuted; }
        public boolean heard() { return heard; }
        public void cannotMute() { stuck = true; }

        public void connect(CastScreen.Events to) { events = to; connected = true; to.connected(false); }
        public boolean connected() { return connected; }
        public void disconnect() { calls.add("disconnect"); connected = false; events = null; channel = false; }
        public String openApp() { return app; }
        public void launch(Consumer<String> done) { if (!app.equals(CastScreen.RECEIVER)) { app = CastScreen.RECEIVER; content = ""; } done.accept("app-session"); }
        public void join(String wanted, Consumer<String> joined) { joined.accept(app.equals(CastScreen.RECEIVER) ? wanted : ""); }
        public void closeApp(String which, Consumer<Boolean> closed) {
            calls.add("close " + which);
            if (!closeAnswers) return;
            app = CastScreen.IDLE_APP; content = ""; closed.accept(true);
            if (events != null) events.appClosed();
        }
        public boolean openChannel() { channel = true; return true; }
        public void setVolume(int to) { deviceLevel = to; }
        public void setMuted(boolean to) { if (!stuck) deviceMuted = to; }

        private void reply(long request) throws Exception {
            JSONArray states = new JSONArray();
            if (!content.isEmpty()) {
                JSONObject state = new JSONObject().put("mediaSessionId", session).put("playerState", !idle.isEmpty() ? "IDLE" : playing ? "PLAYING" : "PAUSED").put("currentTime", position / 1000.0)
                    .put("supportedMediaCommands", videoVolume ? 12 : 0).put("media", new JSONObject().put("contentId", content).put("duration", 3600));
                if (!idle.isEmpty()) state.put("idleReason", idle);
                if (videoVolume) state.put("volume", new JSONObject().put("level", level / 100.0).put("muted", muted));
                states.put(state);
            }
            events.message(new JSONObject().put("type", "MEDIA_STATUS").put("requestId", request).put("status", states).toString());
        }
        public void send(String message, Consumer<Boolean> delivered) {
            if (silent || !channel) return;
            delivered.accept(true);
            try {
                JSONObject in = new JSONObject(message); String type = in.getString("type");
                switch (type) {
                    case "GET_STATUS": looks++; break;
                    case "LOAD": commands.add("load"); content = in.getJSONObject("media").getString("contentId"); session = ++sessions; idle = ""; playing = in.getBoolean("autoplay"); muted = false; level = 100; position = Math.round(in.optDouble("currentTime", position / 1000.0) * 1000); break;
                    case "SEEK": position = Math.round(in.getDouble("currentTime") * 1000); commands.add("seek:" + position); break;
                    case "PAUSE": commands.add("pause"); playing = false; break;
                    case "PLAY": commands.add("play"); playing = true; break;
                    case "STOP": commands.add("stop"); if (in.getLong("mediaSessionId") == session) content = ""; break;
                    case "SET_VOLUME": JSONObject v = in.getJSONObject("volume"); if (v.has("level")) level = (int) Math.round(v.getDouble("level") * 100); if (v.has("muted") && !stuck) muted = v.getBoolean("muted"); break;
                    default: fail(type);
                }
                heard |= playing && !content.isEmpty() && !content.equals("theirs") && !muted();
                if (playing && !content.isEmpty() && !content.equals("theirs") && !muted()) loudest = Math.max(loudest, volume());
                reply(in.getLong("requestId"));
            } catch (Exception bad) { throw new AssertionError(bad); }
        }
    }

    // ---- docs/testing/2026-12-18-nest-mkv-conversion.md, evening: a Nest left on the receiver's idle screen after the video ended ----

    private void endsOnTheScreen(String reason) throws Exception {
        cast().events.message(new JSONObject().put("type", "MEDIA_STATUS").put("requestId", 0).put("status", new JSONArray().put(new JSONObject()
            .put("mediaSessionId", cast().session).put("playerState", "IDLE").put("idleReason", reason).put("media", new JSONObject().put("contentId", VIDEO)))).toString());
    }
    @Test public void aVideoThatEndsClosesTheReceiverBeforeLettingGo() throws Exception {
        play(); screen.videoEnds();
        until("released", () -> released);
        assertEquals(StreamScreens.State.ENDED, seen.now());
        assertEquals(List.of("close app-session", "disconnect"), cast().calls);
        assertEquals("the screen is back on its own display", CastScreen.IDLE_APP, cast().app);
    }
    @Test public void aVideoStoppedOnTheScreenClosesTheReceiverItLeftOpen() throws Exception {
        play(); endsOnTheScreen("CANCELLED");
        until("released", () -> released);
        assertEquals(StreamScreens.State.ENDED, seen.now()); assertEquals(List.of("close app-session", "disconnect"), cast().calls);
    }
    @Test public void aReceiverAlreadyClosedOnTheScreenIsNotClosedAgain() throws Exception {
        play(); cast().app = CastScreen.IDLE_APP; endsOnTheScreen("CANCELLED");
        until("released", () -> released);
        assertEquals(StreamScreens.State.ENDED, seen.now()); assertEquals(List.of("disconnect"), cast().calls);
    }
    @Test public void aVideoInterruptedBySomebodyElsesLeavesTheReceiverToThem() throws Exception {
        play(); endsOnTheScreen("INTERRUPTED");
        until("released", () -> released);
        assertEquals(StreamScreens.State.ENDED, seen.now()); assertEquals(List.of("disconnect"), cast().calls);
    }
    @Test public void aTakenScreenIsNotClosed() throws Exception {
        play(); screen.somebodyElsePlays();
        until("released", () -> released);
        assertEquals(StreamScreens.State.TAKEN_OVER, seen.now()); assertFalse(cast().calls.toString(), cast().calls.stream().anyMatch(call -> call.startsWith("close")));
        assertEquals("YOUTUBE", cast().app);
    }
    /** The media STOP comes first and is confirmed, so the phone knows its video is off before it closes the receiver it played in. */
    @Test public void aStopClosesTheReceiverAfterOurVideoIsOff() throws Exception {
        play(); receiver.stop(); until("released", () -> released);
        assertEquals(List.of("load", "stop"), screen.commands()); assertEquals(List.of("close app-session", "disconnect"), cast().calls);
        assertEquals("the screen is back on its own display", CastScreen.IDLE_APP, cast().app);
    }
    @Test public void aStopAfterATakeoverClosesNothing() throws Exception {
        play(); screen.somebodyElsePlays(); until("released", () -> released);
        receiver.stop(); screen.pass(4_000);
        assertEquals(List.of("disconnect"), cast().calls); assertEquals("YOUTUBE", cast().app);
    }
    @Test public void aStopThatFindsSomebodyElsesVideoLeavesTheReceiverToThem() throws Exception {
        play(); cast().session = 99; cast().content = "theirs";   // their video replaced ours before our STOP was answered
        receiver.stop(); until("released", () -> released);
        assertFalse(cast().calls.toString(), cast().calls.stream().anyMatch(call -> call.startsWith("close")));
    }
    @Test public void aReceiverThatNeverConfirmsClosingIsStillLetGo() throws Exception {
        cast().closeAnswers = false; play(); screen.videoEnds();
        until("released", () -> released);
        assertEquals(List.of("close app-session", "disconnect"), cast().calls);
    }

    @Test public void anIdleNestIsNotBusy() throws Exception { cast().app = CastScreen.IDLE_APP; play(); }
    @Test public void aReceiverLeftOpenAfterAVideoIsFree() throws Exception { cast().app = CastScreen.RECEIVER; play(); }
    @Test public void aReceiverPlayingSomebodysVideoIsBusy() throws Exception {
        cast().app = CastScreen.RECEIVER; cast().content = "theirs"; cast().playing = true; start(false, "");
        until("busy", () -> seen.now() == StreamScreens.State.BUSY);
        assertEquals("theirs", screen.playing()); assertEquals(List.of(), screen.commands());
    }
    @Test public void aDroppedConnectionIsJoinedAgainWithoutLoadingAgain() throws Exception {
        play(); CastScreen.Events events = cast().events;
        cast().connected = false; events.connectionFailed(); screen.pass(Patience.QUIET_MS + 500);
        until("playing again", () -> cast().connected && seen.now() == StreamScreens.State.PLAYING);
        assertEquals(List.of("load"), screen.commands());
    }
    @Test public void aReceiverThatClosedMeanwhileIsNotTakenBack() throws Exception {
        play(); cast().events.connected(true);
        until("taken over", () -> seen.now() == StreamScreens.State.TAKEN_OVER);
    }
    @Test public void aRefusedCommandDoesNotEndTheVideo() throws Exception {
        play();
        for (String type : new String[]{"INVALID_PLAYER_STATE", "INVALID_REQUEST"}) cast().events.message("{\"type\":\"" + type + "\",\"requestId\":999}");
        screen.pass(2_000);
        assertEquals(StreamScreens.State.PLAYING, seen.now()); assertFalse(released); assertEquals(List.of("load"), screen.commands());
    }
    @Test public void aRejectedVideoSaysSoInThePagesLanguage() throws Exception {
        final String[] shown = {""};
        receiver = screen.receiver(VIDEO, false, "", null, () -> released = true);
        cast().silent = true;
        receiver.start(new StreamScreens.Observer() { public void update(StreamScreens.State state, String detail) { seen.update(state, detail); shown[0] = detail; } });
        screen.turn(); cast().events.message("{\"type\":\"LOAD_FAILED\",\"requestId\":11}");
        until("failed", () -> seen.now() == StreamScreens.State.FAILED); assertEquals("cannot play", shown[0]);
    }
    /** docs/plans/2026-12-18-screens-that-cannot-play.md, part 4: the receiver's own reason reaches the row. */
    @Test public void aRejectedVideoNamesTheReceiversReason() throws Exception {
        final String[] shown = {""};
        receiver = screen.receiver(VIDEO, false, "", null, () -> released = true);
        cast().silent = true;
        receiver.start(new StreamScreens.Observer() { public void update(StreamScreens.State state, String detail) { seen.update(state, detail); shown[0] = detail; } });
        screen.turn(); cast().events.message("{\"type\":\"LOAD_FAILED\",\"requestId\":11,\"detailedErrorCode\":102}");
        until("failed", () -> seen.now() == StreamScreens.State.FAILED); assertEquals("cannot play 102", shown[0]);
    }
    @Test public void aDeviceMutedForAJoinGetsItsSoundBackWhenTheScreenLeaves() throws Exception {
        cast().videoVolume = false; join(60_000, false, true); until("playing", () -> seen.now() == StreamScreens.State.PLAYING);
        assertTrue(cast().deviceMuted); assertFalse(screen.heard());
        receiver.stop(); until("released", () -> released); assertFalse("a Nest is never left silent", cast().deviceMuted);
    }
    @Test public void aDeviceThatWasSilentBeforeStaysSilent() throws Exception {
        cast().videoVolume = false; cast().deviceMuted = true; join(60_000, false, true); until("playing", () -> seen.now() == StreamScreens.State.PLAYING);
        receiver.stop(); until("released", () -> released); assertTrue("somebody else muted it", cast().deviceMuted);
    }
    @Test public void aScreenJoiningAPausedVideoOpensPausedAndSilent() throws Exception {
        join(60_000, true, true); until("paused", () -> seen.now() == StreamScreens.State.PAUSED);
        screen.pass(3_000); assertEquals(StreamScreens.State.PAUSED, seen.now()); assertFalse(screen.heard()); assertTrue(screen.muted());
    }
    // ---- docs/plans/2026-12-19-stream-volume-checks.md: a receiver starts every video at 100 %, so a screen turned down played the next one loud ----

    private void startsWith(int level, boolean muted) {
        StreamSession.Joining how = new StreamSession.Joining() {
            public long positionMs() { return 0; } public boolean paused() { return false; } public boolean muted() { return muted; } public int level() { return level; }
        };
        receiver = screen.receiver(VIDEO, false, "", how, () -> released = true); receiver.start(seen);
    }
    @Test public void aScreenStartsAtTheVolumeItWasLeftAtAndNeverLouder() throws Exception {
        startsWith(7, false); until("playing", () -> seen.now() == StreamScreens.State.PLAYING);
        until("7%", () -> seen.available && seen.level == 7);
        assertEquals(7, cast().level); assertEquals("never a moment at the receiver's own 100 %", 7, cast().loudest);
        assertEquals(List.of("load", "play"), screen.commands());
    }
    @Test public void aMutedScreenStartsMutedAtItsLevelAndUnmutesToIt() throws Exception {
        startsWith(30, true); until("playing", () -> seen.now() == StreamScreens.State.PLAYING);
        until("muted at 30%", () -> seen.available && seen.muted && seen.level == 30); assertFalse(screen.heard());
        receiver.volume("unmute", 0, 1); until("sound at 30%", () -> !seen.muted && seen.level == 30 && !screen.muted());
        assertEquals(30, cast().loudest);
    }
    @Test public void aScreenAtFullVolumeStartsPlainly() throws Exception {
        startsWith(100, false); until("playing", () -> seen.now() == StreamScreens.State.PLAYING);
        assertEquals("no paused load, no extra round trip", List.of("load"), screen.commands());
    }
    @Test public void aScreenWithoutAVideoVolumeIgnoresTheLevel() throws Exception {
        cast().videoVolume = false; startsWith(30, false); until("playing", () -> seen.now() == StreamScreens.State.PLAYING);
        assertEquals("the device keeps its own volume", 50, cast().deviceLevel); assertFalse(cast().deviceMuted);
    }
    @Test public void aScreenWithoutAVideoVolumeUsesTheDevices() throws Exception {
        cast().videoVolume = false; play();
        until("the device's volume", () -> seen.available && seen.level == 50);
        receiver.volume("set", 20, 1); until("20%", () -> cast().deviceLevel == 20 && seen.level == 20);
    }
}
