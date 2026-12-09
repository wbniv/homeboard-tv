# Temperature & humidity widget

8 December 2026 · **Initial implementation deployed as 0.1.224; remaining scope and hardware acceptance are tracked below.**

Add a native outdoor-weather widget answering “How hot and humid is it, and how
will that change?” Show temperature and relative humidity together, with
feels-like temperature and forecasts when space permits. Rain remains responsible
for precipitation; Air quality remains responsible for pollution. No indoor
measurement, inferred household comfort score or medical advice.

[Open the complete size gallery](2026-12-08-temperature-humidity/index.html).
The gallery contains **all 32 spans of the reference 8×4 TV grid**, custom spans,
six phone/tablet presentations, first-use/stale/missing-field examples,
configuration and an expanded view. All values are illustrative. The grid is a
reference, not a hardcoded platform limit; actual TV dimensions vary with display
size, dashboard scale and configured rows/columns.

Builds on the [original investigation](../investigations/2026-11-19-temperature-and-comfort-widget.md),
[current touch layout](2026-12-08-touch-interface-second-pass.md),
[full-screen contract](2026-11-17-widget-full-screen.md) and
[shared Cooper filter](/home/will/docs/howtos/alan-cooper-design-filter.md).

## Scope and defaults

- Add **Temperature & humidity** through the normal picker; leave existing dashboards intact.
- Default TV span 3×2, touch Regular. Support multiple independent instances.
- On first configuration, suggest the nearest named locality from the device's
  last known/current location, with explicit location permission. Keep manual city
  search available when permission or reverse geocoding is unavailable. Store the
  resolved coordinates as a fixed place so later device movement does not silently
  move this widget. Never require GPS permission to enter a city.
- Show temperature, humidity and place in every useful card; feels-like is next.
  If the smallest measured bounds cannot hold these at the requested text size,
  prioritize temperature and a visible detail affordance; disclose missing card
  content through accessibility and the richer view, never shrink to illegible type.
- Celsius default follows the existing locale/unit policy once audited; explicit
  °C/°F per widget wins. Store canonical Celsius and convert at presentation.
- Hourly temperature, apparent temperature and humidity for 24 hours; daily
  temperature minimum/maximum for seven days. Optional **daily maximum UV**,
  explicitly dated, is secondary. Do not label a daily maximum “UV now.”
- Defer indoor sensors, smart-home automation, warning thresholds, apparent
  temperature recalculation and mixed-provider weather comparisons.

## Complete size coverage

**Updated 9 December:** these layouts are proposed targets; see the history and humidity size sweep below for rendering and fallback rules.

The preview uses 120×110 CSS-pixel reference cells, **not measured Android dp**.
Implementation chooses content using measured width/height and font scale, not
span names alone. The host owns the touch heading; do not repeat it in the body.

| Height / width | 1 column | 2 columns | 3–4 columns | 5–8 columns |
|---|---|---|---|---|
| 1 row | 1×1: current temperature + humidity; no plot | Two compact forecast sparklines: temperature and humidity | Two separate compact forecast sparklines: temperature and humidity | Two separate compact forecast sparklines: temperature and humidity |
| 2 rows | Past temperature/humidity above forecast temperature/humidity |  Temperature + humidity forecasts in separate stacked plots | Paired temperature and humidity plots, past 6 h + next 18 h | Paired history/forecast plots, with clearly marked now boundary |
| 3 rows | Past temperature/humidity above forecast temperature/humidity | Paired past 6 h / next 18 h plots | Paired past 12 h / next 24 h plots | Paired past 12 h / next 24 h plots and short hourly outlook |
| 4 rows | Past temperature/humidity above forecast temperature/humidity | Paired past 6 h / next 18 h plots | Paired past 12 h / next 24 h plots | Paired past 12 h / next 24 h plots and concise daily outlook |

These are target compositions for the reference gallery, not hardcoded span
checks: measured room, font scale, missing data and actual plot legibility decide
whether each secondary plot fits. Every span except 1×1 retains a temperature
forecast plot whenever usable forecast data exists. Tall layouts use separate past and forecast groups as described below. All
2×1, 3×1 and 4×1 designs include both temperature and humidity forecasts.

