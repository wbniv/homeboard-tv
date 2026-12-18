package com.gathin.tvhome;

import android.content.Context;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import java.io.EOFException;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * The video and audio codec of a chosen video, as Android MIME types ({@code video/hevc}, {@code audio/eac3}), so the stream page can say
 * which screens cannot decode it before anyone tries (docs/plans/2026-12-18-screens-that-cannot-play.md). MP4 is read from its sample
 * descriptions and MKV from its Matroska CodecIDs ({@link MatroskaTracks}), both from the file's own bytes: Robolectric has no media
 * framework, and Android's Matroska extractor hides AC-3 and E-AC-3 tracks. A codec that cannot be read is null, which means unknown.
 */
final class VideoCodecs {
    static final VideoCodecs UNKNOWN = new VideoCodecs(null, null);
    final String video, audio;
    VideoCodecs(String video, String audio) { this.video = video; this.audio = audio; }

    /** Reads the codecs of the video at this content URI; unknown when it cannot be read or is neither MP4 nor MKV. Not on the main thread. */
    static VideoCodecs read(Context context, Uri uri, String name) {
        try {
            ParcelFileDescriptor descriptor = context.getContentResolver().openFileDescriptor(uri, "r");
            if (descriptor == null) return UNKNOWN;
            try (FileInputStream input = new ParcelFileDescriptor.AutoCloseInputStream(descriptor)) { return read(input.getChannel(), name); }
        } catch (IOException | RuntimeException unreadable) { return UNKNOWN; }
    }

    /** By the name's extension: MKV through its tracks, MP4 and MOV through their boxes. Never throws. */
    static VideoCodecs read(FileChannel in, String name) {
        String lower = name == null ? "" : name.toLowerCase(Locale.ROOT);
        try {
            if (lower.endsWith(".mkv") || lower.endsWith(".webm")) {
                String[] ids = MatroskaTracks.codecIds(in);
                return new VideoCodecs(fromMatroska(ids[0]), fromMatroska(ids[1]));
            }
            if (lower.endsWith(".mp4") || lower.endsWith(".m4v") || lower.endsWith(".mov")) return mp4(in);
        } catch (IOException | RuntimeException unreadable) { /* unknown */ }
        return UNKNOWN;
    }

    // ---- MP4 ------------------------------------------------------------------------------------------------

    private static final int MAX_BOXES = 100_000;

    /** The first video and the first audio sample entry: moov / trak / mdia / minf / stbl / stsd. */
    static VideoCodecs mp4(FileChannel in) throws IOException {
        String[] found = new String[2];
        int[] boxes = {0};
        walk(in, 0, in.size(), found, boxes);
        return new VideoCodecs(found[0], found[1]);
    }

    private static void walk(FileChannel in, long start, long end, String[] found, int[] boxes) throws IOException {
        long at = start;
        while (at + 8 <= end && ++boxes[0] <= MAX_BOXES) {
            ByteBuffer head = read(in, at, 8);
            long size = head.getInt(0) & 0xFFFFFFFFL; String type = fourcc(head, 4); long body = at + 8;
            if (size == 1) { size = read(in, at + 8, 8).getLong(0); body = at + 16; }
            else if (size == 0) size = end - at;
            if (size < body - at || at + size > end) throw new IOException("Invalid MP4 box size");
            switch (type) {
                case "moov": case "trak": case "mdia": case "minf": case "stbl": walk(in, body, at + size, found, boxes); break;
                case "stsd": sampleEntry(in, body, at + size, found); break;
                default: break;
            }
            if (found[0] != null && found[1] != null) return;
            at += size;
        }
    }

    private static void sampleEntry(FileChannel in, long body, long end, String[] found) throws IOException {
        if (body + 16 > end) return;   // version and flags, entry count, then the first entry's size and type
        String mime = fromMp4(fourcc(read(in, body + 12, 4), 0));
        if (mime == null) return;
        int slot = mime.startsWith("video/") ? 0 : 1;
        if (found[slot] == null) found[slot] = mime;
    }

