# Homeboard on phones and tablets: touch UX redesign

**Superseded interaction design, 8 December 2026:** Will rejected the implemented
Previous/Next controls and requested a pass over the entire touch interface.
Use the [second design pass and interactive review](2026-12-08-touch-interface-second-pass.md)
for current decisions. The implementation/history below describes 0.1.211 and is
not the accepted touch design. Hardware acceptance remains open.

**Earlier scope:** Will requested a substantial
touch redesign on 7 December 2026. Two reported blockers define the first gate:
**cannot change screens by swiping or any other means**, and **cannot exit settings**.
Settings must have a different presentation on phones/tablets from a TV remote menu.

**Updated scope:** implement native touch navigation and adaptive settings now.
Homeboard's own NPR-seeded podcast player replaces the retired controller
experiments; it already streams and has its own library/discovery. Generic Android
widgets remain optional and receive ordinary provider touch without app-specific
adapters. Finish the already-authorized experiment retirement through existing
coordinator jobs; no new blacklist, migration layer or provider adapter.

[Open the interactive phone/tablet mockups](2026-12-07-touch-device-ux/index.html).
The walkthrough includes Dashboard, Apps, Settings, widget detail and arrangement,
plus the workflow diagram. All episode/weather values are illustrative. These
are design prototypes, not screenshots or evidence of working Android behavior.

## Goal and scope

Use Homeboard directly on a tablet or phone: reach every dashboard page and app,
operate an installed widget, inspect richer information, adjust settings and get
back without a remote, hidden gesture or lost place. Preserve the familiar content,
saved layout and provider-owned controls; replace the remote-dependent interaction.

This covers the **native Android application** on touch devices. The phone browser
that controls a separate TV remains a distinct interface. TV menu depth is a
separate TODO: keep remote operation working during this change, without treating
the current pie hierarchy as the final TV design. The existing native podcast library/player remains the single listening interface;
no provider gesture emulation is proposed.

## Evidence and baseline

Baseline: Homeboard **0.1.202**, source `05407c3` following `3b19bb8` and `6221fa8`.

| Evidence | Finding | Consequence |
| --- | --- | --- |
| Will's tablet/phone report | Cannot switch screens or exit settings | Blocks ordinary use; reproduce both first |
| `MainActivity.buildHome()` | Footer describes Right/held OK; it is a TextView, not a page control | Remote instructions do not provide a touch route |
| `advanceHomePage()`, `showApps()`, `showHome()` and key dispatch | Existing navigation state and actions are available; inspected dashboard code has no horizontal pager gesture handler | Reuse navigation logic behind new touch controls, rather than inventing another page model |
| `showMenuPage()` and `menuCenter()` | Pie center cycles More/First page on multipage menus; Back/Close appears for other cases | Center is not a persistent exit; user can keep cycling pages |
| `backMenu()` | Existing back logic visits prior option pages before parent menus | Touch hierarchy should separate list scrolling/paging from parent navigation |
| `PieMenuView.onTouchEvent()` | Custom drawing maps release location to a sector/center | Enlarging targets alone does not produce a touch settings information architecture |
| Manifest | MainActivity is locked landscape | Respect handheld orientation as part of adaptive layouts; retain TV landscape |
| `AndroidWidgetExpanded` | Fixed horizontal 2:1 provider/detail layout and an Interact control | Reflow for available width and remove the touch prerequisite to enter provider controls |
| Recent acceptance | Cast1 remote restoration passed; tablet app audio/setup passed; direct hosted playback remains open | These do not establish phone/tablet navigation acceptance |

Source inspection explains missing/discoverability risks; it does not establish
the precise cause of every reported settings exit failure. Capture the actual
tablet/phone starting screen and behavior before modifying it. Tablet recovery
is separately being validated in the coordinator; respect its fence and existing
queued installs. No direct-device fallback or duplicate install submission.

## Cooper design review

Apply the [shared Alan Cooper design filter](/home/will/docs/howtos/alan-cooper-design-filter.md).

- **Primary profile/context:** Will touches a nearby tablet/phone to browse the
  household dashboard and listen to a podcast. These behaviors are observed;
  broader household preferences remain assumptions. Remote and accessibility
  users remain supported, including a keyboard attached to a tablet.
- **Ordinary scenario:** open Homeboard → choose a Home page → tap native podcast Play →
  inspect a larger view → Restore dashboard → open Apps → return to the same Home
  page. Finish with playback and location intact, no unexplained mode change.
