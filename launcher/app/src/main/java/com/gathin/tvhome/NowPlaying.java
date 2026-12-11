package com.gathin.tvhome;

import java.util.Set;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * What the TV is playing, for the paired phone (docs/plans/2026-12-11-play-from-phone.md, Decision 2 reversed): the player
 * attaches itself while it is open; the phone page reads the title and position and can pause, play or stop. Main thread
 * only, like the player it describes.
 */
final class NowPlaying {
    static final Set<String> ACTIONS = Set.of("pause", "play", "stop");

    /** The open player. */
    interface Player {
        String title();
        long positionMs();
        long lengthMs();
        boolean playing();
        void play();
        void pause();
        /** Closes the player screen. */
        void stop();
    }

    private static Player current;

    private NowPlaying() { }

    static void attach(Player player) { current = player; }

    static void detach(Player player) { if (current == player) current = null; }

    /** Applies {@code action} (null: just read) and answers the state after it. */
    static JSONObject apply(String action) throws JSONException {
        Player p = current;
        if (action != null && p != null) {
            switch (action) {
                case "pause": p.pause(); break;
                case "play": p.play(); break;
                case "stop": p.stop(); detach(p); p = null; break;
                default: throw new IllegalArgumentException("Unknown action");
            }
        }
        if (p == null) return new JSONObject().put("active", false);
        return new JSONObject().put("active", true).put("title", p.title() == null ? "" : p.title())
            .put("positionMs", Math.max(0, p.positionMs())).put("lengthMs", Math.max(0, p.lengthMs())).put("playing", p.playing());
    }
}
