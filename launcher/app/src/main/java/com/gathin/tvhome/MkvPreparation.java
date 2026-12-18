package com.gathin.tvhome;

import android.content.Context;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMuxer;
import android.net.Uri;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;
import android.os.ParcelFileDescriptor;

/** A deliberately narrow, lossless first path: one AVC video and one AAC audio track. */
final class MkvPreparation {
    private static final int MAX_SAMPLE = 32 * 1024 * 1024;
    private static final long RESERVE = 128L * 1024 * 1024;
    private MkvPreparation() { }

    /** Metadata check only; does not establish that any receiver will play the result. */
    static boolean eligible(Context context, Uri uri) throws IOException {
        ParcelFileDescriptor descriptor = context.getContentResolver().openFileDescriptor(uri, "r");
        if (descriptor == null) throw new IOException(context.getString(R.string.hb_stream_file_unavailable));
        try (FileInputStream input = new ParcelFileDescriptor.AutoCloseInputStream(descriptor)) {
            if (!MatroskaTracks.simpleAudioVideo(input.getChannel())) return false;
        } catch (SecurityException | IllegalArgumentException inaccessible) {
            throw new IOException(context.getString(R.string.hb_stream_file_unavailable), inaccessible);
        } catch (IOException unreadable) { throw localized(context, unreadable); }
        MediaExtractor probe = new MediaExtractor();
        try {
            try { probe.setDataSource(context, uri, null); }
            catch (IOException unreadable) { throw localized(context, unreadable); }
            if (probe.getTrackCount() != 2) return false;
            int video = 0, audio = 0;
            for (int i = 0; i < probe.getTrackCount(); i++) {
                MediaFormat f = probe.getTrackFormat(i); String mime = f.getString(MediaFormat.KEY_MIME);
                if ("video/avc".equals(mime)) {
                    video++;
                    if ((f.containsKey(MediaFormat.KEY_COLOR_TRANSFER) && (f.getInteger(MediaFormat.KEY_COLOR_TRANSFER) == 6 || f.getInteger(MediaFormat.KEY_COLOR_TRANSFER) == 7)) || f.containsKey(MediaFormat.KEY_HDR_STATIC_INFO)) return false;
                } else if ("audio/mp4a-latm".equals(mime)) audio++;
                else return false;
            }
            return video == 1 && audio == 1;
        } catch (RuntimeException invalid) { throw new IOException(context.getString(R.string.hb_stream_prepare_failed), invalid); }
        finally { probe.release(); }
    }

