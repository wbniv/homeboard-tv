# AntennaPod and Pocket Casts widget compatibility

[Adoption lessons and the generic-host boundary](../investigations/2026-12-07-android-widget-adoption-lessons.md).

**Disposition: stop pursuing embedded podcast controllers.** Will, 7 December
2026: “I think pursuing these embedded podcast controllers is futile.” This is
not a successful playback acceptance. **The primary objection is architectural:**
even reliable controls would not justify adapting every external widget
individually to create a consistent Homeboard experience. That would become an
ongoing set of provider-specific integrations. Widget rendering alone does not
provide a uniform podcast library, subscription or playback API.

Homeboard's generic host contract covers ordinary Android input dispatch, legal
sizing, lifecycle and predictable host navigation. The existing touch-dispatch
fix is generic; this investigation has added no AntennaPod/Pocket Casts control
adapter. Keep provider setup and internal actions with the provider. Shared-host
defects warrant shared fixes; do not add per-provider gesture remapping, scraped
view coordinates or custom subscription/playback bridges to normalize arbitrary
widgets. Compatibility observations remain evidence of limits, not a commitment
to repair each provider. Any future Homeboard-owned podcast experience needs its
own deliberate product/API design rather than individual widget adaptation.

Display/return checks remain useful evidence. Subscription and actual hosted
controls are not reliably usable with the TV remote. Will also reports reaching shows/episodes but being unable
to activate AntennaPod's Subscribe button; device/input and precise cause are
unconfirmed. Do not infer a touchscreen failure or an upstream root cause from
that report alone.

No further podcast-widget setup, playback or compatibility expansion is planned
under this investigation. The owned queued Pocket Casts tablet install
J‑77224921bdb6 was canceled. Will subsequently authorized removing both test apps,
their saved data and all experiment-created configuration. The earlier preservation
disposition is superseded; see the [retirement record](../testing/2026-12-07-retire-podcast-apps.md). The generic host touch correction and touch-device UX review are separate
work. Tablet recovery from J‑24c12d948b28 remains necessary to restore original
settings and clear its unfinished cleanup, even though this investigation stops.
The remaining-work sections below record unverified outcomes, not a work queue.

Will requested testing both existing podcast widgets on 7 December 2026.
Use Homeboard's existing Android widget host; no new player or UI workflow is
required for this compatibility investigation.

## Goal and existing interaction

Listen to an episode while keeping the household dashboard available. Install
the separate provider app, configure a public podcast, add its Android widget,
then test the existing full-screen presentation, Interact controls and Restore
dashboard/Back behavior. Tablet touch comes first; Cast1 is the routine TV
acceptance target. Never replace an existing installation with a differently
signed build or delete its subscriptions/settings to make a test pass.

The [shared Cooper filter](/home/will/docs/howtos/alan-cooper-design-filter.md)
applies to this review: preserve the familiar podcast app and its playback
state, avoid duplicate subscription setup in Homeboard, keep playback state
clear, and restore dashboard page/focus/size after expanding a widget. Assess
remote focus separately from touch. Existing host mockups and workflow in the
[Android widget plan](2026-11-19-android-app-widgets.md) remain the baseline;
record any needed UI revision before implementing it.

## Podcast screen mockups and workflow

[Open the visual walkthrough](2026-12-07-podcast-widget-compatibility/index.html)
for full-size mockups alongside actual Cast1 captures. The populated episode
panels below are **illustrative designs, not device evidence**. They reuse the
existing host shell; exact provider layout/content and controls depend on the
installed provider and remain acceptance work. No custom playback engine,
episode transcript or queue is promised by these drawings.

![Illustrative populated dashboard widget](2026-12-07-podcast-widget-compatibility/dashboard.svg)

*Dashboard: the selected 4×2 tile stays on its saved page. Short OK opens the
full-screen view; hold OK offers arrangement controls. Episode content is a sample.*

![Illustrative populated expanded widget](2026-12-07-podcast-widget-compatibility/expanded.svg)

*Full screen: provider-owned player plus complete provider identity, version,
saved size and available app actions. Interact enters provider controls; Back
leaves them. Back again or visible Restore returns to the original Home state.*

![Interrupted setup recovery mockup](2026-12-07-podcast-widget-compatibility/recovery.svg)

