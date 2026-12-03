# 4K tester: comparable mode matrix and readable details

3 December 2026 · Implemented in the existing shared Java tester; edge cases, variant parity and recovery fixes verified. 0.1.201 passed Cast1 acceptance; other fleet installs await connection.
See the [testing record](../testing/2026-12-03-4k-tester-mode-matrix.md) for captures, receipts and remaining work.

## Goal and boundaries

Will compares camera recordings of the purchased TVs and the LG. A raw mode list
makes the same capabilities appear in different orders. Show a stable resolution
by refresh-rate matrix together with the stripe patterns on the main screen,
and present all remaining API data as readable,
labeled sections. Keep the original API strings reachable. All device information
comes from Android: no operator-entered identities, saved TV profiles, network
lookups, guessed capabilities or panel-resolution verdicts.

The tester also has an ongoing purpose beyond the dispute: Will will take it to
shops while choosing an actual 4K TV for a dashboard. Preserve the standalone
app and its immediate comparison workflow. Use a 4K-capable source (Cast1/
Chromecast HD is limited to 1080p), and combine API observations with inspection
of fine stripe detail. Do not turn an API-listed 4K mode into a physical-panel
verdict. Will confirmed responding to Lazada on 3 December; its outcome is
pending. See the [dispute and ongoing-use record](../dispute/README.md).

## Presentation and workflow

[Matrix mockup](2026-12-03-4k-tester-mode-matrix/matrix.svg) ·
[Details mockup](2026-12-03-4k-tester-mode-matrix/details.svg).
Both are 1920 × 1080 designs with illustrative values; they are not evidence.

![Resolution matrix with 90 Hz and resolution tags](2026-12-03-4k-tester-mode-matrix/matrix.svg)

![Labeled display details](2026-12-03-4k-tester-mode-matrix/details.svg)

```mermaid
flowchart LR
    M[Main tester: resolution × refresh matrix plus stripe boxes] -->|Display details| D[Labeled device / output / product / HDR sections and mode table]
    D -->|Exact API output| R[Complete original API strings]
    R -->|Back| D
    D -->|Back| M
    M -->|Back| E[Exit tester]
```

Matrix rows always include 7680 × 4320, 4096 × 2160, 3840 × 2160,
2560 × 1440, 1920 × 1080 and 1280 × 720, in that order. Additional API-reported
resolutions follow, sorted by area. Rows show familiar tags beside the exact
dimensions: 8K, DCI 4K, 4K, QHD, FullHD and HD. Render these as actual
noninteractive pill badges with a filled background, border and rounded corners,
with exact dimensions alongside on the same line. Right-align each pill inside
its badge slot, and left-align the dimensions, keeping one constant gap between
them. A fixed 52 dp badge slot is
reserved even for an untagged size, so every dimension starts at the same x
position; plain label text does not
satisfy this. The identity column is 160 dp (320 buffer pixels at the tester
density), leaving room for a badge and dimensions without wrapping.
The 4K badge accompanies 3840 × 2160 (UHD); DCI 4K accompanies 4096 × 2160. Tags describe dimensions,
not independently verified TV specifications. Unrecognized sizes keep their
exact dimensions without a guessed tag. Columns always show 23.976, 24, 25, 29.97,
30, 50, 59.94, 60, 90, 100, 119.88, 120, 144, 165 and 240 Hz. Other reported rates appear
in an explicit Other Hz cell for their resolution. Fixed axes are comparison
scaffolding, not claims that Android returned those modes. The initial preset rates
were an unresearched design selection. The revised set follows the
[primary-source refresh-rate research](../investigations/2026-12-03-tv-refresh-rates.md),
with 90 Hz explicit because Will reports that the purchased TV advertises it.
The research supports 100/120, 144/165 and conditional 240 Hz coverage, not a
claim that every TV accepts them.
Android’s returned modes remain the only source for populated cells.

✓ means listed by getSupportedModes(); ● means the current listed mode; — means
not reported. Do not label absence unsupported. Match conventional rate columns
within 0.0005 Hz to absorb float representation (59.94006 versus 59.94), never
merge 59.94 and 60 or 23.976 and 24. Exact rates, IDs, duplicate modes, alternative
refresh rates and per-mode HDR remain available in details/exact output. The current
and requested modes remain separate. The matrix describes this Android source and
connection, not a complete independent inventory of the physical TV.

