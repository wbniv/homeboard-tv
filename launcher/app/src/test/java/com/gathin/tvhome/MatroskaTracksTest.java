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
}
