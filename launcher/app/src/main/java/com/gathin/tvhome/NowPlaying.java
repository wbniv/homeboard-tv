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
    static final Set<String> ACTIONS = Set.of("pause", "play", "stop", "seek", "skip");

    /** The open player. */
    interface Player {
        String title();
        long positionMs();
        long lengthMs();
        boolean playing();
        default boolean ready() { return true; }
        void play();
        void pause();
        /** Closes the player screen. */
        void stop();
        /** Jumps to {@code ms} from the start (the player keeps it inside the video). */
        void seekTo(long ms);
        /** Jumps {@code deltaMs} from where it is, forward or back. */
        void skipBy(long deltaMs);
        /** Shows the big skip mark for a step the phone took (a seek to an absolute target carries the step as a hint). */
        void showSkip(long deltaMs);
        default int volume() { return -1; }
        default boolean setVolume(int level) { return false; }
        default int unmuteVolume() { return 100; }
    }

    private static Player current;
    private static String instanceId = "";
    private static String reservedId = "";
    private static long reservedUntil;
    private static java.util.function.BooleanSupplier reservationAuthorized;

    private NowPlaying() { }

    static void attach(Player player) { attach(player, java.util.UUID.randomUUID().toString()); }

    static void attach(Player player, String id) { current = player; instanceId = id; clearReservation(); }

    static void detach(Player player) { if (current == player) { current = null; instanceId = ""; clearReservation(); } }

    /** Reserve a conditional load on the player thread; another load invalidates the reservation. */
    static boolean reserve(String expectedId, String newId, java.util.function.BooleanSupplier authorized) {
        if (!reservationLive()) clearReservation();
        if (authorized == null || !authorized.getAsBoolean() || !reservedId.isEmpty() || !(current == null ? expectedId.isEmpty() : instanceId.equals(expectedId))) return false;
        reservedId = newId; reservedUntil = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(15); reservationAuthorized = authorized;
        return true;
    }

    static boolean hasReservation(String id) { return reservationLive() && reservedId.equals(id); }
    static boolean claimReservation(String id) {
        if (!hasReservation(id)) return false;
        clearReservation(); return true;
    }
    static void cancelReservation(String id) { if (reservedId.equals(id)) clearReservation(); }
    private static boolean reservationLive() { return !reservedId.isEmpty() && System.nanoTime() < reservedUntil && reservationAuthorized != null && reservationAuthorized.getAsBoolean(); }
    private static void clearReservation() { reservedId = ""; reservedUntil = 0; reservationAuthorized = null; }

    /** Volume is scoped to the open player, avoiding full-volume HDMI system output. */
    static JSONObject volume(String action, int level) throws JSONException {
        return volume(action, level, null);
    }

    static JSONObject volume(String action, int level, String expectedId) throws JSONException {
        Player p = current;
        if (expectedId != null && (p == null || !expectedId.equals(instanceId)))
            return new JSONObject().put("ownershipLost", true);
        if (p == null || p.volume() < 0) return new JSONObject().put("available", false);
        int requested = action.equals("set") ? level : action.equals("mute") ? 0 : action.equals("unmute") ? p.unmuteVolume() : p.volume();
        if (!action.equals("get") && !p.setVolume(requested)) throw new IllegalStateException("Playback volume unavailable");
        int actual = p.volume();
        if (actual < 0) return new JSONObject().put("available", false);
        return new JSONObject().put("available", true).put("level", Math.min(100, actual)).put("muted", actual == 0);
    }

    /** Applies {@code action} (null: just read) and answers the state after it. */
    static JSONObject apply(String action) throws JSONException { return apply(action, 0); }

    /** As {@link #apply(String)}; {@code value} is the position for {@code seek} and the step for {@code skip}, in milliseconds. */
    static JSONObject apply(String action, long value) throws JSONException { return apply(action, value, 0); }

    /** {@code shownStep} is the step a seek stands for, in milliseconds, so the TV can show it as a skip; 0 shows none. */
    static JSONObject apply(String action, long value, long shownStep) throws JSONException {
        return apply(action, value, shownStep, null);
    }

    /** The check and action both run on the player thread, so replacement cannot race a control. */
    static JSONObject apply(String action, long value, long shownStep, String expectedId) throws JSONException {
        Player p = current;
        if ("stop".equals(action) && expectedId != null && hasReservation(expectedId)) {
            clearReservation();
            return new JSONObject().put("active", false).put("reservationCancelled", true);
        }
        if (expectedId != null && (p == null || !expectedId.equals(instanceId)))
            return new JSONObject().put("ownershipLost", true);
        if (action != null && p != null) {
            switch (action) {
                case "pause": p.pause(); break;
                case "play": p.play(); break;
                case "stop": p.stop(); detach(p); p = null; break;
                case "seek": p.seekTo(Math.max(0, value)); if (shownStep != 0) p.showSkip(shownStep); break;
                case "skip": p.skipBy(value); break;
                default: throw new IllegalArgumentException("Unknown action");
            }
        }
        if (p == null) return new JSONObject().put("active", false);
        return new JSONObject().put("active", true).put("instanceId", instanceId).put("title", p.title() == null ? "" : p.title())
            .put("positionMs", Math.max(0, p.positionMs())).put("lengthMs", Math.max(0, p.lengthMs())).put("ready", p.ready()).put("playing", p.playing());
    }
}
