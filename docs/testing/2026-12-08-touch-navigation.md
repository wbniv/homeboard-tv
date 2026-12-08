# Touch navigation and settings implementation

8 December 2026. [Updated Cooper review, mockups and scope](../plans/2026-12-07-touch-device-ux.md).
Implements the requested native phone/tablet navigation and settings redesign;
whole-dashboard drag arrangement and searchable provider setup remain future work.

## Behavior implemented

- Visible Home/All Apps/Settings, remembered Home page, explicit bounded paging,
  safe blank-parent/page-band gestures; child widget touch stays with the child.
- Local installed-app search and scrolling grid; query/position retained while
  switching destinations. Touch orientation is unrestricted; actual TV mode
  retains the remote UI and landscape policy, independent of last input.
- Complete existing menu actions rendered as scrolling phone lists and wide-window
  category/content panes. Touch Back skips TV option pages; Close restores origin.
  Custom editors have a persistent Back/Close shell, with width reserved for their
  existing content rather than an extra category sidebar.
- Native touch opacity, grid and scale controls; explicit preview commitment and
  cancellation. Visible widget action list and Move/Resize direction/Done/Cancel
  controls. Large-text navigation reserves its measured height.
- In-memory settings section/scroll survives pause/resume and orientation layout
  changes. Process recreation safely reopens a root category without replaying
  nested mutations, permissions or phone enrollment.
- Adaptive Android provider/detail panes, direct provider touch, keyboard focus
  enabled without an Interact prerequisite on touch devices, and a persistent
  full-screen Restore action. TV provider interaction is unchanged.

## Validation

The updated browser prototype passed phone/tablet page, destination, settings,
parent Back, Close and origin restoration checks and four refreshed screenshots.
These show proposed design, not Android hardware.

Production Android checks are in `TouchNavigationTest`: actual MainActivity,
phone/wide/TV rendering, page boundaries and Home/Apps restoration, complete root
settings rows, Back/Close, adjustment/scale/grid cancellation, pause/resume, resize
Back, enlarged text, canceled/vertical swipes and child gesture ownership. The
initial activity fixture accidentally bound an unstubbed Media3 service; it now
uses native grocery cards so navigation checks do not fake a media service. An
incorrect TV qualifier order was corrected; the subsequent ten-case run passed,
as did Android widget gesture checks and debug lint. The initial full deployment run passed **809 Android tests**, including the
first 12 touch-navigation cases. Final review added read-only, root Back exit and
small-window editor regressions; the corrected **0.1.211** run passed **812 Android tests**, including all **15 touch cases**. [Results](2026-12-08-touch-navigation/validation.json).

## Deployment and remaining hardware acceptance

The corrected **0.1.211** passed the full numbered container check/build/freeze
flow: **812 Android tests**, debug lint with **zero errors**, and debug APK packaging.
Release App Bundle packaging also passed on this touch source before the version
increment. Frozen APK SHA-256: `318d25f1c48cbc9b33ae4549eb58edb323917cbcefa61218426a2e603c867666`.
All launcher sources match the frozen manifest. Fleet install jobs were submitted
with identical APK bytes:

| Target | Job | Current acceptance |
|---|---|---|
| Cast1 | J‑abc3bc8d9e63 | Queued, connection unavailable |
| Pixel | J‑7524a5a17915 | Queued, connection unavailable |
| Tablet | J‑df5b04995d4b | Install/launch completed, cleanup complete; touch acceptance pending |

Cast1 and Pixel currently lack debugging links; tablet 0.1.209 install/launch had
completed before its control link became unavailable again. Installation is
separate from feature acceptance. No live navigation, portrait, TalkBack or
mixed-input acceptance is inferred from the JVM checks or browser prototype.

The [podcast-experiment retirement record](2026-12-07-retire-podcast-apps.md)
now includes Pixel's verified Pocket Casts uninstall, failed older operations,
queued AntennaPod/purge retries and the outstanding coordinator registry rollout.

## Housekeeping carried into this work

One clean main checkout and no side branches/worktrees were present before this
implementation. Rebuildable Gradle outputs and the old generated site `dist` were
removed; frozen deployments, recovery archives, evidence, source/public website
assets and the dispute packet were retained. Current builds recreate their own
outputs. Tablet 0.1.209 installation status/evidence was refreshed separately.

Release App Bundle packaging passed on the final touch UI source (before the
0.1.211 version increment). A simultaneous earlier lint run saw stale offsets
while source was changing; the final 0.1.211 run uses unchanged inputs. No lint
baseline or suppression was added.


## Design review supersedes acceptance target

Will rejected Previous/Next and requested another pass over the entire touch UI
on 8 December. The [hardware review](2026-12-08-touch-review.md) records actual
Pixel/tablet observations and the failed tablet helper/recovery. The
[second design pass](../plans/2026-12-08-touch-interface-second-pass.md) is current;
812 passing tests do not establish acceptance of the rejected design.
