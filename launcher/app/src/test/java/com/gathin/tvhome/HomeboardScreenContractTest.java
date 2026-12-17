package com.gathin.tvhome;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;
import org.json.JSONObject;

/** {@link ScreenContractTest} on a Homeboard TV. */
public class HomeboardScreenContractTest extends ScreenContractTest {
    @Override Rig rig() { return new Tv(); }

    private static final class Tv implements Rig, HomeboardScreen.Transport {
        private final AtomicLong patience = new AtomicLong();
        private final List<String> commands = new CopyOnWriteArrayList<>();
        private volatile boolean silent, playing, heard, stuck;
        private volatile String instance = "", url = "";
        private volatile long position;
        private volatile int level = 80, before = 80, looks, loads;

        public StreamScreens.Receiver receiver(String video, boolean replaceApproved, String replaces, StreamSession.Joining joining, Runnable released) {
            return new HomeboardScreen(this, "tv", video, replaceApproved, replaces, joining, released, () -> { }, new Patience(patience::get));
        }
        public void turn() throws Exception { Thread.sleep(5); }
        public void pass(long ms) { patience.addAndGet(ms); }
        public void silent(boolean value) { silent = value; }
        public void somebodyElsePlays() { instance = "theirs"; url = "theirs"; playing = true; }
        public void videoEnds() { instance = ""; url = ""; }
        public void position(long ms) { position = ms; }
        public String playing() { return url; }
        public List<String> commands() { return commands; }
        public int looks() { return looks; }
        public int volume() { return level; }
        public boolean muted() { return level == 0; }
        public boolean heard() { return heard; }
        public void cannotMute() { stuck = true; }

        private JSONObject status() throws Exception {
            return new JSONObject().put("active", !instance.isEmpty()).put("instanceId", instance).put("ready", true).put("playing", playing).put("positionMs", position).put("lengthMs", 3_600_000);
        }
        @Override public synchronized LocalHttp.Answer post(String path, String body) throws IOException {
            if (silent) throw new IOException("no answer");
            try {
                JSONObject in = new JSONObject(body), out;
                switch (path) {
                    case "/api/status": out = new JSONObject().put("tvId", "tv").put("status", "approved"); break;
                    case "/api/video-status": looks++; out = status(); break;
                    case "/api/video-play-conditional":
                        if (!in.getString("expectedInstanceId").equals(instance)) return new LocalHttp.Answer(409, "{}");
                        commands.add("load"); url = in.getString("url"); instance = "ours" + ++loads; playing = true;
                        position = in.optLong("positionMs", position); if (in.optBoolean("muted")) { if (!stuck) { before = level; level = 0; } } heard |= level > 0;
                        out = new JSONObject().put("instanceId", instance); break;
                    case "/api/video-volume-conditional":
                        if (!in.getString("instanceId").equals(instance)) return new LocalHttp.Answer(409, "{}");
                        switch (in.getString("action")) {
                            case "set": level = in.getInt("level"); break;
                            case "mute": if (!stuck) { before = level; level = 0; } break;
                            case "unmute": level = before; break;
                            default:
                        }
                        out = new JSONObject().put("available", true).put("level", level).put("muted", level == 0); break;
                    default:
                        if (!in.getString("instanceId").equals(instance)) return new LocalHttp.Answer(409, "{}");
                        String action = in.getString("action");
                        commands.add(action.equals("seek") ? "seek:" + in.getLong("positionMs") : action);
                        if (action.equals("seek")) position = in.getLong("positionMs"); else if (action.equals("stop")) videoEnds(); else playing = action.equals("play");
                        out = status();
                }
                return new LocalHttp.Answer(200, out.toString());
            } catch (Exception bad) { throw new IOException(bad); }
        }
    }
}
