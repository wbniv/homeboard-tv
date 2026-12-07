# AntennaPod and Pocket Casts widget compatibility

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
  existing workflow, not a new product redesign. Pocket Casts remains deferred.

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

Will explicitly deferred installation of the oversized Pocket Casts APK. Continue
with AntennaPod; do not substitute the TV build or request a manual Play install.

| Check | AntennaPod | Pocket Casts |
| --- | --- | --- |
| Source, signature, identity, minimum Android and provider declarations | Passed container inspection | Passed inspection for mobile and TV APKs |
| Install preserving app data | Tablet and Cast1 installed; TV launcher continuation failed, later explicit Remote launch passed | Deferred: mobile exceeds coordinator upload policy |
| Discover, configure and add in Homeboard | Passed on Cast1; tablet discovery passed, native setup needs attended taps | Pending installation |
| Real episode and play/pause | Passed in tablet app, including audible speakers confirmed by Will; hosted-widget playback and skip remain unverified | Pending |
| Expanded view, Interact route, Back and visible Restore | Passed on Cast1; Interact entry does not prove provider control operation | Pending |
| Resize and relaunch | Cast1 binding retained; 3×2 → 4×2 passed | Pending |
| Empty/offline state | Genuine “No media playing” rendered; offline/error untested | Pending |
| Tablet widget binding and controls | Pending Android consent/configuration acceptance | Pending |
| TV build widget exposure | Not applicable | TV 8.26.3t declares no providers; not installed |

The [test report](../testing/2026-12-07-podcast-widgets.md) records individual jobs,
selected screenshots, artifact identities and limits. The [usage guide](../how-to/podcast-widgets.md)
documents the existing host flow. No Homeboard Android source/APK change was
needed. The Task wrapper now exposes coordinator-owned `input-touch`, verified
with the tablet's frame-bound play/pause sequence.

## Remaining work

- Render a populated episode in a Homeboard-hosted widget and verify play/pause,
  skip, asynchronous updates and remote focus. App playback alone is insufficient.
- Finish tablet widget consent/configuration through an authorized cross-app
  route or attended input; do not bypass the app-only foreground guard.
- Check offline/error recovery separately from the observed empty state.
- Resume Pocket Casts installation only after the upload-policy issue is resolved
  or Will changes the deferral. Its mobile APK is **41,664,267 bytes**, above the
  coordinator's **32 MiB** limit. Registration was rejected before creating jobs.
  The [coordinator feature request](../../../chromecast-coordinator/docs/requests/2026-12-07-large-apk-upload-policy.md)
  asks for an adjusted policy or explicit override. Do not trim/re-sign the APK.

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
J‑77224921bdb6 and Cast1 J‑9a8ef8ed23bf. Tablet remains recovery-fenced and Cast1
is occupied by another session. No install or widget-function pass is claimed
from these submissions; earlier deferral notes above describe the prior blocker.
