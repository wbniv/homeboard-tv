package com.gathin.tvhome;

import java.io.File;
import java.net.ConnectException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;

/**
 * Verification step 5 of docs/plans/2026-12-19-tv-cleanup-on-the-tv.md: the Java policy and journal pass every case of
 * cleanup/tests/test_core.py and test_workflow.py, read from the same JSON fixture (cleanup/tests/fixtures/core.json).
 * Each test names the Python case it ports.
 */
public class CleanupPolicyTest {
    @Rule public TemporaryFolder tmp = new TemporaryFolder();
    private static final Path FIXTURE = Path.of("../../cleanup/tests/fixtures/core.json");
    private JSONObject fixture;
    private FakeTv tv;
    private JSONObject profile;
    private List<JSONObject> profiles;

    /** test_core.py's TV: exact state, a call log, and a connection that can drop before or after the effect. */
    final class FakeTv implements CleanupJournal.Tv {
        JSONObject state;
        final List<String> calls = new ArrayList<>();
        String fail;
        /** How long one inspection takes: about 4 s on a Chromecast HD. */
        long tick, elapsed;
        long clock() { return System.currentTimeMillis() + elapsed; }
        FakeTv() throws Exception { state = new JSONObject(fixture.getJSONObject("tv").toString()); }
        @Override public JSONObject inspect() throws Exception {
            elapsed += tick;
            return new JSONObject(state.toString()).put("collected_at_ms", clock());
        }
        @Override public void setEnabled(String name, int s) throws Exception {
            calls.add(name + "=" + s);
            if ("before".equals(fail)) throw new ConnectException("Lost before effect");
            state.getJSONObject("packages").getJSONObject(name).put("enabled", s);
            if ("after".equals(fail)) throw new ConnectException("Lost after effect, before acknowledgement");
        }
        JSONObject pkg(String name) throws Exception { return state.getJSONObject("packages").getJSONObject(name); }
    }

    @Before public void setUp() throws Exception {
        fixture = new JSONObject(new String(Files.readAllBytes(FIXTURE), StandardCharsets.UTF_8));
        fresh();
    }

    private void fresh() throws Exception {
        tv = new FakeTv();
        profile = new JSONObject(fixture.getJSONObject("core_profile").toString()).put("match", new JSONObject(tv.state.getJSONObject("device").toString()));
        profiles = List.of(profile);
    }

    private static long now() { return System.currentTimeMillis(); }

    private int journalCount = 0;
    private CleanupJournal session() throws Exception {
        File root = tmp.newFolder("journal" + (journalCount++));
        return new CleanupJournal(new File(root, "primary"), new File(root, "recovery-copy"), null);
    }

    private List<String> names(JSONArray a) throws Exception { List<String> o = new ArrayList<>(); for (int i = 0; i < a.length(); i++) o.add(a.getString(i)); return o; }

    private JSONObject plan(List<String> chosen) throws Exception {
        return CleanupPolicy.selection(tv.inspect(), profiles, chosen == null ? names(fixture.getJSONArray("default_plan")) : chosen, now());
    }

    // test_a_profile_names_the_exact_build_and_may_pin_one_tv
    @Test public void aProfileNamesTheExactBuildAndMayPinOneTv() throws Exception {
        JSONArray cases = fixture.getJSONArray("match_cases");
        assertTrue(cases.length() >= 8);
        for (int i = 0; i < cases.length(); i++) {
            JSONObject c = cases.getJSONObject(i);
            JSONObject p = new JSONObject(fixture.getJSONObject("core_profile").toString()).put("match", c.getJSONObject("match"));
            assertEquals(c.getString("why"), c.getBoolean("matches"), CleanupPolicy.profileMatches(p, tv.state.getJSONObject("device")));
        }
    }

    private static void assertRefused(ThrowingRunnable r) {
        try { r.run(); fail("expected a refusal"); }
        catch (CleanupPolicy.Refused expected) { /* refused */ }
        catch (Exception other) { throw new AssertionError("expected a refusal, got " + other, other); }
    }
    interface ThrowingRunnable { void run() throws Exception; }

