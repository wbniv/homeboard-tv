package com.gathin.tvhome;

import android.content.Context;
import android.media.MediaCodec;
import android.net.Uri;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.SystemClock;
import android.util.Log;
import androidx.media3.common.Format;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.Metadata;
import androidx.media3.muxer.Muxer;
import androidx.media3.transformer.Codec;
import androidx.media3.transformer.Composition;
import androidx.media3.transformer.DefaultEncoderFactory;
import androidx.media3.transformer.DefaultMuxer;
import androidx.media3.transformer.EditedMediaItem;
import androidx.media3.transformer.Effects;
import androidx.media3.transformer.ExportException;
import androidx.media3.transformer.ExportResult;
import androidx.media3.transformer.ProgressHolder;
import androidx.media3.transformer.Transformer;
import com.google.common.collect.ImmutableList;
import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;

/**
 * An MKV with H.264 video and Dolby audio (AC-3 or E-AC-3) as an MP4 a Cast screen plays with sound: the video copied as it is, the audio
 * decoded by the phone's own Dolby decoder, mixed to stereo ({@link StereoDownmix}) and encoded as AAC-LC at 192 kb/s by the platform's
 * encoder, all through Media3 Transformer (docs/plans/2026-12-19-mkv-dolby-audio.md). The whole file is made before any screen reads it, as a
 * remux is. Cancelling stops Transformer and deletes what it wrote.
 */
@androidx.annotation.OptIn(markerClass = androidx.media3.common.util.UnstableApi.class)
final class DolbyAudioPreparation {
    private static final String TAG = "HB_MKV";
    static final int AUDIO_BITRATE = 192_000;
    /** How often the waiting thread looks at progress, cancellation and free space. */
    private static final long LOOK_MS = 500;
    private DolbyAudioPreparation() { }

    /** One conversion. Every call is made on the thread of the looper it was created with, as Transformer requires. */
    interface Engine {
        /** Starts writing {@code output}; calls {@code done} exactly once, with null on success, unless cancelled first. */
        void start(Uri source, File output, Done done);
        /** 0 to 100, or -1 while unknown. */
        int progress();
        void cancel();
        /** What the debug log adds about the result, such as the encoder used and each track's first and last timestamp. */
        String describe();
    }
    interface Done { void finished(Exception failure); }
    interface EngineFactory { Engine create(Context context, android.os.Looper looper); }

    static File convert(Context context, Uri uri, long sourceSize, BooleanSupplier cancelled, StreamSource.Progress progress) throws IOException {
        return convert(context, uri, sourceSize, cancelled, progress, TransformerEngine::new);
    }

    static File convert(Context context, Uri uri, long sourceSize, BooleanSupplier cancelled, StreamSource.Progress progress, EngineFactory engines) throws IOException {
        File dir = MkvPreparation.folder(context, sourceSize);
        File output = File.createTempFile("video-", ".mp4", dir);
        long began = SystemClock.elapsedRealtime(), freeBefore = dir.getUsableSpace();
        HandlerThread thread = new HandlerThread("dolby-audio"); thread.start();
        Handler handler = new Handler(thread.getLooper());
        AtomicReference<Engine> engine = new AtomicReference<>();
        AtomicReference<Exception> failure = new AtomicReference<>();
        CountDownLatch finished = new CountDownLatch(1);
        boolean completed = false;
        try {
            handler.post(() -> {
                try {
                    Engine made = engines.create(context, thread.getLooper()); engine.set(made);
                    made.start(uri, output, problem -> { failure.set(problem); finished.countDown(); });
                } catch (RuntimeException startFailed) { failure.set(startFailed); finished.countDown(); }
            });
            int reported = -1;
            while (!finished.await(LOOK_MS, TimeUnit.MILLISECONDS)) {
                if (cancelled.getAsBoolean()) throw new CancellationException();
                if (MkvPreparation.low(dir)) throw new IOException(context.getString(R.string.hb_stream_prepare_space));
                int percent = onLooper(handler, () -> engine.get() == null ? -1 : engine.get().progress());
                if (percent >= 0 && percent != reported) { reported = Math.min(99, percent); progress.update(true, reported); }
            }
            if (failure.get() != null) throw new IOException(context.getString(R.string.hb_stream_prepare_failed), failure.get());
            if (output.length() <= 0) throw new IOException(context.getString(R.string.hb_stream_prepare_failed));
            progress.update(true, 100);
            completed = true;
            if (MkvPreparation.debuggable(context)) {
                String about = onLooper(handler, () -> engine.get() == null ? "" : engine.get().describe());
                Log.i(TAG, "prepared convert ms=" + (SystemClock.elapsedRealtime() - began) + " in=" + sourceSize + " out=" + output.length()
                    + " freeBefore=" + freeBefore + " freeAfter=" + dir.getUsableSpace() + " boxes=" + MkvPreparation.boxes(output) + " " + about);
            }
            return output;
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new CancellationException();
        } catch (RuntimeException failed) {
            if (failed instanceof CancellationException) throw failed;
            throw new IOException(context.getString(R.string.hb_stream_prepare_failed), failed);
        } finally {
            if (!completed) {
                // Cancel on the engine's thread and wait for it, so that nothing writes the file after it is deleted.
                if (finished.getCount() > 0) onLooper(handler, () -> { if (engine.get() != null) engine.get().cancel(); return 0; });
                output.delete();
            }
            thread.quitSafely();
        }
    }

