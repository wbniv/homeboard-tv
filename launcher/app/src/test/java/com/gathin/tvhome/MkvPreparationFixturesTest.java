package com.gathin.tvhome;

import android.content.Context;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.net.Uri;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.After;
import org.junit.Assume;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;
import static org.junit.Assert.*;

/**
 * Runs MkvPreparation against real Matroska files written by dev/mkv-fixtures.sh.
 *
 * The Matroska track check reads the real bytes. Robolectric has no media framework, so
 * {@link FakeExtractor} stands in for MediaExtractor with the tracks Android's Matroska
 * extractor exposes for each fixture (the manifest's "android" column: it skips AC-3,
 * E-AC-3, DTS and every subtitle track), and Robolectric's MediaMuxer shadow writes the raw
 * samples rather than an MP4. MP4 validity, moov placement and A/V sync of the real
 * MediaMuxer output are device checks; see docs/testing/2026-12-18-nest-mkv-conversion.md.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, shadows = MkvPreparationFixturesTest.FakeExtractor.class)
public class MkvPreparationFixturesTest {
    private static final String DIR = "mkv-fixtures/";
    private static final int VIDEO_SAMPLE = 700, AUDIO_SAMPLE = 300;
    private Context context;
    private final List<File> copies = new ArrayList<>();

    /** Interleaves one second of samples per selected track by timestamp, as the platform extractor does. */
    @Implements(MediaExtractor.class)
    public static class FakeExtractor {
        static final Map<String, List<MediaFormat>> SOURCES = new HashMap<>();
        private List<MediaFormat> tracks = new ArrayList<>();
        private final List<Integer> selected = new ArrayList<>();
        private int[] next;

        private static int count(MediaFormat f) { return f.getString(MediaFormat.KEY_MIME).startsWith("video/") ? 25 : 47; }
        private static long step(MediaFormat f) { return f.getString(MediaFormat.KEY_MIME).startsWith("video/") ? 40_000 : 21_333; }
        private static int size(MediaFormat f) { return f.getString(MediaFormat.KEY_MIME).startsWith("video/") ? VIDEO_SAMPLE : AUDIO_SAMPLE; }

        @Implementation protected void setDataSource(Context c, Uri uri, Map<String, String> headers) throws IOException {
            List<MediaFormat> found = SOURCES.get(uri.toString());
            if (found == null) throw new IOException("no fake tracks for " + uri);
            tracks = found; next = new int[found.size()];
        }
        @Implementation protected int getTrackCount() { return tracks.size(); }
        @Implementation protected MediaFormat getTrackFormat(int i) { return tracks.get(i); }
        @Implementation protected void selectTrack(int i) { if (!selected.contains(i)) selected.add(i); }
        @Implementation protected void unselectTrack(int i) { selected.remove(Integer.valueOf(i)); }
        @Implementation protected int getSampleTrackIndex() {
            int best = -1; long when = Long.MAX_VALUE;
            for (int i : selected) {
                if (next[i] >= count(tracks.get(i))) continue;
                long t = next[i] * step(tracks.get(i));
                if (t < when) { when = t; best = i; }
            }
            return best;
        }
        @Implementation protected long getSampleTime() { int i = getSampleTrackIndex(); return i < 0 ? -1 : next[i] * step(tracks.get(i)); }
        @Implementation protected int getSampleFlags() {
            int i = getSampleTrackIndex(); if (i < 0) return 0;
            return tracks.get(i).getString(MediaFormat.KEY_MIME).startsWith("video/") && next[i] % 12 != 0 ? 0 : MediaExtractor.SAMPLE_FLAG_SYNC;
        }
        @Implementation protected long getSampleSize() { int i = getSampleTrackIndex(); return i < 0 ? -1 : size(tracks.get(i)); }
        @Implementation protected int readSampleData(ByteBuffer buffer, int offset) {
            int i = getSampleTrackIndex(); if (i < 0) return -1;
            int n = size(tracks.get(i));
            buffer.position(offset); for (int b = 0; b < n; b++) buffer.put((byte) i); buffer.position(offset);
            return n;
        }
        @Implementation protected boolean advance() { int i = getSampleTrackIndex(); if (i < 0) return false; next[i]++; return getSampleTrackIndex() >= 0; }
        @Implementation protected void release() { }
    }

    private static final class Row {
        final String name, reason; final boolean eligible; final String[] declared, android;
        Row(String line) {
            String[] c = line.split("\t");
            name = c[0]; eligible = "eligible".equals(c[1]); declared = c[2].split(" "); android = c[3].split(" "); reason = c[4];
        }
        long bytes() { return Arrays.stream(android).mapToLong(m -> m.startsWith("video/") ? 25L * VIDEO_SAMPLE : 47L * AUDIO_SAMPLE).sum(); }
        @Override public String toString() { return name + " (" + reason + ")"; }
    }

    @Before public void setUp() { context = RuntimeEnvironment.getApplication(); FakeExtractor.SOURCES.clear(); }
    @After public void tearDown() { for (File f : copies) f.delete(); FakeExtractor.SOURCES.clear(); }

    private static List<Row> manifest() throws IOException {
        List<Row> rows = new ArrayList<>();
        try (InputStream in = MkvPreparationFixturesTest.class.getClassLoader().getResourceAsStream(DIR + "manifest.tsv")) {
            assertNotNull("run dev/mkv-fixtures.sh --tiny", in);
            String[] lines = new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\n");
            for (int i = 1; i < lines.length; i++) if (!lines[i].isBlank()) rows.add(new Row(lines[i]));
        }
        assertTrue("manifest lists the fixtures", rows.size() >= 8);
        return rows;
    }

    private File copy(String name) throws IOException {
        File out = File.createTempFile("fixture-", "-" + name);
        try (InputStream in = getClass().getClassLoader().getResourceAsStream(DIR + name)) {
            assertNotNull(name, in);
            Files.copy(in, out.toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
        copies.add(out);
        return out;
    }

    /** Registers what the platform extractor would report for this file. */
    private static Uri register(Row row, File file) {
        Uri uri = Uri.fromFile(file);
        List<MediaFormat> formats = new ArrayList<>();
        for (String mime : row.android) {
            MediaFormat format = new MediaFormat();
            format.setString(MediaFormat.KEY_MIME, mime);
            if (mime.startsWith("video/")) { format.setInteger(MediaFormat.KEY_WIDTH, 96); format.setInteger(MediaFormat.KEY_HEIGHT, 54); }
            formats.add(format);
        }
        FakeExtractor.SOURCES.put(uri.toString(), formats);
        return uri;
    }

    private File[] prepared() {
        File[] files = new File(context.getCacheDir(), "cast-preparation").listFiles();
        return files == null ? new File[0] : files;
    }

    @Test public void matroskaTrackCheckReadsEveryRealFixture() throws Exception {
        for (Row row : manifest()) {
            boolean declared;
            try (RandomAccessFile in = new RandomAccessFile(copy(row.name), "r")) { declared = MatroskaTracks.simpleAudioVideo(in.getChannel()); }
            assertEquals(row.toString(), row.declared.length == 2 && Arrays.asList(row.declared).containsAll(List.of("video", "audio")), declared);
        }
    }

    /** The Matroska check is what stops a silent loss: Android hides subtitle tracks entirely. */
    @Test public void subtitlesAreRefusedEvenThoughAndroidReportsTwoUsableTracks() throws Exception {
        for (Row row : manifest()) {
            if (!Arrays.asList(row.declared).contains("subtitle")) continue;
            assertEquals(row.toString(), List.of("video/avc", "audio/mp4a-latm"), Arrays.asList(row.android));
            assertFalse(row.toString(), MkvPreparation.eligible(context, register(row, copy(row.name))));
        }
    }

    @Test public void eligibleMatchesTheManifestForEveryFixture() throws Exception {
        for (Row row : manifest()) assertEquals(row.toString(), row.eligible, MkvPreparation.eligible(context, register(row, copy(row.name))));
    }

    @Test public void remuxRefusesIneligibleFixturesAndLeavesNoOutput() throws Exception {
        for (Row row : manifest()) {
            if (row.eligible) continue;
            File file = copy(row.name);
            try {
                MkvPreparation.remux(context, register(row, file), file.length(), () -> false);
                fail(row + " must be refused");
            } catch (IOException expected) {
                assertEquals(row.toString(), context.getString(R.string.hb_stream_prepare_tracks), expected.getMessage());
            }
            assertEquals(row + " left a partial file", 0, prepared().length);
        }
    }

    @Test public void remuxWritesEverySampleOfBothTracksForEligibleFixtures() throws Exception {
        for (Row row : manifest()) {
            if (!row.eligible) continue;
            File file = copy(row.name);
            File out = MkvPreparation.remux(context, register(row, file), file.length(), () -> false);
            try {
                assertEquals(new File(context.getCacheDir(), "cast-preparation"), out.getParentFile());
                assertTrue(out.getName().startsWith("video-") && out.getName().endsWith(".mp4"));
                assertEquals(row + ": the muxer shadow writes raw samples", row.bytes(), out.length());
            } finally { out.delete(); }
        }
    }

    /** The debug log's box list is what the device test reads for the moov position (row 2d), so it must name boxes in file order. */
    @Test public void boxesListsTopLevelBoxesInFileOrder() throws Exception {
        File mp4 = File.createTempFile("boxes", ".mp4");
        try (java.io.DataOutputStream out = new java.io.DataOutputStream(new java.io.FileOutputStream(mp4))) {
            out.writeInt(24); out.writeBytes("ftyp"); out.write(new byte[16]);
            out.writeInt(8); out.writeBytes("free");
            out.writeInt(1); out.writeBytes("mdat"); out.writeLong(16 + 100); out.write(new byte[100]);   // 64-bit size, as MPEG4Writer writes for a large file
            out.writeInt(16); out.writeBytes("moov"); out.write(new byte[8]);
        }
        try { assertEquals("ftyp@0 free@24 mdat@32 moov@148", MkvPreparation.boxes(mp4)); }
        finally { mp4.delete(); }
        File broken = File.createTempFile("boxes", ".mp4");
        try (java.io.DataOutputStream out = new java.io.DataOutputStream(new java.io.FileOutputStream(broken))) {
            out.writeInt(24); out.writeBytes("ftyp"); out.write(new byte[16]); out.writeInt(3); out.writeBytes("junk");
        }
        try { assertEquals("ftyp@0 junk@24 (bad size)", MkvPreparation.boxes(broken)); }
        finally { broken.delete(); }
    }

    @Test public void cancellationPartWayThroughDeletesTheOutput() throws Exception {
        Row row = manifest().stream().filter(r -> r.name.equals("h264_aac.mkv")).findFirst().orElseThrow();
        File file = copy(row.name);
        AtomicInteger polls = new AtomicInteger();
        try {
            MkvPreparation.remux(context, register(row, file), file.length(), () -> polls.incrementAndGet() > 20);
            fail("cancelled remux must not return a file");
        } catch (CancellationException expected) { }
        assertTrue("cancelled after writing samples", polls.get() > 20);
        assertEquals(0, prepared().length);
    }

    /**
     * A partly downloaded MKV, or one the platform extractor cannot open, must fail with the
     * localized message: StreamService shows the exception message to the user, and before the
     * fix it showed the parser's "Invalid element size", or "null" for an EOFException.
     */
    @Test public void unreadableFilesFailWithTheLocalizedMessage() throws Exception {
        Row row = manifest().stream().filter(r -> r.name.equals("h264_aac.mkv")).findFirst().orElseThrow();
        byte[] whole = Files.readAllBytes(copy(row.name).toPath());
        String expected = context.getString(R.string.hb_stream_prepare_failed);
        for (int cut : new int[] {3, whole.length / 2}) {
            File part = File.createTempFile("fixture-cut-" + cut + "-", ".mkv"); copies.add(part);
            Files.write(part.toPath(), Arrays.copyOf(whole, cut));
            try {
                MkvPreparation.remux(context, register(row, part), part.length(), () -> false);
                fail("a file cut at " + cut + " bytes must fail");
            } catch (IOException failure) { assertEquals("cut at " + cut + " bytes", expected, failure.getMessage()); }
            try {
                MkvPreparation.eligible(context, register(row, part));
                fail("a file cut at " + cut + " bytes must fail the check");
            } catch (IOException failure) { assertEquals("check of a file cut at " + cut + " bytes", expected, failure.getMessage()); }
        }
        File intact = copy(row.name); // the platform extractor refuses a file the Matroska check accepted
        try { MkvPreparation.eligible(context, Uri.fromFile(intact)); fail("extractor failure must surface"); }
        catch (IOException failure) { assertEquals(expected, failure.getMessage()); }
        assertEquals(0, prepared().length);
    }

    /** The 22-minute fixture is not committed: dev/mkv-fixtures.sh --long writes it. */
    @Test public void longFixtureWhenGenerated() throws Exception {
        File long22 = new File("../../artifacts/mkv-fixtures/long_h264_aac.mkv");
        Assume.assumeTrue("dev/mkv-fixtures.sh --long not run", long22.isFile());
        try (RandomAccessFile in = new RandomAccessFile(long22, "r")) { assertTrue(MatroskaTracks.simpleAudioVideo(in.getChannel())); }
        Row row = new Row("long_h264_aac.mkv\teligible\tvideo audio\tvideo/avc audio/mp4a-latm\t22 minutes");
        assertTrue(MkvPreparation.eligible(context, register(row, long22)));
    }
}
