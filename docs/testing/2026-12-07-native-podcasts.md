# Native podcast implementation and acceptance

7 December 2026. The native player is implemented independently of retired Android
podcast providers. AntennaPod/Pocket Casts are not required or reinstalled.

## Container validation

`task check` passed on the implementation, then passed again as part of the
numbered `task deploy` workflow for **0.1.204**. All **787 Android tests** passed,
including eight new podcast cases. Debug lint passed with no errors. The new cases
cover RSS/Atom, Thai text/entities, enclosure URL resolution and duplicate GUIDs,
invalid schemes/external entities/size limits, once-only NPR seeding, persistent
unsubscribe, refresh preserving progress/queue, native layout persistence,
all 576 span measurements, and service recreation restoring a saved item paused.
These are software assertions, not proof of audible playback or all device layouts.

An initial lint pass caught `Context.getMainExecutor()` requiring Android 9; the
controller now posts its completion through a main-looper Handler for minimum
Android 8 support. The initial seven podcast cases passed before the additional
576-span test was added. One shell-attached run was terminated while its build
container continued; that container finished before the final serialized run.
A premature focused retry refused the occupied Gradle cache; no cache locks were
removed and no active build container was killed.

## Architecture and UI

- `PodcastFeed`: bounded HTTPS RSS/Atom fetch and parser; metadata only, no HTML
  execution or automatic audio downloads.
- `PodcastStore`: transactional SQLite subscriptions, metadata, positions, speed,
  current item and explicit queue. NPR News Now seed plus initialized marker are
  committed together. Refresh updates metadata without replacing saved positions.
- `PodcastService`: one Media3 ExoPlayer and MediaSessionService; media notification,
  audio focus/noisy-output handling, five-second checkpoints, explicit queued-next
  playback. Activity/card controllers do not own audio lifetime.
- `PodcastExpanded`: visible shared Restore/Back, feed preview and Subscribe,
  library, episode descriptions and queue. Wide screens use two panes; phones stack
  content, with transport above the scrolling library.
- `PodcastWidgetView`: measured direct transport with a smaller-card expansion
  fallback. Multiple cards share the library and player.
- Phone layout editor recognizes Podcasts and supports adding, arranging and sizing
  cards. Feed subscription from that browser is a follow-up, not implemented here.

No AntennaPod/Pocket Casts source was extracted. Their dependency graphs and license
maintenance were not justified for this bounded implementation. Media3 ExoPlayer
and session 1.4.1 are pinned for the current compile-SDK-34 toolchain.

## Hardware acceptance

**Passed the attended main listening path on 0.1.204**, owned session
J‑323e0f2dd8a6. It installed the frozen APK, added the native card on Home 2/2,
opened the library and fetched real NPR episodes without autoplay. Will physically
tapped the episode and confirmed audible NPR, Play/Resume, Restore dashboard and
direct Home-card Pause/Play. The playing capture reports 0:17 / 5:04 with actual
Media3 Playing state. Returned Home retains the new card and its 2×1 size.
This is attended confirmation, not an automated tap claim or saved-focus proof.

The library's per-second updates prevented UIAutomator from obtaining idle touch
geometry. No stale geometry was injected. Will supplied those physical touches;
Home geometry became available again after restoration. The session was explicitly
finished, completed ready, all journal effects restored and no survivors.
[Portable receipt and confirmations](2026-12-07-native-podcasts/tablet-receipt.json).
Raw 59-artifact export: `docs/diagnostics/2026-12-07-native-podcast204-tablet/`.

Build SHA-256: `1cc04b796ca8f29467bf4de3870b15d95489becabeb612f2a6dbd69cf750aaf8`.
Debug APK is 9,244,486 bytes; 0.1.203 was approximately 5.7 MiB. Release bundle
packaging also passed. Cast1 and Pixel 0.1.204 install/launch receipts passed;
the separately submitted tablet install J‑2a0d24062c62 also completed install/launch verification after the attended session. All three normal fleet targets now have successful 0.1.204 receipts.

The hardware review identified follow-up fixes: align the library pane to the top,
update labels only when their values change, avoid initial feed-field cursor
focus, and label the add-widget Undo notification Podcasts instead of Calendar.
Those source fixes are entering the next numbered deployment; they are not in 0.1.204.

![Native NPR playing](2026-12-07-native-podcasts/playing.png)
![Dashboard card after restoration](2026-12-07-native-podcasts/home-playing.png)

Tablet reconnect Tablet reconnect
J‑ade9b419ec91 completed with health ready before deployment. Do not count old
0.1.203 timer/navigation checks as native podcast acceptance.