*Interruption: Retry resumes native setup; Cancel leaves the dashboard intact.
The native setup's own choices stay in the provider app.*

![Podcast setup, playback and restoration workflow](2026-12-07-podcast-widget-compatibility/workflow.svg)

## Design review using the Cooper filter

- **Profile/context:** Will wants an existing podcast player on a household TV
  dashboard. D-pad input and distant reading are primary on Cast1; tablet touch
  is a separate acceptance context. Broader household behavior is an assumption.
- **Scenario/finish:** set up a public podcast once in the provider, add its widget,
  expand to inspect/control it, then return to the same page, focus and saved size.
  Setup interruption must preserve the dashboard and offer Retry/Cancel.
- **Work removed:** Homeboard adds no second subscription library, account setup
  or playback settings. It reuses the installed provider and existing host flow.
- **Findings:** populated widget playback/control uncertainty blocks complete
  listening acceptance; app playback and empty rendering cannot substitute for it.
  Touch/remote focus must be checked independently. Clearly separate mockups and
  measured device results to avoid implying success from a proposed screen.
- **Framework:** selected dashboard tile → expanded provider/detail view → explicit
  Interact, with persistent Restore and the existing two-stage Back escape.
  Native provider setup precedes Homeboard's Add to Home commitment.
- **Disposition:** conditional. Host setup and restoration passed; provider media
  controls and tablet hosting remain open. These mockups describe the intended
  existing workflow, not a new product redesign. Pocket Casts' initial upload
  deferral is resolved; playback acceptance remains open.

Browser-container validation passed for all three 1440×900 mockups: no clipping,
external resources or browser errors. PNG captures are saved beside the HTML/SVG
sources. This validates the drawings, not provider playback.

## Sources and artifacts

