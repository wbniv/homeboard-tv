# Native 4K dashboard

[Android 4K implementation HOWTO](../how-to/android-4k.md) · [Verification record](../testing/2026-11-25-native-4k-dashboard.md)

**Goal:** render Homeboard's actual dashboard, text, charts and widgets at 3840 × 2160 when the connected device and display can support it, by default, while preserving the existing layout, D-pad focus, accessibility, widget interactions, wallpaper behavior and recovery. A 4K HDMI signal carrying an upscaled 1080p dashboard does not meet this goal. On a device whose UI is already 4K, the existing View hierarchy should use that UI without changing display settings.

**Workspace goal clarified by Will, 25 November:** the 4K dashboard should offer
roughly four times the space for widgets. At that checkpoint the proof doubled both rendering
pixels and density, preserving apparent size and logical workspace; it did not
meet this capacity goal. A candidate Dashboard scale setting at 50% would double
the logical width and height (for example, 8×4 cells to 16×8), with smaller text
and controls. Plan a live preview, intermediate scales, preserved placements and
Undo, and verify widget readability/layout at the chosen scale before implementing.
Implementation was authorized by Will on 25 November and has since shipped.
The current native percentage baseline and acceptance are recorded below.

### Dashboard scale implementation

**Baseline corrected by Will, 26 November:** show widget size from the TV's native
4K workspace perspective. The full 16×8 workspace is **100%**, not “50% of the old
1080p-sized layout”. On UHD-capable TVs the existing three renderer scales are
presented as **100%, 150%, 200%**; higher values enlarge widgets. Fresh UHD layouts
start at native 100%. Existing saved layouts retain their actual visual size and
cell placements; only the percentage's reference changes. The saved renderer-unit
representation need not change or gain a compatibility layer. HD-only devices
retain their own native 100% baseline. Settings/header/All Apps/full-screen views
keep normal readable sizing. Use source/sink UHD capability for the baseline so
temporary output-mode changes or ordinary-renderer fallback do not relabel a
UHD TV's saved choice. This supersedes the old percentage labels below.

Cooper application: percentages must express Will's native workspace goal, not
an implementation's compensation for artificial density doubling. State the
native baseline and resulting grid in the live preview. Keep Save/Cancel/Undo
behavior and existing choices stable. The updated
[mockup and flow](2026-11-25-dashboard-scale.svg) precede implementation.

Apply the [shared Cooper filter](/home/will/docs/howtos/alan-cooper-design-filter.md).
Scope: Home settings → Appearance → Dashboard scale, on both normal and native
dashboard builds. Will's explicit goal is four times the widget capacity. The
current fixed apparent size blocks that goal. Keep settings, header, All Apps
and expanded presentations readable at their existing size; scale only Home tiles.

[Screen and workflow mockup](2026-11-25-dashboard-scale.svg) defines native UHD
100%, 150% and 200% choices, the actual Home preview, grid dimensions and
Save/Cancel. Native 100% provides 16×8; 200% provides the former 8×4 capacity.
HD-only devices keep their own 100%, 75% and 50% choices.
Existing cell spans/positions and widget configurations remain
intact; smaller widgets occupy the same cell coordinates. Explicit grid counts
adjust with scale; Auto calculates the scaled fit. Do not stretch existing spans
to fill the new space. A compact control panel overlays the bottom of the preview;
controls retain normal size and the dashboard is blocked from editing during it.

Flow: Appearance → scale preview → select size → Save → Appearance. Cancel or
Back restores the previous scale, page and focus without saving. Leaving the app
also cancels the draft; recreation loads the saved scale. Save commits scale/grid
counts together using the existing layout Undo. No new credentials, network call,
display mode or Android density setting. Full-screen widgets retain richer content
and their existing Back/Restore behavior. Secondary needs: TV text scaling,
touch/phone editing, translated labels and Android provider sizing.

Acceptance: deterministic 8×4→16×8 capacity and inverse change; persistence and
Undo restore exact layout/widget data; Auto fit, existing positions, invalid saved
scale and grid counts; container tests/lint/build for both packages. Live preview,
focus/touch transforms, provider widgets, small-text readability, Save/Cancel/Back,
interruption and expanded Restore require device evidence. Preview, Save/Cancel,
Undo and built-in widget Back/Restore passed in the follow-up linked below;
native 100% labelling passed in 0.1.170. External phone transport, screen-reader
and broader provider acceptance remain open. Do not infer those from a build.

**Implemented locally in 0.1.161:** the Home tile area scales independently of
settings and expanded widgets, with a separate draft, fixed automatic spans,
24-cell limits and larger-grid phone editing. Six new regression tests and all
697 JVM tests pass; both package lint checks and phone browser suites pass.
Both packages are installed as 0.1.162 on Cast1, Cast2 and Pixel; the tablet is
queued while unreachable. The 26 November follow-up passed native preview,
Cancel, Save/Undo and Rain/Calendar/Air/Favorites Back and visible Restore at 50%.
Phone browser UI, actual Android editor protocol and an ordinary-app provider
control also passed with a 16×8 grid. Native provider fixture hosting also passed on Cast2 that evening, including
move/resize, expansion, Back/Restore and same-binding Remove/Undo. External phone
transport remains unverified; broader accessibility/lifecycle checks remain open.
See the [follow-up acceptance](../testing/2026-11-26-dashboard-scale-acceptance.md)
and the
[scale implementation and acceptance record](../testing/2026-11-25-dashboard-scale.md).

