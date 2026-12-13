# Show where a video jump lands

**Status: implemented locally; device acceptance outstanding, 13 December 2026.** Will wants the TV to show the
destination briefly when a video jumps, how far forward or back it moved, and
a scrubber-like bar for quick orientation. This extends the existing
[phone scrubber and TV skip feedback plan](2026-12-13-scrubber-pending-target.md).
The proposed screen is in the [interactive mockup](2026-12-13-tv-jump-orientation/mockup.html).

The phone bubble and backward connector fixes, and the TV's requested/confirmed
jump indicator, are implemented in the working tree. Focused `JumpStateTest`,
`NowPlayingPlayerTest` and `ScrubberViewTest` plus Android lint passed in the
container. Deployment is pending because separate tablet-pairing changes are
in progress in the same checkout; freeze a combined build only when that work
is ready. The live TV appearance, animation direction and hold time still need
device validation. The current TV indicator times out pending seeks after 20
seconds and retains arrival or failure for three seconds.

## The situation

Will is watching on the TV while controlling playback from the Pixel. After a
large jump, the picture changes abruptly and the TV does not show where it landed.
He wants to understand the destination and distance without returning to the
phone. A captured Pixel screen also showed a clipped time bubble and, during a
backward drag, a solid mint section where the animated line should be visible.
The played track and the intended line share the same color there; the current
drag state also explicitly disables dashes. A still screenshot alone cannot
establish animation direction or what happens after release.

## Proposed experience

Show a compact, non-interactive overlay near the bottom of the picture whenever
the viewer requests a seek or skip, forward or backward. It contains:

- A **timeline** from the beginning to the end, with a dot at the last confirmed
  position and a ring at the requested destination. A moving dashed connector
  travels toward the ring; the two endpoints remain distinct. Reduced-motion
  settings retain a static, distinguishable connector.
- **Time and direction:** for example, `20:43 → 12:40` and `-8:03` (or `+8:03` forward). Show the destination in larger type above its timeline marker, clamped inside the overlay at the ends. While pending, it is the requested time; after arrival it is the actual confirmed time. After failure show the last confirmed position, not a successful destination. Use
  `H:MM:SS` when needed. Show only times and direction known at that moment.
- While the seek is **pending**, label the destination as requested; do not
  pretend the player has already arrived. Once the player reports the new
  position, move the dot there, show the confirmed time, and hold the completed
  state for about 3 seconds before fading. This timing is a usability starting
  point, not a measured requirement.
- If a seek fails or times out, show that it could not complete and retain the
  last confirmed position briefly. If duration or seeking is unavailable, show
  an appropriate text-only status rather than a fabricated timeline.

Repeated skips update the requested destination and cumulative distance while
the overlay is visible. Compute distance from the confirmed origin for that
pending sequence; show the actual confirmed destination when playback reports
it. A change of direction updates the signed net distance. Clamp requests to the
known duration and derive labels from the clamped target. Do not block video,
take focus, or interrupt playback. Respect localized text, contrast, large TV
viewing distances, and content descriptions without repeatedly announcing every
animation frame. Decide whether to retain the existing large VTR chevrons or
integrate them into this single overlay during mockup review; avoid two competing
indicators. The proposed mockup integrates them.

The phone keeps its own target ring and time bubble while dragging, with a
visible animated connector in either direction, including over the already
played part of the track. Give the bubble enough room inside the view; do not
crop text at the top. Preserve the pending ring until actual arrival or failure.

```mermaid
stateDiagram-v2
  [*] --> Playing
  Playing --> Pending: seek or skip requested
  Pending --> Pending: another request updates target
  Pending --> Confirmed: player reports arrival
  Pending --> Failed: timeout or seek error
  Confirmed --> Playing: hold then fade
  Failed --> Playing: explain briefly then fade
```

## Alan Cooper design filter

Applied the shared [design filter](/home/will/docs/howtos/alan-cooper-design-filter.md).
**Person and goal:** a viewer watching from across the room wants immediate
orientation after a jump, including a backward scrub requested from the phone;
this follows Will's direct observation rather than an assumed need. **Scenario:**
watching → request a jump → see origin, requested destination and direction →
see confirmation → return to unobstructed video. Repeated requests and failed
seeks are explicit variations. **Work removed:** no need to reopen controls or
calculate the difference mentally. **Language and control:** time, back and
forward describe the viewer's goal; the overlay takes no focus. **Context:** TV
legibility, phone touch, reduced motion, localization and unknown duration are
part of acceptance. **Evidence:** the screenshot proves the bubble clipping and
shows the backward connector blending into the played track; the live direction,
the proposed hold time and legibility from the couch still require Will's review.
Disposition: **conditional** until the mockup and real-device checks are reviewed.

## Implementation and acceptance

1. Update the existing TV feedback implementation (`SkipMark`,
   `VideoPlayerActivity`, `NowPlaying`) to cover both absolute seeks and skips.
   Keep confirmed and requested position separate; avoid double-counting the
   optional skip cue on phone-originated absolute seeks. Extend the existing
   seek state rather than introducing an unrelated player or background service.
2. Correct the phone scrubber's backing track, animation while dragging, and
   bubble bounds. Check forward and backward with the finger down and after it
   lifts, including reduced motion and short tracks.
3. Add meaningful tests for backwards gaps over the played track, bubble bounds,
   timeline geometry, formatted times, clamping, cumulative direction changes,
   pending/arrival/failure, and absence of duplicate overlays. Run focused
   container tests and lint; follow the project deployment workflow.
4. On the Pixel and Cast1, use a real video and exercise a small skip, a large
   forward scrub, a large backward scrub, repeated skips, a direction reversal,
   and a failed or unavailable seek where practical. Verify legibility, target
   versus actual position, dwell/fade, no focus theft, phone bubble bounds and
   the direction of movement. Record coordinator jobs and private evidence.
   Have Will judge the TV from his viewing position. Do not use a static image as
   proof of animation or claim a failed stream is a successful playback test.

**Open decisions:** the initial 3-second confirmed hold and how much of the
picture the bar covers need viewing review. The exact pending-to-confirmed event
must follow the player's real seek reporting; where it cannot be established,
show a truthful requested state and record the limitation.

## Viewer refinement · 13 December

Will asked for signed jump distances (`-mm:ss` / `+mm:ss`) and the new time in larger type above the circle. Applied the [shared design filter](/home/will/docs/howtos/alan-cooper-design-filter.md): preserve immediate orientation at viewing distance, distinguish pending from confirmed and failed seeks, keep the time on screen at either end of the timeline, and retain descriptive spoken direction for accessibility. The updated mockup illustrates the target; real TV legibility, boundary positions and failure behavior need device acceptance.

The signed-distance and enlarged marker-time implementation passed the focused
`SkipMarkTest`, `JumpStateTest` and `NowPlayingPlayerTest` suite. The pending and
failed mockup states were checked in Chromium. Frozen build 0.1.307 contains the
change; coordinator install jobs succeeded on Cast1 and the tablet. The Pixel
install was refused while Homeboard was foreground; the retry after the owned
Home action was also refused because cleanup restored Homeboard. Physical review
of the TV label and the Pixel install remain outstanding.
Container `task check`, `task build` and `task bundle` passed for this iteration;
TV on-screen legibility still needs the viewer's physical review.