    // test_unknown_and_ambiguous_profiles_are_read_only
    @Test public void unknownAndAmbiguousProfilesAreReadOnly() throws Exception {
        for (List<JSONObject> ps : List.of(List.<JSONObject>of(), List.of(profile, profile))) {
            JSONObject r = CleanupPolicy.review(tv.inspect(), ps, now());
            assertEquals("scan-only", r.getString("status"));
            assertFalse(r.getBoolean("apply_available"));
            assertEquals(0, r.getJSONArray("candidates").length());
        }
        assertEquals(List.of(), tv.calls);
    }

    // test_every_candidate_starts_unselected_and_existing_disabled_is_kept
    @Test public void everyCandidateStartsUnselectedAndExistingDisabledIsKept() throws Exception {
        JSONObject r = CleanupPolicy.review(tv.inspect(), profiles, now());
        JSONArray c = r.getJSONArray("candidates");
        for (int i = 0; i < c.length(); i++) assertFalse(c.getJSONObject(i).getBoolean("selected"));
        JSONArray kept = r.getJSONArray("kept");
        assertEquals(1, kept.length());
        assertEquals("org.example.alreadyoff", kept.getJSONObject(0).getString("package"));
        assertRefused(() -> plan(List.of("org.example.alreadyoff")));
    }

    // test_copied_guards_and_stricter_retained_services
    @Test public void copiedGuardsAndStricterRetainedServices() throws Exception {
        JSONObject s = tv.inspect();
        JSONArray protectedNames = fixture.getJSONArray("protected_names");
        for (int i = 0; i < protectedNames.length(); i++) {
            String name = protectedNames.getString(i);
            assertFalse(name, CleanupPolicy.protectedReason(name, s.getJSONObject("packages").getJSONObject("org.example.promotions"), s).isEmpty());
        }
        tv.pkg("org.example.promotions").put("uid", 10003);
        JSONObject again = tv.inspect();
        assertTrue(CleanupPolicy.protectedReason("org.example.promotions", tv.pkg("org.example.promotions"), again).contains("Shared"));
    }

    // test_apply_and_individual_then_complete_restore_preserve_exact_states
    @Test public void applyAndIndividualThenCompleteRestorePreserveExactStates() throws Exception {
        String before = CleanupPolicy.canonical(tv.state);
        CleanupJournal s = session(); JSONObject p = plan(null);
        assertEquals("applied", s.apply(tv, profiles, p, p.getString("confirmation"), CleanupPolicyTest::now, () -> false).getString("status"));
        assertEquals(3, tv.pkg("org.example.promotions").getInt("enabled"));
        assertEquals("partially-restored", s.restore(tv, List.of("org.example.promotions"), CleanupPolicyTest::now).getString("status"));
        assertEquals("restored", s.restore(tv, null, CleanupPolicyTest::now).getString("status"));
        assertEquals(before, CleanupPolicy.canonical(tv.state));
        assertFalse(tv.calls.contains("org.example.alreadyoff=1"));
    }

    // test_no_mutation_when_either_backup_fails
    @Test public void noMutationWhenEitherBackupFails() throws Exception {
        for (String failing : new String[]{"primary", "recovery-copy"}) {
            fresh();
            File root = tmp.newFolder("disk-full-" + failing);
            CleanupJournal s = new CleanupJournal(new File(root, "primary"), new File(root, "recovery-copy"), null) {
                @Override void writeDurable(File path, JSONObject value) throws Exception {
                    if (path.getParentFile().getName().equals(failing)) throw new java.io.IOException("Recovery disk full");
                    super.writeDurable(path, value);
                }
            };
            JSONObject p = plan(null);
            assertThrows(java.io.IOException.class, () -> s.apply(tv, profiles, p, p.getString("confirmation"), CleanupPolicyTest::now, () -> false));
            assertEquals(List.of(), tv.calls);
        }
    }

