# The real player "closes itself" on Cast1: resume, not a crash

TODO entry: "[T4] Video: close the Cast1 coverage gaps" (TODO.md). Testing record:
[docs/testing/2026-12-10-video-player.md](../testing/2026-12-10-video-player.md), section "Cast1 coverage gaps (2026‑12‑11)".

## Finding

`dev/device/video-player-one.json` opens `real_MFUa0ZCAS50.mp4` (65&nbsp;s) in `VideoPlayerActivity` over HTTP. A run on
2026‑12‑10 lost the player before its 32&nbsp;s capture (`target-left-foreground`). An observe-mode run with logcat
(`dev/device/video-player-one-observe.json`, J‑32438c884fb1) shows:

- no crash: the process (pid 25082) stays alive to the end, and the only `FATAL EXCEPTION` in the log is an older, fixed
  `SubtitleLogProbeActivity` crash from 01:13;
- libvlc plays the file to its end ("Decoder is draining" 65&nbsp;s after the decoder started), and then the player closes,
  which is its designed end-of-media behaviour (`onEnded` with output: forget the place, `finish()`);
- the failed run's 8&nbsp;s and 20&nbsp;s captures match the clip at about 48.6&nbsp;s and 60.9&nbsp;s, so that run
  **started about 33&nbsp;s in**: the player resumed a place saved by an earlier probe run (more than 30&nbsp;s in and under
  95&nbsp;%, `VideoStore.resumePoint`), played the remaining 32&nbsp;s and closed at the end.

```mermaid
sequenceDiagram
  participant Probe as earlier probe / job
  participant Store as VideoStore
  participant Player as VideoPlayerActivity
  participant VLC as libvlc
  Probe->>Player: open clip, leave after about 33 s
  Player->>Store: save 33 s (onStop / every 10 s)
  Note over Probe,VLC: next job: plain ACTION_VIEW, expects playback from 0
  Player->>Store: start(key) returns 33 s
  Player->>VLC: open(uri, 33 s)
  VLC-->>Player: EndReached about 32 s later
  Player->>Store: forget(key)
  Player->>Player: finish(), so Home is in front before the 32 s capture
```

So the player is not broken; the tests were not deterministic. Every scripted check, and `dev/player-probe.py`, inherits
whatever place the previous run left behind.

## Change

1. **`from_start` intent extra** (boolean), the name VLC for Android uses for the same thing: when true the player ignores
   the saved place and plays from the beginning. It applies to the first open and to a second video handed over by
   `onNewIntent`. The saved place is otherwise untouched (it is still saved while playing).
2. **A `HB_PLAYER` log line** at each point where the screen opens, ends, fails or closes (open with its start and demuxer,
   end with time and length and the decision, error, Back, stop and destroy), so the next failed job's logcat says why
   without a guess.
3. **Deterministic harness:** `dev/device/video-player-one.json` and `dev/player-probe.py` pass `from_start`.
4. **Regression tests** (`VideoPlayerActivityTest`): `from_start` ignores a saved place on the first open and
   on a replacing intent; a resumed clip that reaches its end closes and is forgotten.
5. **Found with the new log, same screen:** `mangled_ts_junk_prefix.ts` ended at once with its own demuxer and with forced
   `ts`; forced `ps` then ran the clock to 1.8&nbsp;s decoding nothing, and `producedOutput()` counted the clock
   (`timeMs >= 500`), so the screen closed as "end of media" after about 5&nbsp;s of black instead of saying nothing was
   playable. A moved clock now counts only with the file's own demuxer; a forced demuxer must decode something. The end
   log line carries libvlc's counters. Test: `aForcedDemuxerThatOnlyMovesTheClockIsNotPlayback`. Rejected: dropping the
   clock rule entirely, which would turn any played file whose statistics read zero into "Nothing playable".

Rejected: changing the resume rule (for example, no resume on clips under 2&nbsp;min) or keeping the screen open at the end.
Both change what the person sees and are product calls, not fixes for this finding; the plan
([2026‑12‑10 video player](2026-12-10-video-player.md)) specifies resume past 30&nbsp;s and closing at the end.

No visible surface changes: the extra is for callers and tests, and the log is logcat only.

## Verification

1. `dev/container.sh run ./gradlew :app:testDebugUnitTest --tests com.gathin.tvhome.VideoPlayerActivityTest` passes, and the
   new `from_start` tests fail without the change.
2. On Cast1, the reproduction: seed a place with `dev/device/video-player-one-seed.json` (Back at about 32&nbsp;s), then
   `dev/device/video-player-one-observe.json` without `from_start` shows `HB_PLAYER open … start=…` above 30&nbsp;s and an
   end-of-media `finish` before the 32&nbsp;s capture.
3. After seeding again, `dev/device/video-player-one.json` (with `from_start`) completes: the player is in front at 8, 20 and
   32&nbsp;s, and the 8&nbsp;s capture matches the clip near its start.
