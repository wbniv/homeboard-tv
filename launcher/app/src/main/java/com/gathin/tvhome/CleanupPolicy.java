package com.gathin.tvhome;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * TV cleanup's policy, ported from cleanup/core.py (docs/plans/2026-12-19-tv-cleanup-on-the-tv.md, step 6): what a
 * complete inspection is, which reviewed profile matches, which apps may be offered, and the plan a person confirms.
 * The guards copied from CleanYourTV (vendor/cleanyourtv-cleanup/tools/recovery.py) are here too, unchanged.
 * Nothing here talks to the TV; CleanupInventory reads it and CleanupJournal changes it.
 *
 * <p>Times are epoch milliseconds ({@code collected_at_ms}, {@code created_at_ms}); the Python companion's are seconds.
 * Digests are SHA-256 over canonical JSON (sorted keys, ASCII), as core.py's digest().
 */
final class CleanupPolicy {
    private CleanupPolicy() {}

    /** A refusal: nothing is sent to the TV. The message is for the screen's detail line and the journal. */
    static final class Refused extends Exception {
        Refused(String message) { super(message); }
    }

    // recovery.py, as copied
    static final Pattern PACKAGE_RE = Pattern.compile("[A-Za-z_][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+");
    static final Pattern HOME_RE = Pattern.compile("[A-Za-z_][\\w.]*/[\\w.$]+");
    private static final Set<String> NOT_LAUNCHERS = Set.of("com.google.android.tungsten.setupwraith",
            "com.android.tv.settings", "com.android.settings", "com.android.provision");
    private static final Pattern FALLBACK_HOME_RE = Pattern.compile("/\\S*FallbackHome$");
    private static final Pattern FACTORY_HOME_RE = Pattern.compile("factorytest|factory_test|factorymode", Pattern.CASE_INSENSITIVE);
    private static final Pattern CORE_RE = Pattern.compile("^(android|android\\.ext\\.(services|shared)|com\\.(google\\.)?android\\.sdksandbox|com\\.android\\.location\\.fused|com\\.android\\.systemui|com\\.android\\.shell|com\\.android\\.phone|com\\.android\\.settings|com\\.android\\.tv\\.settings|com\\.(google\\.)?android\\.(permissioncontroller|packageinstaller|ext\\.services|ext\\.shared|modulemetadata)|com\\.google\\.android\\.overlay\\.modules.*|com\\.android\\.providers\\..*|com\\.cltv\\.mal|com\\.mediatek\\.(tis|tv\\.service|tv\\.agent))$");
    private static final Pattern CORE_OK = Pattern.compile("^com\\.android\\.providers\\.(calendar|contacts|userdictionary|blockednumber)$");
    // core.py's stricter V1 list
    private static final Pattern RETAINED = Pattern.compile("launcher|\\.home(?:\\.|$)|cast|airplay|miracast|setup|remote|input|tuner|keyboard|bluetooth|wifi|network|updat|voice|speech|accessib|dream|wallpaper|factory|testmenu", Pattern.CASE_INSENSITIVE);
    static final String[] DEVICE_KEYS = {"id", "manufacturer", "model", "product", "board", "fingerprint"};
    /** A confirmation older than this is refused: inspect and confirm again. */
    static final long CONFIRM_MS = 120_000;

    static boolean core(String name) { return CORE_RE.matcher(name).find() && !CORE_OK.matcher(name).find(); }

    static boolean isChooser(String home) {
        return home != null && !home.isEmpty() && !PACKAGE_RE.matcher(home.split("/", 2)[0]).matches();
    }

    static boolean notALauncher(String home) {
        if (home == null || home.isEmpty()) return false;
        String pkg = home.split("/", 2)[0];
        return NOT_LAUNCHERS.contains(pkg) || FALLBACK_HOME_RE.matcher(home).find() || FACTORY_HOME_RE.matcher(pkg).find();
    }