    // test_confirmation_expiry_and_changed_inventory
    @Test public void confirmationExpiryAndChangedInventory() throws Exception {
        for (String change : new String[]{"confirmation", "expiry", "inventory", "firmware"}) {
            fresh();
            JSONObject p = plan(null); CleanupJournal s = session();
            String confirmation = change.equals("confirmation") ? "wrong" : p.getString("confirmation");
            long at = change.equals("expiry") ? now() + 121_000 : now();
            if (change.equals("inventory")) tv.pkg("org.example.promotions").put("version", "2");
            if (change.equals("firmware")) tv.state.getJSONObject("device").put("fingerprint", "changed");
            assertRefused(() -> s.apply(tv, profiles, p, confirmation, () -> at, () -> false));
            assertEquals(change, List.of(), tv.calls);
        }
    }

    // test_command_unknown_outcome_restores_after_process_restart
    @Test public void commandUnknownOutcomeRestoresAfterProcessRestart() throws Exception {
        String before = CleanupPolicy.canonical(tv.state);
        CleanupJournal s = session(); JSONObject p = plan(null);
        tv.fail = "after";
        assertThrows(ConnectException.class, () -> s.apply(tv, profiles, p, p.getString("confirmation"), CleanupPolicyTest::now, () -> false));
        assertEquals("uncertain", s.record.getString("status"));
        assertEquals(1, tv.calls.size());
        tv.fail = null;
        CleanupJournal restarted = new CleanupJournal(s.primary, s.mirror, s.id);
        assertEquals("restored", restarted.restore(tv, null, CleanupPolicyTest::now).getString("status"));
        assertEquals(before, CleanupPolicy.canonical(tv.state));
        assertRefused(() -> restarted.apply(tv, profiles, p, p.getString("confirmation"), CleanupPolicyTest::now, () -> false));
    }

    // test_failure_before_effect_does_not_enable_or_disable_unattempted_apps
    @Test public void failureBeforeEffectDoesNotTouchUnattemptedApps() throws Exception {
        CleanupJournal s = session(); JSONObject p = plan(null); tv.fail = "before";
        assertThrows(ConnectException.class, () -> s.apply(tv, profiles, p, p.getString("confirmation"), CleanupPolicyTest::now, () -> false));
        tv.fail = null;
        s.restore(tv, null, CleanupPolicyTest::now);
        assertEquals(1, tv.calls.size());
    }

    // test_cancellation_stops_before_next_package
    @Test public void cancellationStopsBeforeNextPackage() throws Exception {
        CleanupJournal s = session(); JSONObject p = plan(null);
        s.apply(tv, profiles, p, p.getString("confirmation"), CleanupPolicyTest::now, () -> tv.calls.size() == 1);
        assertEquals("stopped", s.record.getString("status"));
        assertEquals(List.of("org.example.promotions=3"), tv.calls);
        s.restore(tv, null, CleanupPolicyTest::now);
    }

    // test_no_missing_record_or_blanket_enable_fallback
    @Test public void noMissingRecordOrBlanketEnableFallback() throws Exception {
        CleanupJournal s = session();
        assertThrows(java.io.FileNotFoundException.class, () -> s.restore(tv, null, CleanupPolicyTest::now));
        assertEquals(List.of(), tv.calls);
    }

    // test_corrupt_or_mismatched_record_refuses
    @Test public void corruptOrMismatchedRecordRefuses() throws Exception {
        CleanupJournal s = session(); JSONObject p = plan(null);
        s.apply(tv, profiles, p, p.getString("confirmation"), CleanupPolicyTest::now, () -> false);
        Files.write(new File(s.mirror, s.id + ".json").toPath(), "{}".getBytes(StandardCharsets.UTF_8));
        int count = tv.calls.size();
        assertRefused(() -> s.restore(tv, null, CleanupPolicyTest::now));
        assertEquals(count, tv.calls.size());
    }

