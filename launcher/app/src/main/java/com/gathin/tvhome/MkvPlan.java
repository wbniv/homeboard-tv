package com.gathin.tvhome;

import android.content.Context;
import java.util.function.Predicate;

/**
 * What a Cast screen needs done to an MKV before it can play it: remux it, convert its Dolby audio to AAC, or refuse with a named reason
 * (docs/plans/2026-12-19-mkv-dolby-audio.md). Built from the Matroska track declarations ({@link MatroskaTracks}) and the phone's decoders,
 * never from Android's Matroska extractor, which hides AC-3, E-AC-3 and DTS tracks and every subtitle track.
 */
final class MkvPlan {
    enum Kind { REMUX, CONVERT, REFUSE }

    /** Why a file is refused, in the order the check names them: the first that applies is the one shown. */
    enum Reason { NONE, AUDIO_CODEC, SUBTITLES, AUDIO_TRACKS, VIDEO_CODEC, HDR, TRACKS, NO_DOLBY_DECODER }

    static final String AVC = "V_MPEG4/ISO/AVC", AAC = "A_AAC", AC3 = "A_AC3", EAC3 = "A_EAC3";

    final Kind kind;
    final Reason reason;
    /** The codec the reason names, as people know it ("DTS", "H.265", "Dolby Digital Plus"); empty when the reason names none. */
    final String codec;
    /** For {@link Reason#AUDIO_TRACKS}: how many audio tracks the file declares. */
    final int count;
    /** For {@link Kind#CONVERT}: the Dolby audio's MIME type, {@code audio/ac3} or {@code audio/eac3}. */
    final String audioMime;

    private MkvPlan(Kind kind, Reason reason, String codec, int count, String audioMime) {
        this.kind = kind; this.reason = reason; this.codec = codec == null ? "" : codec; this.count = count; this.audioMime = audioMime;
    }
    private static MkvPlan refuse(Reason reason, String codec, int count) { return new MkvPlan(Kind.REFUSE, reason, codec, count, null); }

    /** The plan for a file with these tracks on a phone whose decoders are {@code decoders} (MIME type to "has a decoder"). */
    static MkvPlan of(MatroskaTracks.Summary tracks, Predicate<String> decoders) {
        if (tracks == null || tracks.video == 0 || tracks.audio == 0) return refuse(Reason.TRACKS, "", 0);
        String audio = tracks.audioCodec == null ? "" : tracks.audioCodec;
        boolean aac = audio.startsWith(AAC), dolby = audio.equals(AC3) || audio.equals(EAC3);
        if (!aac && !dolby) return refuse(Reason.AUDIO_CODEC, name(audio), 0);
        if (tracks.subtitles > 0) return refuse(Reason.SUBTITLES, "", 0);
        if (tracks.audio > 1) return refuse(Reason.AUDIO_TRACKS, "", tracks.audio);
        if (!AVC.equals(tracks.videoCodec)) return refuse(Reason.VIDEO_CODEC, name(tracks.videoCodec), 0);
        if (tracks.hdr) return refuse(Reason.HDR, "", 0);
        if (tracks.video != 1 || tracks.other > 0 || tracks.encrypted) return refuse(Reason.TRACKS, "", 0);
        if (aac) return new MkvPlan(Kind.REMUX, Reason.NONE, "", 0, null);
        String mime = VideoCodecs.fromMatroska(audio);
        if (!decoders.test(mime)) return refuse(Reason.NO_DOLBY_DECODER, VideoCodecs.label(mime), 0);
        return new MkvPlan(Kind.CONVERT, Reason.NONE, "", 0, mime);
    }

    /** A codec's everyday name from its Matroska CodecID, or the CodecID itself for one this app does not name. */
    private static String name(String codecId) {
        if (codecId == null || codecId.isEmpty()) return "?";
        String mime = VideoCodecs.fromMatroska(codecId);
        return mime == null ? codecId : VideoCodecs.label(mime);
    }

    boolean refused() { return kind == Kind.REFUSE; }

    /** The folder list's words for the file, as a Cast screen would get it. */
    String label(Context context) {
        switch (kind) {
            case REMUX: return context.getString(R.string.hb_folder_can_prepare);
            case CONVERT: return context.getString(R.string.hb_folder_will_convert);
            default: return reason == Reason.NO_DOLBY_DECODER ? context.getString(R.string.hb_folder_no_dolby_decoder)
                : context.getString(R.string.hb_folder_cannot_prepare, why(context));
        }
    }

    /** The reason's own words: "DTS audio", "subtitles", "2 audio tracks", "H.265 video", "HDR video". */
    String why(Context context) {
        switch (reason) {
            case AUDIO_CODEC: return context.getString(R.string.hb_mkv_reason_audio, codec);
            case SUBTITLES: return context.getString(R.string.hb_mkv_reason_subtitles);
            case AUDIO_TRACKS: return context.getString(R.string.hb_mkv_reason_audio_tracks, count);
            case VIDEO_CODEC: return context.getString(R.string.hb_mkv_reason_video, codec);
            case HDR: return context.getString(R.string.hb_mkv_reason_hdr);
            case NO_DOLBY_DECODER: return context.getString(R.string.hb_stream_cannot_play_codec_audio, codec);
            default: return context.getString(R.string.hb_mkv_reason_tracks);
        }
    }

    /** What a Cast screen's row in the screen list says for a refused file, so the screen is not offered; null when the file can be prepared. */
    ScreenCodecs.Cannot cannot(Context context) {
        switch (reason) {
            case NONE: return null;
            case AUDIO_CODEC: case NO_DOLBY_DECODER: return new ScreenCodecs.Cannot(false, codec);
            case VIDEO_CODEC: return new ScreenCodecs.Cannot(true, codec);
            default: return new ScreenCodecs.Cannot(false, why(context), R.string.hb_folder_cannot_prepare);
        }
    }

    @Override public String toString() { return kind + (reason == Reason.NONE ? "" : " " + reason + (codec.isEmpty() ? "" : " " + codec) + (count > 0 ? " " + count : "")); }
}