**Evidence:** coordinator passive inspection on Cast2, 2026-11-23, reported physical/output 3840 × 2160 at 60 Hz, Android logical display override 1920 × 1080. The detailed coordinator display evidence is retained locally in `docs/diagnostics/cast2-display-2026-11-23/`. The current dashboard is a normal Android View hierarchy. [Android's surface documentation](https://developer.android.com/media/media3/ui/surface) says a SurfaceView can use the full display resolution even when the UI layer is lower resolution. [SurfaceHolder](https://developer.android.com/reference/android/view/SurfaceHolder#setFixedSize(int,%20int)) supports a fixed buffer size. Neither establishes that the existing View hierarchy can be transparently rendered into that surface with correct input, app widgets, animations, video, overlays and accessibility. [View.draw documentation](https://developer.android.com/reference/android/view/View) warns that software snapshots have compatibility issues with hardware-only features. Android's [TV memory guidance](https://developer.android.com/training/tv/playback/memory) identifies 1080p UI on many 4K devices and limited memory.

Do not change the system-wide display size, density or preferred HDMI mode as a shortcut. Do not claim a 4K dashboard based on HDMI mode, an enlarged bitmap, screenshot size or a 4K wallpaper alone.

## Engineering gates

### Production integration authorized · 26 November

Will directed automatic 4K implementation and clarified that performance metrics
are informative, not a gate on going 4K. Use the proven embedded hierarchy in the
ordinary launcher on Android 11+ when the active TV output is UHD and Android's
ordinary UI is lower resolution. A UI already at native resolution needs no extra
surface. Keep the native 100% workspace preference independent, and preserve existing
settings, widget IDs, focus, phone editing and Home intent identity.

Applying the [shared Cooper filter](/home/will/docs/howtos/alan-cooper-design-filter.md):
Will wants sharper widgets and the chosen larger workspace without launching a
separate engineering app. Automatic selection introduces no new setup or UI flow;
existing About readings explain the actual surface, and existing scale controls
remain the user's capacity/readability choice. Recover to the ordinary renderer
if native allocation/attachment fails, without a crash loop or a settings reset.
Retain accessibility input forwarding and richer full-screen presentations.

```mermaid
flowchart TD
    A[Open existing Homeboard launcher] --> B{UHD TV output, API 30+, lower-resolution UI?}
    B -- No --> C[Ordinary dashboard]
    B -- Yes --> D[Native embedded dashboard, bounded UHD buffers]
    D -- Setup fails --> C
    D -- Output size changes --> E[Recreate with saved navigation and layout]
    C -- Output size changes --> E
    E --> B
```

Acceptance: Cast2 ordinary-package About and actual Home/All Apps, native 100% grid,
widget Back/Restore and pause/resume; Cast1 ordinary 1080p control. Add meaningful
selection/failure-policy tests and container checks. Test output/lifecycle and
larger-text paths without treating a settings readback as visual acceptance.
Physical panel detail, screen-reader behavior, external phone transport and
broader provider compatibility remain explicit follow-ups where device evidence
is unavailable. Review existing FPS evidence; do not duplicate the other agent's
measurement work or make its completion a deployment prerequisite.

1. **Isolated native surface proof:** in a debug-only activity, request a full-resolution SurfaceView buffer using the current physical display mode, display a diagnostic 4K pattern, and report logical UI size, physical mode and actual surface buffer dimensions. On Cast2, verify native-resolution presentation using independent compositor/output evidence; a 1080p screenshot alone cannot resolve one-pixel 4K detail. Test resize, pause/resume, no-4K output and cleanup. No saved settings or system display changes.
2. **Real dashboard renderer proof:** compare candidate approaches against the real dashboard, including custom Canvas widgets, text, app icons, live Android widgets, video TextureView, focus, accessibility, overlays and full-screen widgets. Measure input latency, memory and frame timing on Cast2. A static 4K bitmap or manually redrawn facsimile is not acceptance. Choose an implementation only after it renders the real interactive dashboard faithfully and actually presents native detail.
3. **Automatic mode and fallback:** choose native 4K only when the output and renderer are verified to support it, keep existing 1080p behavior on Cast1 and unsupported devices, and recover safely from allocation, surface, output mode and lifecycle failures. Never change global settings.
4. **Assets and resources:** remove the current provider-image 1080p target only for a verified native 4K path, with bounded memory and real-device measurements. Test static images, animated assets and video separately; prove actual video output rather than assume TextureView is 4K.
5. **Acceptance:** Cast2 4K pixel-detail evidence and actual user interactions (Home, All Apps, focus, menus, live Android widgets, widget expansions, screensaver, Back and Undo); Cast1 1080p regression; text scale, Thai, screen changes, idle and memory/frame pacing. Install one numbered build on the standard fleet via coordinator. Cast2 is justified for this 4K-specific check; let the coordinator admit or defer foreground work.

## Status

**Automatic native UHD rendering is implemented in the normal launcher.** Cast2
ordinary 0.1.165 reports native dashboard/surface dimensions and passed Home,
All Apps, Rain and external-settings return checks; injected attachment failure
recreated an ordinary dashboard with the layout unchanged. The 0.1.168 rollout
corrects menu/editor bounds to the actual embedded hierarchy. Version 0.1.170
labels the full UHD workspace 100% (16×8), with 150%/200% for larger widgets;
Cast2 verified the actual preview without changing saved placements. See the
[production integration record](../testing/2026-11-26-automatic-4k.md) for current
receipts and remaining acceptance. Performance characterization is informative,
not a gate, per Will's direction. Independent pixel detail, broader providers,
accessibility and lifecycle/output coverage remain verification work. Preserve
user data, the existing interaction model and the pinned upstream boundary.
The [closing round](#closing-round--27-november) on 27 November sorts what is
left into device checks, Watch entries and a proposed separate item.

### Historical priority and connection blocker · 24 November

Will requested focusing on using the standalone tester to determine whether the
new TVs display native 4K detail. The LG is already known to be 4K; its panel
capability is settled. Record source, output, buffer size and physical detail
for each new TV. See the [current status and pending work report](../investigations/2026-11-24-4k-status.md).

Coordinator 0.1.232 inventory on 24 November at 21:26 Bangkok time reports Cast1
as Chromecast HD, limited to 1080p; it cannot supply the 4K test signal. Cast2's
last-confirmed display report (23 November at 12:32) names LG TV SSCR2 on HDMI 2,
3840 × 2160 at 60 Hz, maximum 4K. This is historical input-mode evidence, not a
new panel verification or an exact retail model identification.

Cast2 reconnect job `J‑d8c468ecb9a1` failed `device-not-found-on-network`;
Wireless debugging was not advertising. Fresh display inspection and foreground
tester acceptance could not proceed until the enrolled connection returned.
Later coordinator checks succeeded; this is not a current Cast2 connection block. Do not
bypass recovery or change global display settings. Reconnect evidence is retained
locally in `docs/diagnostics/2026-11-24-4k-reconnect/`. At that point, the next
steps were to obtain the TV model numbers, restore the connection, and run the existing standalone
tester with physical observation of the black/white horizontal and vertical
1-, 2- and 4-pixel bands. Record accepted output, buffer size and panel observations
separately for each TV; ordinary coordinator screenshots alone cannot prove panel
pixel detail.

## Design filter

Apply the [shared Alan Cooper design filter](/home/will/docs/howtos/alan-cooper-design-filter.md) to the existing dashboard rather than introduce a separate configuration workflow. The observed goal is a sharp 4K dashboard on the new TVs; assume the same reading distance, remote navigation and layout until measured. The normal scenario is opening Homeboard on a 4K display and seeing the same dashboard at native detail; variations include a 1080p display, mode changes and an unavailable 4K surface. The finish is a readable, responsive dashboard with unchanged focus and settings. Fallback must preserve the working dashboard, never present an upscaled image as verified native 4K. Acceptance requires the device and interaction checks above; native detail and performance remain open findings.

## Historical candidate investigation · before production embedding

Investigate a private, own-content `VirtualDisplay` rendered to the native-size `SurfaceView`, with a `Presentation` hosting Android Views at native dimensions and appropriately scaled density. The [DisplayManager API](https://developer.android.com/reference/android/hardware/display/DisplayManager#createVirtualDisplay(java.lang.String,int,int,int,android.view.Surface,int)) supports an application-supplied output surface. This is an **unverified candidate**, not an implementation decision: it must preserve normal D-pad/touch dispatch, accessibility, embedded app widgets, focus, TextureView/video, dialogs, animations and Homeboard lifecycle without privileged input injection. In particular, it must be compared against a native-size renderer and tested against real widgets before any default change. A surface containing only a drawn clock or image is not the requested dashboard.

**Probe build:** 0.1.119 includes debug-only `Native4kSurfaceProbeActivity`; it requests a display-sized SurfaceView and logs the logical display, mode, callback and canvas dimensions. It was built with `task check` and `task build`. Cast2 install job `J‑3ff5183c40d7` failed `install-over-foreground` while Homeboard was open, without changing the device. No Cast2 surface result yet; even a 3840 × 2160 buffer alone would not establish one-pixel detail at the panel.

**Surface result, 2026-11-23:** Cast1 `J‑76e1bf04b564` reported logical, mode, surface and hardware Canvas 1920 × 1080. Cast2 `J‑31629f813cd8` reported logical 1920 × 1080, mode 3840 × 2160, surface and hardware Canvas 3840 × 2160. Both coordinator jobs completed; [Cast2 log](../testing/2026-11-23-native-4k/cast2-surface/logcat.txt), [Cast1 log](../testing/2026-11-23-native-4k/cast1-final/logcat.txt). This proves allocation and drawing at native buffer size, not native output pixel detail or the interactive dashboard. Initial Cast1 recipes incorrectly contained capture-only input; their failures are not surface results. Catalog registration was restored to MainActivity after the probe.

**Interactive View experiment:** `Native4kViewProbeActivity` is debug-only and creates an own-content private presentation display targeting a display-sized SurfaceView. It hosts the actual `WorldClockWidgetView` and a selectable button, forwarding D-pad events to the presentation. This is a limited technology probe, not a complete dashboard. Checks passed on the host build container; real-device display sizing, focus and physical output remain to be measured.

**Interactive View result, 2026-11-23:** Cast2 job `J‑94a648550e24` reported logical 1920 × 1080, target/surface 3840 × 2160, presentation root 3840 × 2160 and Homeboard clock 3520 × 296, hardware accelerated at 640 dpi. The capture shows the actual clock widget. However, Down then OK did not activate the test button: the captured button remains `Select test` and the log reports clock activation instead. Do not count D-pad navigation as passed. Coordinator cleanup reported the previous Google TV launcher restored; Will reported a transient "Something went wrong" message afterwards, not explained by the probe log. A subsequent passive capture showed Google TV's Your apps screen. No 4K dashboard implementation is enabled. See the [probe capture](../testing/2026-11-23-native-4k/cast2-views/input-frame-001.png); the later capture is retained locally under `docs/diagnostics/`.

## Tester launcher icon

For the debug-only 4K View tester, add a distinct TV launcher entry with a monitor and 4K line-pattern icon, labelled “Homeboard 4K Tester”. Selecting it opens the existing test activity. The [shared design filter](/home/will/docs/howtos/alan-cooper-design-filter.md) applies: the user wants to find and reopen the test on a TV remote without a developer command; an identifiable label and distinct focusable launcher tile shorten that route. Back returns to the prior launcher. Acceptance: the icon and label appear on TV, open the tester, and Back restores the launcher; the entry is absent from release builds. This is a diagnostic, not a 4K dashboard or a public release feature.

```mermaid
flowchart LR
  A[TV apps list] -->|OK on Homeboard 4K Tester| B[4K world-clock and line test]
  B -->|Back| A
```

**Panel observation:** During the Cast2 0.1.121 line-pattern viewing, Will reported the one-pixel vertical band appeared grey with darkish pink stripes. The band used white against the tester's dark navy background. This observation does not establish where color or resolution loss arose. Add true black/white vertical and horizontal patterns at 1, 2 and 4 buffer pixels; compare both orientations and, where possible, use a native-output capture or close panel photograph. Record TV processing and output format before drawing conclusions.

## Tester information and mode list

![4K tester with display measurements and line patterns](2026-11-23-4k-tester.svg)

The debug tester identifies Android's ordinary UI size, the test rendering surface and View dimensions, and the active physical display mode and refresh rate. A remote-focusable **Show supported TV modes** control opens a read-only, screen-filling scrolling list of resolution/refresh-rate combinations reported by the current display; Back returns to the test without changing modes. Refresh on each opening, avoid claiming every supported mode is native panel resolution, and label unavailable data. The pattern compares 1-, 2- and 4-buffer-pixel white/black lines vertically and horizontally. Pixel patterns in the mockup are illustrative; actual buffer-pixel widths are drawn in code.

[Shared Alan Cooper filter](/home/will/docs/howtos/alan-cooper-design-filter.md): the user is checking whether the TV actually displays 4K detail and needs to distinguish the logical interface, test buffer and current HDMI output. Direct labels and a read-only mode list avoid an unrelated display change. Back restores the tester, then exits to the originating screen; ordinary D-pad focus and accessible text are required. The observed darkish pink/grey one-pixel band is retained as evidence, not attributed to a particular cause without further testing. Accept only when Cast2 shows accurate sizes, the mode list matches Android's reported modes, D-pad opens/scrolls/closes it, and individual buffer-pixel widths are verified separately from any scaled screenshot.

```mermaid
flowchart LR
  A[Open 4K tester] --> B[Read UI, buffer and output sizes]
  B --> C[Inspect vertical and horizontal lines]
  B -->|Show supported TV modes| D[Read-only mode list]
  D -->|Back| B
  B -->|Back| E[Previous screen]
```


The [supported modes mockup](2026-11-23-4k-tester-modes.svg) uses the full remaining height for the list, with a single visible Back action. Up and Down scroll when needed; no pagination controls consume space when all modes fit. This follows the shared design filter by making the reported modes immediately scannable and avoiding unnecessary navigation. The workflow remains tester → modes → tester, and the acceptance check includes a short list and a list taller than the screen.


## Standalone tester

The tester becomes a separately installed diagnostic app, `net.biohack.homeboard.tester`, with its own phone and TV launcher entries, label, icon and banner. The Homeboard debug probe remains available for engineering checks but is no longer a second launcher entry. Share the existing tester activity and actual clock widget so the line patterns, measurements and mode list have the same behavior in both contexts. The standalone manifest does not declare a Home launcher or Homeboard services. The [tester mockup](2026-11-23-4k-tester.svg) and [modes mockup](2026-11-23-4k-tester-modes.svg) describe the unchanged screens and workflow: launch → tester → modes → tester → exit.

The [shared Alan Cooper design filter](/home/will/docs/howtos/alan-cooper-design-filter.md) is applied: a distinct icon and name give the user a direct, repeatable way to open the diagnostic; the same screen and remote actions avoid relearning it. Phone touch and TV remote are both intended inputs. Acceptance: a separate package installs without altering Homeboard, the icon launches on phone and TV, the modes list opens and Back returns, and the test reports its own surface and physical display mode. Check device availability through the coordinator; report unverified interactions and queued installs accurately.


## Resolution-size background and fixed content

The standalone tester draws its controls and test content inside a fixed 1920 × 1080 buffer-pixel rectangle anchored at the upper left. Behind it, the full surface contains nested, distinct, labelled 960 × 540, 1280 × 720, 1920 × 1080, 2560 × 1440 and 3840 × 2160 rectangles, all measured in rendering-buffer pixels and anchored to that same corner. Rectangles larger than the surface are naturally clipped; these are size references, not a claim that the panel is displaying one buffer pixel per panel pixel. The test uses the full reported output size up to its existing 4K cap. [Mockup](2026-11-23-resolution-size-background.svg).

Apply the [shared Alan Cooper design filter](/home/will/docs/howtos/alan-cooper-design-filter.md): the user wants to see precisely how much of the available surface a Full HD design occupies, so the common origin and explicit pixel labels make the comparison direct. The existing tester → mode list → Back workflow stays intact, with controls readable over a translucent panel. Verify the actual canvas and root sizes, the 1920 × 1080 bounds, visibly different colours and focus/Back on 4K and 1080p devices; phone and smaller surfaces must clip rather than silently scale the fixed content. Do not interpret a screenshot resampled by the coordinator as proof of native physical pixel delivery.


**Cast1 check, 0.1.126:** The [initial capture](../testing/2026-11-23-native-4k/cast1-size-background-126/input-frame-001.png) shows a 1920 × 1080 UI and test surface; the [modes capture](../testing/2026-11-23-native-4k/cast1-size-background-126/input-frame-002.png) shows the supported-mode list after OK. The size labels were too dim under the content overlay, so the next build reduces that overlay's opacity. Cast1 is 1080p and cannot establish the 4K presentation or physical pixel accuracy.


## Highest available mode and phone orientation

For the standalone diagnostic, choose the largest pixel area from `Display.getSupportedModes()`, preserving the current refresh rate as closely as possible among modes at that resolution. Request that mode on the tester window only; Android may ignore the preference, so show requested, actual and rendering-buffer sizes separately. Update the buffer when the active mode changes. Use the active mode in the activity's rotated orientation, including naturally portrait phones, and preserve aspect ratio. Do not cap the buffer at 4K silently; if allocation fails, report the failure rather than claim native output. The current-mode selection is reset by window lifecycle. This is a diagnostic request, not a global display change or a 4K dashboard implementation.

Apply the [shared Alan Cooper design filter](/home/will/docs/howtos/alan-cooper-design-filter.md): Will needs to see the highest available detail without guessing, while seeing whether the device actually accepted it. The existing layout and mode-list workflow remain; [mockup](2026-11-23-4k-tester.svg) stats gain requested and actual values. Acceptance: prove ranking and refresh tie-breaking, rotated phone sizing, mode-switch buffer rebuild, honest rejected-mode reporting and exit restoration; inspect the Pixel and a 4K Chromecast when available.


**Pixel failure evidence, 0.1.127:** The coordinator's activity dump showed the physical display awake and the tester activity visible in landscape, 2244 × 1008, while the tester-created virtual display was portrait, 970 × 2160. This confirms that the earlier natural-orientation sizing produced a mismatched surface. The virtual display also reported sleeping while the physical display did not; the coordinator incorrectly labeled the launched session `device-asleep`. The [coordinator bug report](/home/will/chromecast-coordinator/docs/inbox/2026-11-23-pixel-virtual-display-device-asleep.md) records the observations without asserting the parser cause.


**Cast1 check, 0.1.128:** The [initial capture](../testing/2026-11-23-native-4k/cast1-highest-mode-128/input-frame-001.png) reports requested, current and surface sizes of 1920 × 1080 at 59.94 Hz, with the size backgrounds visible. The [modes capture](../testing/2026-11-23-native-4k/cast1-highest-mode-128/input-frame-002.png) shows the reported list; Back returned to the test. The standalone selection and rotation unit tests and lint passed. The updated APK installed on the Pixel, but Pixel orientation and actual mode-switch behavior have not yet been checked on-device. Cast2 was unreachable at this 23 November checkpoint. The [current tester record](../testing/2026-12-01-4k-tester-api-information.md) supersedes that connection status: 0.1.191 is installed on all four devices, with UHD API/layout acceptance on Cast2/LG in 0.1.190.


## Consolidation verification, 23 November

**PASS — existing standalone tester source consolidated; no native 4K dashboard implementation added.** Container `:tester:testDebugUnitTest`, `:tester:lintDebug` and `:tester:assembleDebug` passed during repository cleanup. The four mode-selection/orientation tests passed. The tester source/build/test files match the already frozen 0.1.130 source manifest; consolidation records previously loose files rather than changing the main dashboard. Physical 4K pixel-detail, Pixel orientation and dynamic mode-change acceptance remain open; a successful package does not establish those device results.

## Full dashboard activity proof on 25 November

Will authorized implementing the remaining dashboard work. First prove the real
activity before enabling automatic native rendering. The existing Presentation
clock experiment leaves activity windows and input unresolved. The next debug-only
candidate launches a subclass of the actual MainActivity on an app-owned private
VirtualDisplay connected to a native-sized SurfaceView. Android creates its Views,
window and resource configuration on that display; this avoids drawing a snapshot
or rebuilding a second dashboard. The subclass uses the saved dashboard and its
normal controls. The host forwards local key and scaled touch events to that own
activity without privileged injection. A separate task avoids moving the ordinary
launcher task between displays. No display settings are changed.

[Proof screen mockup](2026-11-25-native-dashboard-proof.svg). Applying the shared
Cooper filter: Will wants the existing dashboard sharp without maintaining a
second layout. Keep its normal objects and navigation; engineering entry and Menu
exit exist only in debug. A failed display or activity launch shows an explicit
failure and Exit. Release builds have no proof entry. No default switch until
native pixel detail, windows, external-app return, widgets, accessibility and
lifecycle pass. The LG's physical capability remains settled.

```mermaid
flowchart TD
  A[Coordinator opens dashboard proof] --> B[Surface at active physical output size]
  B --> C[Own private display with proportional density]
  C --> D[Actual dashboard activity and saved layout]
  D --> E[Normal widget expansion and menus]
  E -->|Back or Restore| D
  D -->|Menu or host destruction| F[Finish proof activity and release display]
  B -->|Allocation or launch failure| G[Visible failure and Exit]
  C -->|Failure| G
```

Acceptance: log physical output, surface, dashboard window size and density;
exercise Home/All Apps, expanded widget Back/Restore, menus and focus; verify
host cleanup, original foreground restoration and 1080p control. Continue with
embedded providers, video, text scale/Thai, accessibility, external app return,
performance and mode/lifecycle transitions. This is an architectural candidate,
not acceptance of every engineering gate.

The coordinator rejects duplicate catalog entries for one package. To preserve
other owners' queued jobs and avoid temporarily changing the normal launcher
entry, the proof now has its own `:dashboard-proof` APK,
`net.biohack.homeboard.dashboardproof`, labelled Homeboard 4K Dashboard Test.
It shares the production Java sources/resources and launches the MainActivity
subclass above; its settings are independent, so initial acceptance uses its own
fresh default dashboard rather than copying household state. It declares no Home
intent and no boot receiver filters. The earlier 0.1.141 debug APK contained the
initial proof classes, but no proof entry was selected in its normal catalog.

The ActivityOptions display request is subject to Android's
[secondary-display activity support and admission](https://developer.android.com/reference/android/app/ActivityOptions#setLaunchDisplayId(int)).
The proof checks that platform feature and reports refusal as a failed candidate,
not native dashboard success. Hardware/input/window acceptance is still required.

**142 result:** Cast2 check `J‑006702fa735c` completed its coordinator session,
but the rendering candidate failed: `Secondary-display activities are unsupported`.
The display was 3840 × 2160 and the ordinary UI 1920 × 1080. This is a failed
renderer proof, not native dashboard acceptance. Evidence is retained locally at
`docs/diagnostics/2026-11-25-native-dashboard-cast2/`.

The next candidate keeps the actual MainActivity on the physical display and
attaches its real hierarchy to a native-size Presentation window, as the earlier
clock proof did. A protected window-key dispatch hook lets MainActivity's normal
navigation use that window without privileged injection; touch coordinates map
from the physical viewport. Resources use the proportional-density virtual display.
The separate proof APK keeps its own settings. Workflow and mockup above still
apply, with Presentation hosting the dashboard instead of launching an activity
on the virtual display. Input, accessibility and window behavior remain gates.

**143 observation:** coordinator-owned Remote `J‑39e19e77af08` opened the actual
dashboard, loaded Rain/air data, navigated to All Apps, opened Rain and restored
Home with Back. Rain's Dialog stayed on the physical display and was oversized;
that is a failed expanded-window acceptance. The next revision gives shared
expansion/clock/grocery dialogs the rendering display's context and private
presentation window type, and routes local events to the top showing dialog.
The normal Activity's dialog context and dispatch remain the defaults.

**144 result:** Cast2 `J‑e738cfc3caab` passed its complete navigation script with
reviewed captures: Rain expansion is readable on the native display, Back restores
Rain focus and the original layout, Right reaches All Apps, and Back restores
Home. Logs report `dashboard=3840x2160 surface=3840x2160 density=640 hardware=true`.
Physical pixel detail, the remaining widget/editor types, providers, accessibility,
external-app return, lifecycle/mode recovery and measured performance remain gates.
Evidence is local at `docs/diagnostics/2026-11-25-native-dashboard-144-navigation/`.

The follow-up Restore script did not pass: forwarded D-pad events reached the
Dialog but did not invoke ViewRootImpl's default focus navigation, so OK opened
Rain detail instead of Restore. Revision 145 adds explicit focus search only
when the target window leaves a directional key unhandled. The clock recipe also
needed correction: Up from Rain reaches Settings; three Left presses reach Clock.
Those earlier captures are menu/detail evidence, not Clock/Restore acceptance.

Performance sample `J‑50df18c05376` measured 119 new HWUI rows, median completion
105.56 ms and p95 111.89 ms; all exceeded their recorded deadlines. Normal debug
Homeboard baseline `J‑707db77dbf21` also missed deadlines in its sample (120 rows,
median 84.57 ms, p95 104.96 ms). These runs use separate app state and collection
overhead; they do not isolate the cause or measure physical input latency. Native
memory samples were approximately 80 MiB PSS. Do not enable the default path from
these results; rendering attribution and performance acceptance remain open.

### Direct embedded surface comparison

Compare the Presentation path with Android 11+'s public
[SurfaceControlViewHost](https://developer.android.com/reference/android/view/SurfaceControlViewHost)
through [SurfaceView.setChildSurfacePackage](https://developer.android.com/reference/android/view/SurfaceView#setChildSurfacePackage(android.view.SurfaceControlViewHost.SurfacePackage)).
This API embeds the actual hierarchy, links accessibility hierarchies, and avoids
using a virtual display as the compositing output. That could reduce overhead;
it is a hypothesis until measured on the same hardware. The debug comparison
uses the same screen/workflow mockup and real MainActivity source, proportional
rendering density and the current physical mode; no system settings change.
First compare actual root size and frame/memory samples, then handle dialogs,
input/accessibility and lifecycle before considering it for automatic rendering.
The normal launcher remains unchanged while these candidates are compared.

145's clock capture confirms readable World clock expansion with forwarded focus.
The separate Restore recipe still began from retained toolbar/menu focus, so it
was not a valid Rain-to-Restore test. Explicit acceptance aliases now reset only
navigation in this isolated proof package on a fresh test start; regular icon
launches and restored Activity state retain their original focus. Neither alias
changes household Homeboard settings or fabricates widget data. Acceptance must
review captures instead of inferring UI success from a completed job.

146 direct-embedding check `J‑8b4faf87f160` reports the actual dashboard and
surface at 3840 × 2160 with hardware acceleration; the reviewed capture fits the
full dashboard at the expected size. No extra manual surface scaling was needed.
The next comparison renders modal widget/editor content in the embedded
hierarchy's overlay plane, with focus constrained to the modal and its existing
Back/Save/Cancel behavior. Ordinary windows remain the default when there is no
embedded plane. This avoids sending expanded content back through the physical
1080p window or another display compositor. Same mockup and actions; dimmed
outside-editor clicks are consumed, and explicit Back/Cancel controls exit drafts.

The diagnostic launcher uses a distinct purple 4K dashboard-grid icon and banner
instead of the household Homeboard icon. This applies the shared Cooper filter:
Will must be able to identify the real-dashboard proof separately from ordinary
Homeboard and the striped 4K resolution tester. The label remains Homeboard 4K
Dashboard Test; opening it now selects the verified embedded candidate. Only
launcher artwork/entry changes after the 147 interaction acceptance. No dashboard
layout or new configuration workflow is introduced.

147 deterministic embedded checks passed with reviewed captures: Home/Rain,
expansion/Back, visible Restore, All Apps and World clock. Cast1 control
`J‑5438761fec0a` reports a 1920 × 1080 hierarchy/surface at density 320 and passes
the same navigation script. 148 process-recovery check `J‑6e71ddde8b56` actually
killed and cold-started the proof process (4407 ms), returning to the native 4K
dashboard without persistent settings changes. Remaining gates and measurement
limits are centralized in the [verification record](../testing/2026-11-25-native-4k-dashboard.md).

### All Apps formatting regression

Will reported the dense All Apps layout was broken in the embedded proof. The
previous All Apps capture is a failed formatting result, despite successful
navigation. Diagnostic 0.1.150, Cast2 `J‑63a44501b6ca`, reports resource metrics
1920×1080 at density 4 while the actual root remains 3840×2160. Label height is
22 dp, but using those resource dimensions calculates a 4×1 grid. Fit Home and
All Apps grids to the measured dashboard bounds once available; retain resources
only as the pre-layout fallback. Keep existing icon/banner sizing and saved settings.

Applying the [shared Cooper filter](/home/will/docs/howtos/alan-cooper-design-filter.md):
Will wants to browse installed apps from the sofa with the familiar dense grid;
asking him to compensate with settings would add unnecessary work. This restores
the existing layout and Home → All Apps → Back workflow, without new controls.
The earlier Presentation [All Apps capture](../diagnostics/4k-143-all-apps.png)
is the layout reference. Acceptance must inspect actual icon rows/columns and
labels at 4K, navigate the grid and return Home, plus a 1080p control. A completed
script alone does not establish formatting acceptance.

**151 correction accepted for small icons:** Cast2 `J‑8eac54d92d42` and Cast1
`J‑eb39682aa1cf` both report a 10×4 grid at the appropriate hierarchy/density.
Reviewed captures show the dense app rows, row-2/column-2 focus after Down/Right,
and Back restoring Home/Rain. Container tests/lint passed. See the
[correction evidence](../testing/2026-11-25-native-4k-dashboard.md#all-apps-formatting-correction--01151).
The broader production, banner, font-scale and accessibility gates remain open.

### PM2.5 map stability and deployment handoff — 25 November

The native-sized map now retains every visible tile and deduplicates pending
loads. The 0.1.159 native check reviewed a complete map across redraws, zoom and
pan; ordinary 0.1.158 provided the control. See the
[map stability record](../testing/2026-11-25-pm25-map-stability.md) for evidence and
the native session's remaining Back/reset limitation.

Follow-up ordinary 0.1.160 has verified installed hashes on Cast1, Cast2 and Pixel;
only Cast2's whole job succeeded. Cast1/Pixel cleanup or verification remains
unconfirmed, and the tablet install is queued. Native 0.1.160 is built, linted and
frozen locally but not submitted; native 0.1.159 remains the last verified install.
The workstation has moved to a different network from the Chromecasts. Device
verification and native deployment remain pending until coordinator connectivity
returns. The testing record holds exact hashes/jobs; do not infer completion from
the shared version number across the two separate packages.

The [user guide](../how-to/quick-start.md#check-whether-the-dashboard-is-rendering-at-4k)
now explains About's dashboard/output/surface readings and distinguishes native
detail from widget workspace capacity. The later Dashboard scale and native
100% follow-ups above supersede this network/deployment checkpoint.

## Closing round · 27 November

TODO entry: **Native 4K dashboard** (T4). This round takes each acceptance point
still open after 0.1.177 and decides whether it needs code, a device check, or a
separate item. No new user-visible surface: the only code is two debug-only probe
activities, so there are no mockups.

| Open point | Disposition | Why |
| --- | --- | --- |
| Extra HD acceptance | Device check on Cast1, 0.1.177: **PASS** | The 26 November run was refused as a downgrade and exercised nothing. |
| Isolated provider probe | Probe fix, then a Cast2 native run on 0.1.179: **PASS** (`J‑5e55f777158f`) | The rerun must open the probe, and the probe itself was blind to the native renderer (below). |
| Live output transitions | New debug probe, Cast2 run on 0.1.179: **PASS** (`J‑d55b317ebcd5`) | Only the app can hold the dashboard in the foreground while the output changes; a coordinator mode job cannot. |
| Independent panel detail | Watch, needs Will at the LG | Captures are 1920 × 1080 and cannot show one-pixel detail; the coordinator's detail check plays its own clips, not Homeboard's surface. |
| Screen reader | Watch, blocked on the coordinator | TalkBack enablement is a documented coordinator gap (`documented.talkback-enable`: missing). |
| External phone transport | Own TODO item | Not specific to 4K: it is the phone editor's LAN reachability, which the coordinator's network policy blocks from the host. |
| Broader real providers | Watch | Open-ended; the fixture passed in the native package, and the probe rerun covers the production native path. |

**Provider probe defect.** `AndroidWidgetProbeActivity` searched
`getWindow().getDecorView()` for the widget's text. In native mode that window
holds only the SurfaceView; the dashboard and its modal plane live in the
embedded root (`dashboardOverlayRoot()`), and `DashboardDialog` puts the expanded
content there rather than in its own window. On Cast2 the probe would have
failed at its first assertion whatever the dashboard did. The probe now searches
the embedded root when there is one and reports which renderer it ran on.

**Output transition probe.** `NativeOutputTransitionProbeActivity` (debug only)
extends MainActivity and asks for each output mode through its own window's
`preferredDisplayModeId`, which Android clears when the window goes and which
changes no global setting. Rejected alternative: the coordinator's `display-mode`
workflow with `TEMPORARY=true` changes the output in a job of its own, and
coordinator cleanup restores the previous foreground, so Homeboard cannot be on
screen to observe the change. If Cast2 refuses the window's mode request, the
probe reports a refusal, not a pass, and the fallback is a launch-time check
around `task chromecast:display:set-mode`.

```mermaid
sequenceDiagram
    participant P as Output probe (MainActivity)
    participant W as Probe window
    participant D as Display manager
    P->>P: Stage 0: require native 3840x2160, record layout, page, focus
    P->>W: preferredDisplayModeId = 1920x1080 mode
    W->>D: request HD output
    D-->>P: onDisplayChanged, then recreate()
    P->>P: Stage 1: require ordinary renderer, UHD baseline kept, layout/page/focus kept
    P->>W: preferredDisplayModeId = original UHD mode
    W->>D: request UHD output
    D-->>P: onDisplayChanged, then recreate()
    P->>P: Stage 2: require native 3840x2160 again, layout/page/focus kept
    P->>W: preferredDisplayModeId = 0 (system choice)
    Note over P,D: No recreation within 15 s means a refused request and a fail report
```

### Verification · closing round

Steps are the five engineering gates above, quoted verbatim. Raw output and
results follow each.

1. **Isolated native surface proof:** in a debug-only activity, request a full-resolution SurfaceView buffer using the current physical display mode, display a diagnostic 4K pattern, and report logical UI size, physical mode and actual surface buffer dimensions. On Cast2, verify native-resolution presentation using independent compositor/output evidence; a 1080p screenshot alone cannot resolve one-pixel 4K detail. Test resize, pause/resume, no-4K output and cleanup. No saved settings or system display changes.

    Cast2 `J‑31629f813cd8` (23 November, log quoted above):

    ```text
    logical 1920 x 1080, mode 3840 x 2160, surface and hardware Canvas 3840 x 2160
    ```

    **PARTIAL.** Buffer allocation and drawing at native size passed; Cast1
    `J‑76e1bf04b564` covered the no-4K output. Independent compositor/output
    evidence of one-pixel detail was never obtained: coordinator captures are
    1920 × 1080. Moved to Watch (needs Will at the LG).

2. **Real dashboard renderer proof:** compare candidate approaches against the real dashboard, including custom Canvas widgets, text, app icons, live Android widgets, video TextureView, focus, accessibility, overlays and full-screen widgets. Measure input latency, memory and frame timing on Cast2. A static 4K bitmap or manually redrawn facsimile is not acceptance. Choose an implementation only after it renders the real interactive dashboard faithfully and actually presents native detail.

    Cast2 `J‑e738cfc3caab` (144) log line; 146 `J‑8b4faf87f160` reported the
    same 3840 × 2160 hierarchy and surface for the chosen direct embedding, and
    147 passed its navigation script. See the
    [proof record](../testing/2026-11-25-native-4k-dashboard.md):

    ```text
    dashboard=3840x2160 surface=3840x2160 density=640 hardware=true
    ```

    **PASS** for the chosen SurfaceControlViewHost embedding: real hierarchy,
    focus, overlays, full-screen widgets and the provider fixture. Frame timing
    and memory were sampled (`J‑50df18c05376`, about 80 MiB PSS); per Will they
    inform and do not gate. Video TextureView and accessibility are not covered
    here; accessibility moves to Watch.

3. **Automatic mode and fallback:** choose native 4K only when the output and renderer are verified to support it, keep existing 1080p behavior on Cast1 and unsupported devices, and recover safely from allocation, surface, output mode and lifecycle failures. Never change global settings.

    Cast1 HD control on deployed 0.1.177, owned Remote `J‑f487348f74e2`
    (27 November, 22:09–22:13), About as read from the capture:

    ```text
    Version 0.1.177
    Dashboard rendering: 1920 × 1080
    TV output: 1920 × 1080 · 59.94 Hz
    Preview · 100% · 8 columns × 4 rows   [100%] [75%] [50%] [Save scale] [Cancel]
    ```

    The same build's scripted check `J‑99927171f81c` completed `health: ready`
    and restored the dashboard. Its About step landed on the Home button panel,
    because the settings menu now has three pages, so the About reading comes
    from the Remote session; `dev/device/about-rendering-check.json` is stale.
    The 26 November injected fallback `J‑2feb5a800650`
    (`layoutUnchanged: true`) and process kill `J‑c61f6e848a77` stand.

    Live output transition, Cast2 `J‑d55b317ebcd5` on 0.1.179 (27 November,
    22:46), `logcat.txt`:

    ```text
    22:46:44.279 HomeboardNative: dashboard=3840x2160 surface=3840x2160 hardware=true
    22:46:46.141 HomeboardOutputProbe: {"stage":0,"recreations":0,"output":"3840x2160@60","renderer":"native 3840x2160","dashboard":"1920x1080","uhdWorkspace":true}
    22:46:50.664 HomeboardOutputProbe: {"stage":1,"recreations":1,"output":"1920x1080@60","renderer":"ordinary","dashboard":"1920x1080","uhdWorkspace":true}
    22:46:51.984 HomeboardNative: dashboard=3840x2160 surface=3840x2160 hardware=true
    22:46:54.701 HomeboardOutputProbe: {"stage":2,"recreations":2,"output":"3840x2160@60","renderer":"native 3840x2160","dashboard":"1920x1080","uhdWorkspace":true}
    22:46:54.708 HomeboardOutputProbe: {"status":"pass","detail":"UHD native -> HD ordinary -> UHD native by live output change; layout, page and focus retained; UHD baseline kept", ...}
    ```

    Cast2 honoured the window's mode request both ways, and each change
    recreated the dashboard on the right renderer. The whole cycle took about
    8 s, so all four captures, the first included, show the restored native
    16×8 layout. The 1080p stage is evidenced by the log, not by a capture. The
    probe's `dashboard` field reads the activity's base display metrics, not
    the embedded root, which the `HomeboardNative` lines report. Job ended
    `health: ready`, and the window preference was cleared at the end.

    **PASS** for HD control, fallback, lifecycle and live output transitions.

4. **Assets and resources:** remove the current provider-image 1080p target only for a verified native 4K path, with bounded memory and real-device measurements. Test static images, animated assets and video separately; prove actual video output rather than assume TextureView is 4K.

    **NOT DONE, by scope.** Wallpaper and provider images keep their bounded
    1080p decode target. Native UI rendering makes no claim about wallpaper or
    video resolution. This is an enhancement, not a defect, and is proposed as
    its own item. **Split to its own TODO item (Will, 2026‑11‑27):**
    "4K wallpapers and video". It does not count against closing this item.
    **Done 2026‑11‑28** in [4K wallpapers and video](2026-11-28-4k-wallpapers-and-video.md):
    still images decode at 3840 × 2160 on the native renderer, 4K video output is proven by
    readback, and animated images keep the 1080p target on measured memory grounds.

5. **Acceptance:** Cast2 4K pixel-detail evidence and actual user interactions (Home, All Apps, focus, menus, live Android widgets, widget expansions, screensaver, Back and Undo); Cast1 1080p regression; text scale, Thai, screen changes, idle and memory/frame pacing. Install one numbered build on the standard fleet via coordinator. Cast2 is justified for this 4K-specific check; let the coordinator admit or defer foreground work.

    Interactions: Cast2 0.1.165 to 0.1.170 receipts in the
    [rollout record](../testing/2026-11-26-automatic-4k.md) (Home, All Apps, Rain
    expansion and Back, settings return, 1.3× text, native 100% preview) and the
    native provider fixture `J‑fbd4a4d2143b`. Cast1 1080p regression: step 3
    above. Fleet: 0.1.179 is installed on Cast1 (`J‑f52d02c33582`, deployed by the
    concurrent widget-hosting work); the Pixel and tablet are offline.

    Production-native provider probe, Cast2 `J‑5e55f777158f` on 0.1.179
    (22:49), `wf.log` and `logcat.txt`:

    ```text
    {"status":"pass","detail":"50% / 16×8; actual compact/expanded RemoteViews; short OK, Restore/Back, phone move/resize into extra space/remove/Undo; original binding retained; disposable IDs released; household unchanged","renderer":"native surface 3840x2160, dashboard 1920x1080","homeboardVersion":"0.1.179"}
    22:49:11.852 HomeboardNative: dashboard=3840x2160 surface=3840x2160 hardware=true
    ```

    Captures show the fixture's actual RemoteViews ("Widget bound across apps ·
    id 4") at its moved page‑2 position. Widget binding for `homeboard-tv` was
    already on (`J‑d44b7b84b0e6`: `before: true`, `target: true`,
    `changed: false`), so there was nothing to restore. The probe released its
    disposable host IDs and checked that household settings were unchanged.

    **PASS** for interactions, the provider probe in production native, screen
    changes and the Cast1 regression. One-pixel panel detail stays on Watch,
    because only someone looking at the panel can supply it; this round does
    not claim it.

**Cast2 runs, 27 November.** Both used frozen 0.1.179 (`55c83d05…8d44`, whose
source manifest is byte-identical to 51e8181 for both probes). The
`homeboard-tv` catalog entry was registered to each probe activity for its run
and restored to `com.gathin.tvhome.MainActivity` straight afterwards; the
final registration read back as
`net.biohack.homeboard.debug/com.gathin.tvhome.MainActivity`.