    // test_external_home_package_or_enabled_state_changes_refuse_restore
    @Test public void externalHomePackageOrEnabledStateChangesRefuseRestore() throws Exception {
        for (String target : new String[]{"home", "version", "enabled"}) {
            fresh();
            CleanupJournal s = session(); JSONObject p = plan(null);
            s.apply(tv, profiles, p, p.getString("confirmation"), CleanupPolicyTest::now, () -> false);
            int count = tv.calls.size();
            if (target.equals("home")) tv.state.put("home", "com.vendor.home/.Home");
            else if (target.equals("version")) tv.pkg("org.example.promotions").put("version", "changed");
            else tv.pkg("org.example.promotions").put("enabled", 2);
            assertRefused(() -> s.restore(tv, null, CleanupPolicyTest::now));
            assertEquals(target, count, tv.calls.size());
        }
    }

    // test_source_files_match_pinned_hashes: the Java copy of CleanYourTV's guards matches the pinned recovery.py.
    @Test public void copiedGuardsMatchThePinnedRecoverySource() throws Exception {
        String recovery = new String(Files.readAllBytes(Path.of("../../vendor/cleanyourtv-cleanup/tools/recovery.py")), StandardCharsets.UTF_8);
        String provenance = new String(Files.readAllBytes(Path.of("../../vendor/cleanyourtv-cleanup/provenance.json")), StandardCharsets.UTF_8);
        assertTrue(provenance.contains("3ece7766ad5d6af79a2c4dd73e77b4b9623dfeca"));
        for (String copied : new String[]{CleanupPolicy.PACKAGE_RE.pattern(), CleanupPolicy.HOME_RE.pattern()})
            assertTrue(copied, recovery.contains("re.compile(r\"" + copied + "\")"));
        assertTrue(CleanupPolicy.core("com.android.providers.media"));
        assertFalse(CleanupPolicy.core("com.android.providers.calendar"));
        assertTrue(CleanupPolicy.isChooser("android/com.android.internal.app.ResolverActivity"));
        assertTrue(CleanupPolicy.notALauncher("com.google.android.tungsten.setupwraith/.RecoveryActivity"));
    }

    // ── test_workflow.py ──

    private CleanupWorkflow flow(File root) throws Exception {
        JSONObject wp = new JSONObject(fixture.getJSONObject("workflow_profile").toString()).put("match", tv.state.getJSONObject("device"));
        return new CleanupWorkflow(new File(root, "sessions"), new File(root, "recovery-copy"), List.of(wp), tv, System::currentTimeMillis);
    }

    @Test public void workflowReviewApplyCheckExportRestartRestore() throws Exception {
        File root = tmp.newFolder("flow");
        CleanupWorkflow f = flow(root);
        assertFalse(f.inspect().getJSONArray("candidates").getJSONObject(0).getBoolean("selected"));
        JSONObject plan = f.prepare(List.of("org.example.promotions"));
        JSONObject result = f.apply(plan.getString("token"), plan.getString("confirmation"));
        String key = result.getString("session");
        assertEquals("disabled", f.check(key).getJSONObject("items").getString("org.example.promotions"));
        assertEquals("applied", f.export(key).getString("status"));
        CleanupWorkflow restarted = flow(root);
        assertEquals(key, restarted.sessions().get(0).getString("session"));
        assertEquals("restored", restarted.restore(key, null).getJSONObject("record").getString("status"));
        assertEquals(0, tv.pkg("org.example.promotions").getInt("enabled"));
        assertRefused(() -> f.apply(plan.getString("token"), plan.getString("confirmation")));
    }

