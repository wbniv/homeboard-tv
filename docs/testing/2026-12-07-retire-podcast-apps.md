# Retire the external podcast-widget experiment

7 December 2026. Will explicitly requested retirement of AntennaPod and Pocket
Casts, their configurations, saved data and cruft. This supersedes the earlier
decision to preserve the installed apps. Native podcast development remains
[implemented separately](../plans/2026-12-07-native-podcast-widget.md).

## Execution

| Target | Action | Evidence / status |
| --- | --- | --- |
| Cast1 · AntennaPod | Uninstall package/data for all Android users | **Verified removed**, J‑2f7078f125cf; users 0 and 10, independent package/path absence checks |
| Cast1 · Pocket Casts | Uninstall package/data for all Android users | **Verified removed**, J‑95870ed80890; users 0 and 10, independent package/path absence checks |
| Cast1 · Homeboard tiles | Remove leftover AntennaPod and Podcast Play Button through their native Delete widget actions | J‑8c6e4f694502, frames 4–11; page count fell from 3 to 2, original three fixture widgets and VLC retained |
| Cast1 · Retained configuration | Purge retired references in the maintenance-capable Homeboard 0.1.203 | **Passed**, J‑0151811ba458: one store changed, 14 Undo entries removed, seven old widget IDs released; [report](2026-12-07-retire-podcast-apps/cast1-purge.json) |
| Cast1 · Repeat purge | Verify idempotence | **Passed**, J‑607f311269de: zero store/Undo/ID changes; [report](2026-12-07-retire-podcast-apps/cast1-purge-repeat.json) |
| Cast1 · Widget picker | Inspect all three picker pages after purge | **Passed**, J‑c09f1a37450d: neither retired app appears; [review](2026-12-07-retire-podcast-apps/cast1-picker-validation.json) |
| Tablet · AntennaPod | Uninstall package/data | **Verified removed**, J‑5fca57a460e1, user 0; admitted after supported 0.1.373 recovery |
| Tablet · Pocket Casts | Cancel obsolete installation; remove/verify absence | Install J‑77224921bdb6 was canceled; **already absent**, verified by J‑99ee8b9e0e65 |
| Tablet · Host configuration | Run confirmed retirement maintenance after install/removals | **Passed**, J‑89b0976726bf: one store changed, two Undo entries removed, widget ID 7 released; [report](2026-12-07-retire-podcast-apps/tablet-purge.json). Earlier J‑7a5a9f2aba60 refused launch-target-not-found before the install; no fence |
| Pixel · Pocket Casts | Remove package/data and verify absence | **Verified removed**, J‑516e209660b2, user 0; [report](2026-12-07-retire-podcast-apps/pixel-pocketcasts-uninstall.json) |
| Pixel · AntennaPod | Remove package/data and verify absence | **Verified absent**, J‑412d8430134e, user 0; no uninstall was needed. [Report](2026-12-07-retire-podcast-apps/pixel-antennapod-absence.json) |
| Pixel · Host configuration | Run confirmed retirement maintenance | **Passed**, J‑160d00bf6760 on 0.1.211: zero retained references required removal; [report](2026-12-07-retire-podcast-apps/pixel-purge.json), [verified cleanup](2026-12-07-retire-podcast-apps/pixel-purge-cleanup.json) |
| Other fleet devices | Third-party installation evidence | No completed experiment installation recorded on Cast2 or Nest; Cast2 remains outside the general test list, Nest cannot host these APKs |
| Coordinator registrations | Retire both aliases | **Runtime classification verified** on 8 December: both uninstall previews identify retired aliases; Pixel AntennaPod receipt reports `registered: false`. Staged APKs removed 9 December through the coordinator's reference-aware API (58,256,512 B freed; [receipt](2026-12-07-retire-podcast-apps/coordinator-staged-apk-gc-receipt.txt)) |
| Local downloaded APKs | Delete all three experiment APK files, including uninstalled TV variant | **Removed 79,524,746 bytes** (75.84 MiB); [paths, sizes and checksums](2026-12-07-retire-podcast-apps/removed-local-apks.json) |
| Documentation | Remove old setup guide from how-to navigation; retain archival procedures/evidence | [Historical procedure record](../investigations/2026-12-07-podcast-widget-procedures.md); native plan and TODO require full removal |

Homeboard **0.1.203**, APK SHA-256
`d847970daaa402603b979ce9bc40d8d5d93b1aa378761f334e58a9ac8232d1d9`,
passed Cast1 install and launcher verification in J‑f70c07562cce. The normal fleet
deployment submitted the same frozen bytes to Pixel J‑76ed38a1b72a (still waiting
for connection) and tablet J‑62996c8550ce. After recovery, the first tablet attempt
refused install-over-foreground without installing. Will cleared the foreground;
retry **J‑0aa63a249675 installed and verified launch successfully**, health ready.
[Tablet install receipt](2026-12-07-retire-podcast-apps/tablet-install203.json).
The newer tablet deployment supersedes old 0.1.202 J‑0f8a1b505c07 through normal coalescing.
Frozen maintenance source hashes match the source tested in the build container.