Still to assess separately: audible interruption/recovery and process death on
hardware, portrait/large-font accessibility, two cards controlling one player,
remote acceptance on Cast1, paired-phone feed entry, and a directory provider for
name/topic discovery. Current launcher-wide touch paging and TV pie issues remain
in the separate touch UX plan.

[Plan and mockups](../plans/2026-12-07-native-podcast-widget.md) ·
[Listening guide](../how-to/podcasts.md)

## Follow-up validation on 8 December

0.1.205 passed 789 Android tests and lint and installed/launch-verified on Cast1
and tablet. Pixel installation was independently hash-verified, but its launch
continuation stopped at `device-locked`; no bypass. Tablet session
J‑a8bf6d8fa984 captured the retained paused Home card and ended normally on its
idle limit, health ready with restored settings. It did not complete the planned
expanded-layout inspection.

An additional real-ExoPlayer regression caught an episode-switch bug: after A at
45 seconds was replaced by B at 10 seconds, A incorrectly retained 10 seconds.
The discontinuity callback now saves each PositionInfo against its own media ID,
rather than checkpointing a new position under the old current ID. Checkpointing
also derives the current item directly from the player. Completed items retain
their zero restart position; Play after End seeks to the start and does not show
a misleading Pause action. The focused nine-case podcast suite passed after the
fix. Full validation/deployment is running for 0.1.206.

UI fixes in 0.1.205: top-aligned library, conditional text updates, initial focus
outside the feed editor, and correct Podcasts add/Undo label. Two regression UI
tests cover unchanged text notifications and wide-pane alignment/focus. Actual
full-screen geometry and restoration still need the final tablet check.

## Final tablet follow-up and cold seeking

0.1.206 passed all **790 tests**, lint and APK packaging; installed/hash-verified
on Cast1, Pixel and tablet. Cast1/tablet launch verification passed. Pixel launch
remains blocked by its lock screen, separately from its verified installation.

Tablet J‑4f8f5816cc97 opened the native card with verified touch edges and captured
the corrected top-aligned library. NPR restored **paused at 1:30**, with no
autoplay. The library now returned fresh touch geometry successfully; the earlier
paused text-update/idle failure did not recur.

An injected +30-second tap had no effect while the restored player was unprepared:
the controller did not expose ordinary seek in that state. The later backwards
test did not execute because the owned session had already ended. **No seek pass
is claimed for this run.** Its terminal receipt is completed/ready, all effects
restored, no survivors.

The cold-seek correction uses setMediaItem with the requested start position while
idle, without prepare/play/network buffering, and ordinary seek for a prepared
player. A new real-ExoPlayer regression asserts position/storage changes and no
autoplay/preparation. It is entering numbered deployment 0.1.207; hardware
confirmation of that correction remains separate.

![Corrected library, restored paused position](2026-12-07-native-podcasts/library206.png)

The initial card implementation supplies title and measured Play/Pause/expansion
fallback. The mockups' richer large-card progress/artwork/upcoming presentations,
paired-phone feed entry, persisted per-card browsing selection, directory search
and broader platform/rotation/audio-focus tests remain follow-ups. Full-screen
episodes, descriptions and queue are implemented; prototype validation is not
represented as production parity for every gallery detail.

## Feed refresh completion

The final metadata changes keep requested subscription identity stable across
redirects, refresh on opening the library while retaining cached content, place
new incoming episodes before retained history, and apply refresh only to a still
subscribed show inside the database transaction. A refresh finishing after
Unsubscribe therefore cannot recreate the subscription. Explicit Undo preserves
the cached episode order and progress. The regression retains a queued older
episode and its 42-second progress while a newly published episode sorts first,
then verifies rejected refresh after unsubscribe and explicit restoration.
These changes are entering numbered deployment 0.1.208.

## Delivery status

**0.1.208**: all **792 Android tests**, debug lint and debug APK packaging passed.
The frozen APK SHA-256 is
`b6c51d7df509017218ea1dbe08cd01189039aaa14861b5a9246ba7700e73b8d9`
(9,245,406 bytes). Twelve relevant source files match their frozen source hashes.
[Validation receipt](2026-12-07-native-podcasts/validation208.json).

- **Tablet installed and launch-verified**, J‑762715400890; health ready, test
  settings restored/read back. [Portable receipt](2026-12-07-native-podcasts/tablet208-install.json).
  Normal reconnect J‑510224812fa7 also completed ready.
