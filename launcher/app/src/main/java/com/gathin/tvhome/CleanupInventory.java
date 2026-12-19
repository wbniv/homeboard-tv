package com.gathin.tvhome;

import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Read-only inspection of this TV and the one change cleanup makes, ported from cleanup/inventory.py
 * (docs/plans/2026-12-19-tv-cleanup-on-the-tv.md, step 6). Every command goes through {@link CleanupCommands}; missing
 * facts never imply eligibility.
 */
final class CleanupInventory implements CleanupJournal.Tv {
    private static final Pattern LISTED = Pattern.compile("package:([A-Za-z0-9_.]+)");
    private static final Pattern SECTION = Pattern.compile("(?m)^\\s{2}Package \\[([^\\]]+)\\].*$");
    private static final Pattern UID = Pattern.compile("(?m)^\\s+(?:userId|appId)=(\\d+)\\b");
    private static final Pattern VERSION = Pattern.compile("\\bversionCode=(\\d+)\\b");
    private static final Pattern USER0 = Pattern.compile("(?m)^\\s+User 0:\\s*([^\\n]+)");
    private static final Pattern ENABLED = Pattern.compile("\\benabled=([0-4])\\b");

    private static final Pattern FLAGS = Pattern.compile("(?m)^\\s+(?:flags|pkgFlags)=\\[([^\\]\\n]*)\\]");
    private static final Pattern SIGNATURES = Pattern.compile("(?m)^\\s+signatures=PackageSignatures\\{\\S+ version:-?\\d+, signatures:\\[([^\\]\\n]*)\\](?:, past signatures:\\[([^\\]\\n]*)\\])?");

    private final CleanupCommands commands;
    private final List<JSONObject> profiles;
    private final java.util.function.LongSupplier clock;
    /** The identity of the first inspection: a change between calls means another TV, or new firmware. */
    private JSONObject connected;

    CleanupInventory(CleanupCommands commands, List<JSONObject> profiles, java.util.function.LongSupplier clock) {
        this.commands = commands;
        this.profiles = profiles;
        this.clock = clock;
    }

    /** inventory.py came_with_tv: preinstalled, updated since or not; null when unreadable. */
    private static Object cameWithTv(String body) {
        Matcher flags = FLAGS.matcher(body);
        if (!flags.find() || flags.group(1).trim().isEmpty()) return JSONObject.NULL;
        List<String> set = java.util.Arrays.asList(flags.group(1).trim().split("\\s+"));
        return set.contains("SYSTEM") || set.contains("UPDATED_SYSTEM_APP");
    }

    /** inventory.py signatures: hashes of every certificate the app is or was signed with; empty when unreadable. */
    private static JSONArray signatures(String body) {
        Matcher found = SIGNATURES.matcher(body);
        java.util.TreeSet<String> hashes = new java.util.TreeSet<>();
        if (!found.find()) return new JSONArray();
        for (String group : new String[]{found.group(1), found.group(2)}) {
            if (group == null || group.isEmpty()) continue;
            for (String part : group.split(",", -1)) {
                String hash = part.trim().split("\\s+")[0];
                if (!hash.matches("[0-9a-f]{1,8}")) return new JSONArray();
                hashes.add(hash);
            }
        }
        return new JSONArray(hashes);
    }