    @Test public void workflowWrongConfirmationAndUnknownProfileDoNotMutate() throws Exception {
        CleanupWorkflow f = flow(tmp.newFolder("flow2"));
        assertRefused(() -> f.prepare(null));
        JSONObject p = f.prepare(List.of("org.example.promotions"));
        assertRefused(() -> f.apply(p.getString("token"), "wrong"));
        assertEquals(List.of(), tv.calls);
        CleanupWorkflow none = new CleanupWorkflow(f.primary, f.mirror, List.of(), tv, System::currentTimeMillis);
        assertEquals(0, none.inspect().getJSONArray("candidates").length());
    }

    /** Cast1, 2026-12-19 (0.1.370): the clock was read once before the inspections, so on a real TV the second one was
     *  "from the future", and every change was refused before it was sent. */
    @Test public void aTvThatTakesSecondsToInspectIsStillChangedAndRestored() throws Exception {
        tv.tick = 12_000;
        JSONObject wp = new JSONObject(fixture.getJSONObject("workflow_profile").toString()).put("match", tv.state.getJSONObject("device"));
        File root = tmp.newFolder("slow");
        CleanupWorkflow f = new CleanupWorkflow(new File(root, "sessions"), new File(root, "recovery-copy"), List.of(wp), tv, tv::clock);
        JSONObject p = f.prepare(List.of("org.example.promotions"));
        JSONObject r = f.apply(p.getString("token"), p.getString("confirmation"));
        assertEquals("applied", r.getJSONObject("record").getString("status"));
        assertEquals("restored", f.restore(r.getString("session"), null).getJSONObject("record").getString("status"));
        assertEquals(List.of("org.example.promotions=3", "org.example.promotions=0"), tv.calls);
    }

    @Test public void workflowLostReplyIsReconciledBeforeRestore() throws Exception {
        CleanupWorkflow f = flow(tmp.newFolder("flow3"));
        JSONObject p = f.prepare(List.of("org.example.promotions")); tv.fail = "after";
        assertThrows(ConnectException.class, () -> f.apply(p.getString("token"), p.getString("confirmation")));
        String key = f.sessions().get(0).getString("session"); tv.fail = null;
        assertEquals("disabled", f.check(key).getJSONObject("items").getString("org.example.promotions"));
        assertEquals("restored", f.restore(key, null).getJSONObject("record").getString("status"));
    }

    @Test public void workflowStopBeforeDispatchPreservesEveryApp() throws Exception {
        CleanupWorkflow f = flow(tmp.newFolder("flow4"));
        JSONObject plan = f.prepare(List.of("org.example.promotions")); f.stop.set(true);
        JSONObject result = f.apply(plan.getString("token"), plan.getString("confirmation"));
        assertEquals("stopped", result.getJSONObject("record").getString("status"));
        assertEquals(List.of(), tv.calls);
    }

    // test_running_apps_come_and_go_but_a_chosen_one_that_runs_is_refused
    @Test public void runningAppsComeAndGoButAChosenOneThatRunsIsRefused() throws Exception {
        JSONObject p = plan(List.of("org.example.promotions"));
        tv.pkg("org.example.suggestions").getJSONArray("roles").put("active process");
        CleanupJournal s = session();
        assertEquals("applied", s.apply(tv, profiles, p, p.getString("confirmation"), CleanupPolicyTest::now, () -> false).getString("status"));
        fresh();
        JSONObject both = plan(List.of("org.example.promotions", "org.example.suggestions"));
        CleanupJournal t = session();
        int[] asked = {0};
        assertRefused(() -> t.apply(tv, profiles, both, both.getString("confirmation"), CleanupPolicyTest::now, () -> {
            if (asked[0]++ == 1) try { tv.pkg("org.example.suggestions").getJSONArray("roles").put("active process"); } catch (Exception e) { throw new AssertionError(e); }
            return false;
        }));
        assertEquals("the second app started meanwhile and is left alone", List.of("org.example.promotions=3"), tv.calls);
    }

    // ── Would Android's Settings switch the app back on? The same cases as cleanup/tests/test_inventory.py and test_core.py ──

