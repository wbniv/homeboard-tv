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

## Viewer refinement · 14 December

Will asks for one landing time, above the destination marker, no “Arrived” label, and solid VTR rewind / fast-forward triangles in place of minus / plus, including on the TV transport controls. The pending state keeps its progress cue; the failure state remains explicit and the marker time then shows the last confirmed position. Spoken accessibility descriptions retain backward/forward words and identify the requested and confirmed times. The updated mockup is the reference for this copy change.

Applied the [shared design filter](/home/will/docs/howtos/alan-cooper-design-filter.md): the viewer gets one prominent destination and a familiar direction cue, without repeated text; pending and failed seeks remain distinguishable. Verify forward, backward, confirmed, failed, ends of the bar, long durations and spoken labels on real devices.

### Video name on pause

Chosen recommendation: show the recognizable video filename briefly when playback is paused from the phone, and show it again whenever player controls are open. A remote pause opens the existing controls and title for five seconds, then hides them if the viewer has not interacted; reopening controls keeps them available. Do not add a second title over the controls. A short unobtrusive title chip on the picture accompanies the phone pause indicator, then fades while the paused picture remains. Resume, opening controls, switching videos and leaving the player remove the chip. Use the existing source display name for content files and streamed file URLs; fall back to the existing title when no filename is available. Long names must fit without covering essential controls. The mockup illustrates pause and the workflow below includes both ways in.

Applying the [shared design filter](/home/will/docs/howtos/alan-cooper-design-filter.md): a viewer wants to identify the current video without navigating away; a brief label removes extra work while leaving the paused picture visible. The player’s controls remain an explicit way to find the name again. Test phone and remote pause, resume, controls, changed source, long names, accessibility and network/file sources; actual TV readability remains to be observed.

```mermaid
flowchart LR
  O[Open video] --> N[Brief filename]
  N --> V
  V[Video playing] --> P[Pause]
  P -->|Phone and controls hidden| T[Brief filename and pause indicator]
  P -->|TV remote| C[Controls and filename]
  T --> W[Paused picture]
  W -->|Open controls| C
  C -->|Resume| V
  T -->|Resume| V
```

On first playback of each opened file or stream, show its name for five seconds using the same unobtrusive title as phone pause; when controls are already visible, their existing title supplies the name. Put the jump direction and amount close below the scrub bar, aligned left for backward and right for forward, with the destination time above its marker. Keep the route dashed from the first pending frame and do not display “Jumping”. For fast seeks, animate the TV marker toward the confirmed position, then fold the target ring as on the phone. This is visual feedback after confirmation, not a delay to playback; reduced-motion settings show the confirmed position immediately. The shared design filter favors a visible, familiar progress cue without implying that playback is still waiting.

14 December follow-up: reclaim the unused space above the scrubber by reducing the overlay height, keeping comfortable room above the destination time and preserving the bar and jump amount positions. Speed the confirmed marker movement up to 700 ms with a cubic acceleration toward the target, followed by a 250 ms ring fold; reduced motion remains immediate. The design filter favors an unobtrusive overlay that reveals more of the video and makes a quick seek easy to follow.

Use the same scrubber rendering and seek animation on the phone and TV: colors, markers, dashes, direction, confirmation pull, ring fold, and failure appearance. The phone keeps its touch interaction and surrounding controls; the TV keeps its video overlay and labels. Preserve the origin until a pending seek is confirmed, then animate from it on both screens. Match reduced-motion behavior and allow a new seek to replace an ongoing animation. The shared design filter favors a consistent response to the same action while retaining controls suited to each device. Check pending, repeated seeks, both directions, confirmation, failure, dragging and reduced motion.

The top-right pause indicator uses the same centered VTR pause artwork as the phone controls, in a compact badge; it remains visually balanced regardless of text font metrics. This follows the shared design filter by making the playback state recognizable at a glance without covering the picture.

The 14 December refinement is implemented. Focused player/jump tests passed,
including a phone-streamed filename on pause, five-second dismissal, reopening
controls, remote pause and both directions. Build 0.1.309 installed with
coordinator success on Cast1, Cast2, the Pixel and the tablet. The updated
pause mockup was checked in Chromium; physical legibility and timing remain for
Will to assess. The debug APK and release bundle built successfully.
