# Podcast widget compatibility — 7 December 2026

**Retirement supersedes the installed/setup states below.** Will explicitly
requested uninstalling both test apps, deleting their saved configuration/data
and removing installation cruft. See the [current retirement record](2026-12-07-retire-podcast-apps.md).
The observations below describe the historical experiment, not the current
device inventory or a queue of testing to resume.

**Investigation stopped at Will's direction.** Embedded podcast controllers are
not accepted as a usable TV listening flow. The architectural objection is the
ongoing need to adapt individual providers; reliable controls alone would not
resolve it. The implemented host touch fix remains generic. Will reports that AntennaPod can
reach shows/episodes but Subscribe cannot be activated; the exact device/input
and cause are unconfirmed. Keep the display/return and earlier tablet app-audio
results within their recorded scope. Further podcast-widget testing stops;
restoration of the tablet's unfinished coordinator session remains required.

AntennaPod works with Homeboard's existing Android widget host on Cast1 for
setup, genuine empty-state rendering, expansion, restoration and resizing.
Playback through the hosted widget remains unverified. Pocket Casts mobile is now
installed on Cast1 and passed the empty-state hosting check below; its tablet
install remains queued behind recovery. Initial provider testing needed no source
change; subsequent Homeboard 0.1.202 corrects dashboard touch interception, with
physical touch acceptance still open.

## Artifacts and provenance

All three APK signatures passed `apksigner verify` inside the build container.
[Inspection metadata](2026-12-07-podcast-widgets/apk-inspection.json) retains exact
hashes, byte sizes, identities and SDK levels. Its original provider substring
counts were doubled by aapt's repeated Raw fields; use the corrected
[receiver-element census](2026-12-07-podcast-widgets/provider-census.json) below.

