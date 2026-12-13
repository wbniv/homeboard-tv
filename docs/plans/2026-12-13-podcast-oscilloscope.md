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
3. **Transport in one row:** back 15, pause (largest, focused on opening), forward 30, and the speed as a chip that cycles 1–2× when pressed. Today's full‑width speed bar goes away. A progress bar with time elapsed and remaining is new.
4. **The rarely used buttons move to the title row:** Add podcast, Up next and Podcast options, so they stop taking a full row of the page.
5. **Shows are chips and episodes get the whole right side:** six episodes are visible without scrolling, where today one or two are.
6. **The focused episode shows its action inline** (Play, or Resume with the position). Refresh becomes a small button; Unsubscribe moves into Podcast options (not yet checked: whether that menu can hold it).

Touch layout (phone and tablet) is not touched: it already has its own mini player.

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
- [ ] Tests run; baseline failures listed
- [ ] Evidence recorded in this plan (frames from Cast1)
- [ ] Docs and TODO updated; shared state restored; cleanup done

**Not verified:** nothing yet.
