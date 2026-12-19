package com.gathin.tvhome;

import java.io.EOFException;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;

/** Reads the Matroska Tracks declarations independently of platform codec support. */
final class MatroskaTracks {
    private static final long SEGMENT = 0x18538067L, TRACKS = 0x1654ae6bL, ENTRY = 0xaeL, TYPE = 0x83L, CODEC = 0x86L,
        VIDEO = 0xe0L, COLOUR = 0x55b0L, TRANSFER = 0x55baL, MASTERING = 0x55d0L, ENCODINGS = 0x6d80L, ENCODING = 0x6240L, ENCRYPTION = 0x5035L;
    private MatroskaTracks() { }
    private static final class Element { long id, start, end; }
    private static long variable(FileChannel in, boolean id) throws IOException {
        ByteBuffer one = ByteBuffer.allocate(1);
        if (in.read(one) != 1) throw new EOFException();
        int first = one.array()[0] & 255, mask = 128, n = 1;
        while (mask != 0 && (first & mask) == 0) { mask >>= 1; n++; }
        if (mask == 0 || n > (id ? 4 : 8)) throw new IOException("Invalid EBML value");
        long value = id ? first : first & (mask - 1);
        for (int i = 1; i < n; i++) { one.clear(); if (in.read(one) != 1) throw new EOFException(); value = (value << 8) | (one.array()[0] & 255); }
        if (!id && value == ((1L << (7 * n)) - 1)) return -1;
        return value;
    }
    private static Element element(FileChannel in, long limit, boolean allowUnknown) throws IOException {
        Element e = new Element(); e.id = variable(in, true); long size = variable(in, false); e.start = in.position();
        if (size < 0 && !allowUnknown) throw new IOException("Unknown element size");
        if (size >= 0 && (size > limit - e.start)) throw new IOException("Invalid element size");
        e.end = size < 0 ? limit : e.start + size; return e;
    }
    /** Accept only exactly one declared video and one declared audio; reject all other track types. */
    static boolean simpleAudioVideo(FileChannel in) throws IOException {
        Summary tracks = read(in);
        return tracks != null && tracks.video == 1 && tracks.audio == 1 && tracks.subtitles == 0 && tracks.other == 0;
    }

    /** What a file's Tracks element declares: how many tracks of each type, the first video and audio CodecIDs, and whether the video is HDR. */
    static final class Summary {
        int video, audio, subtitles, other;
        /** The CodecID of the first video and of the first audio track, such as "V_MPEG4/ISO/AVC" and "A_EAC3"; null where there is none. */
        String videoCodec, audioCodec;
        /** The first video track declares a PQ or HLG transfer, or HDR mastering metadata. */
        boolean hdr;
        /** A track declares encrypted content. */
        boolean encrypted;
    }

    /** The Tracks element, with the channel at its first child; null when the file has none. */
    private static Element tracksElement(FileChannel in) throws IOException {
        in.position(0); long length = in.size(); Element segment = null; int elements = 0;
        while (in.position() < length && ++elements <= 100_000) {
            Element e = element(in, length, true);
            if (e.id == SEGMENT) { segment = e; break; }
            if (e.end <= e.start) throw new IOException("Empty element"); in.position(e.end);
        }
        if (segment == null) return null;
        while (in.position() < segment.end && ++elements <= 100_000) {
            Element e = element(in, segment.end, false);
            if (e.id == TRACKS) return e;
            if (e.end <= e.start) throw new IOException("Empty element"); in.position(e.end);
        }
        return null;
    }

    /** The CodecID of the first video track and of the first audio track, such as "V_MPEGH/ISO/HEVC" and "A_EAC3"; null where there is none. */
    static String[] codecIds(FileChannel in) throws IOException {
        Summary tracks = read(in);
        return tracks == null ? new String[2] : new String[] {tracks.videoCodec, tracks.audioCodec};
    }

    /** Every TrackEntry in the Tracks element; null when the file has no Tracks element. Throws on a malformed one. */
    static Summary read(FileChannel in) throws IOException {
        Element tracks = tracksElement(in);
        if (tracks == null) return null;
        Summary found = new Summary(); int entries = 0;
        while (in.position() < tracks.end && entries < 1000) {
            Element e = element(in, tracks.end, false);
            if (e.id == ENTRY) { entries++; entry(in, e.end, found); }
            in.position(e.end);
        }
        return found;
    }

    private static void entry(FileChannel in, long end, Summary found) throws IOException {
        int type = -1, types = 0, elements = 0; String codec = null; boolean hdr = false, encrypted = false;
        while (in.position() < end && ++elements <= 1000) {
            Element field = element(in, end, false); long size = field.end - field.start;
            if (field.id == TYPE) { types++; type = size == 1 ? (int) unsigned(in, size) : -1; }
            else if (field.id == CODEC && size > 0 && size <= 64) {
                ByteBuffer b = ByteBuffer.allocate((int) size); while (b.hasRemaining()) if (in.read(b) < 0) throw new EOFException();
                codec = new String(b.array(), java.nio.charset.StandardCharsets.US_ASCII).replace("\0", "");
            }
            else if (field.id == VIDEO) hdr = hdr(in, field.end);
            else if (field.id == ENCODINGS) encrypted = encrypted(in, field.end, 0);
            in.position(field.end);
        }
        if (types != 1) type = -1;
        if (type == 1) { if (found.video++ == 0) { found.videoCodec = codec; found.hdr = hdr; } }
        else if (type == 2) { if (found.audio++ == 0) found.audioCodec = codec; }
        else if (type == 0x11) found.subtitles++;
        else found.other++;
        found.encrypted |= encrypted;
    }

    /** Video / Colour: TransferCharacteristics 16 (PQ, HDR10) or 18 (HLG), or MasteringMetadata. */
    private static boolean hdr(FileChannel in, long end) throws IOException {
        int elements = 0;
        while (in.position() < end && ++elements <= 1000) {
            Element field = element(in, end, false);
            if (field.id == COLOUR) {
                int inner = 0;
                while (in.position() < field.end && ++inner <= 1000) {
                    Element colour = element(in, field.end, false); long size = colour.end - colour.start;
                    if (colour.id == MASTERING) return true;
                    if (colour.id == TRANSFER && size >= 1 && size <= 8) { long transfer = unsigned(in, size); if (transfer == 16 || transfer == 18) return true; }
                    in.position(colour.end);
                }
            }
            in.position(field.end);
        }
        return false;
    }

    /** ContentEncodings / ContentEncoding / ContentEncryption, at any depth up to three. */
    private static boolean encrypted(FileChannel in, long end, int depth) throws IOException {
        int elements = 0;
        while (in.position() < end && ++elements <= 1000) {
            Element field = element(in, end, false);
            if (field.id == ENCRYPTION) return true;
            if (field.id == ENCODING && depth < 3 && encrypted(in, field.end, depth + 1)) return true;
            in.position(field.end);
        }
        return false;
    }

    private static long unsigned(FileChannel in, long size) throws IOException {
        ByteBuffer b = ByteBuffer.allocate((int) size); while (b.hasRemaining()) if (in.read(b) < 0) throw new EOFException();
        long value = 0; for (byte x : b.array()) value = (value << 8) | (x & 255);
        return value;
    }
}
