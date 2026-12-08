# What we learned from adopting Android widgets

7 December 2026 · Findings from Homeboard's widget host and provider experiments.

**Android widget hosting is useful as an optional way to display another app's
widget. It is a poor foundation for promising consistent Homeboard features
across arbitrary apps.** A host can provide shared input, sizing and lifecycle
behavior; it cannot make every provider's setup, controls, content and navigation
behave like a native Homeboard feature.

Will's objection is architectural: **even if individual controls worked reliably,
adapting each widget separately would become an ongoing integration project.**
The subscription and remote-control problems exposed that cost; fixing those
particular buttons would not resolve the underlying concern.

We have stopped pursuing embedded podcast controllers. We retain the generic
host work and its evidence. Simple, self-contained widgets—often focused on
displaying information—remain plausible candidates, subject to actual setup,
input and lifecycle checks. This is a suitability judgment, not a claim that all
display widgets work or all interactive widgets fail.

Will's replacement direction is the implemented [native podcast widget](../plans/2026-12-07-native-podcast-widget.md)
with a Homeboard-owned library and player. No upstream backend extraction was
justified; broader acceptance remains open. See the [current guide](../how-to/podcasts.md).
That is separate from adapting their Android widgets.

## Why hosting looked attractive

The appeal was reuse: install an existing app, use its widget, and avoid building
another weather service, calendar connection or podcast player. The experiments
confirmed that Homeboard can bind and display real external widgets, including
a populated collection. That is useful capability.

The mistaken leap would be to treat widget availability as equivalent to a
finished integration. Rendering an external control does not establish that a
person can complete its setup, select content, operate it with their input device
and recover from interruptions.

## The boundary of the Android contract

