package com.gathin.tvhome;

import org.junit.Test;
import java.io.RandomAccessFile;
import java.nio.file.Files;
import java.nio.file.Path;
import static org.junit.Assert.*;

public class MatroskaTracksTest {
    private boolean inspect(byte[] bytes) throws Exception {
        Path file = Files.createTempFile("matroska-tracks-", ".mkv");
        try {
            Files.write(file, bytes);
            try (RandomAccessFile in = new RandomAccessFile(file.toFile(), "r")) {
                return MatroskaTracks.simpleAudioVideo(in.getChannel());
            }
        } finally { Files.deleteIfExists(file); }
    }
    private static byte[] file(int... types) {
        byte[] bytes = new byte[10 + 5 * types.length]; int p = 0;
        for (int b : new int[]{0x18,0x53,0x80,0x67,0xff,0x16,0x54,0xae,0x6b,0x80 + 5 * types.length}) bytes[p++] = (byte)b;
        for (int type : types) for (int b : new int[]{0xae,0x83,0x83,0x81,type}) bytes[p++] = (byte)b;
        return bytes;
    }
    @Test public void acceptsExactlyOneAudioAndOneVideo() throws Exception {
        assertTrue(inspect(file(1, 2))); assertTrue(inspect(file(2, 1)));
        assertFalse(inspect(file(1))); assertFalse(inspect(file(1, 2, 2)));
    }
    @Test public void rejectsSubtitleEvenIfAPlatformExtractorWouldOmitIt() throws Exception {
        assertFalse(inspect(file(1, 2, 17)));
    }
    @Test public void malformedLengthFailsClosed() throws Exception {
        byte[] broken = file(1, 2); broken[9] = (byte) 0xff;
        try { inspect(broken); fail("invalid tracks size must be rejected"); }
        catch (java.io.IOException expected) { }
    }

    /** One EBML element: its ID's bytes, a one-byte size, then the payload. */
    private static byte[] el(int[] id, byte[]... children) {
        java.io.ByteArrayOutputStream body = new java.io.ByteArrayOutputStream();
        for (byte[] c : children) body.writeBytes(c);
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        for (int b : id) out.write(b);
        out.write(0x80 | body.size()); out.writeBytes(body.toByteArray());
        return out.toByteArray();
    }
    private static byte[] u(int value) { return new byte[] {(byte) value}; }
    private static byte[] ascii(String text) { return text.getBytes(java.nio.charset.StandardCharsets.US_ASCII); }
    private static final int[] SEGMENT = {0x18, 0x53, 0x80, 0x67}, TRACKS = {0x16, 0x54, 0xae, 0x6b}, ENTRY = {0xae}, TYPE = {0x83}, CODEC = {0x86},
        VIDEO = {0xe0}, COLOUR = {0x55, 0xb0}, TRANSFER = {0x55, 0xba};
    private static MatroskaTracks.Summary summary(byte[]... entries) throws Exception {
        Path file = Files.createTempFile("matroska-summary-", ".mkv");
        try {
            Files.write(file, el(SEGMENT, el(TRACKS, entries)));
            try (RandomAccessFile in = new RandomAccessFile(file.toFile(), "r")) { return MatroskaTracks.read(in.getChannel()); }
        } finally { Files.deleteIfExists(file); }
    }
    @Test public void summaryCountsTracksAndReadsTheFirstCodecs() throws Exception {
        MatroskaTracks.Summary s = summary(el(ENTRY, el(TYPE, u(1)), el(CODEC, ascii("V_MPEG4/ISO/AVC"))), el(ENTRY, el(TYPE, u(2)), el(CODEC, ascii("A_EAC3"))),
            el(ENTRY, el(TYPE, u(2)), el(CODEC, ascii("A_AAC"))), el(ENTRY, el(TYPE, u(0x11)), el(CODEC, ascii("S_TEXT/UTF8"))));
        assertEquals(1, s.video); assertEquals(2, s.audio); assertEquals(1, s.subtitles); assertEquals(0, s.other);
        assertEquals("V_MPEG4/ISO/AVC", s.videoCodec); assertEquals("the first audio track", "A_EAC3", s.audioCodec); assertFalse(s.hdr);
    }
    @Test public void pqAndHlgTransfersAreHdr() throws Exception {
        for (int transfer : new int[] {16, 18}) {
            MatroskaTracks.Summary s = summary(el(ENTRY, el(TYPE, u(1)), el(CODEC, ascii("V_MPEG4/ISO/AVC")), el(VIDEO, el(COLOUR, el(TRANSFER, u(transfer))))),
                el(ENTRY, el(TYPE, u(2)), el(CODEC, ascii("A_AAC"))));
            assertTrue("transfer " + transfer, s.hdr);
            assertEquals(MkvPlan.Reason.HDR, MkvPlan.of(s, mime -> true).reason);
        }
        MatroskaTracks.Summary sdr = summary(el(ENTRY, el(TYPE, u(1)), el(CODEC, ascii("V_MPEG4/ISO/AVC")), el(VIDEO, el(COLOUR, el(TRANSFER, u(1))))));
        assertFalse("BT.709", sdr.hdr);
    }
}
