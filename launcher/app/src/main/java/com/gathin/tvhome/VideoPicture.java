package com.gathin.tvhome;

import android.content.Context;

/**
 * Picture size presets for the player's More panel, in the order ◀ ▶ steps through them
 * (docs/plans/2026-12-11-video-vlc-parity-extras.md, "Picture size"). {@link VideoEngine} maps each to libvlc's own
 * scale type, so the rest of the app never sees libvlc types. FIT is normal: the whole picture, nothing cropped.
 */
enum VideoPicture {
    FIT(R.string.hb_video_picture_fit, null),
    FILL(R.string.hb_video_picture_fill, null),
    STRETCH(R.string.hb_video_picture_stretch, null),
    RATIO_16_9(0, "16:9"),
    RATIO_4_3(0, "4:3"),
    RATIO_235_1(0, "2.35:1"),
    ORIGINAL(R.string.hb_video_picture_original, null);

    private final int label;
    private final String ratio;

    VideoPicture(int label, String ratio) { this.label = label; this.ratio = ratio; }

    /** What the panel and the badge show. Ratios read the same in every language. */
    String label(Context context) { return ratio != null ? ratio : context.getString(label); }

    /** The stored name back to a preset; anything unknown is FIT. */
    static VideoPicture parse(String name) {
        if (name != null) for (VideoPicture p : values()) if (p.name().equals(name)) return p;
        return FIT;
    }
}