- **Settings scenario:** Settings → Appearance → change a reversible value →
  Back to Settings or Close settings → return to the originating screen. A second
  run must not require retracing introductory steps or remote button instructions.
- **Interruption:** rotate, background the app, open provider setup or lose the
  provider during use. Restore the destination/page, open section and any draft;
  do not silently change the default Home app or lose bindings.
- **Work removed:** no remote needed for paging/exit, no repeated widget setup,
  no hidden Interact step for touch, no paging through four-item settings menus.
- **Severity:** missing screen navigation and exit block the goal. Remote-first
  settings hierarchy and fixed detail geometry create substantial friction.
- **Framework:** three named touch destinations, explicit Home page controls,
  adaptive list settings, contextual detail, visible edit commitment and recovery.
- **Disposition:** conditional design direction. Mockups must be walked through;
  implementation and physical phone/tablet acceptance remain open.

## Proposed interaction framework

### Dashboard and Apps

- Touch devices have visible **Home**, **Apps**, **Settings** destinations. Home
  remembers its last page; Apps remembers its own position. Buttons work without
  a prior focus-selection tap. Tapping an already active destination is inert.
- Home shows **Previous · Home 2 of 3 · Next** in a reserved navigation band.
  First/last boundaries are explicit and disabled; no wraparound or accidental
  jump into Apps. Apps is reached by its named destination. TV keeps its existing
  Right-to-All-Apps behavior for this release.
- Swipe horizontally on the page-navigation band or unoccupied dashboard
  background to change Home pages. Use platform touch slop, dominant horizontal
  movement and ACTION_CANCEL handling; one gesture commits at most one page.
  This is an alternative to the visible buttons, never the only route.
- Do **not** install a global interceptor over widget content. A gesture starting
  inside an Android provider or a scrolling native widget belongs to that view.
  Provider horizontal collections and vertical lists must remain usable. When
  tiles cover the page, the reserved navigation band remains available for swipes.
- Apps uses a touch-scrollable grid with readable labels and a visible Home
  destination. Search is a local installed-app filter, with keyboard dismissal
  before leaving; clear preserves the unfiltered position where practical.
- Empty Home still exposes Add widget, Apps, Settings and navigation. One-page
  layouts retain reachable controls with unavailable arrows disabled.

### Settings: a different touch interface

**Phone / narrow window:** full-screen labeled list → section → setting. Standard
rows, switches, selectors and text fields replace the pie. Section lists scroll;
their scroll position is not a navigation-stack entry. Toolbar **Back** means
parent section, with a named destination. **Close settings** is always visible
and returns directly to the screen/page from which settings was opened.

**Tablet / wider window:** category list on the left and selected section on the
right, with a visible title and Close settings at the top. The content pane
scrolls independently; nested sections provide a labeled parent action. Do not
copy the TV pie into a smaller box. Choose one/two panes from measured available
width and minimum readable content widths, not a guessed device name.

Both presentations use the same setting definitions, values, validation and
actions. Extract semantic sections/commands from MenuSpec where appropriate;
keep four-arm placement and option-page indexes in the TV renderer only. Audit
custom screens and commands so no setting becomes available only on TV. This
needs a deliberate presentation layer, not button-by-button copied business logic.

Keep reversible setting saves and Undo consistent with current behavior. Reserve
Apply/Cancel for existing previews or genuinely transactional edits. Back/Close
cancels an uncommitted preview and restores its prior value; preserve explicit
drafts across interruption. Document each editor's save boundary before migration.
Never close an editor by implicitly applying a preview. External Android provider
or system settings retain their own navigation and permission decisions.

### Widget use and richer full-screen views

- Provider controls receive normal touch on Home and in detail. Host title/expand
  opens the richer presentation. Show a discoverable host menu action for widget
  settings/arrangement; long press is an optional shortcut, not the only route.
- Phone details stack the provider or native content above its richer information
  and actions; tablet details may use two panes when both remain usable. Provide
  a persistent **Restore dashboard** action outside the scrolling content.
- Each widget type must still provide more data and/or detail in full screen.
  Preserve existing Calendar/Rain/Air/Clock/Favorites/Timers/Groceries content and
  Android provider identity/version/saved size/app actions. Do not replace detail
  with a stretched duplicate or provider-specific Homeboard playback UI.
- No Interact toggle is needed to touch provider controls. Remote focus entry and
  exit may remain separate; mixed keyboard/touch use cannot leave an invisible
  trap. Back from provider interaction or nested details follows a visible stack;
  Restore always returns to the saved Home page/widget/size.

### Arrangement and adding widgets