Android's host contract covers binding, persistent widget IDs, host views and
communicating display options such as size. The provider supplies its widget
presentation and actions. These responsibilities are described in Android's
[widget-host documentation](https://developer.android.com/develop/ui/views/appwidgets/host).

This is not embedding the provider's complete application. The host contract does
not define podcast subscriptions, episode catalogs, weather-location selection
or calendar editing. Our architectural conclusion is that those capabilities
need to remain in the provider app, or be integrated deliberately through a
separate supported domain API.

| Responsibility | Generic Homeboard host | Provider app/widget |
| --- | --- | --- |
| Add/remove an instance | Binding flow, saved identity and placement, canceled-setup recovery | Widget declaration and any configuration activity |
| Display and size | Legal bounds/options, padding, host chrome and resource limits | Available layouts, resize capabilities and content |
| Input | Normal Android dispatch, distinct host actions, predictable focus/return | Which actions exist and whether their controls support touch/remote |
| Updates | Correct listening and lifecycle management | Data retrieval, refresh timing and playback state |
| Content setup | Open the provider/configuration route and return safely | Accounts, subscriptions, locations, queues and permissions |
| Full-screen view | Restore action, saved origin and available provider metadata | Additional domain content, if the provider supplies it |

The platform explicitly supports information, collection, control and hybrid
widgets. Interaction itself is not a reason to reject a widget; see Android's
[widget overview](https://developer.android.com/develop/ui/views/appwidgets/overview).
The concern is the work needed to make a particular provider fit Homeboard's
promised experience.

## What the experiments actually established

| Example | Observed result | Limit of that evidence |
| --- | --- | --- |
| Homeboard fixture providers | Binding, rendering, configuration, updates and host restoration exercised across the recorded runs | Controlled fixtures do not establish arbitrary-provider compatibility; long exposure remains separate |
| Fossify Calendar on Cast2 | A real event appeared as a row in the hosted list; deleting it restored the empty state | Event creation used an explicit intent through a debug probe because the ordinary add-event route was not remote-operable; updates initially required opening Fossify |
| Breezy Weather on Cast2 | Provider setup was reachable; selecting a location with the remote remained blocked | A rendered unconfigured widget is not a usable weather integration |
| VLC Dark Widget on Cast1 | Rendered the provider's notice that its widgets had been updated | Displaying an obsolete-widget notice does not establish playback controls |
| AntennaPod | Cast1 widget setup/display/return checks passed; tablet app subscription and audible play/pause passed; attended populated widget rendering passed | Playback through the hosted widget was not accepted. Will later reported being unable to activate Subscribe; device/input and cause were not confirmed |
| Pocket Casts mobile | Four provider choices inspected; display/return checks recorded on Cast1, including current and Classic variants | Small's dashboard hit Homeboard's live-view cap; populated playback, queue controls and tablet hosting were not accepted |
| Pocket Casts TV APK | Inspected variant declared no widget providers | A TV-capable player build does not imply a widget is available; its shared package identity also prevents treating it as an independent second installation |

Evidence: [original widget testing](../testing/2026-11-19-android-app-widgets.md),
[Fossify's populated event](../testing/2026-11-19-android-app-widgets.md#fossify-calendar-real-event--cast2--28-november--passed-01183),
[podcast experiments](../testing/2026-12-07-podcast-widgets.md) and the
[corrected provider census](../testing/2026-12-07-podcast-widgets/provider-census.json).

### Keep success claims narrow

“Expansion and restoration passed” means that the tested host view opened and
returned to the recorded dashboard page, focus and size. On Cast1 this was
remote-driven. It says nothing about tablet swipe navigation, choosing a podcast,
pressing Subscribe or successful widget play/pause.

Likewise, audible playback in the standalone player proves that application and
audio route worked in that test. It does not prove the embedded controls work.
An empty player with familiar buttons is especially weak evidence: no selected
episode or active queue has exercised the core listening task.

## Generic defects deserve generic fixes

Our original dashboard wrapper intercepted provider touches and expanded the
tile. That was a host defect. The correction in **0.1.202** gives provider content
ordinary touch dispatch and separates the host title/expand target. It contains
no AntennaPod or Pocket Casts control adapter.

The correction passed 773 Android tests, lint/build and Cast1 remote checks.
Physical tablet touch acceptance remains open. The broader phone/tablet
navigation and settings problems have their own
[touch UX redesign plan](../plans/2026-12-08-touch-interface-second-pass.md).

We also found that lack of keyboard-focusable controls does not establish that a
widget is display-only: its touch actions may still work. Input support must be
checked for the actual device and modality. A host-wide gesture interceptor or
per-provider coordinate remapping would undermine ordinary provider behavior.

Testing each provider is compatibility validation. Writing a special controller,
gesture map, setup workaround or content parser for each provider is adaptation.
The former helps state honest limits; the latter is the maintenance burden we
have decided to avoid.

## Setup and operation are part of adoption

- **Remote suitability includes the provider app.** A widget can display on a TV
  while its app requires touch for subscription or location setup. Homeboard's
  own remote navigation cannot repair that external workflow.
- **Binding has real platform prerequisites.** The tested Chromecasts lacked the
  normal widget-approval UI and needed a one-time developer grant. That is setup
  friction, not something ordinary APK installation solves. Phones/tablets have
  their own consent/configuration flows; see the [hosting guide](../how-to/android-app-widgets.md).
- **Host limits and provider limits differ.** Homeboard's current four-live-view
  cap produced an Open full screen placeholder for a fifth widget. That is a host
  policy, not an Android platform ceiling or a provider failure. Provider fixed
  sizing also caused a resize refusal that correctly retained the original size.
- **Version and distribution matter.** Mobile and TV APKs can expose different
  capabilities. Our AntennaPod tests used the signed F-Droid artifact, not the
  Play binary; results do not establish equivalence between them.
- **Count actual declarations.** Our first APK inspection doubled counts because
  aapt prints a value and its Raw representation. The corrected census records
  one AntennaPod provider, four Pocket Casts mobile providers and zero in its TV
  build. Original inspection evidence is retained with the error documented.
- **Separate test infrastructure failures.** An aborted tablet touch run exposed
  a coordinator cleanup defect. Its recovery is still required, but it is not
  proof that Android widgets inherently leave contacts down or corrupt settings.

## Full-screen presentation has a semantic limit

Homeboard can offer a common full-screen shell, visible Restore, provider
identity/version and saved-size information. A provider may also supply a richer
layout for a larger size. That does not guarantee a native-quality detailed
experience: a small provider can remain a small icon in a much larger area.

Our requirement that widgets offer more information/detail remains important.
For arbitrary external providers, distinguish available host metadata and the
provider's own app from native Homeboard domain detail. Do not invent episode
data, scrape controls or promise a universal library just to fill the shell.
If the required richer experience needs provider-specific interpretation, the
external widget is a poor fit for that feature requirement.

## Adoption boundary going forward

Keep external widgets optional and candidly described. Consider one when its
existing setup and presentation already satisfy the person's goal on the target
device. Display-focused or simple self-contained widgets are the strongest
starting hypothesis; a collection can also fit, as Fossify demonstrated.

Before calling a particular use supported, walk through setup, real populated
content, intended input, updates, legal sizing, return and interruption recovery.
Record device, app version and limits. This is a bounded compatibility check,
not a commitment to make every provider work.

Maintain one generic host contract. Fix shared host failures there. Leave
provider business logic and configuration with its app; do not accumulate
provider-name branches, fixed screen coordinates or widget-specific bridges.
For a core Homeboard experience requiring consistent selection, configuration
and control, make a separate product decision about a supported integration/API
and its maintenance cost.

**Disposition:** stop the podcast-widget effort. The initial instruction to preserve
apps/data was superseded by Will’s explicit full-retirement request; follow the
[retirement record](../testing/2026-12-07-retire-podcast-apps.md). Preserve evidence and
the generic host fixes. The queued Pocket Casts tablet install was canceled.
Experiment app/configuration cleanup is complete on Cast1, tablet and Pixel;
coordinator staged-APK garbage collection remains separate. Later touch-helper
recovery is tracked in the current touch testing record. This conclusion does
not remove existing hosting or certify it across all widgets and devices.