- **Cast1 update queued**, J‑6af5ded4f98e, waiting for its debugging connection.
  Reconnect J‑3a10d96e9862 failed `device-not-found-on-network`; Wireless debugging
  is not advertised. The queued install remains for normal coordinator admission.
- **Pixel update not installed**, J‑77a0d0041b71 failed `transport-unavailable`
  before installation. Reconnect J‑fb48e3cce4e3 failed the same way. Battery is
  92% and charging; this is a connection blocker, not a battery wait or lock-screen
  verification result. Retry the identical frozen APK after connection recovery.

No direct transport, ownership/Personal-use changes or repeated unchanged recovery
attempts were used. Full 0.1.208 install/launch evidence is stored in the deployment
artifact directories; the driver's Cast1 wait can outlive completion on other targets.
The attended audible results above remain scoped to the actual 0.1.204 run; the
later episode-switch, cold-seek and refresh fixes have software regression coverage.
Cold seeking after the final correction has not been rechecked on physical hardware.

## December 8 feature polish

[Richer cards, remembered browsing, phone feed entry and discovery](2026-12-08-podcast-polish.md)
are implemented in 0.1.209; 797 Android tests, lint and Chromium/WebKit checks
passed. Cast1, Pixel and tablet installs are queued pending device admission/access.
Earlier deferrals of these four features describe the initial implementation.

## Re-verification on 9 December (repository at version code 235)

The plan has no numbered verification section, so the steps are its
implementation step 5 (container checks, then fleet acceptance) and its
"Observable finish checks".

**Step 5a — `task check` in the container.**

```text
$ task check            (log: scratchpad check.log)
EXIT=0
BUILD SUCCESSFUL in 4m 18s

JUnit results, launcher/app/build/test-results/testDebugUnitTest:
total 878 skipped 0 failures 0 errors 0
TEST-com.gathin.tvhome.PodcastUiTest.xml        3 tests, 0 failed
TEST-com.gathin.tvhome.PodcastTest.xml         12 tests, 0 failed
TEST-com.gathin.tvhome.PodcastPolishTest.xml    5 tests, 0 failed
```

PASS. The calendar and cleanup checks, all 878 Android tests and debug lint
passed on the current tree, including all 20 podcast cases.

**Step 5b — fleet acceptance.** NOT RUN. `task chromecast:devices` at the start of
this pass showed Cast1 ready, Cast2 and the Pixel unreachable
(`device-not-found-on-network`) and the tablet disconnected. The attended audible
checks need Will, and this tree has not been deployed as a new frozen APK.

**Observable finish checks.** Only the software-testable parts are covered by
the passing suites above (once-only NPR seeding and persistent unsubscribe,
duplicate adds, refresh merge, queue and progress, episode-switch and cold-seek
position, span measurement). Network loss, audio-focus interruption, process
death, system media controls, two cards on one player, rotation and portrait
geometry, the paired-phone entry, discovery and remembered browsing on hardware,
and cold seek and refresh on hardware remain unverified.

Result: software PASS, hardware not run. The `[verify T3]` marker is unchanged.

## Deployment 0.1.236 (9 December)

`task deploy` bumped to version code 236, passed `task check` (878 tests, 0
failures, 0 errors), built the debug APK and froze one copy for the fleet. The
"Release verification does not match APK bytes" line in its log is the
deployment-driver self-test expecting that refusal; that suite printed `OK`.

```text
frozen APK  artifacts/deployments/0.1.236/homeboard.apk  9,401,880 bytes
SHA-256     53451ff2e99b4938197a87a0048ba8754d27e11e01bd44c1c7a6d0348d376d18

Deployment 0.1.236 on chromecast-test-01: succeeded; J-c116cb41ac1c
Deployment 0.1.236 on phone-pixel-8-pro: failed; J-005f400cd99c   (device-locked)
Deployment 0.1.236 on tablet-lenovo-tab-p11-pro-19a57145: succeeded; J-d2d6e8133ff3
```

PASS for Cast1 and the tablet: install and launch verified, health ready.
The Pixel's install session committed, but its launch verification refused with
`device-locked`, as on 0.1.205 and 0.1.206. Verify-launch has no automatic
retry, and no lock-screen bypass was attempted. Unlock the phone, then verify
the installed hash and launch with the identical frozen APK.

This is installation evidence only. The attended listening and hardware checks
listed above are still not run on this build.

**Pixel re-verification, 0.1.236.** With the phone unlocked, the identical frozen
APK was resubmitted: J‑c472fa9013df completed install and launch verification,
health ready, test settings restored and read back (stay awake off, screen
timeout 30 min). All three fleet targets now have a successful 0.1.236 receipt.
Receipt: `artifacts/deployments/0.1.236/phone-pixel-8-pro/evidence-retry/`.

