# Shared Android widget host interaction

**Status: implementation in progress; acceptance open.** Will reported on 7 December 2026 that
pressing Play/Pause in the dashboard widget expands it instead of operating the
button. Fix the shared Android widget host, so this applies to podcast players
and other interactive providers.

**Scope revision, 7 December:** this corrects the shared host's interaction
contract. AntennaPod exposed the problem; passing one podcast's buttons cannot
establish that the host handles other providers correctly. Cover both dashboard
and expanded views, provider actions, collections, gesture ownership, keyboard
focus and accessibility before closing this work.

This supersedes the original [Android widget plan's touch-pass-through
decision](2026-11-19-android-app-widgets.md#compact-and-full-screen-behavior).
That plan deliberately made every dashboard tap expand. Its historical acceptance
does not establish the interaction contract proposed here. The implementation below is under validation; the previously installed APK follows
the earlier behavior.

## Problem and evidence

AntennaPod is configured on the Lenovo tablet. The actual widget shows the NPR
episode, elapsed time and playback controls on Home page 2/2 at a saved **3 × 1**
size. Its expanded view shows the complete episode title and provider details.

The dashboard wrapper in
[AndroidWidgetHostController.java](../../launcher/app/src/main/java/com/gathin/tvhome/AndroidWidgetHostController.java)
returns `true` unconditionally from `onInterceptTouchEvent`. The common tile
handler in [MainActivity.java](../../launcher/app/src/main/java/com/gathin/tvhome/MainActivity.java)
then runs `activate(key)`. Touches on provider buttons therefore become the
host's expand action. This explains Will's reported dashboard behavior.

![Actual populated tablet widget before playback test](../testing/2026-12-07-podcast-widgets/tablet-widget-added.png)

An automated expanded-view play/pause attempt is **inconclusive**: its touch trace
injected the first two taps, then aborted `app-content-unavailable` before the
scheduled Pause. It does not establish a complete control pass. Captures show
playback updating, but cannot by themselves attribute it to a verified sequence.
J‑24c12d948b28 ended `cleanup-unverified`; automatic recovery J‑e2331d28cbc5 and
operator recovery J‑242874df3c7d also failed cleanup. The coordinator recovery
fence remains authoritative. Do not claim settings restoration or run a direct
device fallback. Full evidence: `artifacts/podcast-widgets-2026-12-07/tablet-widget-playback/`.

## Goal, scenario and Cooper review

Apply the [shared Cooper filter](/home/will/docs/howtos/alan-cooper-design-filter.md).

- **Profile/context:** Will uses touch on the tablet while listening through its
  speakers. A TV user still navigates with D-pad and short/held OK. These input
  contexts have different needs; touch should act on the visible control. Include
  people using accessibility services, keyboard or a pointer; do not infer their
  input method solely from whether Android labels the device a TV or tablet.
- **Scenario:** tap the displayed Play icon, hear playback without leaving Home,
  see Pause and advancing time, tap Pause and see progress stop. Tap the title's
  expand action for richer details, then restore the same page/focus/size.
- **Problem → cost → change:** the host steals every tap → visible buttons do
  something unrelated → give live provider content ordinary Android touch
  dispatch. This blocks the listening goal, rather than being visual polish.
- **Unnecessary work removed:** no expansion or Interact mode is required for a
  dashboard playback tap. No duplicate Homeboard player or podcast library.
- **Control/recovery:** clearly separate the host title/expand target from provider
  controls; preserve cancellation, page swipes and normal provider actions.
- **Interruption/variation:** provider updates during a gesture, touch-only and
  non-focusable controls, disabled controls, missing providers and edit previews
  must remain predictable. A provider may legitimately open its own app.
- **Disposition:** revise the shared host interaction. Screen drawings below are
  proposals; implementation and fresh physical-device acceptance remain required.

## Proposed interaction

Homeboard owns placement, lifecycle, navigation and its own chrome. Android and
the provider own the live `RemoteViews` contents and actions. The same routing
applies to every hosted provider: no package allowlist, button-name recognition,
hardcoded hit regions, synthetic media commands or provider-specific exception.
Scope is Android app widgets supported by the platform hosting API; individual
providers still need their own compatibility results, especially for D-pad use.

| Where / input | Result |
| --- | --- |
| Live provider content / touch | Dispatch normally to provider views. Play/Pause, scrolling and other provider actions retain their declared behavior. No host expansion after a consumed gesture. |
| Host title row or visible expand icon / tap | Open the existing full-screen provider presentation. Give the entire title row a minimum 48 dp touch target; the glyph is not the whole hit target. |
| Unhandled provider content / tap | No invented action or automatic zoom. The host title row remains the explicit touch route to full screen. |
| Host title row / long press | Open existing Move / Resize / Remove / setup menu. A provider-owned long press in its content remains the provider's action. |
| Selected widget / short OK | Open full screen, preserving the TV contract. Provider children do not steal dashboard D-pad focus. |
| Selected widget / held OK | Open existing context menu. |
| Full-screen provider / touch | Its controls work directly, including controls that are not keyboard-focusable. Do not require Interact to enable touch. |
| Full screen / remote | Retain explicit Interact for entering provider focus. Back leaves provider focus, then restores Home. |
| Full screen / visible Restore | Return to original Home page, selected widget and saved size. |
| Move/Resize/phone preview/unavailable placeholder | Host owns input; a preview must not trigger real provider actions. |
| Accessibility exploration and activation | Expose provider nodes/actions and separately labeled host Expand / widget-menu actions. Do not replace a provider's accessibility click with the host click. |

Full screen retains the live provider view plus complete app identity/version,
saved size and available app actions. It must offer useful details, beyond an
oversized player. No Homeboard-invented episode data, transcript or queue.

## Gesture, focus and lifecycle contract

- **Event dispatch:** use normal Android view dispatch into the hosted hierarchy,
  including collection rows and provider-declared activity/broadcast/service
  actions. Do not inspect or recreate `PendingIntent` internals. An inert area or
  disabled control stays inert; absence of a provider click is not an expand cue.
- **Gestures:** let provider content receive its down/move/up stream. Respect
  disallowed parent interception. An ancestor taking a permitted gesture must
  deliver cancellation normally, with no delayed host click or replay. Do not
  reserve a global horizontal swipe over live widgets: a provider can use that
  direction itself. Dashboard navigation must remain available from host-owned
  space and existing navigation controls.
- **Long press:** the host title is the touch target for arranging a widget.
  Provider content retains its own long-press handling. A host long press or
  canceled drag must not also activate the provider on release.
- **Focus and access:** preserve one dashboard selection for D-pad navigation,
  while allowing touch and accessibility activation of live child controls.
  Audit keyboard focus and accessibility exposure independently. A zero count of
  keyboard focus targets does not prove that a widget is display-only. Keep
  visible Restore and a reachable Back escape outside provider content.
- **Updates and reparenting:** retain one live host view per instance. Test both
  ordinary `RemoteViews` updates and replacement layouts during a gesture;
  cancellation must not cause a click in the replacement layout. Preserve a
  collection's position and provider state where the provider/platform supports
  it; document observed limits instead of promising to reconstruct that state.
- **Geometry:** reserve host chrome outside provider content and report the
  actual remaining bounds to Android. Never draw an invisible expand hit region
  over a provider button to achieve a 48 dp title target. Before implementation,
  measure the proposed header against existing minimum-size tiles; if it makes a
  saved valid tile unusable, revise the host chrome before shipping. No silent
  span change, clipped provider content or false size report.
- **Editing:** entering an arrangement/preview state stops live provider input
  before any edit gesture is delivered. Restore ordinary dispatch when editing
  finishes or cancels, without replaying the edit's release as a provider click.

## Mockup and event flow

[Open the visual walkthrough](2026-12-07-android-widget-touch-controls/index.html).

![Proposed direct-touch dashboard controls](2026-12-07-android-widget-touch-controls/touch.svg)

![Provider touch and host navigation event flow](2026-12-07-android-widget-touch-controls/workflow.svg)

![Shared host acceptance across different widget behaviors](2026-12-07-android-widget-touch-controls/coverage.svg)

The header expand affordance is the only new visual element. Keep colors,
typography, provider artwork and controls supplied by their existing owners.
Mock episode text/time is illustrative. The earlier
[podcast full-screen mockup](2026-12-07-podcast-widget-compatibility/expanded.html)
provides the existing shell; touch will no longer depend on its Interact button.

## Implementation steps

1. Audit touch dispatch from the common tile wrapper through the live
   `AppWidgetHostView`, including common click/long-click handlers and page swipes.
   Keep native widgets' behavior unchanged. Do not special-case AntennaPod or
   infer button meaning from icons, text, coordinates or private PendingIntent data.
   Include `configureTile`, expanded Interact/`hasControls()`, accessibility
   properties, and view reuse after a provider update or full-screen return.
2. Replace unconditional interception with ordinary child dispatch for live
   provider content. Use a distinct host title row/expand target for navigation
   and context actions. Preserve the saved size and account for the taller header
   in provider minimum-size calculations; never silently resize a user's tile.
3. Keep dashboard remote focus on the host tile. Separate keyboard focusability
   from touch delivery; `hasControls()` must not classify a touch-only provider as
   non-interactive. Retain a visible route into keyboard controls where supported.
4. Ensure each down/move/up/cancel sequence has one owner. Respect provider
   `requestDisallowInterceptTouchEvent`, scrolling and canceled/drag gestures.
   Parent page navigation may take an unclaimed drag with normal cancellation,
   never a click after cancel. Provider updates must not duplicate listeners or
   deliver an old gesture to replacement content.
5. Verify direct touch in the expanded view and explicit Restore/Back behavior.
   Provider activities may cross packages; this is legitimate app behavior, not
   permission to disable a coordinator test guard.
6. Update widget/podcast guides, source mockups and testing records with actual
   results. No compatibility switch or extra user setting for the old interception.

## Provider coverage and evidence

Start with the existing separate-package provider fixture. Its Press counter
proves an action reached the provider; rendering alone does not. Extend that
fixture only where needed to cover behavior missing from its current button:
collection rows/scrolling, disabled or touch-only targets, update/replacement,
and an activity-opening action with a clean return. Run it alongside independent
real providers. Fixture coverage and real-provider acceptance are separate.

| Provider / behavior | Required observation | Evidence limits |
| --- | --- | --- |
| Existing separate-package fixture: button and update counter | One tap produces exactly one provider action/update; no host expansion. Title expansion and long press produce no counter increment. | Deterministic routing evidence; does not establish third-party compatibility. |
| Fixture collection: several rows beyond the viewport | Scroll in both directions, select the intended row once, retain position on ordinary updates, cancel drags without selecting a row or paging Home. | Add a real collection; a vertical stack of buttons is not a scroll test. |
| Fixture edge cases | Disabled and inert targets, touch-only/non-focusable action, provider root action, long press, cancellation and replacement during touch follow the contract above. | Keep dispatch outcomes observable in the provider; do not test only host method return values. |
| AntennaPod: configured media controls | On-dashboard play/pause with audible tablet output, time/icon updates, rewind/forward, and expanded touch/return. | App-only playback and screenshots of a playing widget do not prove which control started it. |
| Independent collection provider, starting with the reviewed Fossify Calendar widget | Populate disposable test entries, verify actual scrolling and row action, then return from its app. Verify the selected variant is a collection before counting it here. | An empty or single-row widget is insufficient. Select another reviewed collection provider if this variant cannot cover scrolling. |
| Independent display/launch provider, starting with the reviewed Breezy Weather widget | Render provider data, preserve its declared root/child app-opening behavior and allow host title expansion separately. | No invented host click for a passive surface. Record missing data/configuration separately. |

Use the tablet for full touch acceptance and audible media, Cast1 for remote
acceptance, and Pixel for representative touch/accessibility and restoration
checks when available. Record provider version, widget variant, host APK/hash,
device, input method, starting state, action and observed result. Several passing
providers demonstrate broader coverage; they do not certify every Android widget.

## Acceptance and validation

- [ ] Tablet, real AntennaPod: from a paused populated widget, tap Play on Home;
  remain on the same Home page, hear audio, see Pause and elapsed-time updates.
  Tap Pause in place; hear audio stop and verify time stops advancing.
- [ ] Record real rewind/fast-forward behavior and asynchronous updates. Skip may
  advance the test episode/queue: use the public test feed and record that change.
- [ ] Tap the title/expand target; verify full title, provider/version, saved size,
  direct full-screen touch, visible Restore and return to original page/focus/size.
- [ ] Cast1: short OK still expands; held OK still opens the context menu; D-pad
  focus stays on the dashboard tile until explicit full-screen Interact.
- [ ] Touch-only/non-focusable provider actions work. Disabled controls do not
  become host expand actions merely because they have no click handler.
- [ ] Accessibility traversal reaches provider controls and host Expand/Restore/
  widget-menu actions with distinct labels. Activating a provider action operates
  it once. Keyboard, touch and accessibility focus do not overwrite each other's
  interaction policy when the input method changes on one device.
- [ ] Drag/scroll/cancel and a provider update during touch do not produce an
  extra playback action, accidental expansion or unintended page change.
- [ ] Move/Resize and phone previews never operate the real provider. Missing,
  unavailable and too-small widgets keep their existing recovery behavior.
- [ ] Fixture, real media, real collection and independent display/launch-provider
  checks above have separate results. No blanket compatibility pass from a single
  player, an empty widget or a successful install.
- [ ] Small saved spans, including this tablet's 3 × 1 and Cast1's 3 × 2 / 4 × 2,
  remain correctly measured with the accessible host header; test text expansion.
- [ ] Add meaningful regression coverage: provider-action consumption versus host
  expansion, unhandled/disabled content, long press, cancellation and edit preview.
  Use an actual clickable/touch-only fixture, not assertions mirroring an override.
- [ ] Run container `task check` and `task build`; deploy one new frozen/versioned
  APK with `task deploy` to Cast1, Pixel and tablet, preserving app data.
  Keep install acceptance separate from foreground tests and coordinator holds.

## Completion gate

Close this shared-host correction only after the gesture/focus/accessibility
contract and provider coverage above pass, or a concrete limitation is explicitly
accepted and documented. A rendering pass, a source change removing the override,
or one successful Play tap is not sufficient. Record open cases in this plan and
TODO; do not mark the parent widget-host interaction work complete while its
dashboard still redirects provider controls to expansion.

## Plan presentation validation — 7 December

The three 1440 × 900 mockup pages passed the pinned browser-container check for
overflow, browser errors and inline assets. The standalone walkthrough now embeds
its SVGs, so it also works inside the Markdown renderer's `srcdoc` frame without
depending on relative image paths. The actual rendered plan and its embedded
walkthrough were checked in Chromium: no broken images or browser errors; all
three walkthrough SVGs loaded. The standalone gallery also fit a 390-pixel mobile
viewport without horizontal overflow. Captures and the review result are under
`artifacts/widget-host-plan-review-2026-12-07/`. These checks validate the plan's
presentation, not Android widget behavior or an implemented fix.

## Dependencies and scope

Resume tablet input only after coordinator recovery clears the outstanding cleanup
safely. Capture a fresh frame before new gestures, separate physical and automated
input during a measured sequence, and verify release/cleanup receipts. App-only
sound already passed with Will's confirmation; this does not waive hosted playback
acceptance. AntennaPod stays installed and its configured widget should be retained.
Pocket Casts mobile installation remains deferred by Will; it is not needed to fix
or test this shared host bug. Will authorized implementation after reviewing this plan. The shared host changes
and versioned deployment are recorded below; acceptance remains open.

## Implementation — 7 December

The live Android widget wrapper now leaves child touch dispatch to Android and
consumes inert content without invoking the host expand listener. Placeholders
and edit previews retain host input. The host title has a visible expand glyph,
click/long-click actions and a 48 dp height; provider geometry now subtracts the
actual 72 dp chrome (48 dp title plus vertical padding). Saved spans are unchanged;
small-span physical acceptance remains required. The wrapper is excluded as an
accessibility node so its title and provider children remain separate targets.
Keyboard `performClick` on the tile still expands. Expanded Interact no longer
uses keyboard focusability to classify a widget as display-only.

A Robolectric API-34 test dispatches actual touch streams through the production
wrapper, verifying one child action, no expansion for child/disabled/inert/canceled
input and retained host keyboard activation. Broader fixture/provider, collection,
accessibility, geometry and hardware checks in this plan remain open. Container
checks and a versioned fleet deployment are in progress; no hardware pass claimed.

### Build and deployment result

`task deploy` passed container checks (773 Android tests, zero failures/skips),
Android lint and APK assembly. Frozen debug **0.1.202**, SHA-256
`5f427a6ad51e90bb0b5c145571948544392694a7a33b55c58c12a3ba8f437792`,
is under `artifacts/deployments/0.1.202/`.
Submitted install-only jobs: Cast1 J‑e086d68147c6 (queued behind another owned
session), Pixel J‑688dfb254d84 (connection unavailable), tablet J‑0f8a1b505c07
(recovery fence). Submission is not an installation or hardware-acceptance pass.
The deployment runner retains their IDs and follows their results.

The same coordinator now reports **0.1.369 / dce707c3** and a 64 MiB APK policy.
The previous large-APK blocker is resolved: Pocket Casts mobile registration
succeeded/already matched the exact inspected hash. Install-only requests were
accepted for tablet J‑77224921bdb6 (recovery held) and Cast1 J‑9a8ef8ed23bf
(another session owns the device). No TV-only APK was substituted.

### Cast1 follow-up

Homeboard 0.1.202 installation and launcher verification **passed** in
J‑e086d68147c6. Remote J‑3e4bbf94c169 then passed short OK → expanded real
provider, Back → same Home page 2/2 and selected instance 34 at 3×2, and held OK
900 ms → the existing widget context menu. The expanded details showed fixture
version 0.0.7 and saved 3×2. Provider updates continued across expansion/return.
The session ended through owner Stop with `cleanup_complete: true`, no unresolved
effects and no recovery fences. These are remote/restoration results, not tablet
touch or audio acceptance. [Expanded](../testing/2026-12-07-widget-touch/cast1-expanded.png),
[restored](../testing/2026-12-07-widget-touch/cast1-restored.png),
[menu](../testing/2026-12-07-widget-touch/cast1-menu.png).

Pocket Casts install J‑9a8ef8ed23bf independently verified SHA-256
`a0159a347ba3a7411b36e08e4869f1c2b9374c07a2f9b8b62a45ec04a705e97a`
on Cast1. Its launcher-only continuation was canceled after retaining the
install receipt; final status is **APK installed; launcher unverified**, with
health ready. This is not a Pocket Casts widget/launch pass.

Next: resolve the tablet's existing coordinator cleanup fence, finish its queued
Homeboard/Pocket Casts installs, verify direct dashboard touch playback with sound
and the saved 3×1 geometry, then collection/gesture/accessibility coverage.
Pixel J‑688dfb254d84 subsequently reconnected and completed APK installation;
its launcher-verification continuation failed `device-locked`. Its final evidence
is retained under `artifacts/deployments/0.1.202/phone-pixel-8-pro/evidence/`.
This is installation evidence, not launch/touch acceptance. Do not resubmit
the tablet's held installs or bypass recovery.

### Tablet connection diagnosis and recovery — follow-up

Will confirmed `@will-latitude5320` is listed under Paired devices. The saved
endpoint 192.168.4.56:42757 was still displayed but refused TCP connections in
J‑79f4647b34d2 (before authentication). After toggling Wireless debugging, Will
reported 192.168.4.56:39311. Supported coordinator readd J‑b6e9594105cd verified the
endpoint change and recovered the connection incident. Re-pairing is not the
remaining blocker. Cleanup still failed when replaying the original touch-test
journal, so the recovery fence and queued installs remain. Current evidence is
`artifacts/podcast-widgets-2026-12-07/tablet-new-port-recovery/`.

A recovery-code investigation/fix and a verified device restart are separate next
steps with different interruption costs; Will was asked which to pursue. No
restart, manual fence clearance or direct device command was performed.

After Will's “ok”, work proceeded on coordinator recovery first. The original
coordinator-owned trace proves two accepted DOWN/UP pairs before
`ABORT,app-content-unavailable`; no contact remains active. Existing recovery
accepted only balanced COMPLETE traces and repeatedly attempted cancellation
against already released contacts. Candidate coordinator 0.1.371 accepts strictly
validated balanced ABORT traces after verifying the owned helper has stopped.
Malformed, ambiguous and active-contact evidence continues to require cancellation
or fencing. Source and acceptance ledger:
`/home/will/chromecast-coordinator/docs/plans/2026-11-06-touch-cancellation-recovery.md`.

Corrected frozen candidate `d80d54cb` passed all 80 combined capability-inventory
and touch-recovery cases (container `20261207-185819-2447460`). Earlier focused
results and generated-inventory failures are retained separately. Its complete
two-shard validation originally waited behind the original live full run. That
waiter exited 143 before starting the corrected run; its old receipt is not a
current liveness signal. The original full run completed all 10,538 primary cases
with 10,532 passes, five justified role skips and the single inventory failure;
all five supplemental replacements passed. The corrected full run was started
directly as `20261207-200013-2583755` (still running at this checkpoint). Its pinned
runtime build `20261207-200031-2584638` passed packaging and runtime imports.
Neither coordinator deployment nor physical tablet recovery is complete. Existing
queued installs remain unchanged; a reboot has not been performed.
