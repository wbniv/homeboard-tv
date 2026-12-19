package com.gathin.tvhome;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.LongSupplier;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * The exact-state journal of one cleanup session, ported from cleanup/core.py's Session
 * (docs/plans/2026-12-19-tv-cleanup-on-the-tv.md, Safety → A restore path Homeboard runs itself).
 *
 * <p>Two private copies, in credential storage and in device-protected storage, written and read back before the first
 * change. Before each change the intent is written; after it, the checked outcome. A lost reply leaves the session
 * "uncertain": its result is checked, never retried blindly. Restore touches only what this journal changed, back to
 * the exact recorded state (Android's default kept apart from "enabled").
 */
class CleanupJournal {
    /** The TV as the journal sees it: a fresh complete inspection, and one package's enabled state set. */
    interface Tv {
        JSONObject inspect() throws Exception;
        void setEnabled(String name, int state) throws Exception;
    }

    static final int DISABLED_USER = 3;
    private static final Set<String> PHASES = Set.of("pending", "intent", "changed", "restore-intent", "restored");

    final File primary, mirror;
    final String id;
    JSONObject record;

    CleanupJournal(File primary, File mirror, String sessionId) throws CleanupPolicy.Refused, IOException {
        this.primary = privateDirectory(primary);
        this.mirror = privateDirectory(mirror);
        if (this.primary.getCanonicalPath().equals(this.mirror.getCanonicalPath()))
            throw new CleanupPolicy.Refused("Two distinct recovery locations are required");
        this.id = sessionId == null ? UUID.randomUUID().toString() : UUID.fromString(sessionId).toString();
    }

    private static File privateDirectory(File dir) throws CleanupPolicy.Refused, IOException {
        File d = dir.getAbsoluteFile();
        if (Files.isSymbolicLink(d.toPath())) throw new CleanupPolicy.Refused("Recovery directory must not be a symlink");
        if (!d.isDirectory() && !d.mkdirs()) throw new IOException("cannot make " + d);
        d.setReadable(false, false); d.setReadable(true, true);
        d.setWritable(false, false); d.setWritable(true, true);
        d.setExecutable(false, false); d.setExecutable(true, true);
        return d;
    }

    /** Every session file in the primary copy, newest name order. */
    static List<String> sessions(File primary) {
        List<String> out = new ArrayList<>();
        String[] names = primary.list();
        if (names != null) for (String n : names) if (n.endsWith(".json")) out.add(n.substring(0, n.length() - 5));
        java.util.Collections.sort(out);
        return out;
    }

    private File file(File folder) { return new File(folder, id + ".json"); }

    /** Writes one copy durably: next to its name first, flushed and synced, then renamed, then the folder synced. */
    void writeDurable(File path, JSONObject value) throws Exception {
        File tmp = new File(path.getPath() + ".tmp");
        if (Files.isSymbolicLink(path.toPath()) || Files.isSymbolicLink(tmp.toPath()))
            throw new CleanupPolicy.Refused("Recovery record must not be a symlink");
        try (FileOutputStream out = new FileOutputStream(tmp)) {
            out.write((value.toString(2) + "\n").getBytes(StandardCharsets.UTF_8));
            out.flush();
            out.getFD().sync();
        }
        if (!tmp.renameTo(path)) throw new IOException("cannot replace " + path.getName());
        try (FileChannel dir = FileChannel.open(path.getParentFile().toPath(), StandardOpenOption.READ)) { dir.force(true); }
        catch (IOException unsupported) { /* some filesystems cannot sync a directory; the file itself is synced */ }
    }

    void save() throws Exception {
        for (File folder : new File[]{primary, mirror}) writeDurable(file(folder), record);
        String expected = CleanupPolicy.canonical(record);
        for (File folder : new File[]{primary, mirror}) {
            if (!CleanupPolicy.canonical(read(file(folder))).equals(expected))
                throw new CleanupPolicy.Refused("Recovery copy verification failed");
        }
    }

    private static JSONObject read(File f) throws Exception {
        if (!f.isFile()) throw new FileNotFoundException(f.getName());
        return new JSONObject(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8));
    }

    private boolean exists() { return file(primary).exists() || file(mirror).exists(); }

    JSONObject load() throws Exception {
        JSONObject a = read(file(primary)), b = read(file(mirror));
        if (!CleanupPolicy.canonical(a).equals(CleanupPolicy.canonical(b)) || a.optInt("format") != 1 || !id.equals(a.optString("session")))
            throw new CleanupPolicy.Refused("Recovery copies differ or are invalid; reconcile before continuing");
        record = a;
        JSONObject baseline = record.optJSONObject("baseline");
        CleanupPolicy.validateSnapshot(baseline, false, 0);
        JSONObject plan = record.optJSONObject("plan");
        JSONObject items = record.optJSONObject("items");
        if (plan == null || items == null) throw new CleanupPolicy.Refused("Recovery plan does not match the recorded baseline");
        Set<String> selected = new HashSet<>(), recorded = new HashSet<>();
        JSONArray sel = plan.optJSONArray("selected");
        for (int i = 0; sel != null && i < sel.length(); i++) selected.add(sel.optString(i));
        for (Iterator<String> i = items.keys(); i.hasNext(); ) recorded.add(i.next());
        if (!CleanupPolicy.stateDigest(baseline).equals(plan.optString("state_digest"))
                || plan.optJSONObject("device") == null
                || !CleanupPolicy.canonical(plan.optJSONObject("device")).equals(CleanupPolicy.canonical(baseline.optJSONObject("device")))
                || !CleanupPolicy.planDigest(plan).equals(plan.optString("confirmation"))
                || !selected.equals(recorded))
            throw new CleanupPolicy.Refused("Recovery plan does not match the recorded baseline");
        JSONObject packages = baseline.getJSONObject("packages");
        for (String name : recorded) {
            JSONObject item = items.optJSONObject(name);
            Object before = item == null ? null : item.opt("before");
            if (!packages.has(name) || !(before instanceof Integer) || ((Integer) before != 0 && (Integer) before != 1)
                    || (Integer) before != packages.getJSONObject(name).optInt("enabled", -1)
                    || !PHASES.contains(item.optString("phase")))
                throw new CleanupPolicy.Refused("Invalid recovery item; no commands will be sent");
        }
        return record;
    }

    JSONObject prepare(JSONObject snapshot, JSONObject plan, long nowMs) throws Exception {
        if (record != null || exists()) throw new CleanupPolicy.Refused("Session already exists");
        CleanupPolicy.validateSnapshot(snapshot, true, nowMs);
        if (!CleanupPolicy.stateDigest(snapshot).equals(plan.optString("state_digest")))
            throw new CleanupPolicy.Refused("Inventory changed before recovery preparation");
        JSONObject items = new JSONObject();
        JSONArray sel = plan.getJSONArray("selected");
        for (int i = 0; i < sel.length(); i++) {
            String n = sel.getString(i);
            items.put(n, new JSONObject().put("before", snapshot.getJSONObject("packages").getJSONObject(n).getInt("enabled")).put("phase", "pending"));
        }
        record = new JSONObject().put("format", 1).put("session", id).put("plan", CleanupPolicy.copy(plan))
                .put("baseline", CleanupPolicy.copy(snapshot)).put("status", "prepared").put("items", items);
        save();
        return record;
    }

    private static List<String> selected(JSONObject plan) throws JSONException {
        List<String> out = new ArrayList<>();
        JSONArray a = plan.getJSONArray("selected");
        for (int i = 0; i < a.length(); i++) out.add(a.getString(i));
        return out;
    }

    JSONObject apply(Tv tv, List<JSONObject> profiles, JSONObject plan, String confirmation, LongSupplier clock, BooleanSupplier stop) throws Exception {
        boolean existing = record != null || exists();
        if (existing) {
            JSONObject r = load();
            boolean allPending = true;
            for (Iterator<String> i = r.getJSONObject("items").keys(); i.hasNext(); )
                if (!"pending".equals(r.getJSONObject("items").getJSONObject(i.next()).optString("phase"))) allPending = false;
            if (!"prepared".equals(r.optString("status")) || !CleanupPolicy.canonical(r.getJSONObject("plan")).equals(CleanupPolicy.canonical(plan)) || !allPending)
                throw new CleanupPolicy.Refused("Session already exists; inspect its result instead of replaying Apply");
        }
        JSONObject current = tv.inspect();
        // Read again at every check: one inspection takes seconds on a TV, so a time taken before it is already wrong.
        long nowMs = clock.getAsLong();
        JSONObject expected = CleanupPolicy.selection(current, profiles, selected(plan), nowMs);
        expected.put("created_at_ms", plan.optLong("created_at_ms"));
        expected.put("confirmation", CleanupPolicy.planDigest(expected));
        long age = nowMs - plan.optLong("created_at_ms");
        if (!(0 <= age && age <= CleanupPolicy.CONFIRM_MS) || !CleanupPolicy.canonical(expected).equals(CleanupPolicy.canonical(plan))
                || !plan.optString("confirmation").equals(confirmation))
            throw new CleanupPolicy.Refused("Review changed or expired; inspect and confirm again");
        if (!existing) prepare(current, plan, nowMs);
        else save();   // reverify both copies before the first command
        JSONObject items = record.getJSONObject("items");
        for (String name : selected(plan)) {
            JSONObject item = items.getJSONObject(name);
            if (stop.getAsBoolean()) {
                record.put("status", "stopped");
                save();
                return record;
            }
            JSONObject fresh = tv.inspect();
            CleanupPolicy.validateSnapshot(fresh, true, clock.getAsLong());
            JSONObject adjusted = CleanupPolicy.copy(fresh);
            for (Iterator<String> i = items.keys(); i.hasNext(); ) {
                String previous = i.next();
                JSONObject info = items.getJSONObject(previous);
                if ("changed".equals(info.optString("phase"))) {
                    if (fresh.getJSONObject("packages").getJSONObject(previous).optInt("enabled") != DISABLED_USER)
                        throw new CleanupPolicy.Refused("An applied state changed externally; stop and reconcile");
                    adjusted.getJSONObject("packages").getJSONObject(previous).put("enabled", info.getInt("before"));
                }
            }
            if (!CleanupPolicy.stateDigest(adjusted).equals(plan.optString("state_digest"))) {
                record.put("status", "conflict");
                save();
                throw new CleanupPolicy.Refused("TV state changed; no further package will be changed");
            }
            if (!CleanupPolicy.protectedReason(name, fresh.getJSONObject("packages").getJSONObject(name), fresh).isEmpty()) {
                record.put("status", "conflict");
                save();
                throw new CleanupPolicy.Refused("An app to switch off is in use; no further package will be changed");
            }
            item.put("phase", "intent");
            record.put("status", "applying");
            save();
            try {
                tv.setEnabled(name, DISABLED_USER);
                JSONObject after = tv.inspect();
                CleanupPolicy.validateSnapshot(after, true, clock.getAsLong());
                JSONObject expectedAfter = CleanupPolicy.copy(fresh);
                expectedAfter.getJSONObject("packages").getJSONObject(name).put("enabled", DISABLED_USER);
                if (!CleanupPolicy.stateDigest(after).equals(CleanupPolicy.stateDigest(expectedAfter)))
                    throw new CleanupPolicy.Refused("Package change or retained TV state was not verified");
            } catch (Exception e) {
                record.put("status", "uncertain");
                save();
                throw e;
            }
            item.put("phase", "changed");
            save();
        }
        record.put("status", "applied");
        save();
        return record;
    }

    JSONObject restore(Tv tv, List<String> chosen, LongSupplier clock) throws Exception {
        JSONObject rec = load();
        JSONObject current = tv.inspect();
        CleanupPolicy.validateSnapshot(current, true, clock.getAsLong());
        JSONObject baseline = rec.getJSONObject("baseline");
        if (!sameDeviceAndHome(current, baseline)) throw new CleanupPolicy.Refused("Device, firmware or Home changed; reconcile before restoration");
        JSONObject items = rec.getJSONObject("items");
        List<String> all = new ArrayList<>();
        for (Iterator<String> i = items.keys(); i.hasNext(); ) all.add(i.next());
        if (chosen == null) chosen = selectedOrder(rec, all);
        if (chosen.isEmpty() || new HashSet<>(chosen).size() != chosen.size() || !all.containsAll(chosen))
            throw new CleanupPolicy.Refused("Restore only recorded session changes");
        for (String name : chosen) {
            JSONObject item = items.getJSONObject(name);
            if ("pending".equals(item.optString("phase"))) continue;
            JSONObject fresh = tv.inspect();
            CleanupPolicy.validateSnapshot(fresh, true, clock.getAsLong());
            if (!sameDeviceAndHome(fresh, baseline)) throw new CleanupPolicy.Refused("Device or Home changed before restoration");
            JSONObject original = baseline.getJSONObject("packages").getJSONObject(name);
            JSONObject actual = fresh.getJSONObject("packages").optJSONObject(name);
            if (actual == null || !String.valueOf(actual.opt("version")).equals(String.valueOf(original.opt("version")))
                    || !String.valueOf(actual.opt("uid")).equals(String.valueOf(original.opt("uid"))))
                throw new CleanupPolicy.Refused("Package identity changed; no blind restoration");
            int before = item.getInt("before");
            if (actual.optInt("enabled", -1) == before) {
                item.put("phase", "restored");
                save();
                continue;
            }
            if (actual.optInt("enabled", -1) != DISABLED_USER) throw new CleanupPolicy.Refused("Package state changed externally; inspect before restoring");
            item.put("phase", "restore-intent");
            save();
            tv.setEnabled(name, before);
            JSONObject after = tv.inspect();
            if (!sameDeviceAndHome(after, baseline) || after.getJSONObject("packages").getJSONObject(name).optInt("enabled", -1) != before)
                throw new CleanupPolicy.Refused("Restoration remains unverified");
            item.put("phase", "restored");
            save();
        }
        boolean done = true;
        for (String n : all) { String ph = items.getJSONObject(n).optString("phase"); if (!ph.equals("pending") && !ph.equals("restored")) done = false; }
        rec.put("status", done ? "restored" : "partially-restored");
        save();
        return rec;
    }

    /** Workflow.check: where each recorded app is now, from a fresh inspection; nothing is changed. */
    JSONObject check(Tv tv) throws Exception {
        load();
        return check(tv.inspect());
    }

    /** The same, from an inspection already made. */
    JSONObject check(JSONObject current) throws Exception {
        JSONObject rec = load();
        JSONObject baseline = rec.getJSONObject("baseline");
        if (!sameDeviceAndHome(current, baseline)) throw new CleanupPolicy.Refused("Reconnect to the original TV and Home before checking results");
        JSONObject out = new JSONObject(), items = rec.getJSONObject("items");
        for (Iterator<String> i = items.keys(); i.hasNext(); ) {
            String name = i.next();
            JSONObject actual = current.getJSONObject("packages").optJSONObject(name), before = baseline.getJSONObject("packages").getJSONObject(name);
            String state;
            if (actual == null || !String.valueOf(actual.opt("uid")).equals(String.valueOf(before.opt("uid")))
                    || !String.valueOf(actual.opt("version")).equals(String.valueOf(before.opt("version")))) state = "unresolved";
            else if (actual.optInt("enabled") == items.getJSONObject(name).getInt("before")) state = "original";
            else if (actual.optInt("enabled") == DISABLED_USER) state = "disabled";
            else state = "unresolved";
            out.put(name, state);
        }
        return new JSONObject().put("status", "checked").put("session", id).put("items", out);
    }

    /** Writes down what a check found: an unanswered change that did happen, and an app that is back as it was (the
     *  person used Settings → Apps → Enable). Nothing is sent to the TV; an unresolved app keeps its record. */
    void settle(JSONObject where) throws Exception {
        JSONObject items = load().getJSONObject("items");
        boolean moved = false, done = true;
        for (Iterator<String> i = items.keys(); i.hasNext(); ) {
            String name = i.next(), state = where.optString(name);
            JSONObject item = items.getJSONObject(name);
            if ("pending".equals(item.optString("phase")) || "restored".equals(item.optString("phase"))) continue;
            String phase = "original".equals(state) ? "restored" : "disabled".equals(state) ? "changed" : item.optString("phase");
            if (!phase.equals(item.optString("phase"))) { item.put("phase", phase); moved = true; }
            if (!"restored".equals(phase)) done = false;
        }
        if (!moved) return;
        record.put("status", done ? "restored" : "partially-restored");
        save();
    }

    /** Homeboard asked for a change and never saw its result. */
    static boolean unanswered(JSONObject item) {
        String phase = item.optString("phase");
        return "intent".equals(phase) || "restore-intent".equals(phase);
    }

    private static List<String> selectedOrder(JSONObject rec, List<String> fallback) throws JSONException {
        JSONArray sel = rec.getJSONObject("plan").optJSONArray("selected");
        if (sel == null) return fallback;
        List<String> out = new ArrayList<>();
        for (int i = 0; i < sel.length(); i++) out.add(sel.getString(i));
        return out;
    }

    private static boolean sameDeviceAndHome(JSONObject a, JSONObject b) {
        return CleanupPolicy.canonical(a.optJSONObject("device")).equals(CleanupPolicy.canonical(b.optJSONObject("device")))
                && a.optString("home").equals(b.optString("home"));
    }
}