    // ── Digests ──

    static String digest(Object value) {
        try {
            byte[] h = MessageDigest.getInstance("SHA-256").digest(canonical(value).getBytes(StandardCharsets.US_ASCII));
            StringBuilder b = new StringBuilder();
            for (byte x : h) b.append(String.format("%02x", x & 0xff));
            return b.toString();
        } catch (Exception e) { throw new IllegalStateException(e); }
    }

    static String canonical(Object v) {
        StringBuilder b = new StringBuilder();
        write(b, v);
        return b.toString();
    }

    private static void write(StringBuilder b, Object v) {
        if (v == null || v == JSONObject.NULL) b.append("null");
        else if (v instanceof JSONObject o) {
            List<String> keys = new ArrayList<>();
            for (Iterator<String> i = o.keys(); i.hasNext(); ) keys.add(i.next());
            Collections.sort(keys);
            b.append('{');
            for (int i = 0; i < keys.size(); i++) {
                if (i > 0) b.append(',');
                string(b, keys.get(i)); b.append(':'); write(b, o.opt(keys.get(i)));
            }
            b.append('}');
        } else if (v instanceof JSONArray a) {
            b.append('[');
            for (int i = 0; i < a.length(); i++) { if (i > 0) b.append(','); write(b, a.opt(i)); }
            b.append(']');
        } else if (v instanceof String s) string(b, s);
        else if (v instanceof Boolean || v instanceof Integer || v instanceof Long) b.append(v);
        else if (v instanceof Number n) {
            if (n.doubleValue() == Math.rint(n.doubleValue()) && Math.abs(n.doubleValue()) < 1e15) b.append(n.longValue());
            else throw new IllegalArgumentException("no fractional numbers in a digest");
        } else throw new IllegalArgumentException("not JSON: " + v.getClass());
    }