Coordinator **0.1.373** cleared the previous tablet blocker through owned readd
**J‑60ae661443b1**, using Will's supplied `192.168.4.56:39311` address and verified
identity. Origin J‑24c12d948b28 now has no unresolved effects or fences; the
recovery job reports cleanup complete and health ready. No reboot or manual fence
clear was used. [Recovery receipt](2026-12-07-retire-podcast-apps/tablet-recovery.json).

Will also requested deployment to Cast2. Additional target **J‑428841aa1faa**
uses the identical frozen APK and waits for its debugging connection. Passive
check J‑31d4c92a8124 is queued; Personal use remains preserved. Cast2 is not
reported installed. Its additional-target record is separate from the original
three-device deployment manifest.

Coordinator staging has **not** been garbage-collected. The owner’s installed reconciliation confirms no
supported reference-aware staged-APK GC API; old persisted registrations,
job/evidence and recovery references must be reconciled before a supported
deletion. No SQLite rows or staged blobs were deleted behind the service.
Installed backend/CLI/MCP verification confirms active advertising excludes both
apps and installation/re-registration is refused; GUI retired targets remain
available for owned uninstall. [Coordinator reconciliation](2026-12-07-retire-podcast-apps/coordinator-retirement.json)
and [registration refusals](2026-12-07-retire-podcast-apps/coordinator-registration-refusal.json)
are retained. Staging deletion remains separate from runtime retirement.

The two Cast1 uninstall receipts report `status: verified`, `listed: false`,
`present_users: []`, `absent_users: [0,10]`, `outcome: removed` and no reinstall.
Both jobs completed with health ready. Their exact packages are
`de.danoeh.antennapod` and `au.com.shiftyjelly.pocketcasts`.

The cleanup Remote ended on its normal 120-second idle limit; its terminal job
and receipt report completed/ready with restored effects. No Remote remains
owned by this retirement session. The last saved "widget-picker" image was taken
before the intended picker navigation completed, so it is **not** picker absence
evidence. A later inspection must use fresh captures.
That later check is J‑c09f1a37450d: all three provider pages were reviewed.
Its fourth capture reached Add to Home after Back navigation, despite its original
"restored-dashboard" label; only the three picker captures establish absence.
The job's cleanup restored the original Google TV foreground with health ready.

![Widget picker page 1 after retirement](2026-12-07-retire-podcast-apps/cast1-picker-page-1.png)
![Widget picker page 2 after retirement](2026-12-07-retire-podcast-apps/cast1-picker-page-2.png)
![Widget picker page 3 after retirement](2026-12-07-retire-podcast-apps/cast1-picker-page-3.png)

Raw receipts/commands are under
`docs/diagnostics/2026-12-07-retire-podcast-apps/`: `cast1-antennapod`,
`cast1-pocketcasts` and `cast1-configuration-cleanup`. Keep historical test evidence
and backend source/license research. Removing installed APKs is separate from
erasing the lessons that informed the native design.

## Saved Homeboard configuration: explicit purge

Deleting tiles normally records Undo snapshots. Those retained snapshots can
contain old provider IDs, geometry and app shortcuts, so visible deletion alone
does not satisfy full retirement. The debug-only maintenance activity
`RetireAppConfigurationActivity` provides a narrow owned cleanup route:

- Explicit `packages` and identical `confirm` extras; targets must already be
  uninstalled. No default package list, launch-menu entry or automatic migration.
- Prepare changes before saving: remove exact target-package tiles, favorites,
  order/hidden entries, geometry, matching pending setup, navigation focus,
  instance-generation entries and cached phone results. Similar package prefixes
  are unrelated and remain intact.
- Remove Undo entries that retain the retired provider/app references. Preserve
  unrelated Undo entries, dashboard settings, native widgets and other providers.
  Inspect the normal and isolated `*widget-home` preference stores.
- Malformed or newer retained state refuses cleanup before any planned mutation.
  Failed writes trigger restoration of touched preference keys; owned widget IDs
  are released only after successful preference writes and verification.
- Emit a compact `wf.log` receipt with counts and IDs, without copying household
  configuration into documentation. The activity is debug-only and does not add
  a podcast blacklist or a backwards-compatibility layer to the launcher.

[Reviewed coordinator recipe](../../dev/device/retire-podcast-configuration.json).
Run it only after the new maintenance-capable APK is installed and both third-party
packages are absent. Use a complete coordinator check, then inspect the actual
receipt; a successfully executed job alone does not prove the purge passed.

Cooper scope: this is operator maintenance for Will's explicit retirement goal,
using the existing coordinator job/confirmation boundary. It adds no consumer
setup flow. Target/scope are explicit, pending/error/completion are distinct, and
unrelated saved work is protected. The native listening mockups remain the product
UI baseline.

## Remaining acceptance

- [x] Container validation: **779 Android tests**, including six retirement cases,
      passed; debug lint/APK and release bundle passed. The release merged manifest
      and compiled classes exclude the maintenance activity/helper. [Validation](2026-12-07-retire-podcast-apps/container-validation.json).
