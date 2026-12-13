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

**Switching back to Variant A.** Will chose Variant B but may change his mind, so the variant is one flag: `PodcastTimeline.TIMELINE` in `launcher/app/src/main/java/com/gathin/tvhome/PodcastTimeline.java`, `true` by default. Set it to `false` and the TV page draws plain rows (no strip, no rail, no day labels, no gap markers, header "Episodes") in the same two columns; everything else on the page is shared. `PodcastTvUiTest.variantAIsPlainRowsInTheSameColumns` covers the `false` side.

What Variant B needed underneath, as built:

- **Dates, lengths and played marks are stored.** The feed parser keeps each episode's `pubDate` (Atom `published`, else `updated`) and `itunes:duration`; the podcast database goes to version 2 with `published`, `duration` and `played` columns, upgraded in place from version 1. The service marks an episode played when it ends, which is what draws it hollow.
- **The decisions are plain Java** in `PodcastTimeline`, unit tested: grouping by local day, quiet days between groups (a marker from 2 empty days, counting the days with nothing, so 12 and 8 December give "3 days with no new episode"), the strip position, the speed notch and next speed, the 30‑minute stale rule and "Updated N ago".
- **The focused row** shows Play, Resume with its position or Pause, and Add to queue (kept from today's TV rows, which had it as a button); OK on the row still opens the details. Up next opens its own screen on a TV instead of sitting under the episodes.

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

## Follow-up: finding earlier episodes

Asked for after Variant B was chosen: "add search for earlier episodes?" and "and/or browse by date?". These are a second step, built after the page above lands, and not part of the agent's current build.

### What the feed allows

A feed fetch keeps up to 200 episodes per show (`PodcastFeed`, the `episodes.size()<200` check), and the store keeps what was fetched. "Earlier", browse by date and search therefore reach as far back as the feed lists, up to 200 episodes. A show whose feed lists only its latest few cannot be searched further back than that.

### Browse by date

[![Browse by date](2026-12-13-podcast-oscilloscope/podcast-browse.png)](2026-12-13-podcast-oscilloscope/podcast-browse.html)

8. **The strip becomes a date picker.** Focus the strip and press Left or Right to move the highlighted day. The list below jumps to that day. A label on the band says how many episodes it holds. The arrows at the strip's ends scroll the axis by a week.
9. **An Earlier row ends the list:** one press shows the previous week, with a count (for example "Nov 30 – Dec 6 · 4 episodes"). No typing, so it works with the D‑pad alone.

### Search

[![Search across the whole feed](2026-12-13-podcast-oscilloscope/podcast-search.png)](2026-12-13-podcast-oscilloscope/podcast-search.html)

10. **Find episode filters by title and date text** (the TV keyboard, or typed on the phone if the phone editor's podcast page can take it; not yet checked). While a search is active the strip zooms out to the whole feed and only matching episodes keep a bright tick, so you see when a topic ran. Down moves into the list, Up returns to the search, and ✕ clears it.

```mermaid
stateDiagram-v2
  [*] --> Week
  Week: Last 7 days<br/>strip and rail
  Day: One day picked<br/>list jumps to it
  Search: Search active<br/>whole feed, matches lit
  Week --> Day: Left or Right on the strip
  Day --> Week: Back
  Week --> Week: Earlier row, previous week
  Week --> Search: Up from the list, type
  Day --> Search: Up, type
  Search --> Week: Clear
```

Not changed by this step: Variant B's rows, the scope, or the transport row.

As built, and where it decides what the mockups leave open:

- **Week windows and day picking are plain Java** in `PodcastTimeline` (`earlier`, `firstPick`, `movePick`, `axisEnd`, `position`), and so is matching (`terms`, `matches`, `highlights`), all unit tested.
- **The strip takes focus** between the episode rows and the search box. On focus it picks the newest day with an episode; Left and Right move one day; one step past either end scrolls the axis a week (the arrows show which ends can scroll); Down or OK goes to the first row on or before the picked day. The list reaches back as far as the axis has scrolled.
- **The Earlier row** adds the 7 days ending on the newest older episode, so a press never adds an empty week; after it the header reads "Episodes · Nov 30 – Dec 13".
- **Back** clears a search first, then returns a picked day or earlier weeks to the last 7 days.
- **Find episode** matches every word, ignoring case, in the title or the date written out in full ("Friday, December 12, 2026"), across every stored episode (up to 200). It marks the words in the titles; the strip spans the oldest stored episode to today, with non-matches as faint marks; the day picker and the Earlier row are off while it is active. The search box takes the header's place, so "Updated N ago" moved under the status line in the title row.
- **Typing on the phone:** not built. `PhonePodcasts` serves only directory search, feed preview and subscribe; nothing in it reaches an open TV screen, so it would need a new route and a way to the live `PodcastExpanded`.
- `PodcastTimeline.TIMELINE=false` (Variant A) turns all of this off: no strip, no search box, no Earlier row.

## Verification

### Checklist

- [ ] The mono mix is pinned by a unit test (opposite channels cancel, equal channels add)
- [ ] The widget's trace is unchanged: the existing scope tests pass
- [ ] `PodcastUiTest` passes, and a new case covers the two‑column TV layout
- [ ] On Cast1, the Podcasts full screen shows the trace moving while an episode plays, and a flat line when paused
- [ ] On Cast1, six episodes are visible without scrolling, and Up, Down, Left and Right reach every control
- [ ] Earlier, browse by date and search each reach an episode older than 7 days on a feed that has one
- [ ] Opening the screen refreshes a feed older than 30 minutes and leaves a fresh one alone; "Updated" shows the stored time
- [ ] Tests run; baseline failures listed
- [ ] Evidence recorded in this plan (frames from Cast1)
- [ ] Docs and TODO updated; shared state restored; cleanup done

**Not verified:** nothing yet.