    /** inventory.py parse_packages: exact state for every listed package, or a refusal. */
    static JSONObject parsePackages(String listing, String dump) throws Exception {
        Set<String> names = new HashSet<>();
        for (String line : listing.split("\n")) {
            if (line.trim().isEmpty()) continue;
            Matcher m = LISTED.matcher(line.trim());
            if (!m.matches()) throw new CleanupPolicy.Refused("Incomplete installed-package list");
            names.add(m.group(1));
        }
        JSONObject result = new JSONObject();
        dump = packagesSection(dump);
        Matcher sections = SECTION.matcher(dump);
        String name = null;
        int bodyStart = 0;
        while (true) {
            boolean more = sections.find();
            if (name != null) {
                String body = dump.substring(bodyStart, more ? sections.start() : dump.length());
                if (names.contains(name)) {
                    Matcher uid = UID.matcher(body), version = VERSION.matcher(body), user = USER0.matcher(body);
                    boolean hasUid = uid.find(), hasVersion = version.find(), hasUser = user.find();
                    Matcher enabled = hasUser ? ENABLED.matcher(user.group(1)) : null;
                    boolean hasEnabled = enabled != null && enabled.find();
                    if (!hasUid || !hasVersion || !hasEnabled || !user.group(1).contains("installed=true"))
                        throw new CleanupPolicy.Refused("Exact package state unavailable: " + name);
                    if (result.has(name)) throw new CleanupPolicy.Refused("Duplicate package state");
                    result.put(name, new JSONObject().put("uid", Integer.parseInt(uid.group(1))).put("version", version.group(1))
                            .put("enabled", Integer.parseInt(enabled.group(1))).put("roles", new JSONArray()).put("dependencies_verified", false)
                            .put("came_with_tv", cameWithTv(body)).put("signatures", signatures(body)));
                }
            }
            if (!more) break;
            name = sections.group(1);
            bodyStart = sections.end();
        }
        Set<String> got = new HashSet<>();
        for (Iterator<String> i = result.keys(); i.hasNext(); ) got.add(i.next());
        if (names.isEmpty() || !got.equals(names)) throw new CleanupPolicy.Refused("Package inventory is incomplete");
        return result;
    }

    /** Only the "Packages:" section: "Hidden system packages:" lists the factory copy of each updated system app again. */
    private static String packagesSection(String dump) {
        StringBuilder kept = new StringBuilder();
        boolean inside = false;
        for (String line : dump.split("\\r?\\n")) {
            if (!line.isEmpty() && !Character.isWhitespace(line.charAt(0))) inside = line.trim().equals("Packages:");
            else if (inside) kept.append(line).append('\n');
        }
        return kept.toString();
    }

    private String run(CleanupCommands.Command c) throws Exception { return commands.run(c).trim(); }

    /** The identity this TV gives now; inspect() refuses when it changes while collecting. */
    JSONObject identity() throws Exception {
        String features = run(CleanupCommands.Command.FEATURES);
        if (!features.contains("feature:android.software.leanback") && !features.contains("feature:android.hardware.type.television"))
            throw new CleanupPolicy.Refused("This connection does not identify an Android TV");
        JSONObject device = new JSONObject()
                .put("id", run(CleanupCommands.Command.SERIAL)).put("manufacturer", run(CleanupCommands.Command.MANUFACTURER))
                .put("model", run(CleanupCommands.Command.MODEL)).put("product", run(CleanupCommands.Command.PRODUCT))
                .put("board", run(CleanupCommands.Command.BOARD)).put("fingerprint", run(CleanupCommands.Command.FINGERPRINT));
        for (String k : new String[]{"id", "model", "fingerprint"})
            if (device.optString(k).isEmpty()) throw new CleanupPolicy.Refused("TV identity is incomplete");
        return device;
    }