    static File remux(Context context, Uri uri, long sourceSize, BooleanSupplier cancelled) throws IOException {
        if (!eligible(context, uri)) throw new IOException(context.getString(R.string.hb_stream_prepare_tracks));
        File dir = new File(context.getCacheDir(), "cast-preparation");
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException(context.getString(R.string.hb_stream_prepare_failed));
        if (sourceSize <= 0 || dir.getUsableSpace() < sourceSize + RESERVE)
            throw new IOException(context.getString(R.string.hb_stream_prepare_space));
        File output = File.createTempFile("video-", ".mp4", dir);
        MediaExtractor extractor = new MediaExtractor(); MediaMuxer muxer = null;
        boolean started = false, completed = false;
        try {
            extractor.setDataSource(context, uri, null);
            int tracks = extractor.getTrackCount(), video = 0, audio = 0;
            if (tracks != 2) throw new IOException(context.getString(R.string.hb_stream_prepare_tracks));
            muxer = new MediaMuxer(output.getAbsolutePath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
            int[] mapped = new int[tracks];
            for (int i = 0; i < tracks; i++) {
                MediaFormat f = extractor.getTrackFormat(i);
                String mime = f.getString(MediaFormat.KEY_MIME);
                if ("video/avc".equals(mime)) {
                    video++;
                    if ((f.containsKey(MediaFormat.KEY_COLOR_TRANSFER) && (f.getInteger(MediaFormat.KEY_COLOR_TRANSFER) == 6 || f.getInteger(MediaFormat.KEY_COLOR_TRANSFER) == 7))
                            || f.containsKey(MediaFormat.KEY_HDR_STATIC_INFO)) throw new IOException(context.getString(R.string.hb_stream_prepare_tracks));
                    if (f.containsKey(MediaFormat.KEY_ROTATION)) muxer.setOrientationHint(f.getInteger(MediaFormat.KEY_ROTATION));
                } else if ("audio/mp4a-latm".equals(mime)) audio++;
                else throw new IOException(context.getString(R.string.hb_stream_prepare_tracks));
                mapped[i] = muxer.addTrack(f); extractor.selectTrack(i);
            }
            if (video != 1 || audio != 1) throw new IOException(context.getString(R.string.hb_stream_prepare_tracks));
            muxer.start(); started = true;
            ByteBuffer buffer = ByteBuffer.allocateDirect(MAX_SAMPLE);
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            while (true) {
                if (cancelled.getAsBoolean()) throw new CancellationException();
                int track = extractor.getSampleTrackIndex(); if (track < 0) break;
                if ((extractor.getSampleFlags() & MediaExtractor.SAMPLE_FLAG_ENCRYPTED) != 0)
                    throw new IOException(context.getString(R.string.hb_stream_prepare_tracks));
                if (dir.getUsableSpace() < RESERVE) throw new IOException(context.getString(R.string.hb_stream_prepare_space));
                if (android.os.Build.VERSION.SDK_INT >= 28 && extractor.getSampleSize() > MAX_SAMPLE)
                    throw new IOException(context.getString(R.string.hb_stream_prepare_failed));
                buffer.clear(); int size = extractor.readSampleData(buffer, 0);
                if (size < 0 || size >= MAX_SAMPLE) throw new IOException(context.getString(R.string.hb_stream_prepare_failed));
                info.set(0, size, extractor.getSampleTime(), (extractor.getSampleFlags() & MediaExtractor.SAMPLE_FLAG_SYNC) != 0 ? MediaCodec.BUFFER_FLAG_KEY_FRAME : 0);
                muxer.writeSampleData(mapped[track], buffer, info); extractor.advance();
            }
            muxer.stop(); started = false; muxer.release(); muxer = null;
            if (output.length() <= 0) throw new IOException(context.getString(R.string.hb_stream_prepare_failed));
            completed = true; return output;
        } catch (RuntimeException failed) {
            if (failed instanceof CancellationException) throw failed;
            throw new IOException(context.getString(R.string.hb_stream_prepare_failed), failed);
        } catch (IOException failed) {
            throw localized(context, failed);
        } finally {
            extractor.release();
            if (muxer != null) { if (started) try { muxer.stop(); } catch (RuntimeException ignored) { } try { muxer.release(); } catch (RuntimeException ignored) { } }
            if (!completed) output.delete();
        }
    }

    /**
     * StreamService shows a failure's message to the user, so a parser, extractor or muxer
     * IOException (an EOFException has none) becomes the localized preparation failure.
     */
    private static IOException localized(Context context, IOException failure) {
        String message = failure.getMessage();
        for (int id : new int[] {R.string.hb_stream_file_unavailable, R.string.hb_stream_prepare_failed,
                R.string.hb_stream_prepare_tracks, R.string.hb_stream_prepare_space})
            if (context.getString(id).equals(message)) return failure;
        return new IOException(context.getString(R.string.hb_stream_prepare_failed), failure);
    }

    /** Called on service creation, before any new job starts. */
    static void clearAbandoned(Context context) {
        File[] files = new File(context.getCacheDir(), "cast-preparation").listFiles();
        if (files != null) for (File f : files) if (f.isFile() && f.getName().startsWith("video-") && f.getName().endsWith(".mp4")) f.delete();
    }
}
