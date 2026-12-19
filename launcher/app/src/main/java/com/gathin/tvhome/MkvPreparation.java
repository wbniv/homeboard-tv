package com.gathin.tvhome;

import android.content.Context;
import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaCodecList;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMuxer;
import android.net.Uri;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.util.Log;

/**
 * Makes an MKV playable on Cast screens: one H.264 video and one audio track, remuxed losslessly when the audio is AAC, or with Dolby audio
 * converted to stereo AAC by {@link DolbyAudioPreparation} (docs/plans/2026-12-19-mkv-dolby-audio.md). Anything else is refused by name.
 */
final class MkvPreparation {
    private static final int MAX_SAMPLE = 32 * 1024 * 1024;
    private static final long RESERVE = 128L * 1024 * 1024;
    private static final String TAG = "HB_MKV";
    private MkvPreparation() { }

    /** One refused file: the message is the plan's own words, such as "Cannot prepare: DTS audio", shown as they are. */
    static final class Refused extends IOException { final MkvPlan plan; Refused(String message, MkvPlan plan) { super(message); this.plan = plan; } }

    /**
     * What a Cast screen needs done to this MKV (docs/plans/2026-12-19-mkv-dolby-audio.md), from its Matroska track declarations and this
     * phone's decoders. Metadata only; does not establish that any receiver will play the result.
     */
    static MkvPlan plan(Context context, Uri uri) throws IOException { return plan(context, uri, MkvPreparation::hasDecoder); }

    /** As above, with the phone's decoders given: MIME type to whether one decodes it. */
    static MkvPlan plan(Context context, Uri uri, Predicate<String> decoders) throws IOException {
        ParcelFileDescriptor descriptor;
        try { descriptor = context.getContentResolver().openFileDescriptor(uri, "r"); }
        catch (SecurityException | IllegalArgumentException inaccessible) { throw new IOException(context.getString(R.string.hb_stream_file_unavailable), inaccessible); }
        if (descriptor == null) throw new IOException(context.getString(R.string.hb_stream_file_unavailable));
        try (FileInputStream input = new ParcelFileDescriptor.AutoCloseInputStream(descriptor)) {
            return MkvPlan.of(MatroskaTracks.read(input.getChannel()), decoders);
        } catch (SecurityException | IllegalArgumentException inaccessible) {
            throw new IOException(context.getString(R.string.hb_stream_file_unavailable), inaccessible);
        } catch (IOException unreadable) { throw localized(context, unreadable); }
    }

    /** Whether this phone has a decoder, of any maker, for this MIME type: {@code audio/eac3} is Dolby's on a Pixel and absent on many phones. */
    static boolean hasDecoder(String mime) {
        if (mime == null) return false;
        try {
            for (MediaCodecInfo info : new MediaCodecList(MediaCodecList.REGULAR_CODECS).getCodecInfos()) {
                if (info.isEncoder()) continue;
                for (String type : info.getSupportedTypes()) if (type.equalsIgnoreCase(mime)) return true;
            }
        } catch (RuntimeException unavailable) { /* treated as none */ }
        return false;
    }

    /**
     * Prepares the MKV for Cast screens by its plan: a lossless remux, or the Dolby audio converted to stereo AAC with the video copied
     * ({@link DolbyAudioPreparation}). A refused file throws {@link Refused} with its reason.
     */
    static File prepare(Context context, Uri uri, long sourceSize, BooleanSupplier cancelled, StreamSource.Progress progress) throws IOException {
        MkvPlan plan = plan(context, uri);
        switch (plan.kind) {
            case REMUX: return remux(context, uri, sourceSize, cancelled, progress);
            case CONVERT: return DolbyAudioPreparation.convert(context, uri, sourceSize, cancelled, progress);
            default: throw new Refused(plan.label(context), plan);
        }
    }

