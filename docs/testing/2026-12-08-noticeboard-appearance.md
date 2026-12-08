# Noticeboard and widget appearance acceptance

8 December 2026. [Implementation plan](../plans/2026-12-08-noticeboard-and-widget-appearance.md).
Will confirmed one local household list initially and widget-level icons only.

## Container validation

Core build 0.1.216 passed 839 Android tests and lint (zero errors, 480 warnings).
The final 0.1.217 build adds the compact notice count, fixed-header clock icon,
and per-instance focus styling. Its focused 16-case run passed before the full run.
The tests exercise the production activity, draft Save/Cancel/Undo, stale commits,
shared content with isolated appearance, overlay accessibility handoff, richer-view
restoration, occupied cross-page movement and held-key release boundaries.

The production phone editor passed Chromium and WebKit scenarios for message
creation/editing/pinning/archive/restoration, explicit Update TV, independent
appearance, reset/default inheritance, canonical colors, fixed-header appearance
and Trello list selection. Pure model checks passed independent note/style merge,
same-board conflict review and resolution, and English/Thai placeholder parity.
These use controlled API data; they do not prove live Trello authentication.

Native graphics fixtures measured and rendered these Android views:

- [Phone portrait](2026-12-08-noticeboard-appearance/390x844.png)
- [Phone landscape](2026-12-08-noticeboard-appearance/844x390.png)
- [Wide tablet](2026-12-08-noticeboard-appearance/1000x800.png)

These are rendered test fixtures, not physical captures or device rotation evidence.
The appearance sample previews background/text/icon, not a second live provider.

## Hardware acceptance still required

No physical pass is claimed for noticeboard or appearance yet. Verify on the final
installed build: TV edge movement and focus, physical touch and rotation, large
text/accessibility, provider host-frame boundaries, 0/50/100% over bright/dark/moving
wallpaper, native and phone edits, and restoration of original page/focus/size.
Live Trello authorization retains its existing separate acceptance gates.

## Deployment

0.1.216 froze and submitted identical APK bytes to Cast1, Pixel and tablet.
The final 0.1.217 full checks and APK packaging passed. Queue submission is
not installation confirmation; device outcomes are recorded below.

Final 0.1.217 full run passed **841 Android tests across 115 suites**, with zero failures, errors or skips. Lint passed with zero errors and 484 warnings. [Machine-readable validation](../testing/2026-12-08-noticeboard-appearance/validation.json). Debug APK packaging and coordinator submission also passed.

0.1.217 debug APK assembly passed and 685 frozen build inputs match the working source. APK SHA-256: `c34bb2c89ce82f6177b34405dbc70c3d6079d63bee17fb0a54d209dc05be81b4`. Identical APK jobs: Cast1 J‑57ccf95fdd38; Pixel J‑ee82bb8249ea; tablet J‑dbb9a3645e52. Submission is confirmed; installation is not. Cast1 is waiting for control availability, Pixel failed with `device-not-found-on-network` (cleanup complete), and the tablet is fenced by earlier cleanup-unverified J‑7ed184eb1a8f. The deployment watcher ended before device receipts; queued jobs remain owned by the coordinator and were not resubmitted.

The host route to the Pixel address `192.168.4.35` uses Wi-Fi `wlp0s20f3` with source `192.168.4.25`; this observation does not show VPN routing. It does not establish current device reachability. Pixel failure evidence is retained at `docs/diagnostics/2026-12-08-noticeboard-217/pixel/`. No hold or recovery fence was cleared.

The matching unsigned release App Bundle passed container packaging in 5m 7s. No runtime source changed after the 0.1.217 freeze.

## Requested deployment: 0.1.218

Will requested deployment again. The standard numbered container workflow passed
841 Android tests, lint and APK packaging; all 685 frozen build inputs match.
The identical APK was accepted for Cast1 J‑ac39f3a2cc48, Pixel J‑c2c30676b7d0
and tablet J‑aa733b2a7636. All three are queued for connection; no installation
is confirmed. Earlier queued app installs are superseded by the newest candidate.
Cast1 is not advertising debugging; Pixel advertises but ends the secure handshake;
tablet reports post-reboot access required and no debugging advertisement. Host
routes for all three use local Wi-Fi, with no VPN detour observed. No data reset,
hold change, transport bypass or manual pairing was performed.
[Deployment validation](../testing/2026-12-08-noticeboard-appearance/deployment-218.json).

Tablet became available again: existing install J‑aa733b2a7636 completed without resubmission. The installed SHA-256 matches the frozen 0.1.218 APK (`f4f3da52b45e06acde800ab77c91dc928a13a43ef0f10d13283533835d7be1a5`); coordinator reports ready and cleanup complete. Sixteen verified artifacts are retained under `docs/diagnostics/2026-12-08-noticeboard-218/tablet/`. This confirms deployment; feature-specific physical acceptance remains pending.

## Attended tablet acceptance: 0.1.218

Will reported “1-5 all work as descrbe” after the five requested hardware checks.
All five passed by user observation:

1. Add noticeboard, add two messages, pin and save.
2. Open complete-message view; Back and Restore dashboard return correctly.
3. Edit, archive and restore; Cancel discards the next draft.
4. Change widget icon/color/opacity, readability, Cancel and Use defaults.
5. Swipe pages, open/close Settings and rotate without reported lost edits, clipping or navigation failures.

This is user-reported physical acceptance; no screenshots or automated touch trace were captured for these steps. TV remote edge movement, phone-specific acceptance, explicit large-text/accessibility, arbitrary provider frames and the full wallpaper matrix remain separate checks.

Will requested Cast1 testing after the tablet pass. Fresh coordinator connection check J‑bb430d1b29ec failed with `device-not-found-on-network`: the enrolled address answers, but Wireless debugging is not advertising and its setting is unknown. The 0.1.218 install remains queued, so no new Cast1 feature acceptance was run. Wake/check Wireless debugging locally before the next owned connection check.

After 0.1.219 installed on Cast1, acceptance job J‑e6c3178c763f was submitted behind a tray preview. It reached the interactive phase as Will requested the oscilloscope plan; the owned session was cancelled and cleanup returned ready. No remote widget test was executed or claimed. Evidence is retained under `docs/diagnostics/2026-12-08-noticeboard-219/cast1-test-cancel/`; remote edge-move acceptance remains pending.
