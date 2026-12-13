# Podcasts full screen: a mono oscilloscope, and a refined layout around it

**Status: plan for review, 2026‑12‑13. Nothing is built.** Needs Will's go‑ahead on the layout below before any code.

## Why

Will, 2026‑12‑13: "add mono oscilloscope to podcast full screen", then "you'd better re-use (or refactor existing oscilliscope code, yes). main difference is that it's not in a widget, but you can share the same rendering code", then "i think we might as well work on refining this layout while we're at it".

## What changes for people

[![The proposed Podcasts full screen](2026-12-13-podcast-oscilloscope/podcast-proposed.png)](2026-12-13-podcast-oscilloscope/podcast-proposed.html)

Today's screen, at the same scale, for comparison:

[![The Podcasts full screen today](2026-12-13-podcast-oscilloscope/podcast-today.png)](2026-12-13-podcast-oscilloscope/podcast-today.html)

1. **Scope:** new, mono (left and right mixed into one lane), drawn by the dashboard widget's own renderer. It is flat when paused or between sounds, and about 150 dp tall.
2. **Now playing is one card:** show, episode, scope, progress and transport together, in place of two text lines and four stacked bars.
3. **Transport in one row:** back 15, pause (largest, focused on opening), forward 30, and the speed as a chip. Today it is a plain button that steps 1.0, 1.25, 1.5, 1.75, 2.0× and wraps, with only the words "cycle 1–2×" as a hint. The chip keeps that behaviour (OK steps to the next speed) and adds a visual hint: a "Speed" label and five notches with the current one lit, plus, when focused, a caption of what the next press gives ("OK → 1.25×"). Not a slider or a menu: Left and Right already move focus along the transport row. Today's full‑width speed bar goes away. A progress bar with time elapsed and remaining is new.
4. **The rarely used buttons move to the title row:** Add podcast, Up next and Podcast options, so they stop taking a full row of the page.
5. **Shows are chips and episodes get the whole right side:** six episodes are visible without scrolling, where today one or two are.
6. **The focused episode shows its action inline** (Play, or Resume with the position). The big Refresh episodes and Unsubscribe buttons go: both are already items in Podcast options, which also holds Add by feed address (checked in `PodcastExpanded`).
7. **No Refresh button; the screen refreshes itself.** Feeds are fetched today only when someone presses Refresh, so a show that published overnight is missing until then. The page now refreshes a feed when it opens if the last fetch is older than 30 minutes, and shows "Updated 4 min ago". Manual Refresh stays in Podcast options. This needs a stored fetch time per show (new).

Touch layout (phone and tablet) is not touched: it already has its own mini player.

### Variant B: episodes on a timeline

[![The Podcasts full screen with episodes on a timeline](2026-12-13-podcast-oscilloscope/podcast-timeline.png)](2026-12-13-podcast-oscilloscope/podcast-timeline.html)

Shows publish in bursts (three episodes in one day, then days of nothing), which a plain list hides and a strict time axis crams together. This variant does both:

- **Overview strip (new, number 7 in the mockup):** the last 7 days on a time axis, one tick per episode. Blue is new, hollow is played, teal is playing, white outline is the focused one. It shows at a glance that three episodes landed today and none for four days.
- **Rail with day labels:** the list below keeps readable rows, grouped by day on a vertical rail, with a dashed marker for a gap ("4 days with no new episode"). Dot colours match the ticks.
- Long titles are cut with an ellipsis; the details open on OK as today.

Variant A (the rows above) is the cheaper build and keeps today's focus behaviour. Variant B adds the strip and the grouping, and needs episode dates, which the feed already carries. The rows in both mockups are illustrative: only the two NPR episodes seen on Cast1 are real.

## How

```mermaid
flowchart LR
  P["Podcast player<br/>(ExoPlayer)"] --> A["ScopeAudioProcessor"]
  A --> H["AudioSignalHub<br/>(the PCM frame)"]
  H --> V["ScopeWidgetView<br/>(subscription, foreground,<br/>reduced motion)"]
  V -->|card mode| W["Dashboard widget<br/>card, title, two lanes"]
  V -->|bare mode| S["Podcasts strip<br/>no card, one mono lane"]
  W --> T["ScopeTrace.lane()<br/>min and max columns"]
  S --> T
```

| Piece | Change |
| --- | --- |
| `ScopeTrace` (new) | The min/max column drawing that lived inside `ScopeWidgetView.onDraw`, as one function both screens call. The widget's picture does not change. |
| `AudioSignalHub.envelope` | A new `MONO` channel: the envelope of the mean of both channels, so a stereo source shows one lane. |
| `ScopeWidgetView` | A "bare" mode: no card, no title, no text, one mono lane. It keeps the widget's subscription, foreground and reduced‑motion handling, so none of that is duplicated. |
| `PodcastExpanded` | On a TV, the page becomes two columns: now playing (with the scope) on the left, show chips and episode rows on the right. The strip is switched on and off with the screen. The touch layout keeps its current code path. |

Not changed: the scope widget, the spectrum widget, the capture source choice. The strip draws whichever source is selected.

Risk to watch: `PodcastExpanded` is 114 dense lines and `PodcastUiTest` covers it. The layout change is the larger half of the work; the scope itself is small.

## Verification

### Checklist

- [ ] The mono mix is pinned by a unit test (opposite channels cancel, equal channels add)
- [ ] The widget's trace is unchanged: the existing scope tests pass
- [ ] `PodcastUiTest` passes, and a new case covers the two‑column TV layout
- [ ] On Cast1, the Podcasts full screen shows the trace moving while an episode plays, and a flat line when paused
- [ ] On Cast1, six episodes are visible without scrolling, and Up, Down, Left and Right reach every control
- [ ] Opening the screen refreshes a feed older than 30 minutes and leaves a fresh one alone; "Updated" shows the stored time
- [ ] Tests run; baseline failures listed
- [ ] Evidence recorded in this plan (frames from Cast1)
- [ ] Docs and TODO updated; shared state restored; cleanup done

**Not verified:** nothing yet.
