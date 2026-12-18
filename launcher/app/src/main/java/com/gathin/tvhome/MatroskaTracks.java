package com.gathin.tvhome;

import java.io.EOFException;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;

/** Reads the Matroska Tracks declarations independently of platform codec support. */
final class MatroskaTracks {
    private static final long SEGMENT = 0x18538067L, TRACKS = 0x1654ae6bL, ENTRY = 0xaeL, TYPE = 0x83L, CODEC = 0x86L;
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
        Element tracks = tracksElement(in);
        return tracks != null && tracks(in, tracks.end);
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
        String[] found = new String[2];
        Element tracks = tracksElement(in);
        if (tracks == null) return found;
        int entries = 0;
        while (in.position() < tracks.end && entries < 1000) {
            Element e = element(in, tracks.end, false);
            if (e.id == ENTRY) {
                entries++; int type = -1; String codec = null; int elements = 0;
                while (in.position() < e.end && ++elements <= 1000) {
                    Element field = element(in, e.end, false); long size = field.end - field.start;
                    if (field.id == TYPE && size == 1) { ByteBuffer b = ByteBuffer.allocate(1); if (in.read(b) != 1) throw new EOFException(); type = b.array()[0] & 255; }
                    else if (field.id == CODEC && size > 0 && size <= 64) {
                        ByteBuffer b = ByteBuffer.allocate((int) size); while (b.hasRemaining()) if (in.read(b) < 0) throw new EOFException();
                        codec = new String(b.array(), java.nio.charset.StandardCharsets.US_ASCII).replace("\0", "");
                    }
                    in.position(field.end);
                }
                if (type == 1 && found[0] == null) found[0] = codec; else if (type == 2 && found[1] == null) found[1] = codec;
            }
            in.position(e.end);
        }
        return found;
    }
    private static boolean tracks(FileChannel in, long end) throws IOException {
        int video = 0, audio = 0, entries = 0;
        while (in.position() < end && entries < 1000) {
            Element e = element(in, end, false);
            if (e.id == ENTRY) {
                entries++; int type = trackType(in, e.end);
                if (type == 1) video++; else if (type == 2) audio++; else return false;
            }
            in.position(e.end);
        }
        return in.position() == end && entries == 2 && video == 1 && audio == 1;
    }
    private static int trackType(FileChannel in, long end) throws IOException {
        int type = -1, elements = 0;
        while (in.position() < end && ++elements <= 1000) {
            Element e = element(in, end, false);
            if (e.id == TYPE) {
                long size = e.end - e.start; if (type != -1 || size != 1) return -1;
                ByteBuffer b = ByteBuffer.allocate(1); if (in.read(b) != 1) throw new EOFException(); type = b.array()[0] & 255;
            }
            in.position(e.end);
        }
        return type;
    }
}