    @Test public void eachKindOfAppsWayBackIsReadFromTheInstalledPackage() throws Exception {
        JSONArray cases = fixture.getJSONArray("way_back_cases");
        String platform = fixture.getString("way_back_platform"), state = "    userId=10012\n    versionCode=3 minSdk=24\n    User 0: installed=true hidden=false enabled=0\n";
        java.util.Map<String, String> says = java.util.Map.of("settings", "", "installed", CleanupPolicy.WAY_BACK_INSTALLED,
                "platform-key", CleanupPolicy.WAY_BACK_PLATFORM_KEY, "essential", CleanupPolicy.WAY_BACK_ESSENTIAL, "unreadable", CleanupPolicy.WAY_BACK_UNREADABLE);
        for (int i = 0; i < cases.length(); i++) {
            JSONObject one = cases.getJSONObject(i);
            String app = one.optString("package", "org.example.app");
            String dump = "Packages:\n  Package [android] (a1):\n" + state + platform + "  Package [" + app + "] (b2):\n" + state + one.getString("dump");
            JSONObject p = CleanupInventory.parsePackages("package:android\npackage:" + app, dump);
            if (one.has("setup_package")) p.getJSONObject("android").put("setup_package", one.getString("setup_package"));
            assertEquals(one.getString("why"), says.get(one.getString("way_back")), CleanupPolicy.noWayBack(app, p.getJSONObject(app), p.getJSONObject("android")));
            p = CleanupInventory.parsePackages("package:android\npackage:" + app, dump.replace(platform, ""));
            assertEquals("without the platform key nothing can be compared", CleanupPolicy.WAY_BACK_UNREADABLE,
                    CleanupPolicy.noWayBack(app, p.getJSONObject(app), p.getJSONObject("android")));
        }
    }

    private interface Change { void to(JSONObject pkg) throws Exception; }
    private static final java.util.Map<String, Change> NO_BUTTON = java.util.Map.of(
            CleanupPolicy.WAY_BACK_INSTALLED, p -> p.put("came_with_tv", false),
            CleanupPolicy.WAY_BACK_PLATFORM_KEY, p -> p.put("signatures", new JSONArray(List.of("1a2b3c4d"))),
            CleanupPolicy.WAY_BACK_UNREADABLE, p -> p.put("signatures", new JSONArray()));

    @Test public void anAppSettingsCannotSwitchBackOnIsNeverOffered() throws Exception {
        for (java.util.Map.Entry<String, Change> e : NO_BUTTON.entrySet()) {
            fresh();
            e.getValue().to(tv.pkg("org.example.promotions"));
            JSONObject r = CleanupPolicy.review(tv.inspect(), profiles, now());
            assertFalse(r.getJSONArray("candidates").toString().contains("org.example.promotions"));
            JSONObject kept = r.getJSONArray("kept").getJSONObject(0);
            assertEquals("org.example.promotions", kept.getString("package"));
            assertEquals("Fixture app", kept.getString("label"));
            assertEquals(e.getKey(), kept.getString("reason"));
            assertRefused(() -> plan(List.of("org.example.promotions")));
        }
    }

    @Test public void anAppThatLosesItsWayBackAfterTheReviewIsNotSwitchedOff() throws Exception {
        for (Change c : NO_BUTTON.values()) {
            fresh();
            JSONObject p = plan(null); CleanupJournal s = session();
            c.to(tv.pkg("org.example.suggestions"));
            assertRefused(() -> s.apply(tv, profiles, p, p.getString("confirmation"), CleanupPolicyTest::now, () -> false));
            assertEquals(List.of(), tv.calls);
            // And between two changes of one run: the first is done, the second is left alone.
            fresh();
            JSONObject q = plan(null); CleanupJournal t = session();
            int[] asked = {0};
            assertRefused(() -> t.apply(tv, profiles, q, q.getString("confirmation"), CleanupPolicyTest::now, () -> {
                if (asked[0]++ == 1) try { c.to(tv.pkg("org.example.suggestions")); } catch (Exception x) { throw new AssertionError(x); }
                return false;
            }));
            assertEquals(List.of("org.example.promotions=3"), tv.calls);
        }
    }