    /** The cache folder prepared files go in, checked for space for one of {@code sourceSize}. */
    static File folder(Context context, long sourceSize) throws IOException {
        File dir = new File(context.getCacheDir(), "cast-preparation");
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException(context.getString(R.string.hb_stream_prepare_failed));
        if (sourceSize <= 0 || dir.getUsableSpace() < sourceSize + RESERVE)
            throw new IOException(context.getString(R.string.hb_stream_prepare_space));
        return dir;
    }

    /** Space left below which a preparation stops: room for the phone. */
    static boolean low(File dir) { return dir.getUsableSpace() < RESERVE; }

    static File remux(Context context, Uri uri, long sourceSize, BooleanSupplier cancelled) throws IOException {
        return remux(context, uri, sourceSize, cancelled, (converting, percent) -> { });
    }

    /** One H.264 and one AAC track copied into an MP4, lossless; progress is the share of the source's bytes read. */
    static File remux(Context context, Uri uri, long sourceSize, BooleanSupplier cancelled, StreamSource.Progress progress) throws IOException {
        MkvPlan plan = plan(context, uri);
        if (plan.kind != MkvPlan.Kind.REMUX) throw new IOException(context.getString(R.string.hb_stream_prepare_tracks));
        File dir = folder(context, sourceSize);
        File output = File.createTempFile("video-", ".mp4", dir);
        long began = SystemClock.elapsedRealtime(), freeBefore = dir.getUsableSpace();
        long[] first = {-1, -1}, last = {-1, -1}, samples = {0, 0};   // per output track: what the device test compares (video, audio)
        MediaExtractor extractor = new MediaExtractor(); MediaMuxer muxer = null;
        boolean started = false, completed = false;
        try {
            extractor.setDataSource(context, uri, null);
            int tracks = extractor.getTrackCount(), video = 0, audio = 0;
            if (tracks != 2) throw new IOException(context.getString(R.string.hb_stream_prepare_tracks));
            muxer = new MediaMuxer(output.getAbsolutePath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
            int[] mapped = new int[tracks], kinds = new int[tracks];
            for (int i = 0; i < tracks; i++) {
                MediaFormat f = extractor.getTrackFormat(i);
                String mime = f.getString(MediaFormat.KEY_MIME);
                if ("video/avc".equals(mime)) {
                    video++; kinds[i] = 0;
                    if ((f.containsKey(MediaFormat.KEY_COLOR_TRANSFER) && (f.getInteger(MediaFormat.KEY_COLOR_TRANSFER) == 6 || f.getInteger(MediaFormat.KEY_COLOR_TRANSFER) == 7))
                            || f.containsKey(MediaFormat.KEY_HDR_STATIC_INFO)) throw new IOException(context.getString(R.string.hb_stream_prepare_tracks));
                    if (f.containsKey(MediaFormat.KEY_ROTATION)) muxer.setOrientationHint(f.getInteger(MediaFormat.KEY_ROTATION));
                } else if ("audio/mp4a-latm".equals(mime)) { audio++; kinds[i] = 1; }
                else throw new IOException(context.getString(R.string.hb_stream_prepare_tracks));
                mapped[i] = muxer.addTrack(f); extractor.selectTrack(i);
            }
            if (video != 1 || audio != 1) throw new IOException(context.getString(R.string.hb_stream_prepare_tracks));
            muxer.start(); started = true;
            ByteBuffer buffer = ByteBuffer.allocateDirect(MAX_SAMPLE);
            long read = 0; int reported = -1;
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            while (true) {
                if (cancelled.getAsBoolean()) throw new CancellationException();
                int track = extractor.getSampleTrackIndex(); if (track < 0) break;
                if ((extractor.getSampleFlags() & MediaExtractor.SAMPLE_FLAG_ENCRYPTED) != 0)
                    throw new IOException(context.getString(R.string.hb_stream_prepare_tracks));
                if (low(dir)) throw new IOException(context.getString(R.string.hb_stream_prepare_space));
                if (android.os.Build.VERSION.SDK_INT >= 28 && extractor.getSampleSize() > MAX_SAMPLE)
                    throw new IOException(context.getString(R.string.hb_stream_prepare_failed));
                buffer.clear(); int size = extractor.readSampleData(buffer, 0);
                if (size < 0 || size >= MAX_SAMPLE) throw new IOException(context.getString(R.string.hb_stream_prepare_failed));
                info.set(0, size, extractor.getSampleTime(), (extractor.getSampleFlags() & MediaExtractor.SAMPLE_FLAG_SYNC) != 0 ? MediaCodec.BUFFER_FLAG_KEY_FRAME : 0);
                muxer.writeSampleData(mapped[track], buffer, info);
                read += size; int percent = (int) Math.min(99, read * 100 / sourceSize);
                if (percent != reported) { reported = percent; progress.update(false, percent); }
                int kind = kinds[track];
                if (first[kind] < 0) first[kind] = info.presentationTimeUs; last[kind] = Math.max(last[kind], info.presentationTimeUs); samples[kind]++;
                extractor.advance();
            }
            muxer.stop(); started = false; muxer.release(); muxer = null;
            if (output.length() <= 0) throw new IOException(context.getString(R.string.hb_stream_prepare_failed));
            completed = true;
            progress.update(false, 100);
            if (debuggable(context)) Log.i(TAG, "prepared remux ms=" + (SystemClock.elapsedRealtime() - began) + " in=" + sourceSize + " out=" + output.length()
                + " freeBefore=" + freeBefore + " freeAfter=" + dir.getUsableSpace() + " boxes=" + boxes(output)
                + " video=" + samples[0] + "@" + first[0] + ".." + last[0] + " audio=" + samples[1] + "@" + first[1] + ".." + last[1]);
            return output;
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

    static boolean debuggable(Context context) { return (context.getApplicationInfo().flags & android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0; }

    /**
     * StreamService shows a failure's message to the user, so a parser, extractor or muxer
     * IOException (an EOFException has none) becomes the localized preparation failure.
     */
    static IOException localized(Context context, IOException failure) {
        if (failure instanceof Refused) return failure;
        String message = failure.getMessage();
        for (int id : new int[] {R.string.hb_stream_file_unavailable, R.string.hb_stream_prepare_failed,
                R.string.hb_stream_prepare_tracks, R.string.hb_stream_prepare_space})
            if (context.getString(id).equals(message)) return failure;
        return new IOException(context.getString(R.string.hb_stream_prepare_failed), failure);
    }

    /**
     * The top-level MP4 boxes in file order with their offsets, such as {@code ftyp@0 free@24 mdat@32 moov@2690180}, for the
     * device test's moov-position check (docs/testing/2026-12-18-nest-mkv-conversion.md, row 2d). Stops at a malformed size.
     */
    static String boxes(File file) {
        StringBuilder out = new StringBuilder();
        try (RandomAccessFile in = new RandomAccessFile(file, "r")) {
            long at = 0, end = in.length();
            for (int n = 0; at + 8 <= end && n < 32; n++) {
                in.seek(at); long size = in.readInt() & 0xFFFFFFFFL; byte[] type = new byte[4]; in.readFully(type);
                if (size == 1 && at + 16 <= end) size = in.readLong(); else if (size == 0) size = end - at;
                if (out.length() > 0) out.append(' ');
                out.append(new String(type, java.nio.charset.StandardCharsets.ISO_8859_1)).append('@').append(at);
                if (size < 8) { out.append(" (bad size)"); break; }
                at += size;
            }
        } catch (IOException unreadable) { out.append(out.length() > 0 ? " " : "").append("(unreadable)"); }
        return out.toString();
    }

    /** Called on service creation, before any new job starts. */
    static void clearAbandoned(Context context) {
        File[] files = new File(context.getCacheDir(), "cast-preparation").listFiles();
        if (files != null) for (File f : files) if (f.isFile() && f.getName().startsWith("video-") && f.getName().endsWith(".mp4")) f.delete();
    }
}
