package com.gathin.tvhome;

import org.json.JSONException;
import org.json.JSONObject;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.function.LongSupplier;

/**
 * Videos sent to the TV from the paired-phone page (docs/plans/2026-12-11-play-from-phone.md, layer 1).
 *
 * <p>One folder per file, named from a hash of the person's file name and size, so sending the same file again lands on
 * the same path and the player resumes it (the player keys resume by URI). Inside: {@code meta.json}, the partial
 * {@code <name>.part} while receiving, and {@code <name>} once complete. At most one finished file is kept, for 24 h; a
 * partial is kept for 1 h without progress. Nothing here is a credential: uploads are authorised by the phone session.
 */
final class SentVideoStore {
    static final long SLICE = 8L * 1024 * 1024;
    /**
     * Kept free beyond what Android already holds back: its allocatable figure excludes its own low-storage margin. Will,
     * 2026-12-11: 128 MiB, after Cast1 showed 639 MB allocatable of a 4.67 GB data partition (a 1 GiB reserve left 0).
     */
    static final long RESERVE = 128L * 1024 * 1024;
    static final long KEEP_FINISHED = 24 * 3_600_000L, KEEP_PARTIAL = 3_600_000L, BUSY = 60_000L;
    static final int NAME_LIMIT = 120;

    /** The storage the folder lives on. */
    interface Space {
        /** Bytes Android could make available to this app now, including space it can free from caches. */
        long allocatable() throws IOException;
        /** Ask Android to make {@code bytes} available, clearing caches if it must; throws when it cannot. */
        void allocate(long bytes) throws IOException;
    }

    static final class Busy extends Exception { Busy() { super("busy"); } }
    static final class Conflict extends Exception { final long offset; Conflict(long offset) { super("offset"); this.offset = offset; } }
    static final class Unknown extends Exception { Unknown() { super("unknown"); } }

    /** What the page needs after start or status. */
    static final class Upload {
        final String id, name; final long size, offset, maxBytes; final boolean fits, complete;
        Upload(String id, String name, long size, long offset, long maxBytes, boolean fits, boolean complete) {
            this.id = id; this.name = name; this.size = size; this.offset = offset; this.maxBytes = maxBytes; this.fits = fits; this.complete = complete;
        }
        JSONObject json() throws JSONException {
            return new JSONObject().put("uploadId", id).put("name", name).put("size", size).put("offset", offset)
                .put("maxBytes", maxBytes).put("fits", fits).put("complete", complete);
        }
    }

    private final File root;
    private final LongSupplier clock;
    private final Space space;
    private final Set<String> writing = new HashSet<>();
    private final long reserve;

    SentVideoStore(File root, LongSupplier clock, Space space) { this(root, clock, space, RESERVE); }

    /** {@code reserve}: bytes kept free beyond what Android already holds back (its allocatable figure excludes its own margin). */
    SentVideoStore(File root, LongSupplier clock, Space space, long reserve) { this.root = root; this.clock = clock; this.space = space; this.reserve = reserve; }

    /** How many bytes a new file may have right now: what Android can give, less the reserve, plus what sending would free. */
    synchronized long maxBytes() throws IOException { return maxBytes(null); }

    private long maxBytes(String keep) throws IOException {
        long freeable = 0;
        for (File entry : entries()) if (!entry.getName().equals(keep)) freeable += bytes(entry);
        return Math.max(0, space.allocatable() - reserve + freeable);
    }

    /** Begin or resume receiving a file. A file that is already complete answers complete, so the page can play it at once. */
    synchronized Upload start(String rawName, long size, long lastModified) throws IOException, Busy {
        if (size <= 0) throw new IllegalArgumentException("size");
        String name = safeName(rawName), key = key(name, size);
        File dir = new File(root, key);
        JSONObject meta = read(dir);
        if (meta != null && meta.optLong("lastModified") != lastModified) { delete(dir); meta = null; }
        for (File other : entries()) {
            if (other.getName().equals(key)) continue;
            JSONObject m = read(other);
            if (m != null && !m.optBoolean("complete") && clock.getAsLong() - m.optLong("updated") < BUSY) throw new Busy();
        }
        if (meta != null && meta.optBoolean("complete") && new File(dir, name).isFile())
            return new Upload(meta.optString("id"), name, size, size, maxBytes(key), true, true);
        long offset = meta == null ? 0 : partLength(dir, name);
        long max = maxBytes(key);
        boolean fits = size - offset <= max;
        if (!fits) return new Upload("", name, size, offset, max, false, false);
        for (File other : entries()) if (!other.getName().equals(key)) delete(other);
        try { space.allocate(size - offset); } catch (IOException full) { return new Upload("", name, size, offset, max, false, false); }
        if (meta == null) {
            if (!dir.mkdirs() && !dir.isDirectory()) throw new IOException("Cannot create " + dir);
            meta = new JSONObject();
            try { meta.put("id", random()).put("name", name).put("size", size).put("lastModified", lastModified).put("complete", false); }
            catch (JSONException impossible) { throw new IllegalStateException(impossible); }
        }
        touch(dir, meta);
        return new Upload(meta.optString("id"), name, size, offset, max, true, false);
    }

    synchronized Upload status(String id) throws IOException, Unknown {
        File dir = find(id); JSONObject meta = read(dir); String name = meta.optString("name"); long size = meta.optLong("size");
        boolean complete = meta.optBoolean("complete");
        return new Upload(id, name, size, complete ? size : partLength(dir, name), 0, true, complete);
    }

    synchronized void cancel(String id) throws Unknown { delete(find(id)); }