- Expose **Arrange** on Home and a labeled per-widget menu. Editing has a visible
  scope and a fixed **Cancel / Done** bar. Tap selects a widget; drag/resize shows
  a preview. Also offer explicit Move/Size controls for accessibility and cases
  where dragging is difficult. A scroll/swipe must not delete or activate a tile.
- Keep the prior layout until Done; Cancel restores it. Preserve the draft across
  rotation/backgrounding; Android Back cancels the edit with the same documented
  outcome. Do not introduce per-tile save rituals or lose current Undo semantics.
- Add widget uses a searchable/labeled list of native types and installed Android
  providers, with provider setup and consent delegated to Android. After return,
  review placement, then Add; canceled/failed setup keeps existing widgets.
- Respect provider minimums and source host limits. Never shrink or crop an
  interactive provider to pretend it fits. A narrow screen needs either a layout
  that really fits, or an honest Open widget placeholder with the reason; full
  detail remains reachable. Reflow never rewrites saved sizes/positions silently.

### Device, input and accessibility policy

Use Android TV presentation on actual TV mode; use touch presentation on phones
and tablets. Width controls touch pane layout. Input capabilities/last interaction
control hints and focus treatment, not a sudden settings redesign after one key.
An attached keyboard or remote does not turn a tablet into a TV. Pointer and
touchscreen support on a TV do not silently migrate its menus mid-session.

Respect handheld orientation and insets; keep TV landscape. Audit native UHD
embedding, root coordinates, system gesture edges and dialog back dispatch before
changing orientation policy. Test the existing landscape phone case as well as
portrait, split-screen and wider tablets. Saved dashboard geometry remains a
user choice; orientation changes only the presentation/viewport.

Use native accessible controls, meaningful names, logical focus/reading order,
at least 48 dp action targets and visible enabled/selected states. Check large
text, English/Thai, TalkBack, keyboard and Android system Back. Android Back and
the visible Back action must converge on the same controller, without requiring
hardware key-up events to exit an embedded overlay.

## Mockups and workflow

[Interactive walkthrough with phone/tablet views and diagram](2026-12-07-touch-device-ux/index.html).
Use its top scenario buttons or the controls inside either device. It illustrates
navigation and restoration, not Android provider internals. Phone/tablet sizes
are illustrative layout targets; measurements must be verified on the actual devices.

![Touch dashboard design](2026-12-07-touch-device-ux/dashboard.png)
![Adaptive settings design](2026-12-07-touch-device-ux/settings.png)
![Touch widget detail design](2026-12-07-touch-device-ux/widget.png)

## Implementation sequence and gates

1. **Capture the blockers.** On the current tablet/phone build, capture starting
   page, attempted swipe, settings root/submenu, system Back and exit attempts.
   Distinguish missing touch routes, clipped targets and a back-dispatch defect.
   Finish coordinator recovery first; preserve the evidence and existing installs.
2. **Extract shared actions/state.** Map all settings and custom panels to semantic
   categories, commands and persistence boundaries. Keep one navigation controller
   for page/location, touch buttons and remote actions; preserve saved data.
3. **Restore basic navigation.** Implement Home/Apps/Settings destinations, page
   controls, safe page gestures and reachable settings exit. Reproduce and fix
   both reported blockers before treating visual work as accepted.
4. **Replace touch settings.** Native phone lists/tablet panes; shared editor
   actions; consistent Back/Close, value previews and return state. Audit reachability
   against every existing setting, including specialized/custom screens.
5. **Adapt detail and arrangement.** Rich full-screen content, touch host menu,
   provider dispatch, adaptive layout, explicit edit draft/Done/Cancel and setup
   return. Verify this across native and third-party widgets, not just podcasts.
6. **Validate and deploy.** Use container build/check/bundle and meaningful Android
   interaction tests. Deploy a new version with `task deploy` to Cast1/Pixel/tablet;
   use owned coordinator jobs, battery override if required and preserved app data.
   Keep installation, launch, physical navigation and audible playback as separate
   results. No acceptance based only on this browser prototype.

## Acceptance matrix