This table covers 1×1 through 8×4 inclusive; the gallery renders each separately.
Beyond the reference grid, repeat the measured-content rules. Taller adds rows;
wider adds context and plots. More area never enlarges numbers indefinitely.
Fill Home uses available dashboard bounds and **still opens a richer full-screen
view**. Missing/hidden optional values do not leave reserved empty slots.

| Touch mode | Phone | Tablet |
|---|---|---|
| Small | Values + compact temperature forecast; humidity forecast when measured space fits | Same, with humidity forecast when it fits |
| Regular | Values + separate temperature and humidity forecasts | Paired past 6 h / next 18 h plots if they fit; otherwise forecasts |
| Wide | Same available width as Regular on a one-column phone | Metrics beside two past 12 h / next 24 h plots |
| Expanded portrait | Scrollable, separate 12 h past / 24 h forecast plots and hourly table | Adaptive columns based on available width |
| Expanded landscape | Paired plots and hourly details when they fit | Plots plus hourly/daily detail; bounded reading width |

Touch heights are current host baselines and scale with font size. Accept both
orientations at Small/Regular/Wide, split-screen and 200% text. At 200%, hide
secondary plots before clipping metrics. The mockup large-text switch is a stress
preview, not proof of native large-text behavior. Keep touch paging gestures
owned by the host; dashboard plots are passive, with exploration in expanded view.

## Richer full-screen presentation

Header: place, **Outdoors · model forecast**, visible Restore dashboard. Include
valid time, fetched time, location timezone and source. Never call retrieval time
“model updated” unless an actual issue timestamp is provided.

Main panel: temperature, apparent temperature, humidity, today's low/high.
Past 12 hours and next 24 hours: temperature and apparent-temperature lines on one labeled °C/°F
axis; humidity in its own 0–100% plot. Mark Now and distinguish modeled past from forecast. Distinguish lines by labels/patterns as well
as colors. Do not overlay unlike units on an unexplained axis. Missing samples
leave gaps. Supply an equivalent textual hourly table.

Tap or D-pad-select a time to inspect exact values. Left/Right moves hourly;
Up/Down moves between chart/table sections. This does not change location or
start requests. Seven-day low/high rows add information beyond the card.
Optional daily UV has its own date and availability label.

Actions: compact **Refresh** and **Configure** near source/settings context.
No full-width isolated action bars. Back exits nested configuration first;
Back or Restore from the main detail restores the original Home page, widget
focus, scroll position and saved size. Closing detail does not resize the card.

## Setup, settings and recovery

Native touch: grouped settings sheet with place search, selected-location summary,
units and optional fields. Search dismisses the keyboard; each named result and
its compact Select action occupy one row/card. Retain query on error. TV uses
remote-focusable controls and predictable Back. Paired-phone editing uses the
existing draft/review/Apply contract, conflict detection and operation receipts.

Explicit choices: **Follow dashboard location** or **Fixed place**. Follow updates
as that shared location changes; choosing a fixed place changes only this widget.
Do not assume Rain currently has a globally shared location preference: audit and
introduce an explicit shared location identity before offering Follow. If no such
identity exists at first implementation, start with a prefilled fixed-place draft
from a selected Rain instance and label it as a copy, not a live link.

Save atomically through layout Undo. Cancel restores settings without fetching a
new location. Restore previous location/settings with Undo, but keep weather
cache outside configuration history. Common widget appearance, move, resize,
remove and cross-dashboard movement continue through existing host actions.

```mermaid
flowchart TD
 A[Add widget] --> B{Shared weather place available?}
 B -->|Yes| C[Show cached data then refresh]
 B -->|No| D[Choose place: manual search or optional device location]
 D --> E[Review place and units]
 E -->|Save| C
 E -->|Cancel| F[Keep previous settings or first-use card]
 C --> G[Glance: temperature and humidity]
 G -->|Click or short OK| H[Richer hourly and daily detail]
 H --> I[Configure draft]
 I -->|Cancel| H
 I -->|Save and Undo available| H
 H -->|Back or Restore| G
 C -->|Request fails| J[Keep matching last-good data with age]
 J -->|Retry| C
```

## Provider and data contract