    @Test public void theWayBackNeverStandsInTheWayOfRestoring() throws Exception {
        JSONObject p = plan(null); CleanupJournal s = session();
        s.apply(tv, profiles, p, p.getString("confirmation"), CleanupPolicyTest::now, () -> false);
        for (Change c : NO_BUTTON.values()) { c.to(tv.pkg("org.example.promotions")); c.to(tv.pkg("org.example.suggestions")); }
        assertEquals("restored", s.restore(tv, null, CleanupPolicyTest::now).getString("status"));
    }

    /** A release has no rehearsal app (null); cleanup/tests/test_core.py holds the release's own sources to that. */
    @Test public void onlyADebugBuildMaySwitchOffTheRehearsalApp() throws Exception {
        String app = "org.example.rehearsal", other = app + "2";
        JSONObject installed = new JSONObject(tv.pkg("org.example.promotions").toString()).put("came_with_tv", false).put("uid", 10077);
        tv.state.getJSONObject("packages").put(app, installed);
        JSONObject seen = tv.inspect();
        assertEquals("a debug build", "", CleanupPolicy.protectedReason(app, installed, seen, app));
        assertEquals("a release", CleanupPolicy.WAY_BACK_INSTALLED, CleanupPolicy.protectedReason(app, installed, seen, null));
        assertEquals("these tests run in a debug build", app, CleanupRehearsalApp.NAME);
        assertEquals("one name only", CleanupPolicy.WAY_BACK_INSTALLED, CleanupPolicy.protectedReason(other, installed, seen, app));
        JSONObject unread = new JSONObject(installed.toString()).put("signatures", new JSONArray());
        assertEquals("only for not having come with the TV", CleanupPolicy.WAY_BACK_UNREADABLE, CleanupPolicy.protectedReason(app, unread, seen, app));
        JSONObject maker = new JSONObject(installed.toString()).put("came_with_tv", true).put("signatures", new JSONArray(List.of("1a2b3c4d")));
        assertEquals(CleanupPolicy.WAY_BACK_PLATFORM_KEY, CleanupPolicy.protectedReason(app, maker, seen, app));
    }

    // ── inventory.py parsing, from the same shapes test_inventory.py uses ──

    @Test public void packageStateIsExactOrRefused() throws Exception {
        String listing = "package:org.example.one\npackage:org.example.two\n";
        String dump = "Packages:\n  Package [org.example.one] (abc):\n    userId=10050\n    versionCode=7 minSdk=21\n    User 0: ceDataInode=1 installed=true hidden=false suspended=false enabled=0\n"
                + "  Package [org.example.two] (def):\n    appId=10051\n    versionCode=3 minSdk=21\n    User 0: installed=true enabled=3\n";
        JSONObject p = CleanupInventory.parsePackages(listing, dump);
        assertEquals(0, p.getJSONObject("org.example.one").getInt("enabled"));
        assertEquals(10051, p.getJSONObject("org.example.two").getInt("uid"));
        assertEquals("3", p.getJSONObject("org.example.two").getString("version"));
        String hidden = "Hidden system packages:\n  Package [org.example.one] (fff):\n    userId=10050\n    versionCode=1 minSdk=21\n    User 0: installed=true enabled=1\n";
        assertEquals("the factory copy of an updated app is not a second state", CleanupPolicy.canonical(p), CleanupPolicy.canonical(CleanupInventory.parsePackages(listing, dump + hidden)));
        assertRefused(() -> CleanupInventory.parsePackages(listing, dump + dump));
        assertRefused(() -> CleanupInventory.parsePackages(listing + "package:org.example.three\n", dump));
        assertRefused(() -> CleanupInventory.parsePackages(listing, dump.replace("enabled=3", "")));
        assertRefused(() -> CleanupInventory.parsePackages("garbage\n", dump));
    }
}