    /** The finished file for {@code id}, or null while it is still arriving. */
    synchronized File finished(String id) throws Unknown {
        File dir = find(id); JSONObject meta = read(dir);
        if (!meta.optBoolean("complete")) return null;
        File file = new File(dir, meta.optString("name"));
        return file.isFile() ? file : null;
    }

    /**
     * Append one slice. {@code start}-{@code end} of {@code total} is the Content-Range; {@code length} the Content-Length.
     * Bytes that arrive before a dropped connection are kept, so the next slice resumes from what the TV actually has.
     */
    Upload write(String id, long start, long end, long total, long length, InputStream in) throws IOException, Conflict, Unknown {
        File dir, part; String name; long size;
        synchronized (this) {
            dir = find(id); JSONObject meta = read(dir); name = meta.optString("name"); size = meta.optLong("size");
            if (meta.optBoolean("complete")) throw new Conflict(size);
            if (total != size || length != end - start + 1 || length <= 0 || length > SLICE || end >= size)
                throw new IllegalArgumentException("Content-Range");
            part = new File(dir, name + ".part");
            long offset = part.length();
            if (start != offset || writing.contains(id)) throw new Conflict(offset);
            writing.add(id);
        }
        long copied = 0;
        try (OutputStream out = new FileOutputStream(part, true)) {
            byte[] buffer = new byte[64 * 1024];
            while (copied < length) {
                int n = in.read(buffer, 0, (int) Math.min(buffer.length, length - copied));
                if (n < 0) break;
                out.write(buffer, 0, n); copied += n;
            }
        } finally {
            synchronized (this) {
                writing.remove(id);
                JSONObject meta = read(dir);
                if (meta != null) touch(dir, meta);
            }
        }
        if (copied < length) throw new IOException("Slice ended early at " + (start + copied));
        synchronized (this) {
            JSONObject meta = read(dir);
            if (part.length() == size) {
                File done = new File(dir, name);
                if (!part.renameTo(done)) throw new IOException("Cannot finish " + done);
                try { meta.put("complete", true).put("completed", clock.getAsLong()); } catch (JSONException impossible) { throw new IllegalStateException(impossible); }
                touch(dir, meta);
                return new Upload(id, name, size, size, 0, true, true);
            }
            return new Upload(id, name, size, part.length(), 0, true, false);
        }
    }

    /** Delete partials idle for 1 h, finished files older than 24 h, and anything here this store does not recognise. */
    synchronized int sweep() {
        int removed = 0; long now = clock.getAsLong();
        File[] all = root.listFiles();
        if (all == null) return 0;
        for (File entry : all) {
            JSONObject meta = entry.isDirectory() ? read(entry) : null;
            boolean keep = meta != null && (meta.optBoolean("complete")
                ? now - meta.optLong("completed") < KEEP_FINISHED && new File(entry, meta.optString("name")).isFile()
                : now - meta.optLong("updated") < KEEP_PARTIAL);
            if (!keep) { delete(entry); removed++; }
        }
        return removed;
    }

    /** The person's file name as a display title and a safe file name: no path, no control characters, at most 120 characters. */
    static String safeName(String raw) {
        String name = raw == null ? "" : raw;
        int slash = Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\'));
        name = name.substring(slash + 1).replaceAll("[\\p{Cntrl}:*?\"<>|]", "").trim();
        while (name.startsWith(".")) name = name.substring(1);
        if (name.isEmpty() || name.endsWith(".part") || name.equals("meta.json")) name = "video" + (name.isEmpty() ? "" : "-" + name);
        if (name.length() > NAME_LIMIT) {
            int dot = name.lastIndexOf('.');
            String ext = dot > 0 && name.length() - dot <= 10 ? name.substring(dot) : "";
            name = name.substring(0, NAME_LIMIT - ext.length()) + ext;
        }
        return name;
    }

    static String key(String name, long size) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest((name + "\n" + size).getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder();
            for (int i = 0; i < 8; i++) hex.append(String.format(Locale.ROOT, "%02x", digest[i]));
            return hex.toString();
        } catch (NoSuchAlgorithmException impossible) { throw new IllegalStateException(impossible); }
    }

    private File find(String id) throws Unknown {
        if (id != null && !id.isEmpty()) for (File entry : entries()) {
            JSONObject meta = read(entry);
            if (meta != null && PhoneEditorSession.equal(meta.optString("id"), id)) return entry;
        }
        throw new Unknown();
    }

    private File[] entries() {
        File[] all = root.listFiles(File::isDirectory);
        return all == null ? new File[0] : all;
    }

    private static long partLength(File dir, String name) { return new File(dir, name + ".part").length(); }

    private static long bytes(File entry) {
        long total = 0; File[] files = entry.listFiles();
        if (files != null) for (File f : files) total += f.length();
        return total;
    }

    private void touch(File dir, JSONObject meta) {
        try {
            meta.put("updated", clock.getAsLong());
            Files.write(new File(dir, "meta.json").toPath(), meta.toString().getBytes(StandardCharsets.UTF_8));
        } catch (JSONException | IOException failure) { throw new IllegalStateException("Cannot record upload state", failure); }
    }

    private static JSONObject read(File dir) {
        File file = new File(dir, "meta.json");
        if (!file.isFile()) return null;
        try { return new JSONObject(new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8)); }
        catch (IOException | JSONException damaged) { return null; }
    }

    private static void delete(File file) {
        File[] children = file.listFiles();
        if (children != null) for (File child : children) delete(child);
        //noinspection ResultOfMethodCallIgnored
        file.delete();
    }

    private static String random() {
        byte[] bytes = new byte[16]; new SecureRandom().nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