| Artifact | Source | Bytes | Minimum Android API | Widget receiver declarations |
| --- | --- | ---: | ---: | ---: |
| AntennaPod 3.13.0 / 3130095 | [Signed F-Droid APK](https://f-droid.org/repo/de.danoeh.antennapod_3130095.apk) | 16,592,245 | 23 | 1 |
| Pocket Casts 8.26.3 / 9475 | [Publisher mobile APK](https://github.com/Automattic/pocket-casts-android/releases/download/8.26.3/app-8.26.3.apk) | 41,664,267 | 24 | 4 |
| Pocket Casts TV 8.26.3t / 159475 | [Publisher TV APK](https://github.com/Automattic/pocket-casts-android/releases/download/8.26.3/tv-8.26.3.apk) | 21,268,234 | 28 | 0 |

Pocket Casts hashes match the publisher's release asset digests. Declaration
counts are one per receiver element with widget-update/provider metadata. The
original inspection is preserved, with its counting error recorded explicitly.
The mobile and TV Pocket Casts builds share a package; the smaller TV APK was
not installed. AntennaPod testing used F-Droid, so it does not prove equivalence
with a Play-distributed binary.

## Tablet

AntennaPod install/launch J‑01d62749f4eb and local capture J‑50fc5c43d138 passed.
Owned interactive job J‑52d7cd6a2b9c opened the public
`https://feeds.npr.org/500005/podcast.xml` feed, subscribed and exercised play/pause.
The frame geometry was 2560×1600 with a 2560×1568 content rectangle. The tested
play/pause sequence verified all four touch edges, captured the playing state,
then paused; progress advanced from 27 to 30 seconds. The initial 27-second
position was observed, not produced by this test.

[Playing](2026-12-07-podcast-widgets/tablet-playing.png) ·
[Paused](2026-12-07-podcast-widgets/tablet-paused.png)

This proves application playback, not a Homeboard-hosted tablet widget. The
separate [tablet lifecycle check](2026-12-07-tablet.md) reached Android binding
consent outside its app-only foreground guard. That consent/configuration
acceptance remains open; no guard or device ownership was bypassed.

The new `task chromecast:input-touch JOB=<id> RECIPE=<file>` wrapper forwards
frame-bound recipes to the coordinator, using the existing JOB/RECIPE environment
contract. It was exercised for both subscription and the play/pause sequence.

## Tablet speakers — attended playback confirmation

Will requested the tablet because it has speakers, then confirmed **“can hear”**
during the new AntennaPod test. Audible application playback is therefore an
attended pass, independently of the earlier visual-only play/pause check.

J‑1769efa4e37d completed a 30-second frozen-APK `check`: tap Play, capture the
playing state twice, then tap Pause automatically. All four touch edges were
verified (`device-edges-verified`). Captures show progress from **00:30 to 00:52**,
a pause icon while playing, then a play triangle after pausing. No volume or
output route was changed. Cleanup restored the previous foreground and original
screen-timeout/stay-awake settings; device health ended ready with safe restoration.

[Playing through tablet speakers](2026-12-07-podcast-widgets/tablet-speaker-playing.png) ·
[Automatically paused](2026-12-07-podcast-widgets/tablet-speaker-paused.png)

The preceding interactive attempt J‑3b865d4c402d produced a fresh frame but ended
without sending playback input: socket denial and a rejected overlong touch
command preceded session expiry. It is not a playback pass. The successful
30-second check above replaced that attempt; its full evidence is under
`artifacts/podcast-widgets-2026-12-07/tablet-speaker-check/`.

This confirms sound from AntennaPod's **application on the tablet**. It does not
complete Homeboard-hosted widget control, tablet binding consent or Pocket Casts
acceptance. Those remain separate checks.

## Cast1

| Check | Evidence and outcome |
| --- | --- |
| Install | J‑85afd3d0a18b verified the installed APK hash. Its launcher continuation ended `launcher-unverified` after cancellation; it is not a complete install-and-launch pass. Explicit app launch in Remote J‑b7905e526b59 subsequently succeeded. |
| Discovery/configuration | J‑64f3a5f4a58e discovered AntennaPod in the real provider picker and opened native configuration. Idle expiry interrupted setup safely. |
| Interrupted setup | J‑fe31c7abd8d1 showed Retry/Cancel, retried native setup, selected Create widget and completed Homeboard Add to Home. |
| Rendering | Actual AntennaPod widget, minimum 3×2, page 3/3, “No media playing”. Provider metadata showed version 3.13.0. |
| Expansion/restoration | Short OK expanded the provider view; Interact entered the provider-control route. Back left controls and restored the original Home page/focus/3×2 size. This does not prove widget playback controls work. |
| Relaunch/resize | J‑6e672479b9fb retained the binding after cold launch, resized 3×2 → 4×2 and rendered the provider again. Expanded view reported saved 4×2. |
| Visible Restore | The visible Restore dashboard action returned to page 3 and the selected 4×2 tile. |
| Test cleanup | Only the temporary AntennaPod tile was removed. Existing fixture/VLC widgets were preserved. Final owned Remote stop restored prior foreground, released helpers and left health ready with safe cleanup. |

[Provider picker](2026-12-07-podcast-widgets/provider-picker.png) ·
[Interrupted setup](2026-12-07-podcast-widgets/interrupted-setup.png) ·
[Added 3×2](2026-12-07-podcast-widgets/widget-added.png) ·
[Expanded](2026-12-07-podcast-widgets/widget-expanded.png) ·
[Resized 4×2](2026-12-07-podcast-widgets/widget-resized.png) ·
[Dashboard restored](2026-12-07-podcast-widgets/dashboard-restored.png) ·
[Test tile removed](2026-12-07-podcast-widgets/widget-removed.png)

TV feed attempts J‑b7905e526b59, J‑0c869c0e765a and J‑d3fb852a2c88 reached feed or
episode screens but did not establish subscription/playback with the tested D-pad
paths. This does not prove all remote paths fail. A populated episode in the
hosted widget, actual widget play/pause/skip, asynchronous updates and offline
recovery remain open. The empty state is a rendering pass only.

## Job completion and retained evidence

[Job summary](2026-12-07-podcast-widgets/job-summary.json) records terminal reasons,
health, cleanup and unrestored journal counts. Deliberately stopped Remote jobs
report `owner-cancelled`; this is the normal explicit stop outcome, not an input
or rendering failure. The first configuration session ended on idle timeout.
All listed device receipts have safe restoration and no unrestored journal
entries. AntennaPod remains installed on both devices; tablet playback is paused.

Full receipts, configuration and touch evidence, source APKs and signature logs
remain in ignored `artifacts/podcast-widgets-2026-12-07/`; selected screenshots
and public metadata are retained alongside this report. No Pocket Casts install
job was created: registration rejected its oversized mobile artifact. Its upload
policy request is linked from the [plan](../plans/2026-12-07-podcast-widget-compatibility.md).

## Tablet Homeboard widget playback follow-up — pending

J‑2a393fd29d84 opened the registered Homeboard build without replacing it
(catalog APK SHA-256 `355cc3914b26a25c8fb1175098411ce3f334938e7b158dd09688d9f2a4c1c899`).
Frame-bound touches navigated Settings → Widgets & restore → Add widget → Android
app widgets. The actual tablet picker showed AntennaPod. All eight navigation
touch edges verified; owner Finish completed safely and restored original settings.

The installed 0.1.361 client could not reuse a staged APK digest via its scalar
CLI, so submission used its authenticated `Client.call("submit", request)` API.
Service-side APK identity, ownership, admission and cleanup remained enforced.
No catalog replacement, raw device access or guard change was made.

A proposed `foreground: observe` key check for native binding consent was refused
before job creation: **Owned timed input requires a TV profile with held-key
support**. The tablet's normal touch session remains app-guarded. This route does
not establish a supported automatic cross-app tablet setup; Will was asked to
complete normal Android consent and AntennaPod configuration on the tablet.
Playback through the Homeboard widget is still pending that setup and its actual
test. Earlier audible application playback remains a separate pass.

### Setup recovery prompt captured

At Will's request, passive capture J‑0db022838e2b saved the tablet's **Finish
widget setup** screen: “Setup was interrupted. Retry setup or cancel without
changing your dashboard.” Try again and Cancel are visible. The unedited capture
also contains Android's wireless-debugging connection notification. This is
Homeboard's recovery prompt, **not** Android's binding-consent dialog. The latter
still needs a screenshot when displayed during the redo.

![Actual tablet setup recovery prompt](2026-12-07-podcast-widgets/tablet-setup-interrupted.png)

### AntennaPod configuration captured

Passive capture J‑a38726d3d139 saved the actual tablet **Widget settings** screen.
It shows the provider preview, opacity, optional Playback speed/Rewind/Fast-forward/
Skip episode/Cover as background checkboxes and **Create widget**. All optional
checkboxes were unchecked in this capture. The screenshot is unedited and includes
the wireless-debugging connection notification. This is AntennaPod configuration,
not Android binding consent; adding to Home and playback verification remain pending.

![AntennaPod tablet widget settings](2026-12-07-podcast-widgets/tablet-antennapod-widget-settings.png)

## Pocket Casts on Cast1 — hosting and restoration

Owned Remote **J‑66933318427a** used installed Homeboard **0.1.202** and Pocket
Casts mobile **8.26.3**. The earlier install hash is
`a0159a347ba3a7411b36e08e4869f1c2b9374c07a2f9b8b62a45ec04a705e97a`.
The TV APK was not substituted.

- Homeboard's actual Android widget picker discovered Pocket Casts. Selected
  **Podcast Controls & Up Next Queue**, reviewed its minimum **4×3**, then Add
  to Home. Existing fixtures stayed on Home 2/2; the temporary tile occupied 3/3.
- The provider rendered **No episode playing** and **Nothing in Up Next**,
  with rewind/play/forward controls. This is an empty-state rendering pass.
- Short OK expanded the same provider; details identified the package, version
  8.26.3 and saved size 4×3. Open launched the mobile app, and Back from onboarding
  revealed Discover. Down/OK did not yield a clearly verified focus/selection
  outcome; TAB was rejected by the coordinator before injection. No universal
  provider remote failure is inferred from these observations.
- Back from Discover restored the expanded host. Back again restored Home 3/3
  with the same focused tile and geometry. Held OK opened the widget menu.
- Removed only this temporary test tile through Delete widget. Home returned
  to 2/2 with the original fixture tiles and VLC widget intact. The Pocket Casts
  installation remains. No subscription, account or podcast playback was created.

Owner Stop ended the Remote session as `cancelled / owner-cancelled`, with
`cleanup_complete: true`, no unresolved effects, no recovery fences and device
health ready. Watch's cancellation exit is intentional, not a failed cleanup.
Evidence export verified **28 artifacts** under
`artifacts/podcast-widgets-2026-12-07/pocketcasts-cast1-widget/`.

[Picker](2026-12-07-podcast-widgets/pocketcasts-cast1-picker.png) ·
[Added](2026-12-07-podcast-widgets/pocketcasts-cast1-added.png) ·
[Expanded](2026-12-07-podcast-widgets/pocketcasts-cast1-expanded.png) ·
[Mobile onboarding](2026-12-07-podcast-widgets/pocketcasts-cast1-provider-open.png) ·
[Discover](2026-12-07-podcast-widgets/pocketcasts-cast1-returned.png) ·
[Restored](2026-12-07-podcast-widgets/pocketcasts-cast1-restored.png) ·
[Removed](2026-12-07-podcast-widgets/pocketcasts-cast1-removed.png).

Remaining: choose a real episode and verify populated hosted play/pause, skip,
queue selection and asynchronous updates. Audible playback uses the tablet once
its existing coordinator recovery and queued installs complete. This run does
not establish those outcomes or compatibility of every provider. The earlier
eight-receiver statement was a doubled substring count; the corrected census
above records four Pocket Casts providers.

### Pocket Casts public-show entry follow-up

Owned Remote **J‑30e5b31fd562** launched the registered Pocket Casts mobile app
with `android.intent.action.VIEW` and `https://pca.st/lrwvunt4`. The initial
onboarding was dismissed with Back; delivering the same intent to the running
instance then opened the correct **NPR News Now** show with its visible Follow
action. Tested Down/OK sequences returned to Discover rather than following;
no subscription or episode playback pass is claimed. This is a successful
public-link entry plus a bounded remote-navigation limitation, not a host defect
or proof that every remote route fails.

[Actual NPR show](2026-12-07-podcast-widgets/pocketcasts-cast1-npr-show.png).
Owner Stop completed cleanup with no unresolved effects or fences and health
ready. Evidence export verified **16 artifacts** under
`artifacts/podcast-widgets-2026-12-07/pocketcasts-cast1-npr-deeplink/`. Continue
subscription/playback on the tablet once recovery and queued installs complete.

## Pocket Casts provider variants — Cast1 display checks

Owned Remote **J‑1d5cdb98d8d8** used Homeboard 0.1.202 and the same installed
Pocket Casts 8.26.3 mobile APK. Receiver names and default English labels are
resolved in the corrected census; the resource labels were inspected inside the
Android build container. No provider APK was modified.

| Widget choice | Homeboard minimum reviewed | Actual display result | Return/cleanup result |
| --- | --- | --- | --- |
| Podcast Play Button (SmallPlayerWidgetReceiver) | 1×2 | Added as fifth widget on Home 2; host four-live-view cap showed its full-screen placeholder. Expanded view rendered the provider icon. A 4×3 resize attempt was refused and the original 1×2 retained. Live dashboard controls remain untested. | Visible Restore returned to Home 2 and the same tile; temporary tile removed. |
| Podcast Playback Controls (MediumPlayerWidgetReceiver) | 3×2 | Added on Home 3; provider showed its genuine No episode playing state; expanded view showed provider/version and saved 3×2. | Visible Restore returned to its dashboard; temporary tile removed. |
| Podcast Playback Controls (Classic) (core.ui.widget.PodcastWidget) | 4×2 | Added on Home 3; provider rendered its empty logo bar both on the dashboard and in detail. | Back returned to the dashboard; temporary tile removed. |
| Podcast Controls & Up Next Queue (LargePlayerWidgetReceiver) | 4×3 | Earlier J‑66933318427a rendered No episode playing / Nothing in Up Next, expanded and opened the app. | Earlier Back restoration and test-tile removal passed. |

These are **display and return checks**, not successful podcast play/pause,
queue actions, populated resizing, offline recovery or tablet navigation tests.
The first tested Controls & Up Next Queue choice is the Large receiver, not
the separately labeled Classic provider.

Selected captures:
[Small host-cap placeholder](2026-12-07-podcast-widgets/pocketcasts-modern-added.png) ·
[Small detail](2026-12-07-podcast-widgets/pocketcasts-modern-expanded.png) ·
[Small restored](2026-12-07-podcast-widgets/pocketcasts-modern-visible-restore.png) ·
[Classic dashboard](2026-12-07-podcast-widgets/pocketcasts-modern-large-added.png) ·
[Classic detail](2026-12-07-podcast-widgets/pocketcasts-classic-expanded.png) ·
[Current controls dashboard](2026-12-07-podcast-widgets/pocketcasts-medium-added.png) ·
[Current controls detail](2026-12-07-podcast-widgets/pocketcasts-medium-expanded.png) ·
[Original Home restored](2026-12-07-podcast-widgets/pocketcasts-modern-final-restored.png).

Final Home returned to 2/2 with the original four fixtures/VLC tiles. Owner Stop
completed cleanup with no unresolved effects or fences and device health ready.
Full private evidence is under
`artifacts/podcast-widgets-2026-12-07/pocketcasts-cast1-provider-variants/`.
