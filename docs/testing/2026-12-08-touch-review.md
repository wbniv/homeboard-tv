# Touch hardware review and revised design target

8 December 2026. Build **0.1.211**, frozen SHA-256
`318d25f1c48cbc9b33ae4549eb58edb323917cbcefa61218426a2e603c867666`.

Will requested remaining touch and podcast-polish hardware acceptance, then
rejected the touch paging controls and requested a complete design pass.
Acceptance was paused at that point. The [second design pass](../plans/2026-12-08-touch-interface-second-pass.md)
supersedes the earlier interaction target; no new APK was built in this review.

## Observations

- Tablet **J‑3810bc1c1fc9** opened Home page 2. The owned Previous tap completed
  and a fresh capture showed page 1, with the boundary button disabled.
- Pixel **J‑087b6bcbe62e** opened in portrait. The screenshot exposes compressed
  TV-card geometry: clipped calendar text, wrapped PM2.5 units/source and a large
  two-row bottom button area. This is design evidence, not a completed phone
  navigation/accessibility test. Finish was requested; terminal status is
  completed, cleanup complete, no unresolved effects. Stay-awake and timeout were
  restored to `0` and `1800000`, with readback.
- Will explicitly rejected Previous/Next for touch and requested swiping, then
  another pass over the whole interface. The new plan addresses navigation,
  card reflow, settings, contextual actions, arrangement, setup, detail and Podcasts.

[Actual Pixel portrait](2026-12-08-touch-review/pixel-baseline.png) ·
[actual tablet landscape](2026-12-08-touch-review/tablet-baseline.png).

## Failed gesture and recovery

The tablet swipe used the fresh coordinator-reported frame
`2560×1600`, rotation `1`, display `0`, content rect `[0,0,2560,1568]`.
Down `(1100,1424)` at 0.2 s, move `(700,1424)` at 0.5 s, up at 0.8 s;
capture at 1.5 s in a two-second score. The coordinator rejected it with
**Device touch helper did not complete**. Evidence reports `result: failed`,
no device anchor and no confirmed observed edges. Do not infer successful swipe,
no input, or an application crash from this result.

Origin **J‑3810bc1c1fc9** ended `recovery-required / cleanup-unverified`.
Automatic recovery **J‑983107eb07c7** also ended recovery-required; explicit owned
readd **J‑a87535310038** failed `transport-unavailable`. Outstanding origin effects
include temporary stay-awake/timeout (`3` / `600000` owed), foreground and touch
release uncertainty. Recovery was reported to the coordinator owner; no direct
transport, raw fence clear or duplicate gesture was used. Device control needs
supported recovery before further acceptance.

Raw coordinator evidence, frames, scores and receipts are retained under
`docs/diagnostics/2026-12-08-hardware-acceptance/`. Coordinator recovery status must
be rechecked before resuming; this dated failure record is not a permanent ban.

## Still unverified

Phone/tablet full navigation, real rotation, 200% text/TalkBack, mixed keyboard/
touch, generic provider gestures and live podcast discovery, paired-browser feed
entry and remembered browsing remain open. No playback/subscription or layout
changes were made by this hardware review. Passing revised browser mockups will
be recorded separately from these Android checks.