    private static void string(StringBuilder b, String s) {
        b.append('"');
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"': b.append("\\\""); break;
                case '\\': b.append("\\\\"); break;
                case '\n': b.append("\\n"); break;
                case '\r': b.append("\\r"); break;
                case '\t': b.append("\\t"); break;
                case '\b': b.append("\\b"); break;
                case '\f': b.append("\\f"); break;
                default:
                    if (c < 0x20 || c > 0x7e) b.append(String.format("\\u%04x", (int) c));
                    else b.append(c);
            }
        }
        b.append('"');
    }

    static JSONObject copy(JSONObject o) {
        try { return new JSONObject(o.toString()); } catch (JSONException e) { throw new IllegalStateException(e); }
    }

    // ── Snapshots ──

    /** core.py validate_snapshot: a complete, verified, user-0 inventory, fresh unless fresh is false. */
    static JSONObject validateSnapshot(JSONObject s, boolean fresh, long nowMs) throws Refused {
        if (s == null || s.optInt("format", -1) != 1 || s.optInt("user", -1) != 0 || !(s.opt("user") instanceof Integer))
            throw new Refused("A complete user-0 inventory is required");
        JSONObject device = s.optJSONObject("device");
        if (device == null) throw new Refused("Missing verified device field: id");
        for (String k : DEVICE_KEYS) {
            Object v = device.opt(k);
            if (!(v instanceof String) || ((String) v).trim().isEmpty()) throw new Refused("Missing verified device field: " + k);
        }
        if (!Boolean.TRUE.equals(s.opt("identity_verified"))) throw new Refused("Device identity has not been verified");
        long age = nowMs - s.optLong("collected_at_ms", 0);
        if (fresh && !(-5_000 <= age && age <= 300_000)) throw new Refused("Inspect the TV again; inventory is stale");
        Object homeValue = s.opt("home");
        String home = homeValue instanceof String ? (String) homeValue : null;
        if (home == null || !HOME_RE.matcher(home).matches() || notALauncher(home) || isChooser(home))
            throw new Refused("Default Home could not be verified");
        JSONObject packages = s.optJSONObject("packages");
        if (packages == null || packages.length() == 0) throw new Refused("Package inventory is incomplete");
        for (Iterator<String> i = packages.keys(); i.hasNext(); ) {
            String name = i.next();
            JSONObject item = packages.optJSONObject(name);
            // The framework itself is "android", on every TV; only the inventory may name it, never a profile or a change.
            if (!(name.equals("android") || PACKAGE_RE.matcher(name).matches()) || item == null) throw new Refused("Invalid package inventory: " + name);
            Object enabled = item.opt("enabled");
            if (!(enabled instanceof Integer) || (Integer) enabled < 0 || (Integer) enabled > 4)
                throw new Refused("Exact enabled-setting value missing for " + name);
            Object uid = item.opt("uid");
            Object version = item.opt("version");
            if (!(uid instanceof Integer) || (Integer) uid < 0 || version == null || String.valueOf(version).isEmpty())
                throw new Refused("Package identity missing for " + name);
        }
        if (!packages.has(home.split("/", 2)[0])) throw new Refused("Default Home is missing from inventory");
        return s;
    }

    static String stateDigest(JSONObject snapshot) {
        JSONObject o = new JSONObject();
        try {
            for (String k : new String[]{"device", "user", "home"}) o.put(k, snapshot.opt(k));
            // Which apps happen to run changes by itself between two inspections; a chosen app that runs is refused by
            // protectedReason instead.
            JSONObject packages = snapshot.optJSONObject("packages") == null ? new JSONObject() : copy(snapshot.optJSONObject("packages"));
            for (Iterator<String> i = packages.keys(); i.hasNext(); ) {
                JSONObject item = packages.getJSONObject(i.next());
                JSONArray roles = new JSONArray();
                for (int r = 0; r < item.getJSONArray("roles").length(); r++)
                    if (!"active process".equals(item.getJSONArray("roles").getString(r))) roles.put(item.getJSONArray("roles").getString(r));
                item.put("roles", roles);
            }
            o.put("packages", packages);
        } catch (JSONException e) { throw new IllegalStateException(e); }
        return digest(o);
    }

    /** Why Android's Settings would not offer Enable for an app; "" when it would. The screens say it in plain words. */
    static final String WAY_BACK_INSTALLED = "Settings cannot switch it back on: it did not come with the TV",
            WAY_BACK_PLATFORM_KEY = "Settings cannot switch it back on: it is signed with the TV maker's system key",
            WAY_BACK_ESSENTIAL = "Settings cannot switch it back on: Android needs it and gives it no button",
            WAY_BACK_UNREADABLE = "Settings may not be able to switch it back on: Homeboard could not read how it was installed and signed";

    /**
     * core.py ESSENTIAL_RE, SettingsLib's isEssentialPackage: Android gives these no Disable button whoever signed them.
     * "provision" is a guess: the setup package is essential too, but each maker chooses its name. Android's own setting
     * names it (setup_package on the "android" item); that is used as well when the TV gave it.
     */
    private static final Pattern ESSENTIAL = Pattern.compile("(?:^|\\.)(?:permissioncontroller|printspooler|ext\\.services|ext\\.shared)$|provision", Pattern.CASE_INSENSITIVE);

    /** Any of the reasons Settings could not switch an app back on. */
    static boolean saysNoWayBack(String reason) {
        return reason.equals(WAY_BACK_INSTALLED) || reason.equals(WAY_BACK_PLATFORM_KEY) || reason.equals(WAY_BACK_ESSENTIAL) || reason.equals(WAY_BACK_UNREADABLE);
    }

    /**
     * core.py way_back: TV Settings shows Disable and Enable for an app that came with the TV, does not share a signature
     * with the "android" package and is not essential (EnableDisablePreference, android14). Android prints 32-bit hashes of the
     * certificates: different hashes are always different certificates, and an equal hash refuses.
     */
    static String noWayBack(String name, JSONObject item, JSONObject platform) {
        Set<String> own = hashes(item), system = hashes(platform);
        if (!(item.opt("came_with_tv") instanceof Boolean) || own.isEmpty() || system.isEmpty()) return WAY_BACK_UNREADABLE;
        if (!item.optBoolean("came_with_tv")) return WAY_BACK_INSTALLED;
        own.retainAll(system);
        if (!own.isEmpty()) return WAY_BACK_PLATFORM_KEY;
        return ESSENTIAL.matcher(name).find() || name.equals(platform.optString("setup_package")) ? WAY_BACK_ESSENTIAL : "";
    }

    private static Set<String> hashes(JSONObject item) {
        Set<String> out = new HashSet<>();
        JSONArray a = item == null ? null : item.optJSONArray("signatures");
        for (int i = 0; a != null && i < a.length(); i++) {
            if (!(a.opt(i) instanceof String) || a.optString(i).isEmpty()) return new HashSet<>();
            out.add(a.optString(i));
        }
        return out;
    }

    static String protectedReason(String name, JSONObject item, JSONObject snapshot) {
        return protectedReason(name, item, snapshot, CleanupRehearsalApp.NAME);
    }

    /** core.py protected_reason: why an app is kept, or "" when it may be offered. */
    static String protectedReason(String name, JSONObject item, JSONObject snapshot, String rehearsal) {
        if (core(name)) return "Protected by CleanYourTV core-package guards";
        if (name.equals("android") || name.startsWith("android.") || name.startsWith("com.android.") || name.startsWith("com.google.")
                || name.startsWith("net.biohack.homeboard") || name.startsWith("com.gathin.tvhome"))
            return "Android, Google services or Homeboard are kept in this release";
        JSONArray roles = item.optJSONArray("roles");
        if (name.equals(snapshot.optString("home").split("/", 2)[0]) || (roles != null && roles.length() > 0))
            return "Provides Home or another retained TV function";
        if (item.optInt("uid") < 10000) return "Privileged Android UID is protected";
        String way = noWayBack(name, item, snapshot.optJSONObject("packages").optJSONObject("android"));
        if (!way.isEmpty() && !(name.equals(rehearsal) && way.equals(WAY_BACK_INSTALLED))) return way;
        if (RETAINED.matcher(name).find()) return "May provide a retained TV or recovery function";
        if (!Boolean.TRUE.equals(item.opt("dependencies_verified"))) return "Dependencies have not been reviewed";
        int sharing = 0;
        JSONObject packages = snapshot.optJSONObject("packages");
        for (Iterator<String> i = packages.keys(); i.hasNext(); ) if (packages.optJSONObject(i.next()).optInt("uid") == item.optInt("uid")) sharing++;
        if (sharing != 1) return "Shared package UID; dependency is not isolated";
        int enabled = item.optInt("enabled");
        if (enabled != 0 && enabled != 1) return "Already disabled; preserve its current state";
        return "";
    }

    private static final String[] MATCH_KEYS = {"manufacturer", "model", "product", "board", "fingerprint"};

    /** core.py profile_matches: an approved profile naming all five fields exactly; it may also pin one TV's serial. */
    static boolean profileMatches(JSONObject profile, JSONObject device) {
        JSONObject match = profile.optJSONObject("match");
        if (!Boolean.TRUE.equals(profile.opt("approved")) || match == null) return false;
        for (String k : MATCH_KEYS) if (!match.has(k)) return false;
        if (match.length() != MATCH_KEYS.length + (match.has("id") ? 1 : 0)) return false;
        for (java.util.Iterator<String> i = match.keys(); i.hasNext(); ) {
            String k = i.next();
            Object v = match.opt(k);
            if (!(v instanceof String) || ((String) v).trim().isEmpty() || !v.equals(device.opt(k))) return false;
        }
        return true;
    }

    /** core.py review: scan-only without exactly one approved profile matching this device and firmware. */
    static JSONObject review(JSONObject snapshot, List<JSONObject> profiles, long nowMs) throws Refused {
        validateSnapshot(snapshot, true, nowMs);
        try {
            JSONObject device = snapshot.getJSONObject("device");
            List<JSONObject> matches = new ArrayList<>();
            for (JSONObject p : profiles) {
                if (profileMatches(p, device)) matches.add(p);
            }
            if (matches.size() != 1) {
                return new JSONObject().put("status", "scan-only").put("reason", "No exact reviewed profile for this device and firmware")
                        .put("device", device).put("candidates", new JSONArray()).put("kept", new JSONArray()).put("apply_available", false);
            }
            JSONObject profile = matches.get(0);
            if (profile.optString("revision").isEmpty() || profile.optString("source_commit").isEmpty())
                throw new Refused("Profile provenance is missing");
            JSONArray candidates = new JSONArray(), kept = new JSONArray();
            Set<String> seen = new HashSet<>();
            JSONArray entries = profile.optJSONArray("packages");
            JSONObject packages = snapshot.getJSONObject("packages");
            for (int i = 0; entries != null && i < entries.length(); i++) {
                JSONObject item = entries.getJSONObject(i);
                String name = item.optString("package");
                if (!PACKAGE_RE.matcher(name).matches() || item.optString("reason").isEmpty() || item.optString("label").isEmpty())
                    throw new Refused("Reviewed package entry is incomplete");
                if (!packages.has(name)) { kept.put(new JSONObject().put("package", name).put("reason", "Not installed for user 0")); continue; }
                String blocked = protectedReason(name, packages.getJSONObject(name), snapshot);
                if (!blocked.isEmpty()) kept.put(new JSONObject().put("package", name).put("label", item.optString("label")).put("reason", blocked));
                else {
                    if (!seen.add(name)) throw new Refused("Duplicate package in profile");
                    candidates.put(copy(item).put("selected", false));
                }
            }
            return new JSONObject().put("status", "review").put("reason", candidates.length() > 0 ? "" : "Nothing recommended for this TV")
                    .put("device", device).put("profile_revision", profile.getString("revision"))
                    .put("profile_digest", digest(profile)).put("state_digest", stateDigest(snapshot))
                    .put("created_at_ms", nowMs).put("candidates", candidates).put("kept", kept).put("apply_available", false);
        } catch (JSONException e) { throw new Refused("Invalid profile or inventory"); }
    }

    /** core.py selection: 1–8 distinct, eligible apps; the plan carries the digest the person confirms. */
    static JSONObject selection(JSONObject snapshot, List<JSONObject> profiles, List<String> chosen, long nowMs) throws Refused {
        JSONObject result = review(snapshot, profiles, nowMs);
        Set<String> allowed = new HashSet<>();
        JSONArray candidates = result.optJSONArray("candidates");
        for (int i = 0; i < candidates.length(); i++) allowed.add(candidates.optJSONObject(i).optString("package"));
        if (chosen == null || chosen.isEmpty() || chosen.size() > 8 || new HashSet<>(chosen).size() != chosen.size() || !allowed.containsAll(chosen))
            throw new Refused("Choose 1–8 reviewed, eligible packages");
        try {
            JSONObject plan = new JSONObject();
            for (String k : new String[]{"device", "profile_revision", "profile_digest", "state_digest", "created_at_ms"}) plan.put(k, result.get(k));
            plan.put("selected", new JSONArray(chosen));
            plan.put("confirmation", digest(plan));
            return plan;
        } catch (JSONException e) { throw new Refused("Invalid review"); }
    }

    /** The digest a plan's confirmation must equal: every field but the confirmation itself. */
    static String planDigest(JSONObject plan) {
        JSONObject p = copy(plan);
        p.remove("confirmation");
        return digest(p);
    }
}