    private static ByteBuffer read(FileChannel in, long at, int length) throws IOException {
        ByteBuffer b = ByteBuffer.allocate(length);
        while (b.hasRemaining()) if (in.read(b, at + b.position()) < 0) throw new EOFException();
        return b;
    }
    private static String fourcc(ByteBuffer b, int at) { return new String(b.array(), at, 4, StandardCharsets.ISO_8859_1); }

    /** An MP4 sample entry's type as a MIME type; null for one this page does not name. {@code mp4a} is AAC, by far its usual content. */
    static String fromMp4(String fourcc) {
        switch (fourcc) {
            case "avc1": case "avc3": return "video/avc";
            case "hvc1": case "hev1": return "video/hevc";
            case "dvh1": case "dvhe": return "video/dolby-vision";
            case "vp08": return "video/x-vnd.on2.vp8";
            case "vp09": return "video/x-vnd.on2.vp9";
            case "av01": return "video/av01";
            case "mp4v": return "video/mp4v-es";
            case "mp4a": return "audio/mp4a-latm";
            case "ac-3": return "audio/ac3";
            case "ec-3": return "audio/eac3";
            case "ac-4": return "audio/ac4";
            case ".mp3": return "audio/mpeg";
            case "Opus": return "audio/opus";
            case "fLaC": return "audio/flac";
            case "dtsc": case "dtsh": case "dtsl": case "dtse": return "audio/vnd.dts";
            case "mlpa": return "audio/true-hd";
            default: return null;
        }
    }

    /** A Matroska CodecID as a MIME type; null for one this page does not name. */
    static String fromMatroska(String id) {
        if (id == null) return null;
        if (id.equals("V_MPEG4/ISO/AVC")) return "video/avc";
        if (id.equals("V_MPEGH/ISO/HEVC")) return "video/hevc";
        if (id.equals("V_VP8")) return "video/x-vnd.on2.vp8";
        if (id.equals("V_VP9")) return "video/x-vnd.on2.vp9";
        if (id.equals("V_AV1")) return "video/av01";
        if (id.startsWith("V_MPEG4/ISO/")) return "video/mp4v-es";
        if (id.startsWith("A_AAC")) return "audio/mp4a-latm";
        if (id.equals("A_AC3")) return "audio/ac3";
        if (id.equals("A_EAC3")) return "audio/eac3";
        if (id.equals("A_MPEG/L3")) return "audio/mpeg";
        if (id.equals("A_OPUS")) return "audio/opus";
        if (id.equals("A_VORBIS")) return "audio/vorbis";
        if (id.equals("A_FLAC")) return "audio/flac";
        if (id.startsWith("A_DTS")) return "audio/vnd.dts";
        if (id.equals("A_TRUEHD")) return "audio/true-hd";
        return null;
    }

    /** The codec's name as people know it, the same in every language: "H.265", "Dolby Digital Plus". */
    static String label(String mime) {
        if (mime == null) return "";
        switch (mime) {
            case "video/avc": return "H.264";
            case "video/hevc": return "H.265";
            case "video/dolby-vision": return "Dolby Vision";
            case "video/x-vnd.on2.vp8": return "VP8";
            case "video/x-vnd.on2.vp9": return "VP9";
            case "video/av01": return "AV1";
            case "video/mp4v-es": return "MPEG-4";
            case "audio/mp4a-latm": return "AAC";
            case "audio/ac3": return "Dolby Digital";
            case "audio/eac3": return "Dolby Digital Plus";
            case "audio/ac4": return "Dolby AC-4";
            case "audio/mpeg": return "MP3";
            case "audio/opus": return "Opus";
            case "audio/vorbis": return "Vorbis";
            case "audio/flac": return "FLAC";
            case "audio/vnd.dts": return "DTS";
            case "audio/true-hd": return "Dolby TrueHD";
            default: return mime;
        }
    }
}