- [x] Freeze 0.1.203, submit the identical APK to the normal fleet; Cast1 installed.
- [x] Run Cast1 configuration purge; inspect its emitted report and rerun for idempotence.
- [x] Fresh Cast1 picker check: all three pages exclude both providers; no retired setup retry.
- [x] Coordinator runtime retirement classification: both aliases retired; owned uninstall remains available.
- [x] Coordinator reference-aware staged-APK cleanup, 9 December on coordinator 0.1.386 (`ee64d39f`), through `task chromecast:staged-apk:remove`, with no direct database or filesystem edit. [Preview](2026-12-07-retire-podcast-apps/coordinator-staged-apk-gc-preview.txt) named the historical jobs (AntennaPod 6, Pocket Casts 3) and said both blobs were safe; the TV-variant hash `4e56f8f0…` was never staged. Receipt event #401154: removed `61ebc5e7…` (16,592,245 B) and `a0159a34…` (41,664,267 B), freed 58,256,512 B; kept untouched 9 jobs, 11 events, 30 evidence files, 7 recovery records and 2 retired registrations ([receipt](2026-12-07-retire-podcast-apps/coordinator-staged-apk-gc-receipt.txt)). After: a preview reads both as "already removed on request"; job J‑01d62749f4eb (completed) and J‑9d3e72e0879e (failed) still open and `evidence` downloads J‑01d62749f4eb's 17 verified artifacts; `app:register` for `podcast-antennapod` and `podcast-pocketcasts` is still refused ("Application ID names a retired registration"); the unrelated staged `homeboard-fossify-calendar` APK (8,228,441 B) is untouched and still BLOCKED by its live registration.
- [x] Complete existing tablet recovery, install/verify 0.1.203 and remove/verify both retired apps.
- [x] Inspect the tablet host-purge retry report (J‑89b0976726bf): status pass; restored test-session settings, no unresolved effects.
- [x] Pixel Pocket Casts removal: completed/ready, package/data absent for user 0.
- [x] Pixel AntennaPod absence and host purge verified on 8 December; foreground/settings restored.

Do not report the entire retirement complete while these items remain open.

## December 8 remaining cleanup

The remaining Pixel operations received fresh coordinator jobs after inspecting
their earlier terminal failures; both have now completed, as recorded below.
No duplicate successful uninstall was submitted.
The earlier **0.1.373** preview classified the aliases as registered. The
coordinator/client has since upgraded to **0.1.382 / a58064f1** and the active
registry contains both retired aliases. The owner reports all 1,463 installed
hashes verified and prior job owners/requests preserved. Installed retirement
checks now pass across backend/CLI/MCP, with bounded native GUI acceptance.
Reference-aware staged-APK cleanup is done (9 December, receipt above); historical
recovery/job/evidence references are retained.

A source sweep finds no retired podcast-controller code, recipes or app-specific
configuration in active launcher workflows; remaining device recipes are the
explicit maintenance purge and picker absence check. The touch mockup Apps screen
no longer promotes either retired app. Pixel's successful Pocket Casts receipt
confirms a real uninstall, rather than assumed absence.

The intermediate queued purge jobs J‑b67a6ec573f0 (0.1.209) and
J‑a879ff0a0162 (0.1.210) were canceled before execution when the final frozen
build changed; the current J‑160d00bf6760 uses 0.1.211. No successful purge was
repeated or old APK deliberately reinstalled.


## December 8 Pixel cleanup completion

After Will identified the host VPN/network mismatch, Pixel connectivity returned.
Readd **J‑6b2a386e128e** completed with health ready; the queued **0.1.211**
install and launch verification **J‑7524a5a17915** also completed. The earlier
client diagnosis that Wireless debugging was not advertising described failed
host discovery too definitively: it did not establish whether the phone was
advertising on its own network. Will confirmed it was advertising. Check the
host network/VPN path before recommending device debugging toggles.

The existing AntennaPod job **J‑412d8430134e** reports `already-absent`, user 0,
`listed: false`, no holders, and a retired/unregistered alias. No additional
uninstall was needed. Pocket Casts already has its independent verified removal
receipt. The existing guarded host purge **J‑160d00bf6760** reports `pass`, zero
stores changed, zero Undo entries removed and no widget IDs released: no retained
references needed removal. Its receipt verifies restoration of the previous
foreground, stay-awake and screen-timeout settings; health is ready.

Both retired aliases were independently previewed through the deployed
`uninstall-package` command without confirmation or duplicate submission. Each
was correctly identified as retired, with its exact package and retained
uninstall-only purpose. This verifies live retirement classification; it does
not prove staged APKs have been deleted. Raw owned-job evidence is under
`docs/diagnostics/2026-12-08-podcast-retirement/`. Device and Homeboard saved-state
cleanup is complete across all experiment targets. Coordinator staging remains
open because the installed coordinator has no supported reference-aware GC API;
the owner’s reconciliation explicitly confirms zero DB/blob deletions. No
historical job/evidence/recovery data was deleted.
