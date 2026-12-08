# Native podcast widget: choose a show, then listen

**Status: native listening feature implemented; 0.1.208 installed/launch-verified on the tablet, 8 December 2026. Attended NPR playback and Home controls passed; broader acceptance and UI enrichment remain open.** Will requested
a native Homeboard widget after ending the external podcast-widget investigation.
Reuse useful backend source from AntennaPod or Pocket Casts where it earns its
dependencies and license obligations; Homeboard owns the listening experience.

[Open the interactive mockups](2026-12-07-native-podcast-widget/index.html).
[Explore all widget sizes](2026-12-07-native-podcast-widget/sizes.html).
The walkthrough includes TV, tablet and phone layouts, subscription, episodes,
queue and network recovery. NPR News Now is the real starter subscription;
episode values, placeholder artwork and the additional Field Notes show are design
fixtures. Buttons simulate state; these are not captures of working playback.

## Implementation record

[Implementation and attended tablet evidence](../testing/2026-12-07-native-podcasts.md).

Native Java feed parser, transactional SQLite library, Media3 service/controller,
measured card and richer library/episode/queue presentation are implemented.
No AntennaPod/Pocket Casts source is incorporated: their app-wide dependencies and
license maintenance do not earn their cost for the bounded public-feed parser and
player required here. Media3 ExoPlayer/session **1.4.1** is pinned for the current
compile-SDK-34 toolchain; this is an explicit compatible baseline, not a claim to
use the latest release. Official [background playback guidance](https://developer.android.com/media/media3/session/background-playback)
informs the service boundary. Apache-2.0 dependency notices remain with the artifacts.

Cooper application carries forward the reviewed mockups/workflow above: one
visible exit, direct transport, no navigation-triggered playback, explicit feed
preview/Subscribe, retained address on errors and separate browsing/playing state.
The first native implementation uses side-by-side library/episodes on wide screens
and stacked content on phones. Transport remains outside the scrolling library.
The initial measured card supplied title and direct Play/Pause. The
[December 8 polish](2026-12-08-native-podcast-polish.md) adds progress, seek,
description and queued-episode detail as space permits, persistent per-card
browsing selection, paired-phone feed entry and name/topic discovery. Artwork
remains a prototype concept; broader device acceptance stays explicitly open.

## Outcome and first release

From Home, resume a podcast or open **Podcasts**, choose a show, subscribe and play
an episode. Keep listening while using the dashboard or another app. Return to
the same episode and position later. Configure everything with a remote or touch;
no separate podcast app, Android widget consent or account is required.

First release includes public RSS/Atom feed entry and preview, subscriptions,
episode descriptions, streaming, resume, seek, playback speed, a small explicit
queue and a native dashboard card. A visible **Add podcast** action is available
in the empty state and library. Public directory search is a later increment,
after selecting and reviewing a documented provider; the first release must say
**Add by feed address**, rather than showing a nonfunctional search field.

On a TV, enter an address using the Android keyboard or the existing paired-phone
editor. Extend that editor with the same feed preview and subscription command;
the local editor remains optional. Never make a QR code the only setup route.
The first listening slice can precede the editor extension, but complete TV setup
acceptance includes both.

### Starter subscription: NPR News Now

Will requested **NPR** on 7 December. Initialize the native podcast library with
one visible subscription: **[NPR News Now](https://www.npr.org/podcasts/500005/npr-news-now)**,
using the public **[RSS feed](https://feeds.npr.org/500005/podcast.xml)**. Feed metadata
was checked on 7 December: the channel identifies itself as NPR News Now and
describes brief hourly news updates. Other NPR shows are not seeded automatically.

On first use of native Podcasts, commit the subscription and a library-initialized
marker in one transaction, then fetch episodes. This applies equally to a fresh
install and an existing Homeboard install opening the new feature for the first
time. Show NPR immediately, with Loading episodes or a recoverable fetch error;
do not fabricate an episode, played position, queue entry or successful fetch.
The first available episode is a suggestion until the person presses Play.
**No automatic audio or downloads.**

Seeding runs once per local library initialization, not on every launch, widget
addition or upgrade. Users can unsubscribe normally; retain the initialized
marker so NPR stays removed, including when the library becomes empty. Multiple
cards and concurrent first opens must not create duplicate subscriptions. Only
clearing application data or an explicit future library reset reinitializes it.
The mockups use NPR in their populated examples, with simulated episode/progress
values; empty-state examples represent a library after all subscriptions are removed.

Downloads, OPML import/export, cloud synchronization, private/paid feeds,
transcripts, chapters, casting to another device, sleep timers and directory
recommendations are follow-ups. Streaming needs a network connection; cached
metadata is available offline. This is a deliberately small player, not an import
of either application's entire feature set.

## Baseline and evidence

Homeboard 0.1.202 has a Java launcher, native widget detail/restore conventions,
direct public network integrations and no Media3 dependency. Its
`KitchenTimerSound` is a bounded alarm service using `MediaPlayer`; it is not a
podcast player or reusable media-session implementation. Minimum Android API is
26; select and pin compatible media dependencies during the implementation spike.

The [Android-widget adoption review](../investigations/2026-12-07-android-widget-adoption-lessons.md)
records that app audio and provider rendering worked in separate tests, while
hosted playback was not accepted. Will reported being unable to activate
AntennaPod's Subscribe despite reaching shows and episodes; the input/device
cause was not established. The architectural objection stands independently:
adapting every provider's controls is the wrong integration boundary.

The [touch redesign](2026-12-07-touch-device-ux.md) remains separate and proposed.
Implement this widget's adaptive detail and visible exits without claiming that
the launcher-wide navigation problems are fixed. Shared touch navigation may
land first; do not make a usable podcast page depend on TV pie menus on a phone.

## Retire the external podcast-widget experiment

The native feature replaces the experimental podcast setup path. Cleanup is part
of delivery, not a separate compatibility effort to keep the abandoned route alive.
Will explicitly requested **full retirement**, including both installed apps,
their saved data/configuration and remaining cruft. This supersedes the earlier
preserve-apps disposition. [Execution record](../testing/2026-12-07-retire-podcast-apps.md).

Source inspection on 7 December found **no hardcoded AntennaPod/Pocket Casts menu
entries or podcast-specific runtime adapters** in the launcher. The generic
`AndroidWidgetHostController.picker()` lists providers returned by Android's
`AppWidgetManager.getInstalledProviders()`. Their names can therefore remain in
**Android app widgets** as long as those third-party apps are installed. Adding a
native Podcasts entry or deleting test tiles does not remove that discovery result.

Delivery cleanup must:

- Inventory the experiment's saved tiles/bindings, incomplete setup records,
  test-only Favorites/shortcuts and installed test apps per fleet device. Use the
  recorded evidence to identify experiment-created items; preserve unrelated
  dashboard layout and widgets.
- Remove identified experimental podcast tiles and cancel their pending setup
  through the existing host lifecycle, releasing the corresponding widget IDs.
  Ensure no Retry/Configure/Restore entry points reopen an abandoned test setup.
  Purge their retained Undo snapshots, cached phone results, instance generations
  and saved focus as well, so Undo cannot recreate the retired configuration.
  Use the explicitly confirmed debug maintenance activity described in the
  [retirement record](../testing/2026-12-07-retire-podcast-apps.md); never clear
  Homeboard’s whole data store. Retain native Podcasts as the single supported
  Homeboard podcast setup route when that feature is implemented.
- Keep the generic Android widget host, consent/repair lifecycle and ordinary app
  launching intact. Do not introduce a hardcoded podcast-provider blacklist just
  to hide the test apps, and do not convert provider-specific state into native
  subscriptions or claim their app playback history was imported.
- Uninstall AntennaPod (`de.danoeh.antennapod`) and Pocket Casts
  (`au.com.shiftyjelly.pocketcasts`) through owned coordinator jobs, removing
  their saved app data for all installed Android users. Verify package absence
  and removal from app/widget choices. No subscription export or retention is
  requested. Do not erase Homeboard or unrelated apps' data.
- Retire their coordinator registrations, cancel any remaining experiment-owned
  installs, remove downloaded APKs and unused installation inputs, and prevent
  obsolete install recipes from becoming active work again. Keep compact
  provenance and historical test evidence; backend source research for the new
  native player remains useful and does not require installed old apps.
- Archive the old setup how-to and stop linking to it as the current listening
  path. Link ordinary podcast guidance to the native feature once implemented;
  retain test receipts, screenshots, source/license research and adoption lessons
  as historical evidence. Remove stale queued-install or ongoing-investigation
  claims rather than restarting the stopped work.

Acceptance: inspect Widgets/Add widget, widget settings, Favorites, pending setup
and dashboard pages after cleanup on each affected device; no experiment-created
tile, shortcut or setup retry remains. Native Podcasts is clearly identified.
Neither retired app should remain in the generic provider picker or All Apps
after uninstall/refresh. There must be no unrelated layout/data loss or new
device cleanup fence. Devices held by existing recovery remain explicitly
pending until coordinator-owned removal can execute; do not bypass recovery.

## Backend reuse assessment

Inspected public source on 7 December. These revisions pin the assessment, not
the older installed application binaries:

| Source | What is actually reusable or coupled | Decision |
| --- | --- | --- |
| [AntennaPod, `08d5fba29907fdbe2f39e27afaa5b7b5873604a9`](https://github.com/AntennaPod/AntennaPod/tree/08d5fba29907fdbe2f39e27afaa5b7b5873604a9) | Explicit feed parser, model, storage and playback modules. `FeedHandler.java` delegates parsing with AntennaPod's Feed model. The playback service depends on storage, sync interfaces and several UI modules. | Useful feed edge-case and playback reference; the module names do not establish a drop-in backend. GPL reuse needs a distribution decision first. |
| [Pocket Casts, `6197c8170a3b998c88e8801a7c7b1136e715ccae`](https://github.com/Automattic/pocket-casts-android/tree/6197c8170a3b998c88e8801a7c7b1136e715ccae) | Repository module includes player/session support but also billing, analytics, Hilt, Room, sync, servers and UI dependencies. Inspected `PodcastManagerImpl.kt` and `PlaybackManager.kt` import app database/settings/sync and playback collaborators. | Preferred candidate for small isolated MPL source extractions; reject importing the repository graph wholesale. No standalone public feed-parser library was established by this inspection. |

Evidence: [AntennaPod module map](https://github.com/AntennaPod/AntennaPod/blob/08d5fba29907fdbe2f39e27afaa5b7b5873604a9/settings.gradle),
[feed parser dependencies](https://github.com/AntennaPod/AntennaPod/blob/08d5fba29907fdbe2f39e27afaa5b7b5873604a9/parser/feed/build.gradle),
[playback dependencies](https://github.com/AntennaPod/AntennaPod/blob/08d5fba29907fdbe2f39e27afaa5b7b5873604a9/playback/service/build.gradle),
[Pocket Casts repository dependencies](https://github.com/Automattic/pocket-casts-android/blob/6197c8170a3b998c88e8801a7c7b1136e715ccae/modules/services/repositories/build.gradle.kts).

**Proposed implementation choice:** Homeboard Java UI and domain/storage, direct
public feeds, and AndroidX Media3 ExoPlayer/MediaSessionService. Inspect the selected
apps' resume, queue and interruption handling while designing that backend. Extract
only source that is smaller to maintain than implementing its bounded behavior.
An isolated Kotlin file is acceptable if justified; converting licensed code to
Java does not remove its license. Do not introduce Compose, Hilt, billing, analytics
or private Pocket Casts server access to obtain basic playback.

Before copying code, record the exact files, commit, original headers, dependency
closure, modifications and tests in `docs/upstream/`; preserve the applicable
license alongside the source and add distribution/source notices. Audit individual
files and transitive components rather than relying only on the repository badge.
The first spike must end with an explicit **reuse these files** or **no extraction
justified** record, including cost/dependency evidence. No source has been copied
by this plan.

AntennaPod's [license is GPL-3.0](https://github.com/AntennaPod/AntennaPod/blob/08d5fba29907fdbe2f39e27afaa5b7b5873604a9/LICENSE).
Direct incorporation into the launcher needs review of combined-work distribution
obligations; do not silently describe that result as MIT-only. Default to no GPL
incorporation under the current distribution model. Pocket Casts uses
[MPL-2.0](https://github.com/Automattic/pocket-casts-android/blob/6197c8170a3b998c88e8801a7c7b1136e715ccae/LICENSE.md).
Mozilla describes file-level copyleft and source/notice duties for distributed
covered files, allowing separate files under other licenses; retain those duties
for any extraction. [Mozilla's licensing FAQ](https://www.mozilla.org/en-US/MPL/2.0/FAQ/).
This is a bounded engineering choice, not authorization to relicense Homeboard.

## Cooper design review

Applied the [shared Alan Cooper design filter](/home/will/docs/howtos/alan-cooper-design-filter.md)
to the new first-use, repeat listening and recovery workflows.

**Profile and goal:** observed: Will wants audible podcasts on the tablet, usable
dashboard controls and a way to choose/subscribe to shows. Remote use on Homeboard
is an existing product requirement. Assumptions: a small local library, shared
household playback and streaming are sufficient initially; directory discovery and
cross-device progress have not been established as first-release needs. The library
belongs to this device, with no claim of personal account separation.

**First use:** open Podcasts → see the seeded NPR subscription → wait for actual
episode metadata → choose Play. Adding a different show remains: Add by feed address → preview the show and
episodes → Subscribe → choose Play. The recognizable finish is audible playback,
an advancing position and a usable Pause control. Subscribing does not start audio.
Repeat use starts at Continue listening, avoiding setup and app handoffs.

**Variation:** choose a different subscribed show, inspect an episode's description,
and Add to queue without interrupting the current episode. Changing the viewed show
does not change the playing show. Play now on a different episode explicitly replaces
current playback, retains its saved position and leaves the upcoming queue intact.

**Interruption:** a call, alarm or another app takes audio focus; reflect the actual
pause/duck state. A network failure retains the episode, queue and last confirmed
position, with Retry beside the problem. Returning from details restores the original
Home page, widget focus and size. Navigation never starts or stops audio by itself.

| Severity | Current behavior → cost | Proposed behavior and reason |
| --- | --- | --- |
| Blocks goal | Subscription lives in another app with reported unreachable action | Own a visible Subscribe button in a native preview, reachable by touch and D-pad |
| Blocks goal | A rendered provider can still have unusable controls | Own semantic Play/Pause commands and observe engine state |
| Substantial friction | Different widget variants require individual knowledge | One Library, Episodes and Queue model on all form factors |
| Substantial risk | Viewed, selected and playing show can be confused | Separate library selection from a persistent Now playing strip |
| Substantial risk | Optimistic buttons can imply audio or subscription succeeded | Show Adding/Connecting/Buffering, acknowledge committed storage and actual player callbacks |
| Substantial friction | TV hierarchy and hidden gestures on a handheld | Visible Back/Restore, touch lists and tablet panes; explicit remote focus |
| Substantial friction, unresolved | Feed-address setup assumes the person can find a public RSS address | Keep it as the first bounded listening slice; add name-based discovery after provider review. Do not claim this slice solves easy show discovery for everyone. |
| Polish | Long titles compete with transport controls | Two-line title, fixed control area, full text in details; no required marquee |

**Work removed:** widget consent, provider setup/interaction modes, app switching,
per-provider adapters, repeated feed entry and compulsory account creation.
**Disposition: conditional.** Framework and prototypes are reviewable; audible
playback, source-reuse feasibility, dependency compatibility and physical access
checks remain unverified. Mockup checks cannot close those risks.

## Screens and action rules

![TV dashboard and native podcast card — design only](2026-12-07-native-podcast-widget/dashboard.png)
![Richer library and episodes — design only](2026-12-07-native-podcast-widget/library.png)
![Phone subscription preview — design only](2026-12-07-native-podcast-widget/subscribe-phone.png)

The interactive gallery also shows queue management and a recoverable network error.

### Widget sizes: every span, with content that fits

Homeboard does not offer a finite set of podcast sizes today: native widgets use
integer width/height spans. `HomeLayout.setPanelSpan()` bounds stored dimensions
to 1–24; `MainActivity.changeResize()` further limits them to the active dashboard
grid. The proposed podcast minimum is **1×1**, default **2×1**. No separate sizing
system or provider minimum is introduced.

The [size explorer](2026-12-07-native-podcast-widget/sizes.html) previews **all 576
combinations from 1×1 through 24×24**, within a selected comparison grid. Its four
contact sheets show **every width 1–6 at every height 1–4**, so all 24 sizes in
that illustrative grid can be compared at once. Larger previews retain their
logical dimensions in a scrollable inspection area; contact sheets disclose any
scale used to fit them on the page. Grid and pixel dimensions are illustrative,
not a measurement of an installed device.

| Available space | Card content and priority | Common roomy-cell examples |
| --- | --- | --- |
| Too narrow or short for safe transport | Visible Podcasts target, state if space permits; short OK/tap opens all controls | Any span whose measured width is below 148 or height below 132 logical px; dense 1×1 and short strips |
| Compact square | Podcasts/expand target, show/state and direct Play/Pause; episode title and seeking live in detail | 1×1 |
| Wide, one row | Show/episode beside Play/Pause; seek buttons only when they fit with the title | 2×1, 3×1, 4×1, 5×1, 6×1 |
| Narrow, multiple rows | Stacked artwork/title, state, Play/Pause; position/progress as height permits | 1×2, 1×3, 1×4 |
| Medium rectangle | Artwork/show/episode, progress/time, Play/Pause; seek buttons when width permits | 2×2, 2×3, 2×4, 3×2, 4×2, 5×2, 6×2 |
| Larger rectangle | Player, description and upcoming episodes; Library & queue opens richer detail | 3×3–6×3, 3×4–6×4 and larger spans |

These are measured-space rules, not hardcoded meanings of a span: a dense 2×2
can show less than a roomy 2×2. The HTML uses explicit provisional breakpoints;
implementation must use available dp, font scale and measured text to select a
layout before controls collide. Preserve at least 48dp for every touch target.
Remove artwork/description/seek controls before shrinking targets; fall back to
the visible expand target when necessary. Never show a miniature full player
that needs precision taps. Wider/taller cards add useful content, rather than
stretching artwork or moving transport arbitrarily far away.

Every size has paused, playing, unavailable and empty variants in the explorer,
plus long English/Thai title fixtures. Play/Pause acts directly in a card that
has room; opening detail from any size gives the same complete library and queue.
Returning restores that exact size and focus without changing playback. Removing
controls for a small card does not remove the underlying actions from detail or
system media controls. This applies Cooper's context, hierarchy and access tests
to constrained space; the compact fallback intentionally prioritizes a reachable
action over decorative detail.

![Every one-row size, widths 1–6 — design only](2026-12-07-native-podcast-widget/sizes-row-1.png)
![Every two-row size, widths 1–6 — design only](2026-12-07-native-podcast-widget/sizes-row-2.png)
![Every three-row size, widths 1–6 — design only](2026-12-07-native-podcast-widget/sizes-row-3.png)
![Every four-row size, widths 1–6 — design only](2026-12-07-native-podcast-widget/sizes-row-4.png)

```mermaid
flowchart LR
    S[Saved span and current dashboard grid] --> B[Measure available space and text]
    B --> G[Glance or compact player]
    B --> P[Horizontal, vertical or standard player]
    B --> Q[Player with upcoming episodes]
    G -->|Visible Podcasts target| D[Complete library and controls]
    P -->|Title or short OK| D
    Q -->|Library and queue| D
    D -->|Back or Restore| R[Same Home page, span and focus]
```

| Surface | Content and controls | Navigation/input contract |
| --- | --- | --- |
| Dashboard card | Show/episode, actual state, elapsed/total, Play/Pause, −15s/+30s when space permits | Short OK on the card/title opens detail. On touch, title/body opens detail and labeled transport controls execute directly. Remote media Play/Pause works while card focused; otherwise use detail controls. Hold OK retains widget actions. |
| Full screen: Library | Subscribed shows, selected show's dated episodes, descriptions and resume positions, Now playing | TV/tablet: library plus episode panes. Phone: stacked list → show → episode, with a persistent player strip. Visible Restore dashboard and Back; restore original Home state. |
| Add by feed address | Labeled address field → loading → show/source preview → Subscribe | Paste/keyboard or optional paired-phone input. Preview cannot play or subscribe silently. Invalid/non-feed response retains address; Cancel returns to the library. |
| Episode detail | Complete title, show, date, duration if known, sanitized description, progress, Play/Resume and Add to queue | Unknown duration uses an indeterminate rail; no invented total/seek maximum. Seek uses accessible commands as well as touch. |
| Queue | Current episode separately, ordered upcoming episodes with Move up/down and Remove | Drag is optional, not required. Remove offers Undo. Queue actions do not automatically start playback. |

One backend/player is shared by all card instances. Card size, selected browsing
show and return context are per-widget; playback, library and queue are per-device.
An empty card says Add podcast. Deleting a card keeps the library and playback;
Pause remains available from system media controls. Unsubscribe removes the show
from subscriptions with Undo, keeps playback history, and explains if its current
episode continues; it does not delete queue items or interrupt audio implicitly.

Episode completion starts the next explicitly queued episode; an empty queue stops.
No automatic latest-episode enqueue. Speed starts at 1× and remembers a device-level
choice. Reopening the app/rebooting restores metadata/position **paused**. Transient
focus loss may resume only if playback was active before loss and the person has
not paused since; permanent loss/noisy-output events require explicit Resume.

Use native focusable controls, minimum 48dp touch targets, readable 1080p TV text,
non-color state labels, TalkBack descriptions and a stable D-pad graph. At large
text sizes scroll detail instead of hiding transport/exit controls. English and
Thai resource parity is required; preserve original feed language and titles.

## Workflow

```mermaid
flowchart TD
    H[Dashboard podcast card] -->|Short OK or title tap| L[Library and continue listening]
    L --> A[Add by feed address]
    A --> F[Fetch and parse preview]
    F -->|Valid podcast| V[Show and source preview]
    F -->|Error| E[Explain error and retain address]
    E -->|Retry or edit| F
    V -->|Subscribe| S[Commit subscription once]
    S --> D[Show episodes]
    L -->|Choose subscribed show| D
    D -->|Play or Resume| P[Connecting then confirmed playback]
    D -->|Add to queue| Q[Update upcoming queue]
    P -->|Network failure| R[Paused with Retry and saved position]
    R -->|Explicit Retry| P
    L -->|Back or Restore dashboard| H
    P -->|Restore dashboard, audio continues| H
```

```mermaid
flowchart LR
    U[Java card and adaptive detail] --> C[Podcast commands and observable state]
    W[Optional paired phone feed editor] --> C
    C --> R[Feed repository and subscription store]
    N[Public RSS or Atom hosts] -->|Bounded fetch and parsing| R
    R --> DB[Local subscriptions, episodes, queue and positions]
    C --> M[Media3 controller]
    M --> S[MediaSessionService and one ExoPlayer]
    S --> O[Audio output and focus]
    S --> B[System media controls]
    S -->|Confirmed state and checkpoints| DB
    S -->|Callbacks| C
    R -->|Cached or fresh metadata| C
```

## Backend responsibilities and failure handling

- **Feeds:** work off the UI thread; handle RSS/Atom, namespaces, relative links,
  dates, missing optional duration/artwork, redirects and duplicate episodes. Use
  GUID scoped to feed, then a documented enclosure-based fallback. A refresh does
  not reset played state. Cap response size, redirects, parse depth and image
  decode memory; disable external entities and render descriptions without active
  web content. Allow cancellation and reject non-network URL schemes. Respect
  Android network policy and report unsupported plain-HTTP feeds explicitly.
- **Storage:** use a small transactional SQLite store behind a Java repository;
  persist subscriptions, normalized feed identity, episodes, queue, speed and
  playback checkpoints. Concurrent add/refresh is idempotent. Preview is a draft;
  announce Subscribed only after successful commit. A failed refresh retains old
  usable data with its last-updated time. Never overwrite newer progress with an
  older refresh or stale controller callback.
- **Playback:** a dedicated Media3 service owns the single player/session, audio
  focus and media notification. The Activity/card is a controller, not the player
  lifetime. Official guidance places player/session in a service for background
  playback and supplies Java examples. Follow its foreground-service declarations
  and lifecycle rules. [Android background playback guide](https://developer.android.com/media/media3/session/background-playback).
- **State:** distinguish idle, connecting, buffering, playing, paused, ended and
  error. Play request is not proof of sound. Save position on pause/seek/episode
  transition and bounded periodic checkpoints; abrupt death resumes from the last
  committed checkpoint. Constrain retry/backoff and permit explicit cancellation.
- **Resource/privacy:** no prefetch/download of entire audio files; bound metadata
  and artwork cache with eviction. Fetch on add/open/explicit Refresh and a modest
  staleness interval while in use, with no new permanent polling service. Feed and
  media hosts see normal network requests; add no analytics, credentials or account
  synchronization. Private feeds remain outside the first release.

## Implementation sequence and acceptance

0. **Inventory and retire the abandoned integration.** Record affected devices,
   tile/widget IDs and pending setup before changing them. Remove experiment-owned
   configuration through the supported host/coordinator paths, archive obsolete
   guidance, uninstall both test apps/data, retire registrations and installation
   inputs, and verify the menu/dashboard outcomes described above.
1. **Dependency and reuse spike.** Pin compatible Media3 artifacts; compile a
   minimal Java service in the build container. Record extraction/no-extraction
   findings and notices for the inspected upstream revisions. Review APK size,
   method/dependency growth and startup cost against the existing launcher. Resolve
   this before importing a source graph or promising a date.
2. **Feed/library backend.** Fixture tests cover RSS/Atom, redirect identity,
   malformed input, missing duration, Unicode/Thai, duplicate adds, refresh merge,
   size/depth limits and interrupted commits. Add preview/subscription and cached
   library with real failure states. No UI success on storage/network failure.
3. **One player/service.** Implement streaming/resume/queue and controller callbacks.
   Check buffering, failed enclosure, seek, episode end, audio focus, system controls,
   service teardown and process recreation. Use deterministic local fixtures for
   failure tests, plus a public feed for integration; keep network timing out of unit
   assertions. Confirm pause persists position without resurrecting playback.
4. **Native card and richer detail.** Implement the reviewed TV/tablet/phone layouts,
   feed entry and optional paired-phone editor extension. Test two cards sharing one
   player, long lists/titles, rotation, text scaling, English/Thai, D-pad traversal,
   touch controls, Back and visible Restore. No provider-specific adapter.
   Cover every legal span through the measured-space rules; inspect every layout
   family and the transitions between them, including the smallest dense cell,
   large text, long Thai titles and resize cancellation. Require no clipped
   transport/exit controls or playback changes merely from resize.
5. **Container and fleet acceptance.** Run `task check`, `task build` and relevant
   release packaging checks in containers. Every working deployment uses `task
   deploy` to freeze one newly numbered APK for Cast1, Pixel and tablet, preserving
   their data. Device jobs use the coordinator; submit passive/install work
   independently, honor fences and complete cleanup. Cast1 for remote navigation;
   tablet for attended audible proof; Pixel for portrait touch/accessibility when
   unlocked. Do not represent Cast1 silent captures as audible acceptance.

Observable finish checks:

- A first-use library contains exactly one NPR News Now subscription, no invented
  playback progress and no automatic playback/download. Offline first use retains
  the seed with a recoverable loading error; concurrent initialization is idempotent.
  Unsubscribe, restart, upgrade and add another card: NPR must remain removed.
- A library can add another public feed, preview, Subscribe, choose an episode,
  hear it on the tablet, pause it and resume after app relaunch at its saved position.
- A second show can be added and browsed without interrupting the current episode;
  Play now switches deliberately, Add to queue does not. Duplicate subscription
  and repeated Play taps do not create duplicate rows, queue entries or players.
- Touch Play/Pause acts directly and never expands; card/title short OK/click opens
  detail. Back and Restore return the exact original Home page, widget focus and
  saved size. Rich details expose descriptions, other episodes and queue.
- Network loss, unavailable enclosure and audio-focus interruption show truthful
  state, preserve work and offer recovery without restarting at zero. Unknown
  duration, large feeds, slow artwork and long Thai titles remain usable.
- Other apps/system controls and Homeboard show one consistent playing episode.
  Reboot/forced process recreation never auto-plays. No volume/default-Home change,
  unrequested downloads, service leak or unresolved device effects.

## Review artifacts and remaining decisions

The mockup gallery and workflow are a design baseline; its validation receipt
records **54 layout combinations** (six scenarios, three form factors, three browser
widths) and seven interaction flows, with no page errors or external requests.
[Browser validation receipt](2026-12-07-native-podcast-widget/validation.json).
The size gallery additionally passed **4,608 card checks**: all 576 spans, two
cell densities and four player states, using the long English/Thai title fixture.
Checks cover card bounds and minimum button geometry, direct transport, size/focus
restoration, all matrix choices and page widths 1440/768/390. Upcoming lists are
deliberately scrollable; their offscreen rows are not treated as clipped controls.
[Size-gallery validation receipt](2026-12-07-native-podcast-widget/sizes-validation.json).
Reproduce in the pinned browser container:

```sh
docker run --rm -v "$PWD:/workspace" -w /workspace \
  mcr.microsoft.com/playwright:v1.59.1-noble \
  node docs/plans/2026-12-07-native-podcast-widget/check.cjs

docker run --rm -v "$PWD:/workspace" -w /workspace \
  mcr.microsoft.com/playwright:v1.59.1-noble \
  node docs/plans/2026-12-07-native-podcast-widget/sizes-check.cjs
```

These checks cover the HTML prototype only. Actual implementation and device evidence must be
added separately. Source reuse remains conditional on the bounded spike. Search
provider choice, cross-device sync and offline downloads are deliberately deferred;
they do not block the public-feed listening path.

For discovery, Apple's documented API is a candidate to evaluate, not an assumed
unrestricted service: its documentation covers podcasts, rate limits and content-use
terms. Review suitability, attribution and returned feed availability before selecting
it; preserve direct-feed entry when directory search is unavailable.
[Apple Search API documentation](https://performance-partners.apple.com/search-api).

- [x] Record the native direction and observed problems.
- [x] Inspect both apps' source boundaries and licenses.
- [x] Apply the shared Cooper review and provide mockups/diagrams.
- [ ] Retire external podcast experiment tiles/setup, both apps and saved data,
      registrations, downloaded APKs and current-facing guidance; verify removal.
- [x] Complete reuse/dependency spike: pin compatible Media3; no app-source extraction justified.
- [x] Implement native feed library, player/service, queue, basic measured card and richer detail; verify the attended NPR listening/Home-control path.
- [ ] Complete broader hardware/platform cases; the December 8 polish implements large-card/phone-editor presentation and discovery, with its validation recorded separately.

## December 8 polish

The [polish implementation](2026-12-08-native-podcast-polish.md) follows up on
measured richer cards, per-card browsing memory, paired-phone feed entry and
catalog discovery. Earlier deferral statements describe the first slice.