    @Override public JSONObject inspect() throws Exception {
        JSONObject device = identity();
        sameTv(device);
        if (!"0".equals(run(CleanupCommands.Command.CURRENT_USER))) throw new CleanupPolicy.Refused("Cleanup supports the primary TV user only");
        JSONObject packages = parsePackages(run(CleanupCommands.Command.PACKAGES), commands.run(CleanupCommands.Command.PACKAGE_DUMP));
        String[] homeLines = run(CleanupCommands.Command.HOME).split("\n");
        String home = homeLines[homeLines.length - 1].trim();
        String launchers = run(CleanupCommands.Command.LAUNCHERS);
        for (String component : (launchers + "\n" + home).split("\n")) {
            String pkg = component.trim().split("/", 2)[0];
            if (packages.has(pkg)) packages.getJSONObject(pkg).getJSONArray("roles").put("home");
        }
        // All processes, not just the visible activity, are retained.
        String[] processes = run(CleanupCommands.Command.PROCESSES).split("\n");
        if (processes.length == 0 || !processes[0].trim().split("\\s+")[0].equals("UID") || processes[0].trim().split("\\s+").length != 2)
            throw new CleanupPolicy.Refused("Active processes could not be verified");
        Set<Integer> active = new HashSet<>();
        for (int i = 1; i < processes.length; i++) {
            String[] parts = processes[i].trim().split("\\s+", 2);
            if (parts.length != 2 || !parts[0].matches("\\d+")) throw new CleanupPolicy.Refused("Active process ownership unavailable");
            active.add(Integer.parseInt(parts[0]) % 100000);
        }
        for (Iterator<String> i = packages.keys(); i.hasNext(); ) {
            JSONObject item = packages.getJSONObject(i.next());
            if (active.contains(item.getInt("uid") % 100000)) item.getJSONArray("roles").put("active process");
        }
        // Dependency eligibility comes only from an exact reviewed profile, never from a name or the screen.
        for (JSONObject profile : profiles) {
            if (!CleanupPolicy.profileMatches(profile, device)) continue;
            JSONArray entries = profile.optJSONArray("packages");
            for (int i = 0; entries != null && i < entries.length(); i++) {
                JSONObject entry = entries.getJSONObject(i);
                JSONObject item = packages.optJSONObject(entry.optString("package"));
                if (item != null && Boolean.TRUE.equals(entry.opt("dependencies_reviewed")) && entry.optString("version").equals(item.optString("version")))
                    item.put("dependencies_verified", true);
            }
        }
        if (!CleanupPolicy.canonical(identity()).equals(CleanupPolicy.canonical(device))) throw new CleanupPolicy.Refused("TV changed during collection");
        String setup = setupPackage();
        if (!setup.isEmpty() && packages.has("android")) packages.getJSONObject("android").put("setup_package", setup);
        long now = clock.getAsLong();
        JSONObject snapshot = new JSONObject().put("format", 1).put("user", 0).put("identity_verified", true)
                .put("collected_at_ms", now).put("device", device).put("home", home).put("packages", packages);
        return CleanupPolicy.validateSnapshot(snapshot, true, now);
    }

    /** The app Android itself names as this TV's setup app, which Settings never lets anyone disable; empty when it names none. */
    static String setupPackage() {
        try {
            android.content.res.Resources r = android.content.res.Resources.getSystem();
            int id = r.getIdentifier("config_deviceProvisioningPackage", "string", "android");
            return id == 0 ? "" : r.getString(id).trim();
        } catch (RuntimeException unknown) { return ""; }   // the guess by name still holds
    }

    private void sameTv(JSONObject device) throws CleanupPolicy.Refused {
        if (connected == null) { connected = device; return; }
        if (!connected.optString("id").equals(device.optString("id")) || !connected.optString("fingerprint").equals(device.optString("fingerprint")))
            throw new CleanupPolicy.Refused("TV identity changed");
    }

    /** 0 Android's default, 1 enabled, 3 switched off for user 0: the only states cleanup ever sets. */
    @Override public void setEnabled(String name, int state) throws Exception {
        if (!name.matches("[A-Za-z0-9_]+(?:\\.[A-Za-z0-9_]+)+") || (state != 0 && state != 1 && state != 3))
            throw new CleanupPolicy.Refused("Invalid package operation");
        sameTv(identity());
        CleanupCommands.Command c = state == 3 ? CleanupCommands.Command.DISABLE : state == 1 ? CleanupCommands.Command.ENABLE : CleanupCommands.Command.DEFAULT_STATE;
        commands.run(c, name);
    }
}
