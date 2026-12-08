# Noticeboard, Trello list view and widget appearance

8 December 2026. Implementation authorized by Will after reviewing the
[investigation](../investigations/2026-12-08-noticeboard-and-widget-appearance.md).
Its [interactive mockup](../investigations/2026-12-08-noticeboard-and-widget-appearance/appearance.html)
and [workflow](../investigations/2026-12-08-noticeboard-and-widget-appearance/workflow.svg)
are the design baseline. Apply the linked shared Alan Cooper filter: local messages
need no account; optional appearance inherits defaults; preview/Cancel preserves
content; source ownership and provider styling limits remain explicit.

Implement and verify:

1. Bounded local message boards, stable note IDs, edit/pin/reorder/archive, retained
   records when removing a widget, independent multiple-instance board selection.
   Native touch/remote and approved phone editing; richer complete-message/archive
   view with Back/Restore preserving original page, focus and size.
2. Common per-instance appearance model: optional named icon, inherited or explicit
   background color/opacity, reset and atomic Save/Cancel/Undo. Apply to native TV,
   touch, rich views and phone preview; provider styling affects host frame only.
   Preserve text/control opacity, semantic colors and credentials.
3. Trello board/selected-list display setting with stable list ID, source order and
   honest missing-list state. Read-only; preserve current full-board behavior.
4. Meaningful persistence, validation, isolation, draft/cancel, inheritance, native
   rendering, provider boundary, full-screen restore and phone-conflict checks.
   English/Thai, long text, large text and 0/50/100% opacity coverage.
5. Container checks/build and newly numbered identical fleet deployment. Use owned
   coordinator sessions for physical acceptance; retain blocked cases explicitly.

Will confirmed the starting point: one local household list and widget-level icons only. Per-message icons and sync are deferred as recommended in the report. No household
credentials or data reset. Track actual results here before claiming acceptance.

## Added requirement: move across dashboard edges

Will, 8 December: while moving a widget, Left/Right at the page edge must carry it
between dashboards. Existing move preview currently refuses the off-grid step.
Change the preview destination to the adjacent Home page, retaining row and size
and entering from the opposite horizontal edge. Left from page 1 stays on page 1;
Right beyond the last occupied page can create a new Home page. Never navigate to
All Apps while moving a Home widget. Keep collision resolution visible and retain
all widgets. A held key may move within a page but must require release before a
second page crossing. OK saves once with Undo; Back restores the complete original
placement and page. Verify wide/full-width widgets, occupied destinations, repeated
keys, first/last-page behavior, cancel, save, recreation and Undo.

![Cross-page move draft and commitment](2026-12-08-noticeboard-edge-move.svg)

Touch Arrange already has a destination-page chooser and continues to use its
separate touch layout. This requirement concerns remote grid movement; mixed-input
acceptance must verify that the saved arrangement stays with its intended layout.

## Implementation and validation

The local note store/editor/rich view, common appearance model/editor/phone fields,
Trello list selection and remote edge-page movement are implemented. Two instances
can share one note board with independent appearance. Per-message icons, expiry
and sync are deferred. Schema 3 prevents an older deployed app from interpreting
and rewriting the new saved fields; existing settings/data remain preserved.

Native functional checks cover Save/Cancel/Undo, an interrupted message draft,
shared records, full-screen origin restoration, invalid/stale appearance edits,
edge movement, occupied destinations and held-key page crossing. The native overlay
hide/show regression also passes after correcting its input/accessibility handoff.
The screenshot fixture's null-label/type assertion was corrected before the full
run; actual native fixtures are measured viewports, not device captures or proof
of physical rotation.

Chromium and WebKit passed the new noticeboard/appearance/Trello-list scenarios
and the existing production phone-editor regression suite. A collapsed appearance
section during edit was fixed; its open state is retained across redraws. The
reload test now performs the required authenticated reconnect, rather than expecting
a previous session's credentials to remain in browser storage.

The native appearance sample previews background, text and icon; it does not
embed a second live copy of arbitrary provider content. Physical checks must still
cover actual bright/dark/moving wallpaper and source-specific content.

Core build 0.1.216 passed 839 Android tests and lint (zero errors, 480 warnings), built and froze its APK, and submitted fleet installs. Subsequent focused checks passed all 16 noticeboard/appearance cases, including compact count layout and the fixed-clock icon strip. Phone model checks passed independent content/style merging and explicit same-board conflict review. Final build 0.1.217 includes those refinements; its full results and deployment status are recorded below. No new physical noticeboard, appearance or edge-move pass
is claimed yet. Live Trello setup/authorization retains its earlier release gates.

[Detailed validation and rendered fixtures](../testing/2026-12-08-noticeboard-appearance.md).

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