## Tablet acceptance session, 0.1.236 (9 December)

Owned interactive session J‑5ef48311f6d6 on the Lenovo tablet (recipe
`dev/device/touch-podcast-acceptance.json`, frozen APK
`53451ff2e99b4938197a87a0048ba8754d27e11e01bd44c1c7a6d0348d376d18`). Taps were
frame-bound scripted touches; sound was judged from the Spectrum analyzer and
Oscilloscope widgets, which read Homeboard's own audio output (signal while
Playing, "No recent signal" while Paused). That shows non-silent output, not
speaker loudness. Receipt: `status: failed`, `touch-content-unavailable`, health
ready, settings restored and read back, no survivors (100 artifacts under
`artifacts/deployments/0.1.236/tablet-lenovo-tab-p11-pro-19a57145/session-J-5ef48311f6d6/`).
The failure was my last Restore tap from the library screen, which could not get
touch geometry, as in the 0.1.204 run; the session had not otherwise misbehaved.

| Check | Result |
|---|---|
| 1 First use and seed | **PASS.** Library lists exactly one show, NPR News Now; Paused 0:00, no progress; Will confirmed nothing started automatically. |
| 2 Play and resume | **PARTIAL.** Play and Pause toggle correctly from the bottom bar (Playing 1:51, 1:54, 1:57; Paused 2:21 stable); audio signal present only while playing. Resume after force-close **not run**. |
| 3 Direct card controls | **PARTIAL PASS.** Card Play gave Playing 3:15 with signal; card Pause gave Paused 3:20 with "No recent signal"; the card never expanded. Restore dashboard returned to Home page 3 with the card paused at 3:10 / 5:10. Title tap opened the full-screen library. Restore after the title tap **not verified** (session ended). |
| 4–9, process death, reboot | **Not run.** |

Findings from the session:

- **Pause is hard to find and Will could not use it.** The playing episode's list
  row keeps the same ▶ icon as every other row. The only Pause control is the
  bottom-bar corner button, which is dim and close to the system gesture bar.
  Will's finger presses did nothing; my scripted taps worked every time, so a
  real press near the gesture inset is the suspect, unconfirmed. Planned fix: a
  Pause icon on the playing row and the player bar lifted clear of the inset.
- **Translucent library panel.** The Home dashboard shows through behind the
  library, with text overlapping at "Library · choose a show" and "Settings".
  Not yet confirmed by Will as a defect on the device.
- One frame taken straight after my first Pause tap still showed Playing; not
  reproduced in two later runs.
- `input-sample` refused scoped logs (`sample-logs-unavailable`); frames are the
  evidence.

## Tablet sessions two and three, 0.1.236 (9 December)

Sessions J‑f3980f0d8c5f and J‑5db21c891eba (same recipe and frozen APK as above).
Each began with the coordinator relaunching Homeboard, so each first frame is a
resume-after-relaunch observation. Whether the relaunch killed the process or only
restarted the Activity is not recorded; this is not a force-stop test.

| Check | Result |
|---|---|
| 2 Resume after relaunch | **PASS, twice.** Both relaunches came back on Home page 3 with the card **Paused · 3:20** (then **3:40**), the position saved before, no autoplay, signal widgets idle. A second card I added also persisted across the relaunch. |
| 3 Back/Restore to the same page | **PASS.** Restore from the library returned to Home page 3 with both cards intact and paused at 3:40 / 5:10. |
| 4 Cold seek | **PASS.** On the paused, unprepared card, +30 moved 3:20 to 3:50 and −15 moved it to 3:35; it stayed paused and nothing prepared or played. This is the 0.1.207 fix, now seen on hardware. |
| 5 Two cards, one player | **PASS (part).** With two Podcasts cards, Play on card two put **both** at Playing 3:36 / 5:10 with live Spectrum and Oscilloscope signal; Pause on card one put **both** at Paused 3:40 with "No recent signal". Add to queue, Play now on a second show and repeated-Play duplication were **not run** (see below). |
| 6, 7, 8, 9, process death, reboot | **Not run.** |

The second card was added through Add widget and removed through its ⋮ menu →
Delete widget; Home is back to its original four widgets (Spectrum analyzer,
Podcasts, Temperature & humidity, Oscilloscope).

