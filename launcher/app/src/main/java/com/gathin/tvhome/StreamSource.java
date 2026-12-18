package com.gathin.tvhome;

import java.io.Closeable;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * The video being streamed, for every screen it plays on. A Homeboard TV gets the file as it is. A Cast screen gets MP4 and WebM as they
 * are, and an MKV as an MP4 that is prepared once, when the first Cast screen needs it, and shared by the others. Closing deletes the
 * prepared file; screens still reading it keep their open handle until they let go.
 */
final class StreamSource implements Closeable {
    interface Opener { StreamFileServer.Source open() throws IOException; }
    interface Preparer { File prepare(BooleanSupplier cancelled) throws IOException; }
    /** This kind of screen cannot play this video. The message is for the person. */
    static final class Unplayable extends IOException { Unplayable(String message) { super(message); } }

    final String name;
    private final Opener original;
    private final Preparer preparer;
    private final String unsupported;
    private final Object preparing = new Object();
    private final List<BooleanSupplier> waiting = new ArrayList<>();
    private File prepared;
    private volatile boolean closed;

    StreamSource(String name, Opener original, Preparer preparer, String unsupported) {
        if (original == null) throw new IllegalArgumentException("Missing video");
        this.name = name == null || name.isBlank() ? "video" : name; this.original = original; this.preparer = preparer; this.unsupported = unsupported;
    }

    boolean needsPreparing(boolean cast) { return cast && CastPlaybackRules.mkv(name); }

    /** The name the screen sees at the end of the address; a Cast screen picks its decoder from it. */
    String servedName(boolean cast) { return needsPreparing(cast) ? name.substring(0, name.length() - 4) + ".mp4" : name; }

    /** Opens the video for one screen. Blocks while an MKV is prepared; {@code cancelled} says this screen no longer wants it. */
    StreamFileServer.Source open(boolean cast, BooleanSupplier cancelled) throws IOException {
        if (closed) throw new IOException("The stream is over");
        if (!cast || CastPlaybackRules.supported(name)) return original.open();
        if (!CastPlaybackRules.mkv(name) || preparer == null) throw new Unplayable(unsupported);
        return new Prepared(prepared(cancelled));
    }

    private File prepared(BooleanSupplier cancelled) throws IOException {
        synchronized (waiting) { waiting.add(cancelled); }
        try {
            synchronized (preparing) {   // the first screen prepares; the others wait here and share the result
                if (prepared == null) {
                    File made = preparer.prepare(this::unwanted);
                    if (closed) { made.delete(); throw new IOException("The stream is over"); }
                    prepared = made;
                }
                return prepared;
            }
        } finally { synchronized (waiting) { waiting.remove(cancelled); } }
    }

    private boolean unwanted() {
        if (closed) return true;
        synchronized (waiting) { for (BooleanSupplier cancelled : waiting) if (!cancelled.getAsBoolean()) return false; }
        return true;
    }

    @Override public void close() {
        closed = true;   // an unfinished preparation stops at its next sample, and deletes what it made
        synchronized (preparing) { if (prepared != null) prepared.delete(); prepared = null; }
    }

    /** Reads a video that starts at {@code from} in a larger file and is {@code size} long, never past its end; -1 at the end. */
    static int readPart(FileChannel file, long from, long size, long position, byte[] buffer, int offset, int length) throws IOException {
        int most = (int) Math.min(length, size - position);
        return most <= 0 ? -1 : file.read(ByteBuffer.wrap(buffer, offset, most), from + position);
    }

    private static final class Prepared implements StreamFileServer.Source {
        private final FileInputStream input; private final FileChannel channel;
        Prepared(File file) throws IOException { input = new FileInputStream(file); channel = input.getChannel(); }
        @Override public long size() throws IOException { return channel.size(); }
        @Override public String mime() { return "video/mp4"; }
        @Override public int read(long position, byte[] buffer, int offset, int length) throws IOException { return channel.read(ByteBuffer.wrap(buffer, offset, length), position); }
        @Override public void close() throws IOException { input.close(); }
    }
}
