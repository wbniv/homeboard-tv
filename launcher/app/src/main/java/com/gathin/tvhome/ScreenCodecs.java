package com.gathin.tvhome;

import com.google.android.gms.cast.MediaError;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Whether a screen can decode a video's codecs, before anyone tries (docs/plans/2026-12-18-screens-that-cannot-play.md). Only a screen
 * that certainly cannot is marked; unknown is offered, as before.
 *
 * <p>Cast screens are looked up by their Cast model name ({@code CastDevice.getModelName()}) in a table built only from Google's
 * <a href="https://developers.google.com/cast/docs/media">Supported Media for Google Cast</a>, read 2026-12-18 (page last updated
 * 2024-09-18). The page lists video codecs per device; it lists no audio codecs for these devices, so audio is unknown for every Cast screen.
 * "Chromecast" is left out: Chromecast 1st, 2nd and 3rd gen (no H.265) and Chromecast with Google TV (4K) (H.265) all use that name.
 * "Chromecast HD" is Chromecast with Google TV (HD); the page has one list for Chromecast with Google TV.
 *
 * <p>Homeboard TVs are unknown: they play through libvlc, which decodes in software what the TV's hardware cannot, so the TV's
 * hardware decoders (MediaCodecList) do not say what it cannot play.
 */
final class ScreenCodecs {
    private ScreenCodecs() { }

    enum Verdict { CAN, CANNOT, UNKNOWN }

    /**
     * The video codecs the page lists for some device; a listed device lacking one of these cannot decode it. Dolby Vision is not among
     * them: the page lists it only under Chromecast Ultra, yet marks its profile 8 "compatible with HEVC decoder".
     */
    static final Set<String> NAMED = Set.of("video/avc", "video/hevc", "video/x-vnd.on2.vp8", "video/x-vnd.on2.vp9", "video/av01");

    /** Cast model name, lower case, to the video codecs the page lists for it. */
    static final Map<String, Set<String>> CAST = Map.of(
        // "Chromecast Ultra": H.264, VP8, HEVC / H.265, VP9, HDR (Dolby Vision, HDR10)
        "chromecast ultra", Set.of("video/avc", "video/x-vnd.on2.vp8", "video/hevc", "video/x-vnd.on2.vp9", "video/dolby-vision"),
        // "Chromecast with Google TV": H.264, HEVC / H.265, VP9
        "chromecast hd", Set.of("video/avc", "video/hevc", "video/x-vnd.on2.vp9"),
        // "Google Nest Hub": H.264, VP9
        "google nest hub", Set.of("video/avc", "video/x-vnd.on2.vp9"),
        // "Nest Hub Max": H.264, VP9
        "google nest hub max", Set.of("video/avc", "video/x-vnd.on2.vp9"),
        // "Google TV Streamer": H.264, HEVC / H.265, VP9, AV1
        "google tv streamer", Set.of("video/avc", "video/hevc", "video/x-vnd.on2.vp9", "video/av01"));

    /** Whether the Cast screen of this model can decode this video codec. */
    static Verdict castVideo(String model, String mime) {
        if (model == null || mime == null) return Verdict.UNKNOWN;
        Set<String> listed = CAST.get(model.trim().toLowerCase(Locale.ROOT));
        if (listed == null) return Verdict.UNKNOWN;
        if (listed.contains(mime)) return Verdict.CAN;
        return NAMED.contains(mime) ? Verdict.CANNOT : Verdict.UNKNOWN;
    }

    /** Why a screen cannot play the video: which codec, and whether it is the picture or the sound. Null when it can or nobody knows. */
    static final class Cannot {
        final boolean video; final String codec; private final int words;
        Cannot(boolean video, String codec) { this(video, codec, video ? R.string.hb_stream_cannot_play_codec_video : R.string.hb_stream_cannot_play_codec_audio); }
        /** Words of their own, such as "Cannot prepare: %1$s" for an MKV refused for its subtitles; {@code codec} fills them in. */
        Cannot(boolean video, String codec, int words) { this.video = video; this.codec = codec; this.words = words; }
        /** The row's words: "Can't play H.265 video". */
        int words() { return words; }
    }

    /** For a Cast screen of this model: what it certainly cannot play of this video, or null. */
    static Cannot cast(String model, VideoCodecs codecs) {
        if (codecs == null) return null;
        if (castVideo(model, codecs.video) == Verdict.CANNOT) return new Cannot(true, VideoCodecs.label(codecs.video));
        return null;   // the page names no audio codecs for these screens
    }

    /**
     * The words for a Cast screen that failed to play, from the receiver's {@code detailedErrorCode}
     * (<a href="https://developers.google.com/cast/docs/reference/web_receiver/cast.framework.messages.ErrorData">ErrorData</a>);
     * the general words when it gives none this page names.
     */
    static int failure(int detailedErrorCode) {
        switch (detailedErrorCode) {
            case MediaError.DetailedErrorCode.MEDIA_DECODE: return R.string.hb_stream_failed_decode;
            case MediaError.DetailedErrorCode.MEDIA_SRC_NOT_SUPPORTED: return R.string.hb_stream_failed_format;
            case MediaError.DetailedErrorCode.MEDIA_NETWORK: return R.string.hb_stream_failed_network;
            default: return R.string.hb_stream_cannot_play_video;
        }
    }
}
