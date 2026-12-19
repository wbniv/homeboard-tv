package com.gathin.tvhome;

import android.content.Context;
import android.net.Uri;
import android.os.Looper;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

/**
 * The conversion's housekeeping around Media3 Transformer, which needs a device's codecs and so is replaced here by a fake engine that
 * writes the output file the way Transformer does: progress, cancelling part-way, failure, and the thread every engine call is made on.
 * The real conversion is plan step 4, on the Pixel (docs/plans/2026-12-19-mkv-dolby-audio.md).
 */
@RunWith(RobolectricTestRunner.class) @Config(sdk = 34)
public class DolbyAudioPreparationTest {
    private Context context;
    private File source;

    @Before public void setUp() throws IOException {
        context = RuntimeEnvironment.getApplication();
        source = File.createTempFile("dolby-", ".mkv"); java.nio.file.Files.write(source.toPath(), new byte[4096]);
    }
    @After public void tearDown() { source.delete(); }

    private File[] prepared() {
        File[] files = new File(context.getCacheDir(), "cast-preparation").listFiles();
        return files == null ? new File[0] : files;
    }

    /** Writes part of the file and reports {@code percent}, then finishes only when {@code finish} is counted down. */
    private static final class FakeEngine implements DolbyAudioPreparation.Engine {
        final Looper looper; final int percent; final CountDownLatch finish; final Exception failure;
        final List<Thread> threads = new CopyOnWriteArrayList<>(); final AtomicBoolean cancelled = new AtomicBoolean();
        final CountDownLatch wrote = new CountDownLatch(1);
        DolbyAudioPreparation.Done done; File output;
        FakeEngine(Looper looper, int percent, CountDownLatch finish, Exception failure) { this.looper = looper; this.percent = percent; this.finish = finish; this.failure = failure; }
        @Override public void start(Uri from, File to, DolbyAudioPreparation.Done whenDone) {
            threads.add(Thread.currentThread()); output = to; done = whenDone;
            try (FileOutputStream out = new FileOutputStream(to)) { out.write(new byte[1000]); } catch (IOException e) { throw new RuntimeException(e); }
            wrote.countDown();
            new Thread(() -> {
                try { finish.await(); } catch (InterruptedException e) { return; }
                new android.os.Handler(looper).post(() -> { if (!cancelled.get()) done.finished(failure); });
            }).start();
        }
        @Override public int progress() { threads.add(Thread.currentThread()); return percent; }
        @Override public void cancel() { threads.add(Thread.currentThread()); cancelled.set(true); }
        @Override public String describe() { return "fake"; }
    }

    @Test public void aFinishedConversionIsKeptAndItsProgressReachesTheStreamPage() throws Exception {
        CountDownLatch finish = new CountDownLatch(1); FakeEngine[] engine = new FakeEngine[1];
        List<String> seen = new CopyOnWriteArrayList<>();
        File out = DolbyAudioPreparation.convert(context, Uri.fromFile(source), source.length(), () -> false, (converting, percent) -> {
            seen.add(converting + ":" + percent);
            if (percent == 37) finish.countDown();   // finishes once the 37 % has been passed on
        }, (c, looper) -> engine[0] = new FakeEngine(looper, 37, finish, null));
        try {
            assertEquals(new File(context.getCacheDir(), "cast-preparation"), out.getParentFile());
            assertEquals(1000, out.length());
            assertEquals(List.of("true:37", "true:100"), seen);
            Thread worker = engine[0].threads.get(0);
            assertEquals("dolby-audio", worker.getName());
            for (Thread t : engine[0].threads) assertSame("every engine call is made on its own looper's thread", worker, t);
        } finally { out.delete(); }
    }

    @Test public void cancellingPartWayStopsTheEngineAndDeletesTheOutput() throws Exception {
        CountDownLatch never = new CountDownLatch(1); FakeEngine[] engine = new FakeEngine[1];
        AtomicBoolean reported = new AtomicBoolean();
        try {
            DolbyAudioPreparation.convert(context, Uri.fromFile(source), source.length(), reported::get,
                (converting, percent) -> reported.set(true),   // the screen goes away once the conversion is under way
                (c, looper) -> engine[0] = new FakeEngine(looper, 12, never, null));
            fail("a cancelled conversion must not return a file");
        } catch (CancellationException expected) { }
        assertTrue("it had written part of the file", engine[0].wrote.getCount() == 0);
        assertTrue("Transformer is told to stop", engine[0].cancelled.get());
        assertFalse(engine[0].output.exists());
        assertEquals(0, prepared().length);
        never.countDown();
    }

    @Test public void aFailedConversionGivesTheLocalizedMessageAndLeavesNothing() throws Exception {
        CountDownLatch now = new CountDownLatch(0);
        try {
            DolbyAudioPreparation.convert(context, Uri.fromFile(source), source.length(), () -> false, (converting, percent) -> { },
                (c, looper) -> new FakeEngine(looper, -1, now, new IllegalStateException("decoder init failed")));
            fail("a failed conversion must throw");
        } catch (IOException failure) {
            assertEquals(context.getString(R.string.hb_stream_prepare_failed), failure.getMessage());
            assertEquals("decoder init failed", failure.getCause().getMessage());
        }
        assertEquals(0, prepared().length);
    }

    @Test public void noSpaceIsRefusedBeforeStarting() throws Exception {
        List<Boolean> started = new ArrayList<>();
        try {
            DolbyAudioPreparation.convert(context, Uri.fromFile(source), 0, () -> false, (converting, percent) -> { },
                (c, looper) -> { started.add(true); return null; });
            fail("an unknown size cannot be checked for space");
        } catch (IOException failure) { assertEquals(context.getString(R.string.hb_stream_prepare_space), failure.getMessage()); }
        assertTrue(started.isEmpty());
    }

    /** Transformer 1.4.1 asks the encoder for 128 kb/s; the plan's 192 kb/s replaces it, for audio only. */
    @Test public void theAudioEncoderIsAskedFor192Kbps() throws Exception {
        List<androidx.media3.common.Format> asked = new ArrayList<>();
        androidx.media3.transformer.Codec.EncoderFactory recording = new androidx.media3.transformer.Codec.EncoderFactory() {
            @Override public androidx.media3.transformer.Codec createForAudioEncoding(androidx.media3.common.Format format) { asked.add(format); return null; }
            @Override public androidx.media3.transformer.Codec createForVideoEncoding(androidx.media3.common.Format format) { asked.add(format); return null; }
        };
        DolbyAudioPreparation.Bitrate bitrate = new DolbyAudioPreparation.Bitrate(recording, DolbyAudioPreparation.AUDIO_BITRATE);
        bitrate.createForAudioEncoding(new androidx.media3.common.Format.Builder().setSampleMimeType("audio/mp4a-latm").setAverageBitrate(131072).build());
        bitrate.createForVideoEncoding(new androidx.media3.common.Format.Builder().setSampleMimeType("video/avc").setAverageBitrate(5_000_000).build());
        assertEquals(192_000, asked.get(0).averageBitrate);
        assertEquals("video is left alone", 5_000_000, asked.get(1).averageBitrate);
    }
}
