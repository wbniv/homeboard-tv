# The scrubber keeps its target until the TV arrives, and skips show a big VTR mark on the TV

**Status: built, awaiting the device check, 2026‑12‑13.** Unit tests and lint pass; `dev/stream-vtr-e2e.cjs` covers the TV side on Cast1, and the phone screen's animation needs Will's eyes on the Pixel.

## Why

Will, 2026‑12‑13, testing the VTR on the Pixel: "when we change the position (skip, scrub, etc.) right now, the circle appears at the new desired spot but then jumps back to the current spot. i want the new circle to show, STAY until the video is actually at that point, and animate the line between the current position and the desired position. something that no one else does", and "pressing back and forward skip should show >> and << (real VTR format) LARGE OVERLAY over the video".

**Why it jumps back today:** a seek is sent, the TV takes a moment (a 2 GB file read from the phone over Wi‑Fi), and the next status poll still reports the old position, so the dot returns to it until the TV arrives.

## What changes for people

[![The scrubber's six states: playing, dragging, waiting, arrived, repeated skips, failed](2026-12-13-scrubber-pending-target/scrubber-states.png)](2026-12-13-scrubber-pending-target/scrubber-states.html)

**On the phone** (the mockup animates: open it live):

1. **Playing:** one dot, where the TV is.
2. **Dragging:** the finger sets a target ring with a bubble showing its time. Nothing is sent until the finger lifts.
3. **Waiting for the TV:** after release the dot stays at the TV's real position and the ring stays at the target. A dashed line flows from the dot toward the ring and the ring pulses, for as long as the TV takes. The time row reads "12:04 → 31:40" and "Jumping…". No snap back.
4. **Arrived:** the TV reports it is playing at the target (within 1.5 s of it and moving, or paused there): the ring folds into the dot and the line retracts.
5. **Repeated skips add up:** each ▶▶ moves the target on from the previous target, so three taps become one jump with one ring, not three flickers.
6. **The TV did not get there:** after 20 s the ring shakes, turns amber and fades, and the row says "Could not jump". This is a failure guard only; success is the TV saying it arrived.

**On the TV:**

[![Big VTR skip marks over the video](2026-12-13-scrubber-pending-target/skip-overlay.png)](2026-12-13-scrubber-pending-target/skip-overlay.html)

7. **A large skip mark over the picture** whenever the player skips, from the phone or from the TV's own remote: ▶▶ on the right for forward, ◀◀ on the left for back, with the amount below ("30 s"). The two chevrons light in turn like a tape counter. The TV shows it at once and does not wait for arrival.
8. **Taps add up** while they keep coming (30 + 30 + 30 reads "90 s"), and the mark fades a moment after the last one. With reduced motion the chevrons stay lit and do not alternate.

```mermaid
stateDiagram-v2
  [*] --> Playing
  Playing --> Dragging: finger down on the scrubber
  Dragging --> Waiting: finger up, seek sent
  Playing --> Waiting: skip key, target = position + step
  Waiting --> Waiting: another skip, target moves on
  Waiting --> Arrived: TV within 1.5 s and moving, or paused there
  Waiting --> Failed: 20 s with no arrival
  Arrived --> Playing: ring folds into the dot
  Failed --> Playing: ring shakes and fades
```

## How

| Piece | Change |
| --- | --- |
| `StreamService` | Holds the pending `seekTarget`. A seek sets it to the position, a skip sets it to the previous target (or the position) plus the step, clamped to the video. The poller looks every 300 ms while a target is pending (the TV cannot push, so this is a cadence, not a wait) and every second otherwise. Arrival clears the target; 20 s clears it as a failure. |
| `ScrubberView` (new, replaces the `SeekBar`) | Draws the track, the dot at the TV's position, the ring at the target, the flowing dashed line and the fold‑in. Touch sets the target while dragging and sends one seek on release. Exposes range and progress to accessibility services, with actions to step by 10 s. |
| TV player | A `SkipMark` overlay in `VideoPlayerActivity`, shown from `seekBy`, so the phone's skip and the remote's keys both get it. It sums skips within a short window and fades after the last. |

## Verification

### Checklist

- [ ] A unit test drives the arrival rule: pending target, a stale position keeps it, a position within 1.5 s and moving clears it, a paused position at the target clears it, repeated skips move the target on, 20 s clears it as failed
- [ ] The overlay's amount adds up across rapid skips and resets after it fades (unit test on the pure summing logic)
- [ ] On the Pixel and Cast1: the ring stays and the line flows from release until the TV arrives, and never snaps back
- [ ] On Cast1: ▶▶ and ◀◀ appear large over the picture on a phone skip and on a remote key
- [x] `dev/stream-vtr-e2e.cjs` passes on Cast1: a host plays a served test video as a fake phone (connecting by the top‑row code with no Allow), the TV reports position and length, a forward skip shows the big mark on the right and the TV reaches the target, a back skip shows it on the left, and stop returns Home — **PASS on Cast1 0.1.294**: 8 steps (connected at once by the top‑row code with no Allow, the code changed, the TV played the served file, a forward skip put the big ▶▶ on the right with 10 095 more white pixels there and the TV reached its target, a back skip put ◀◀ on the left with 9 562, and stop returned Home). A frame from an earlier run shows the real mark: ▶▶ with "2:34" in its dark pill on the right of the picture.
- [ ] Tests run; baseline failures listed
- [ ] Evidence recorded in this plan (frames from Cast1, a screenshot from the Pixel)
- [ ] Docs and TODO updated; cleanup done

**Not verified:** the phone screen's ring, flowing line and fold‑in on the Pixel (the Pixel install is waiting for the Homeboard app to be closed on it), and ◀◀ and ▶▶ from the TV remote's own keys (the player calls the same code, but the check drives the phone path).