Details uses readable headings and labeled values, not a reformatted object dump:
Android device, active/requested output and rendering, display identity/state,
product information, HDR and every supported mode. Modes use aligned columns
for ID, resolution, exact Hz, alternative Hz and HDR types. Exact API output
retains every original mode/product/metrics/display string. No returned data is
removed merely because the primary presentation groups or formats it.

Keep the compact matrix, title, navigation and all six stripe boxes visible together
at 1920 × 1080. Matrix rows are 15 dp high with inline badges; retain the existing
225 dp stripe view and original 1/2/4-buffer-pixel drawing unchanged. The main
content remains anchored to 1920 × 1080 on larger surfaces. Only extra matrix
rows/long Other Hz cells scroll inside their allotted area, never moving the
stripe boxes off screen. Details uses the full available surface. No sideways
scrolling on TVs.
Raw output retains its full-surface two-column layout. Back restores the parent
screen and its invoking control; the pattern geometry remains unchanged. A
physical-display update refreshes data and surface recreation restores the
current information page.

## Cooper review

Apply the [shared design filter](/home/will/docs/howtos/alan-cooper-design-filter.md).
Profile/evidence: Will filming TVs and comparing supported modes, using remote or
touch; 1080p fit is an explicit requirement. Main friction: unordered verbose API
objects force mental matching between recordings. Resolution/rate axes remove
that matching work. Details headings and aligned fields let the viewer find one
fact quickly, while exact output keeps completeness without dominating reading.
No setup, labeling, storage or comparison administration is added. Missing product
information remains null/unavailable, including documented -1 year/week values.
[Android product API reference](https://developer.android.com/reference/android/hardware/display/DeviceProductInfo)
and [mode API reference](https://developer.android.com/reference/android/view/Display.Mode)
define the structured getters; original object strings remain in exact output. Ordinary use shows a readable matrix and the stripe evidence in one camera frame;
long/odd modes remain visible with vertical scrolling and exact output. Acceptance
is conditional until real 1080p/4K captures and navigation checks pass.

## Acceptance

- [x] Deterministic axes, duplicates, fractional-rate separation, uncommon resolutions
  and rates, current-mode marker and empty-mode behavior verified in container tests.
- [x] Matrix and labeled details implemented in the shared standalone/debug activity;
  every original API string remains accessible.
- [x] Mockups and workflow updated before implementation; matrix and all stripe boxes fit together at 1080p.
- [x] Remote and touch details/exact/Back navigation and observed seven-row fit checked on Cast1/tablet (0.1.198); final pill alignment inspected on Cast1 and tablet (0.1.199).
- [x] Long values, empty data, overflowing mode/rate lists, display callbacks, surface recreation and full activity recreation verified in container Android view tests.
- [x] Repeat the real HDMI/relaunch case with the page-restoration fix (0.1.200); see the [edge-case record](../testing/2026-12-03-4k-tester-edge-cases.md).
- [x] Container checks/package pass; new numbered frozen APK submitted through coordinator.
- [x] Final tablet installation/layout check passed after connection recovery; all four installation hashes are verified.
- [x] Cast1 matrix/details/exact-output screenshots inspected.
- [x] Standalone/debug compiled-module and rendered-view parity, ignored UHD preference, allocation/presentation failures, Back/exit and cleanup verified in containers.
- [x] 0.1.201 Cast1 normal navigation and frozen hash verified.
- [ ] 0.1.201 installation on Cast2/Pixel/tablet after connection recovery; Cast2 UHD acceptance after personal use.

Physical camera comparison, other tester edge cases and submission to Lazada
remain in the [investigation record](../testing/2026-12-01-4k-tester-api-information.md#remaining-investigation-and-evidence-work).

## Iteration during build

The initial 0.1.193 attempt passed checks but packaging was interrupted before
deployment to add the requested 90 Hz column and resolution tags. Its deployment
number is consumed; the revised build uses a new number.

The 0.1.194 packaging attempt was also interrupted before deployment after Will
clarified that row tags must be actual visual chips, not plain text. The badge
revision receives a fresh deployment number.

The 0.1.195 attempt was stopped before deployment to incorporate the clarified
single-frame layout: inline tags, compact matrix and original stripe boxes
together on the main 1080p screen.

## On-device correction after 0.1.196

Cast1 and tablet checks completed and passed details/exact-output/Back navigation.
The 1080p main layout showed all stripe boxes, but the seventh resolution row was
below the initial matrix viewport: Cast1 reports 720 × 480 and the tablet reports
1600 × 2560 at 60 Hz. The tablet therefore initially appeared to have no listed
modes. The correction uses a 30-buffer-pixel minimum row height (15 dp) and slightly
smaller markers. Both observed seven-row cases fit the existing viewport; actual
font metrics determine row height. Keep all
preset rows and all reported sizes; larger or unusually tall data can still scroll.
Actual data is not removed to fit. Badge slots become fixed width to align exact
dimensions across rows. Deploy and recheck this correction with a fresh version.

## Chromecast context without hiding the TV comparison

Keep every rate column in its fixed position. For the API-identified Google
Chromecast and Chromecast HD models, dim only unreported columns above the
published 60 fps video specification; identify that context in the legend.
Use exact manufacturer/model matches, not a broad Cast-name substring. Unknown
devices, tablets and phones receive no source-limit styling. If Android reports
a mode in a higher-rate column, keep that header and its reported cells normal:
observed API output takes precedence over the contextual profile. Other Hz and
all exact API output remain available. This is an explicit, requested addition
to the API presentation, grounded in Google's published model comparison, not
an inferred physical-TV limit. No mode checkmarks come from the profile.
The 0.1.197 attempt was stopped before deployment to include this styling.

After 0.1.198 acceptance, Will requested right-aligned pills inside the fixed
badge slot. Dimensions keep the same aligned start; this visual adjustment uses
a fresh deployment version.

## Edge-case acceptance follow-up

Exercise the production activity in containerized Android view tests with synthetic
framework display responses, isolated to the test source set. Check changing
current/supported modes while each page is open, recreation of the rendering
surface, long product/device strings, long alternative-rate arrays, uncommon
resolutions and enough rows to require scrolling. Assert actual view bounds,
scroll reachability and preserved page/focus/position, plus original API output
completeness. Ordinary API-backed app behavior and the existing screen workflow
remain the design baseline; the Cooper review above still applies. Any discovered
UI correction must keep the matrix and original stripe geometry in 1080p.

Use [Robolectric’s documented Gradle setup](https://robolectric.org/getting-started/)
with test-only dependencies; no synthetic inputs or test controls ship in the APK.
Framework simulation does not establish HDMI hardware-switch behavior. Perform
coordinator-owned device acceptance where the supported workflow allows it, and
state the distinction in the testing record.

The owned Remote session can navigate native Google TV resolution settings, with
the tester task alive in the background. A real 720p change caused an Android
activity relaunch, beyond surface-only recreation, and 0.1.199 lost its details
page. Preserve the current page in Android saved instance state and test full
activity recreation as well as surface recreation. This is a restoration fix to
the existing workflow, not a new screen or operator setup step. Restore Automatic
after each physical test and preserve its captured setting evidence.

## Broader verification follow-up

Run the same tester view suite against the standalone module and debug launcher's
compiled shared activity, merged manifest and resources. A test-only Gradle init
script supplies the fixture source/dependencies to the debug unit-test invocation;
it changes no APK/runtime configuration. Exercise a silently ignored preference
(the requested UHD mode must remain distinct from the actual HD mode), null
virtual-display allocation, runtime allocation rejection, out-of-memory failure
and failure after virtual-display creation. Verify clear failure output, release
of owned displays, safe Back/exit and recovery on recreation. Keep injected faults
in test sources. No runtime fault switch or invented API result is added.
The existing Cooper review and workflow apply: failure must remain understandable
and permit recovery; preserve normal navigation and the original stripe geometry.

Injected out-of-memory failure during `Presentation.show()` exposed a recovery
bug: the pending page was cleared before the presentation had successfully
opened. Keep it until `show()` succeeds, so recreating after a failed presentation
restores the original Details/Exact page rather than the main tester. No new UI
workflow is introduced.

[Broader verification results and remaining deployment blockers](../testing/2026-12-03-4k-tester-failure-and-parity.md)
record 17 passing scenarios per variant, identical classes/fixtures, the
post-allocation restoration fix and Cast1 0.1.201 navigation acceptance.