    /** Runs {@code call} on the engine's thread and waits for its answer. */
    private static <T> T onLooper(Handler handler, java.util.function.Supplier<T> call) {
        AtomicReference<T> answer = new AtomicReference<>(); AtomicReference<RuntimeException> thrown = new AtomicReference<>();
        CountDownLatch done = new CountDownLatch(1);
        if (!handler.post(() -> { try { answer.set(call.get()); } catch (RuntimeException e) { thrown.set(e); } finally { done.countDown(); } })) return null;
        boolean interrupted = false;
        while (true) {
            try { done.await(); break; } catch (InterruptedException e) { interrupted = true; }
        }
        if (interrupted) Thread.currentThread().interrupt();
        if (thrown.get() != null) throw thrown.get();
        return answer.get();
    }

    /** The real conversion, through Media3 Transformer 1.4.1. */
    static final class TransformerEngine implements Engine {
        private final Transformer transformer;
        private final ProgressHolder holder = new ProgressHolder();
        private final Timestamps timestamps = new Timestamps();
        private ExportResult result;

        TransformerEngine(Context context, android.os.Looper looper) {
            Codec.EncoderFactory encoders = new Bitrate(new DefaultEncoderFactory.Builder(context).build(), AUDIO_BITRATE);
            Muxer.Factory muxers = new Recording(new DefaultMuxer.Factory(), timestamps);
            transformer = new Transformer.Builder(context).setLooper(looper).setAudioMimeType(MimeTypes.AUDIO_AAC)
                .setEncoderFactory(encoders).setMuxerFactory(muxers).build();
        }

        @Override public void start(Uri source, File output, Done done) {
            transformer.addListener(new Transformer.Listener() {
                @Override public void onCompleted(Composition composition, ExportResult exportResult) { result = exportResult; done.finished(null); }
                @Override public void onError(Composition composition, ExportResult exportResult, ExportException exportException) { result = exportResult; done.finished(exportException); }
            });
            EditedMediaItem item = new EditedMediaItem.Builder(MediaItem.fromUri(source))
                .setEffects(new Effects(ImmutableList.of(StereoDownmix.processor()), ImmutableList.of())).build();
            transformer.start(item, output.getAbsolutePath());
        }

        @Override public int progress() { return transformer.getProgress(holder) == Transformer.PROGRESS_STATE_AVAILABLE ? holder.progress : -1; }
        @Override public void cancel() { transformer.cancel(); }
        @Override public String describe() {
            String codecs = result == null ? "" : "audioEncoder=" + result.audioEncoderName
                + " channels=" + result.channelCount + " rate=" + result.sampleRate + " audioBitrate=" + result.averageAudioBitrate
                + " videoEncoder=" + result.videoEncoderName + " durationMs=" + result.durationMs + " ";
            return codecs + timestamps;
        }
    }

    /** Asks the audio encoder for {@link #AUDIO_BITRATE}: Transformer 1.4.1 asks for 128 kb/s and has no setting for it. */
    static final class Bitrate implements Codec.EncoderFactory {
        private final Codec.EncoderFactory delegate; private final int bitrate;
        Bitrate(Codec.EncoderFactory delegate, int bitrate) { this.delegate = delegate; this.bitrate = bitrate; }
        @Override public Codec createForAudioEncoding(Format format) throws ExportException { return delegate.createForAudioEncoding(format.buildUpon().setAverageBitrate(bitrate).build()); }
        @Override public Codec createForVideoEncoding(Format format) throws ExportException { return delegate.createForVideoEncoding(format); }
        @Override public boolean audioNeedsEncoding() { return delegate.audioNeedsEncoding(); }
        @Override public boolean videoNeedsEncoding() { return delegate.videoNeedsEncoding(); }
    }

    /** Each track's sample count and first and last timestamps, for the debug log the device test reads (as {@code remux} logs them). */
    static final class Timestamps {
        private final long[] first = {-1, -1}, last = {-1, -1}, samples = {0, 0};
        synchronized void sample(int kind, long us) {
            if (first[kind] < 0) first[kind] = us; last[kind] = Math.max(last[kind], us); samples[kind]++;
        }
        @Override public synchronized String toString() {
            return "video=" + samples[0] + "@" + first[0] + ".." + last[0] + " audio=" + samples[1] + "@" + first[1] + ".." + last[1];
        }
    }

    /** A muxer that tells {@link Timestamps} about every sample it writes. */
    static final class Recording implements Muxer.Factory {
        private final Muxer.Factory delegate; private final Timestamps timestamps;
        Recording(Muxer.Factory delegate, Timestamps timestamps) { this.delegate = delegate; this.timestamps = timestamps; }
        @Override public Muxer create(String path) throws Muxer.MuxerException {
            Muxer muxer = delegate.create(path);
            return new Muxer() {
                private final java.util.Map<TrackToken, Integer> kinds = new java.util.HashMap<>();
                @Override public TrackToken addTrack(Format format) throws MuxerException {
                    TrackToken token = muxer.addTrack(format); kinds.put(token, MimeTypes.isVideo(format.sampleMimeType) ? 0 : 1); return token;
                }
                @Override public void writeSampleData(TrackToken token, ByteBuffer data, MediaCodec.BufferInfo info) throws MuxerException {
                    Integer kind = kinds.get(token); if (kind != null) timestamps.sample(kind, info.presentationTimeUs);
                    muxer.writeSampleData(token, data, info);
                }
                @Override public void addMetadataEntry(Metadata.Entry entry) { muxer.addMetadataEntry(entry); }
                @Override public void close() throws MuxerException { muxer.close(); }
            };
        }
        @Override public ImmutableList<String> getSupportedSampleMimeTypes(int trackType) { return delegate.getSupportedSampleMimeTypes(trackType); }
    }
}