Both sessions ended `failed` with health ready, no survivors and settings
restored and read back: `touch-content-changed`, each time on a tap into a popup
menu (the episode row's ⋮ → Add to queue). A fresh frame before the tap did not
help (session three), so the owned touch helper cannot drive a popup-menu window.
That is a coordinator limit, not an app failure. Receipts:
`artifacts/deployments/0.1.236/tablet-lenovo-tab-p11-pro-19a57145/session-*/`.

What the coordinator cannot do for this tablet profile (`task chromecast:support`):
rotate the display, switch Wi-Fi (the control link is wireless), force-stop the
app, create an audio-focus interruption, or tap inside popup windows.
`phone-input` offers only tap, swipe, Back and Home, and `media-state` only
samples whether something is playing. Checks 6 to 8, the network-loss check,
process death, reboot, and Add to queue therefore need a person at the tablet or
new coordinator capabilities; requested in
[the coordinator request](../investigations/2026-12-09-coordinator-tablet-ui-acceptance-capabilities-request.md).

## Pause row fix, 0.1.237 (9 December)

Commit `e89c64b` makes each touch episode row's button follow the player: Pause
while that episode plays, and a tap pauses it. Before, `play(e)` on the current
episode only called `play()`, so the playing row kept its Play icon and pressing
it again did nothing, which is why Will could not pause from the library. The
bottom player bar also gets a larger button (56 dp tall, 132 dp wide) and 20 dp
of room below it. The gesture-inset explanation for the bar was a guess and is
not confirmed; the row explanation fits Will's report.

```text
Regression test  PodcastUiTest.playingEpisodeRowShowsPauseAndPausesOnTap   PASS
                 (real ExoPlayer: playing row shows Pause, others Play; a tap pauses)
Focused suites   PodcastUiTest, PodcastTest, PodcastPolishTest              BUILD SUCCESSFUL
task deploy      0.1.237  SHA-256 1d4053ee3bfbb0e83b498c5a47d118b1e9ba3d5f395c7b09fac10a847ba4b29f
Deployment 0.1.237 on chromecast-test-01: succeeded; J-a7d62c90664c
Deployment 0.1.237 on phone-pixel-8-pro: succeeded; J-5872fe77556a
Deployment 0.1.237 on tablet-lenovo-tab-p11-pro-19a57145: succeeded; J-d043b6a8c237
```

PASS on hardware. Owned tablet session J‑3006d52bb39b (completed, health ready, no
survivors): tapping the Play on the 8am ET, December 09 row, the loaded episode
paused at 3:40, changed that row to **Pause** with the bar at **Playing · 3:40 /
5:10**; tapping the same row again gave **Paused · 3:47 / 5:10** and the row
returned to Play. The other rows kept Play throughout.

![Playing row shows Pause, then pauses](2026-12-07-native-podcasts/row-pause-0237.png)

Still open: the checks in the coordinator request (popup taps, rotation, force-stop, audio focus, media
controls, network drop). The Pixel and Cast1 installs are verified; no pause check
was run on them.

## Translucent library panel, 0.1.238 and 0.1.239 (9 December)

On the tablet the expanded Podcasts view let the dashboard show through: the
clocks and widget titles overlapped "Library · choose a show". The cause was not a
layout bug. `WidgetExpansion` filled its root with the widget's own background
opacity, so any widget set below 100% bled through. Commit `4d608ff` floored the
expanded opacity at 90% (and made the root fill use the floored value; the first
test run caught it still using the raw parameter). Commit `76c495e` raised the floor
to 100% after the 0.1.238 frame still showed a faint ghost.

Regression test `WidgetExpansionOpacityTest`: a widget at 20% opens expanded at the
floor (root fill alpha at or above the floor), and 100% stays fully opaque. `task
check` passed before each deploy.

```text
Deployment 0.1.238 on chromecast-test-01 / phone-pixel-8-pro / tablet: succeeded (J-0581137f3161, J-545d10f1533d, J-12364747fa92)
Deployment 0.1.239 on chromecast-test-01 / phone-pixel-8-pro / tablet: succeeded (J-1e1d04c107b7, J-5643caf09f1b, J-1869305017f2)
```

0.1.238 (90% floor, owned session J‑778b1eb3ead9): faint dashboard ghost remains.

![0.1.238, 90% floor](2026-12-07-native-podcasts/library-panel-0238-90pct.png)

0.1.239 (100%, owned session J‑99718c1db847): solid panel, no ghosting, no overlap.
PASS.

![0.1.239, fully opaque](2026-12-07-native-podcasts/library-panel-0239-opaque.png)

Still open: the checks in the coordinator request (popup taps, rotation, force-stop,
audio focus, media controls, network drop), paired-phone entry and discovery on
0.1.239, and a pause check on Cast1 and the Pixel.

