package com.gathin.tvhome;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The sound each screen was last heard with for our video: the video's own volume (not the device's) and whether it was muted. A Cast
 * receiver starts every video at full volume, so without this a screen that was turned down plays the next video at 100 %
 * (docs/plans/2026-12-19-stream-volume-checks.md). Kept across streams and app restarts, keyed by the screen's stream id; a TV that plays
 * through Homeboard one time and through Cast another is one screen with one sound ({@link #same}).
 */
final class ScreenSound {
    static final class Level {
        final int level; final boolean muted;
        Level(int level, boolean muted) {
            if (level < 0 || level > 100) throw new IllegalArgumentException("Invalid volume");
            this.level = level; this.muted = muted;
        }
    }
    interface Store { String read(String id); void write(String id, String value); }

    private final Store store;
    ScreenSound(Store store) { if (store == null) throw new IllegalArgumentException("Missing store"); this.store = store; }

    static ScreenSound inMemory() {
        Map<String, String> values = new ConcurrentHashMap<>();
        return new ScreenSound(new Store() {
            @Override public String read(String id) { return values.get(id); }
            @Override public void write(String id, String value) { values.put(id, value); }
        });
    }
    static ScreenSound of(Context context) {
        SharedPreferences saved = context.getApplicationContext().getSharedPreferences("screen_sound", Context.MODE_PRIVATE);
        return new ScreenSound(new Store() {
            @Override public String read(String id) { return saved.getString(id, null); }
            @Override public void write(String id, String value) { saved.edit().putString(id, value).apply(); }
        });
    }

    /** The sound the screen was last left at, or null when it never changed. */
    Level get(String id) {
        if (id == null) return null;
        String value = store.read(one(id));
        if (value == null) return null;
        String[] parts = value.split(" ");
        try { return new Level(Integer.parseInt(parts[0]), parts.length > 1 && "muted".equals(parts[1])); }
        catch (IllegalArgumentException unreadable) { return null; }
    }
    void put(String id, Level sound) { if (id != null && sound != null) store.write(one(id), sound.level + (sound.muted ? " muted" : "")); }

    /**
     * The Cast screen and the Homeboard TV are the same device, seen while the TV was connected. From now on both ids have the TV's sound;
     * if it has none yet, it takes the Cast screen's. A Cast screen that turns out to be another TV (it was reset) moves with its sound.
     */
    void same(String cast, String homeboard) {
        if (homeboard.equals(store.read(SAME + cast))) return;
        Level was = get(cast);
        store.write(SAME + cast, homeboard);
        if (was != null && get(homeboard) == null) put(homeboard, was);
    }
    private static final String SAME = "same ";
    private String one(String id) { String same = store.read(SAME + id); return same == null ? id : same; }
}