Open-Meteo documents temperature, apparent temperature and relative humidity in
its forecast API. Request current values where available, hourly samples and
seven-day daily min/max; `daily=uv_index_max` is optional. Treat model output as a
forecast, not a station or indoor observation. Validate array alignment, units,
nulls and field availability. [Provider documentation](https://open-meteo.com/en/docs).

The free API is limited to non-commercial use and specified quotas, with CC BY
attribution. Public/commercial distribution must use an appropriate provider
arrangement rather than embedding a private subscription key in the APK. Keep
provider attribution in details and a compact source label on larger cards.
[Provider terms](https://open-meteo.com/en/terms). Reviewed 8 December 2026;
recheck applicable terms before publishing the integration.

Audit evidence: `RainClient` currently requests rain/showers/precipitation
probability/snowfall. `RainWidgetController` owns per-widget preferences/cache.
**There is no existing shared temperature snapshot to simply switch on.** Refactor
only the necessary request/cache layer; preserve Rain behavior and its settings.

Suggested repository contract: provider + coordinates + timezone policy + field
set identify a weather request; immutable snapshot carries valid times, fetched
instant, field-level optionals, units and provenance. Equivalent concurrent requests
coalesce; reference-count visibility so details do not double the fetch rate.
Reuse one combined forecast response where Rain's coverage requirements remain
satisfied, otherwise share common fetching infrastructure without falsely claiming
identical requests. Do not let a late old-location response replace a new place.

```mermaid
flowchart LR
 L[Resolved location identity] --> R[Weather repository: coalescing and bounded cache]
 P[Forecast provider] --> V[Validate units times and nullable fields]
 V --> R
 R --> T[Temperature and humidity presenter]
 R --> W[Rain adapter: existing precipitation contract]
 T --> C[Measured card layout]
 T --> D[Expanded charts and text table]
 S[Per-widget settings and Undo] --> T
```

Proposed refresh policy: 15-minute foreground cadence per request key, manual
refresh throttled to 30 seconds with explicit status, exponential retry capped at
one hour. No perpetual background poll for invisible cards. These are product
choices, not provider guarantees. Keep at most 16 recently used location snapshots.
Label data older than 60 minutes stale. Beyond 24 hours, show a saved-forecast
state and its age rather than a current headline. Valid-time coverage matters:
a freshly fetched response with no current interval is still unavailable now.

Missing humidity is “—” with an explanation in detail, not zero. Negative Celsius
is valid; percentages outside 0–100 are invalid. Do not synthesize UV or feels-like.
Keep all timestamps as instants and format in the selected place's timezone;
cover DST duplicate/missing hours and Thai date conventions. Follow existing
network timeouts, bounded responses and location permission handling.

## Cooper review

- **Profile/goal:** household member glancing from across the room or checking a
  tablet before going out; wants outdoor heat/humidity and the next few hours.
  The dashboard use is established; exact glance-distance thresholds are hypotheses.
- **Ordinary scenario:** add once, reuse a known place, see two principal values;
  activate for trend; return to the same dashboard context.
- **Variation/failure:** fixed second city, denied location, unavailable humidity,
  offline cached data, large text and long Thai place names.
- **Findings:** separate weather widgets should not duplicate setup silently;
  ambiguous “comfort” claims imply measurements we do not have; duplicate host
  titles and detached full-width buttons waste space and weaken associations.
- **Framework:** explicit location scope, one heading, labeled metrics, compact
  grouped actions, progressive detail by measured bounds, stable Restore.
- **Acceptance:** no setup repetition for a genuine shared place; show age and
  missingness honestly; inspect every span and touch mode; prove Cancel/Undo and
  original page/focus restoration. No color-only status or unbounded animation.
- **Disposition:** conditional on minimum-card readability, source contract and
  native input/accessibility evidence. No claim that mockups establish usability.

## Implementation sequence and acceptance

1. Audit Rain location/cache, provider field/time semantics and source terms.
   Add validated temperature/humidity fixtures and repository tests first.
2. Implement per-instance settings, shared fetching, source/status formatting and
   EN/TH resources. Add parser/unit/timezone/partial/out-of-order/cache tests.
3. Add widget kind, normal/phone pickers, measured native card layouts and common
   appearance. Inspect all 32 reference spans and custom extremes with fixture data.
4. Implement richer detail, selected-hour inspection, textual equivalent,
   configuration, paired-phone review and exact Restore/Undo behavior.
5. Container `task check` and relevant browser checks; then `task deploy` to
   Cast1, Pixel and tablet using one new frozen version. Never use raw ADB.
6. Cast1: remote navigation and smallest/largest spans at 1080 output. Tablet/Pixel:
   six touch modes, both orientations, paging, large text and screen-reader labels.
   Live provider check is separate from fixtures. Record APK hash, receipts and
   screenshots under `docs/testing/`; preserve household layout/settings.

Required edge cases: −15°C, 0% and 100% humidity, missing humidity, only one valid
hour, stale/offline/no-cache, failed location search, Unicode long place, °F
conversion/rounding, network retry, location switched during a request, duplicate
instances, remove-last-viewer, process recreation, changed font scale, translucent
wallpaper and reduced motion. Use stable chart axes and never interpolate across
missing forecast intervals. Refresh errors remain scoped to this widget/place.

## Plan deliverables

This turn creates the plan and interactive mockups only. Implementation, provider
integration and device acceptance remain pending. The complete gallery is linked
above; prototype verification records live alongside its HTML.

Preview verification passed in containerized Chromium and WebKit at desktop,
phone and tablet viewports: 32 TV cards and six touch cards present, no document
horizontal overflow or JavaScript errors, full-screen Restore returned focus.
State selectors and large-text stress controls were exercised. This is prototype
verification, not native fit or field-source acceptance.
[Results](2026-12-08-temperature-humidity/verification.json) ·
[Desktop capture](2026-12-08-temperature-humidity/desktop-chromium.png) ·
[Phone capture](2026-12-08-temperature-humidity/phone-chromium.png).

## Temperature sparklines — accepted refinement

**Historical decision:** the history and humidity size sweep below supersedes the forecast-only details in this section.

Every tile size except 1×1 includes a temperature sparkline. Shallow 2×1 and wider
one-row tiles use a compressed 24-hour line with compact 00 / 06 / 12 / 18 ticks;
taller tiles show the labeled temperature range and full 00:00 / 06:00 / 12:00 /
18:00 marks. Temperature and humidity remain readable. The preview and native
size rules must honor this across the complete size gallery.

Temperature cards use a **24-hour forecast sparkline** with **local hour-of-day
marks**, normally **00:00, 06:00, 12:00 and 18:00** in the selected place's timezone.
This change is only to the sparkline markings; the forecast window is unchanged.
These are clock times, not offsets from now. For a forecast starting at 14:00,
the upcoming marks read 18:00, 00:00, 06:00 and 12:00. Place them according to their
actual timestamps within the visible window. Label midnight as the following day
where space allows; expanded detail always supplies dates. Daylight-saving
transitions preserve real time spacing and timezone-aware labels.

Keep temperature and humidity readable first. Draw the sparkline in Regular,
Wide and suitable TV cards; at narrow widths or enlarged text, omit the chart
rather than overlap time labels. A 1×1 glance opens the richer view for the same
trend. Show a labeled temperature range in °C/°F; leave gaps for missing samples
and never extend beyond available forecast coverage. No invented smoothing or
decorative animation.

Acceptance: verify local 00/06/12/18 placement, a window beginning between ticks,
midnight/DST transitions, partial coverage, both units and large text.

## Implementation progress

Native widget and richer hourly/seven-day view, fixed-place city search, units,
UV option, per-instance persistence, phone editor and shared combined weather
requests are implemented in the working tree. Temperature sparklines use local
hour-of-day labels. Parser and independent-instance tests were added.
The first container run compiled and reached lint, then failed from disk
exhaustion; no temperature APK was installed by that attempt. Retry validation passed: 864 Android tests, lint, and the phone browser suite.
Version 0.1.224 installed and passed launch verification on Cast1, Pixel and
tablet. Evidence is under `artifacts/deployments/0.1.224/`. Widget interaction
and all-size physical acceptance remain pending. The richer humidity plot, complete
all-size acceptance and exact restoration/configuration checks remain open.


## Nearest-city default refinement

A newly added Temperature widget starts without copied Rain coordinates. Opening
its settings requests device location through MainActivity's existing permission-
aware location flow, then resolves the nearest named locality with Android
Geocoder off the UI thread. The resulting city and coordinates prefill the draft;
the user can accept it or search for another place. If location permission is
denied, no fix is available, or no locality resolves, manual search remains
available with a clear status. Saved weather coordinates remain fixed and do not
track subsequent device movement.

## Tile layout review — 8 December

The earlier gallery squeezed a full-size chart and duplicate time labels into
small tiles, clipped content, and applied size gates that excluded requested spans.
The revised design gives each shape its own composition: 1×1 is a readable glance;
2×1 and wider shallow tiles place a compact 24-hour line beside the readings;
1×2 and taller narrow tiles stack the readings and line; wider/taller tiles add
feels-like information. All except 1×1 show the sparkline and clock marks 00,
06, 12 and 18 placed on the actual local-time axis. No duplicated tick legend.

Cooper review: the person's goal is a quick temperature and humidity glance and
an immediate sense of the next 24 hours. Keep the place, main values, and trend
together; adapt the composition to available width and height rather than merely
shrinking the same layout. Full-screen detail remains available through the tile.
These are design fixtures; native layout, actual data, larger text and device
acceptance remain to be implemented and verified.

## Native layout and nearby-city progress — 9 December

Version 0.1.228 implements shallow/stacked tile compositions, a 24-hour
sparkline on non-1×1 tiles when forecast data is available, and automatic nearby
locality initialization when device location permission is already granted.
Manual location choice remains available and is not overwritten. If permission,
a location fix or Android Geocoder is unavailable, the card asks for a place;
configuration can request permission and offer a city search.

Container checks and Android lint passed; the same APK was installed and launch
verified on Cast1, Pixel and tablet. Tablet job `J‑d1c27d6f16ee` showed the
previously unlocated widget populated with Krung Thep Maha Nakhon, temperature,
humidity, a forecast sparkline and local clock ticks. [Tablet capture](../testing/2026-12-09-temperature/tablet-regular.png).
The tablet job ended `recording-log-scope-unavailable` because the coordinator
could not verify private app logs; device health was ready and test settings were
restored. The screenshot confirms the existing Regular tablet card only. Physical verification of
1×1, 1×2, 2×1 and all remaining TV/touch spans, manual-city preservation, denied
permission, large text, and full-screen restoration remains open. Cast1 check
`J‑3506c0ded981` completed but its captured dashboard page did not contain the
Temperature widget; it is not evidence of its layout. Frozen APK SHA-256:
`23633a2b246bf6db10dd91d4286085209b96c7b8427af183f343665549bafc2b`.


## Humidity plot implementation — 9 December

The richer view adds a dedicated 24-hour relative-humidity chart with a fixed
0–100% scale and local clock marks. A missing value breaks the line; a single
valid value is a dot; no valid samples show an explicit unavailable message.
The existing hourly table supplies the exact values and screen-reader equivalent.
The forecast window remains the upcoming 24 hours. Back and Restore retain the
existing expanded-view behavior.

```text
Humidity · next 24 hours
100% ─────────────────────────
 50%      ╲────╱╲──────
  0% ─────────────────────────
       12:00   18:00   00:00   06:00
Hourly detail: time · temperature · feels like · humidity
```

```mermaid
flowchart LR
 A[Open temperature tile] --> B[Full-screen forecast]
 B --> C[Humidity trend: 0–100 percent]
 C --> D[Hourly values below chart]
 D --> E[Restore dashboard / Back]
 B --> F[Missing data: unavailable, retain hourly values]
```

Cooper review: a listener glancing at outdoor conditions needs to see how humidity
changes without comparing unlike units on the temperature axis. A dedicated plot
and the existing text rows make that relationship clear on touch, remote and
assistive input. This initial plot is passive; selection/cursor, temperature
comparison and hardware accessibility verification remain open.

### Humidity chart validation

Version 0.1.229 passed container checks and lint and was installed and launch
verified on Cast1, Pixel and tablet. On the tablet, job `J‑e751825aa0b7` opened
the actual Temperature widget: the humidity plot displayed a 0/50/100% scale,
local time marks and hourly values. Restore returned to the same dashboard page
with the Temperature card at its prior size. [Chart screenshot](../testing/2026-12-09-humidity-chart/tablet-expanded.png) ·
[Restored dashboard](../testing/2026-12-09-humidity-chart/tablet-restored.png).
The coordinator marked the recording `recording-log-scope-unavailable`;
the screenshots survived and session settings were restored, but private app logs
were not verified. Missing-sample, large-text, screen-reader and TV remote hardware
acceptance remain pending.

## History and humidity sparkline size sweep — 9 December

**Proposed design, not implemented.** This sweep supersedes the earlier
forecast-only tile rules wherever they conflict. [Open the revised gallery](2026-12-08-temperature-humidity/index.html)
for all 32 TV spans, arbitrary grid spans, six touch sizes, unavailable data and
large-text stress. Real dimensions, localizations and native font metrics remain
to be tested. The request currently includes `past_days=1`; audit actual returned
coverage and current provider semantics rather than treating that parameter as
a promise of 24 valid samples. Past values are **past model estimates**, not
measured sensor history. Provider attribution and valid/retrieved timestamps stay
in the richer view.

- Temperature and humidity have separate labeled plots with a shared time axis,
  never a shared unexplained vertical scale. Temperature follows selected units;
  humidity is percent and uses a stable 0–100% scale. A faint percent scale or
  accessible label states this; do not imply a large change by auto-scaling.
- Compact plots prefer the next 24 h. Where two readable plots and the Now
  boundary fit, use 6 h past / 18 h ahead; spacious cards and details use 12 h
  past / 24 h ahead. These are target windows, clipped to actual coverage.
- A labeled Now divider plus a solid past line, lightly shaded future region and dashed forecast line make
  the boundary legible without color. Forecast-only plots say “Next 24 h”;
  mixed plots say “Past · Now · Forecast”. Time ticks are local clock hours
  00, 06, 12 and 18 only where they fall inside the actual domain; suppress
  overlapping tick labels, not data. Current values need no synthetic joining
  point: leave real gaps and do not interpolate across missing samples.
- Keep current place, temperature and humidity legible first. At large text or
  narrow measured bounds, remove extra labels, then history, then the humidity
  plot; retain the temperature forecast on every tile except 1×1 whenever its
  minimum readable plot fits. Show unavailable values as —; if humidity data
  are absent, omit its plot and say unavailable in detail. If history is absent,
  show forecast only, never a fabricated flat line. If the forecast is absent,
  show valid past labeled as past and do not imply it predicts the future.
- Stale snapshots show their age and actual time window; expired or mismatched
  location data is not presented as current. A plot is passive on dashboard;
  click/short OK opens richer separate plots and exact hourly values. Back or
  Restore returns the original page, focus and size.

```mermaid
flowchart LR
 A[Validated hourly data and place timezone] --> B[Split at current time]
 B --> C[Past model estimates: solid]
 B --> D[Forecast: dashed]
 C --> E[Measured-size layout]
 D --> E
 E --> F[Temperature plot]
 E --> G[Humidity plot when room and data permit]
 F --> H[Open detailed plots and hourly values]
 G --> H
 H --> I[Back or Restore dashboard]
```

**Cooper review:** The primary user glances from a TV or tablet to decide whether
conditions are changing; a secondary user needs exact values in the expanded
view. The earlier design hid humidity trends and mixed a blanket 24-hour window
with tile rules that contradicted the accepted layouts. Separate, directly named
plots answer both questions without configuration; the Now divider prevents past
model estimates being mistaken for forecast. Missing data, stale state, larger
text, Thai labels, touch and D-pad, and restoring dashboard state are required
acceptance cases. This is a design hypothesis, not observed accessibility proof.

**Implementation and acceptance:** Extend the actual request/repository and
chart model only after confirming coverage, limits and provenance. Test each
metric independently for missing/gapped history and forecast, stale data,
location changes, units, DST and clock tick collisions. Measure every supported
span plus phone/tablet sizes at normal and large text; verify no clipping,
contrast and non-color distinction. On hardware inspect narrow and roomy sizes,
forecast-only fallback, both plots, full-screen navigation and exact restoration.
No history or humidity tile plot is claimed implemented by this plan update.

### Tall widgets: past above forecast

For any **measured widget body taller than it is wide**, place a clearly labeled
**Past model estimates** section at the top, above the current temperature and
humidity; place the **Forecast** section at the bottom, below current conditions. Each section has
separate temperature and humidity sparklines, in the same order and with clear
units. Past ends at Now; forecast begins at Now. Do not join the two rows or
imply observations: history is modeled. The proposed windows are up to 12 h
past and 24 h ahead, clipped to actual available coverage; clock marks are local
hour-of-day and each row has its own correct time domain. Taller custom spans
and tall touch bodies follow measured aspect ratio, not the device or grid name.
If one time period or metric is unavailable, label it unavailable without
inventing values; preserve current readings and show available plots. At large
font sizes or truly insufficient height, remove nonessential tick labels before
secondary plots, and keep accessible descriptions and expanded details.

The gallery expresses this ordering for tall reference and custom spans. Review
1×2, 1×3, 2×3, 2×4 and tall custom bounds for legibility, complete data,
missing history/forecast/humidity, local time and restored dashboard state on
real hardware. This remains a design proposal. Applying the
[Cooper filter](/home/will/docs/howtos/alan-cooper-design-filter.md): a returning
viewer scans from past conditions through the current reading to what comes next; visible group labels and
non-color line styling keep the temporal meaning clear, while the current
readings remain prominent.

In the split layout the vertical order is **place → historical sparklines → current temperature and humidity → forecast sparklines**. Keep these sections distinct even when values are missing; 1×1 remains a current-conditions glance.

### Implementation status · 9 December

The native widget now draws temperature and humidity trends from the existing
hourly weather response. A tall measured body puts past model sparklines above
current values and forecast sparklines below; other measured sizes use compact
forecasts or a single timeline with a Now divider. The detail humidity chart
and hourly rows include past and future data. Missing samples are not filled
with synthetic values; humidity uses a fixed 0–100% scale. The 1×1 TV glance
remains current readings only. The focused temperature tests, full Android
unit tests and lint passed, and build 0.1.234 installed on Cast1 and Pixel.
Size-specific on-device rendering and missing-data/large-text acceptance remain
open: the tablet installation was refused while Homeboard was foreground, and
an owned Home action restored the previous foreground during cleanup. See the
[coordinator handoff request](../investigations/2026-12-09-coordinator-leave-app-before-install.md).

**Tablet follow-up:** Frozen 0.1.234 installed and launch verification passed in
J‑4580e6f357bb. A real regular-card frame shows both past/forecast plots;
[tablet screenshot](../diagnostics/temp-history-live-tablet.png). The humidity
line appears low-contrast and needs correction and retesting. Tall-size ordering,
missing-data states and accessibility remain unverified on hardware. The
recording job J‑e62b25b7359c captured the frame but ended
`recording-log-scope-unavailable`; that failure does not negate the visible
frame or establish private-log coverage.

**Contrast follow-up:** Build 0.1.235 uses the palette's text color for both
humidity charts. The Android tests, lint and the dark/light palette contrast
check passed. Tablet frames show the regular card and expanded humidity chart
with a visibly brighter line: [card](../diagnostics/temp-contrast-tablet.png) ·
[expanded](../diagnostics/temp-contrast-expanded.png). Cast1 and tablet installs
and launch checks passed. Pixel's install receipt verifies the APK hash but the
job reported `install-foreground-changed`, so foreground preservation and launch
verification are not claimed. The tablet recording J‑48ef390079f9 produced the
frames, then failed `touch-content-unavailable` on the Restore tap; session
settings were restored, but dashboard restoration was not verified in that run.
Tall-size and broader device/accessibility checks remain open.

**Pixel follow-up:** After the install receipt verified the 0.1.235 APK,
coordinator check J‑4cb55dd0610b completed and its screenshot showed Homeboard.
The job restored the temporary test-session settings. This verifies a later
launch; it does not change the earlier `install-foreground-changed` result.

### Tablet restoration, large text and tall rendering follow-up

On 0.1.235, owned interactive job J‑87ada1ecb73b opened the regular tile's
full view and Restore returned to the same dashboard and tile size; its session
completed and restored settings. The original failed recording's recovered trace
shows both touch edges accepted and its final frame already on the dashboard;
the coordinator then reported `app-content-unavailable` after UP. This matches
the existing [final-edge content guard investigation](/home/will/chromecast-coordinator/docs/plans/2026-11-06-touch-cancellation-recovery.md),
so it does not justify a duplicate request. A 200% font-scale screenshot in
J‑de914f3f98cb showed the regular widget's current values and both forecasts;
the prior 1.0 setting was verified restored. This is a static screenshot, not
screen-reader, touch interaction, or complete accessibility acceptance.

A container-native canvas fixture renders a 240×440 tall widget with past plots,
current values, then forecast plots. [Rendered fixture](../diagnostics/temp-tall-native.png).
It is not a tablet screenshot. The tablet touch layout exposes Small, Regular and
Wide rather than arbitrary tall spans. For combined temporary text scale, interaction and scoped semantics, see
the [coordinator accessibility request](../investigations/2026-12-09-coordinator-accessibility-acceptance-request.md).

**Cast1 device follow-up:** On 0.1.235, owned Remote session J‑fa50bf2f9f82
added a temporary temperature tile with live Bangkok data and previewed sizes in
the TV resize workflow. The [2×3 preview](../diagnostics/temp-cast-resize-tall.png)
shows past temperature and humidity above the current readings and both forecasts
below. The [1×1](../diagnostics/temp-cast-resize-small.png),
[2×1](../diagnostics/temp-cast-resize-2x1.png) and
[4×1](../diagnostics/temp-cast-resize-4x1.png) previews also rendered. On 2×1,
the two forecast traces cross and their association with the degree and percent
labels is visually unclear; review that compact layout. These are resize previews,
not saved-size or full-screen restoration checks. Resize was cancelled, the temporary
tile removed, and the coordinator reported cleanup complete with no unresolved
effects. Other sizes, missing samples, manual-city preservation, denied location,
and interactive screen-reader behavior remain open on hardware.

**Further Cast1 previews:** Owned session J‑a283836154d1 additionally captured
[1×2](../diagnostics/temp-remaining-1x2.png),
[1×3](../diagnostics/temp-remaining-1x3.png), and
[3×1](../diagnostics/temp-remaining-3x1.png). Both narrow tall sizes place past
plots above the readings and forecasts below, but their forecast lines cross and
cannot readily be distinguished. Review these together with 2×1. The 3×1 preview
shows separate temperature and humidity forecast strips. Weather settings were
opened and cancelled without changing the saved city. The temporary tile was
removed and the coordinator reported cleanup complete with no unresolved effects.
These screenshots do not establish saved-size behavior, other spans, denied-location
behavior, manual-city preservation, missing-data display, or screen-reader operation.

**Additional tablet attempt:** J‑bc12cb202ddc opened the existing widget's
arrange screen, but the scripted swipe did not move the list to the temperature
entry, so no additional size was checked. Arrange was cancelled and the job
completed with its temporary device settings restored. The container's targeted
`TemperatureTest` and `TemperatureTallRenderTest` passed, including parser and
trend handling of missing humidity; these do not prove the missing-data UI on a
device. Location and interactive screen-reader cases remain open.

**Manual city and additional TV sizes:** Cast1 Remote session J‑3fd254b57ce3
searched for and selected Seattle on a temporary tile, saved it, returned to the
dashboard and reopened the full view. Seattle and its local forecast remained
selected ([reopened](../diagnostics/temp-city-reopen.png)); this verifies that
interaction, not persistence across an app or device restart. Resize previews
also captured [1×4](../diagnostics/temp-city-1x4.png),
[2×4](../diagnostics/temp-city-2x4.png), and
[3×2](../diagnostics/temp-city-3x2.png). The narrow 1×4 plot shares the compact
trace-identification concern. The test tile was removed and coordinator cleanup
completed with no unresolved effects. Other spans and missing-data, denied-location,
restart persistence and screen-reader device acceptance remain open.

**Missing-state view check:** A container native-canvas test now exercises the
actual temperature view without a location, without a forecast, and with missing
current samples. It verifies the corresponding status and em-dash accessibility
description instead of a fabricated zero, and draws the missing-sample view without
crashing. This is not a visual device acceptance or spoken screen-reader test.
The current drawing code shows dashes for missing readings but does not draw the
unavailable/choose-location status text in the compact card; assess whether that
state is clear enough visually. Denied permission and its recovery still require
a controlled device check. Coordinator 0.1.382 does not expose a scoped temporary
location-permission change during interactive app testing; see the
[permission testing request](../investigations/2026-12-09-coordinator-scoped-permission-testing-request.md).

**More TV spans:** Cast1 session J‑cd0863b93e9b captured resize previews of
[2×2](../diagnostics/temp-more-2x2.png),
[4×2](../diagnostics/temp-more-4x2.png),
[3×3](../diagnostics/temp-more-3x3.png),
[3×4](../diagnostics/temp-more-3x4.png),
[4×3](../diagnostics/temp-more-4x3.png), and
[4×4](../diagnostics/temp-more-4x4.png). These render both measures; 3×4
places past above the readings and forecast below, while 4×3 and 4×4 show past
and forecast side by side. The first three captures retain a transient undo
banner, so 4×2's lower edge is obscured. All are previews rather than saved-size
checks. Resize was cancelled, the temporary tile removed and coordinator cleanup
completed with no unresolved effects. Other widths and touch sizes remain open.