| Scenario | Expected observable result |
| --- | --- |
| Touch-only Home with 1, 2 and many pages | Every page reachable by visible controls; safe swipe alternative; correct disabled boundaries |
| Home ↔ Apps | Direct tap succeeds; both prior page/scroll states survive return; empty states work |
| Settings root and deeply nested section | Back reaches parent; Close exits directly to origin; neither cycles option pages |
| Settings entered from Home 2 and Apps | Correct origin, page and scroll restored; no layout reset |
| Phone vs tablet | Phone lists and tablet panes; all sections/actions reachable; no remote-only instruction or pie dependency |
| Reversible values, preview, draft | Save boundary matches UI; Cancel restores; Close/Back never commits a preview implicitly |
| Gesture on provider button/list/horizontal collection | Provider owns the gesture; one intended action; no host expansion or page change |
| Swipe on navigation band / blank background | At most one page change; short/vertical/canceled gesture does not activate controls |
| Rich widget view | More data/detail, reachable Restore, original page/focus/size restored; audio continues as intended |
| Edit drag/resize + Cancel/Done + Undo | Preview accurate; Cancel restores; Done commits once; Undo scope correct |
| Rotation, background/resume, setup cancellation | Location/draft/binding retained, no duplicate widget or lost settings |
| Insets, 200% text, Thai, TalkBack, keyboard | Controls reachable/readable, no focus trap; system Back and visible Back agree |
| TV remote regression | Existing short/held OK, paging, menu Back, widget restoration and Cast1 checks pass |
| External provider on a touch device | Ordinary provider input is dispatched without host expansion/page changes; provider limitations are recorded. Podcast-specific playback acceptance has stopped; no custom adapter is required to close this redesign |

Mockup browser validation and real-device receipts will be recorded separately.
The original prototype checks did not establish Android implementation or device
acceptance; December 8 implementation and checks are recorded below.

## Related work

- [Shared Android widget touch controls](2026-12-07-android-widget-touch-controls.md).
- [Podcast compatibility](2026-12-07-podcast-widget-compatibility.md).
- [Existing full-screen widget requirement](2026-11-17-widget-full-screen.md).
- [TV menu depth exploration](../../TODO.md): eight-way pie, shallower settings
  hub, common actions and ancestor shortcuts; deliberately separate from this work.

## December 8 implementation decisions

Baseline 0.1.209 / d816da1. Tablet install/launch is now verified; source blockers
remain the missing visible destinations and radial-menu-only touch settings.
Apply the shared Cooper filter above to this updated scope: listening and routine
configuration come first; visible location, Back/Close, preserved origin, direct
touch and truthful preview commitment remain the acceptance boundary.

- Implement Home / Apps / Settings, explicit Previous/Next, and one safe swipe on
  the reserved page band or unoccupied Home background. Child widgets retain all
  gestures that start on their content. No global touch interceptor.
- Phone settings become full-screen scrolling native rows. Wide touch windows
  retain root categories beside the current section. Render the existing semantic
  labels/actions and custom editors; remove TV option pagination only in the touch
  presentation. Close is always visible, including custom panels; Back goes to
  the parent, not the previous group of four choices. TV presentation is selected
  by actual television UI mode/features and never changes after keyboard input.
- Keep settings' existing save/Undo boundaries; adjustments offer native touch
  controls with explicit Done/Cancel. Close cancels uncommitted adjustment,
  wallpaper and scale previews. A current-value selector may return to its parent
  after committing; launching another app remains an explicit action.
- Apps gets local search, scrolling content and remembered position. Home retains
  saved grid positions; narrow windows scroll the viewport rather than silently
  changing the saved layout. Touch orientation is unrestricted; TV stays landscape.
- Widget detail keeps visible Restore, adapts provider/detail panes to width and
  permits direct provider touch. Existing Move/Resize previews gain explicit touch
  controls and Done/Cancel. A whole-dashboard drag editor and searchable provider
  add flow remain separate future work; do not claim those prototype gestures.
- Retain touch location and settings section/scroll while rotating or backgrounding.
  On process recreation, reopen the safe top-level category; do not replay nested
  actions, permission requests, device settings or phone enrollment. Cancel
  transient previews before recreation and restore their parent without committing.

Mockups are updated before code to show native Podcasts and the actual shared
settings categories. Validate production Android navigation/Back/Close and child
gesture ownership in containers, then deploy one new frozen version to the fleet.
Record actual tablet/TV acceptance and remaining Pixel access separately.

Specialized editors keep their own content across the available width, within a
persistent touch Back/Close shell; tablet category panes apply to ordinary settings
sections. This avoids compressing the existing multi-pane screensaver chooser.

Final review added explicit read-only guards to the new touch shortcuts and a
regression for leaving Settings with Back before opening widget actions. Preview
editors keep the exit outside scrollable content, including small windows. The
corrected deployment is 0.1.211; 0.1.210 remains an earlier frozen build.

[Implementation, validation and deployment](../testing/2026-12-08-touch-navigation.md)
records the passing 812-test suite and explicit remaining device checks.