- [AntennaPod on Play](https://play.google.com/store/apps/details?id=de.danoeh.antennapod)
  explicitly documents its playback widget. The project's GitHub release has
  source assets only; the signed F-Droid 3.13.0 build is the initial test artifact.
  Record its distribution separately from a Google Play installation.
- [Pocket Casts widgets](https://support.pocketcasts.com/knowledge-base/widgets/)
  include Small, Medium and Large players; Large includes Up Next entries.
  Use publisher-provided 8.26.3 APKs from
  [GitHub releases](https://github.com/Automattic/pocket-casts-android/releases/tag/8.26.3),
  verifying their release digests. Inspect the distinct TV APK for widget
  providers before calling it compatible with Homeboard.

APK signatures, identities, provider manifests, downloaded hashes, complete
coordinator jobs and evidence belong under `artifacts/podcast-widgets-2026-12-07/`.
Only coordinator-owned device access is allowed. Android consent/configuration
screens must follow supported owned cross-app interaction or attended input;
an app-only foreground guard is not permission to bypass it.

## Acceptance and current disposition — 7 December

Will initially deferred installation of the oversized Pocket Casts APK. The
coordinator now accepts its unmodified mobile APK under the revised 64 MiB
policy. Cast1 installation/hosting passed; the tablet install remains queued
behind recovery. Do not substitute the TV build.

| Check | AntennaPod | Pocket Casts |
| --- | --- | --- |
| Source, signature, identity, minimum Android and provider declarations | Passed container inspection | Passed inspection for mobile and TV APKs |
| Install preserving app data | Tablet and Cast1 installed; TV launcher continuation failed, later explicit Remote launch passed | Mobile installed/hash verified on Cast1; tablet install queued behind recovery |
| Discover, configure and add in Homeboard | Passed on Cast1 and tablet with attended tablet setup | Controls & Up Next Queue added at 4×3 on Cast1 |
| Real episode and play/pause | Passed in tablet app, including audible speakers confirmed by Will; hosted-widget playback and skip remain unverified | Pending |
| Expanded view, Interact route, Back and visible Restore | Passed on Cast1; Interact entry does not prove provider control operation | Expansion/Open/Back passed on Cast1; Interact controls and visible Restore action untested |
| Resize and relaunch | Cast1 binding retained; 3×2 → 4×2 passed | Pending |
| Empty/offline state | Genuine “No media playing” rendered; offline/error untested | Genuine “No episode playing” and “Nothing in Up Next” rendered; offline/error untested |
| Tablet widget binding and controls | Attended consent/configuration and populated 3×1 rendering passed; direct hosted controls pending recovery | Pending installation |
| TV build widget exposure | Not applicable | TV 8.26.3t declares no providers; not installed |

The corrected manifest census is **one** AntennaPod provider and **four** Pocket
Casts providers. Original substring counts doubled aapt's repeated Raw values;
the original inspection remains preserved with that error recorded. Pocket Casts'
four choices now have separate Cast1 display observations: Play Button 1×2
(expanded icon; dashboard hit the four-live-view cap), Playback Controls 3×2,
Playback Controls (Classic) 4×2, and Controls & Up Next Queue 4×3. Small's fixed-size
resize refusal preserved its original size. Temporary test tiles were removed
and cleanup passed. These observations establish neither populated controls nor
tablet touch behavior. See the [corrected census](../testing/2026-12-07-podcast-widgets/provider-census.json)
and [variant results](../testing/2026-12-07-podcast-widgets.md#pocket-casts-provider-variants--cast1-display-checks).

The [test report](../testing/2026-12-07-podcast-widgets.md) records individual jobs,
selected screenshots, artifact identities and limits. The [archived procedure record](../investigations/2026-12-07-podcast-widget-procedures.md)
documents the existing host flow. Initial compatibility testing needed no source
change; the shared touch-host correction subsequently shipped in 0.1.202.
The Task wrapper now exposes coordinator-owned `input-touch`, verified
with the tablet's frame-bound play/pause sequence.

## Remaining work

- Render a populated episode in a Homeboard-hosted widget and verify play/pause,
  skip, asynchronous updates and remote focus. App playback alone is insufficient.
- Preserve the tablet's completed AntennaPod setup; finish its queued Homeboard
  and Pocket Casts installs after supported coordinator recovery, then check
  direct widget playback with sound. Do not bypass the app-only foreground guard.
- Check offline/error recovery separately from the observed empty state.
- Pocket Casts' **41,664,267-byte** mobile APK now fits the coordinator's **64 MiB**
  policy. Its Cast1 install and empty hosting passed in J‑66933318427a; tablet
  J‑77224921bdb6 remains queued. Do not resubmit it or trim/re-sign the APK.

Temporary Cast1 AntennaPod tiles were removed after testing; other widgets were
preserved. Both AntennaPod installations remain, and tablet playback was paused.
Final Remote cleanup restored the prior foreground, released input helpers and
left device health ready. Full compatibility acceptance remains open.

## Attended tablet audio result

On 7 December, Will confirmed “can hear” during NPR News Now playback in
AntennaPod on the tablet. J‑1769efa4e37d passed the automatic play/pause check,
verified four touch edges and ended safely paused. Screenshots show progress
00:30 → 00:52. No volume or route was changed. This is an application audio pass;
tablet Homeboard widget consent/controls and populated hosted playback remain
open. See the [attended test record](../testing/2026-12-07-podcast-widgets.md#tablet-speakers--attended-playback-confirmation).

## Dashboard touch-control defect

Will reported that touching the widget's buttons expands the widget instead of
performing the provider action. Source inspection confirms unconditional touch
interception by the host wrapper. The [touch-controls plan](2026-12-07-android-widget-touch-controls.md)
specifies the shared host fix, mockup, event flow and physical acceptance.
Tablet setup/populated rendering passed after attended provider configuration;
Play/Pause acceptance remains open. J‑24c12d948b28's control sequence aborted
`app-content-unavailable`, then cleanup and both recovery attempts failed. Do not
count its playback captures as verified control/cleanup success.

## Upload policy resolved — 7 December

Will reported the coordinator feature deployed. Verified coordinator/client
0.1.369 (dce707c3) advertises 64 MiB per APK; the exact 41,664,267-byte Pocket Casts
mobile APK now registers successfully. Resumed install-only requests on tablet
J‑77224921bdb6 and Cast1 J‑9a8ef8ed23bf. The Cast1 install hash was verified;
its launcher continuation was canceled after retaining that proof. Later owned
Remote J‑66933318427a passed actual widget discovery, adding at 4×3, empty-state
rendering, expansion, Open into Pocket Casts and Back restoration. Only the
temporary test tile was removed; cleanup completed with no unresolved effects.
Tablet remains recovery-fenced. See the [detailed result and screenshots](../testing/2026-12-07-podcast-widgets.md#pocket-casts-on-cast1--hosting-and-restoration).
