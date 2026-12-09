# Coordinator request: owned tablet and phone UI actions that acceptance still needs by hand

9 December 2026 · Homeboard TV · request, not implemented

Homeboard's podcast acceptance on the Lenovo tablet got as far as the coordinator's
owned touch session allows, then stopped at six actions only a person can do.
Provide coordinator-owned, reviewed ways to do them for an authorized session on a
phone or tablet, without changing the default launcher or bypassing personal-use
and ownership rules, and restore every effect on cleanup. Priorities follow the
order below; the first two unblock the most.

1. **Tap inside popup windows.** An episode row's ⋮ opens an Android `PopupMenu`;
   its "Add to queue" and "Episode details" items cannot be tapped.
2. **A rejected touch should not end the session.** Today one rejection finishes
   the owned job as `failed`, so the rest of a planned check is lost.
3. **Display rotation** to portrait and back, restored to the original setting.
4. **Force-stop the app, and reboot the device,** inside an owned session, with
   the app relaunched afterwards for the resume check.
5. **An audio-focus interruption:** a coordinator-supplied short audio source that
   takes focus, plays and releases it, so a player's pause-and-recover behaviour
   can be seen.
6. **System media controls:** pull down the notification shade, tap Pause or Play
   on the media notification, and close the shade.

A seventh item is a constraint, not a feature: network-loss checks cannot switch
Wi‑Fi off, because the control link is wireless debugging. A supported
"drop the app's network for N seconds" (for example a per-app network block that
leaves the control link alone, restored on cleanup) would cover it.

## Evidence

On 9 December Homeboard 0.1.236 was driven on the tablet through
`dev/device/touch-podcast-acceptance.json`. Frame-bound scripted taps worked
reliably on the dashboard and the full-screen library: play, pause, seek, add and
delete a widget, Restore. Three owned sessions ended `failed`, all with health
ready, no survivors and settings restored:

| Job | Reason | Last action |
|---|---|---|
| J‑5ef48311f6d6 | `touch-content-unavailable` | Restore tap from the library screen |
| J‑f3980f0d8c5f | `touch-content-changed` | tap on "Add to queue" in a row's popup menu |
| J‑5db21c891eba | `touch-content-changed` | the same popup tap, after a fresh `input-frame` |

The third run rules out a stale frame: the helper rejected the tap with a fresh
frame in hand, so the popup window itself is not touchable. Receipts are under
`artifacts/deployments/0.1.236/tablet-lenovo-tab-p11-pro-19a57145/session-*/` in the
Homeboard workspace.

`task chromecast:support DEVICE=tablet-lenovo-tab-p11-pro-19a57145` (coordinator
0.1.382) shows no workflow for rotation, force-stop, reboot or audio focus.
`phone-input` offers one tap, swipe, Back or Home, and `media-state` is a
read-only sample of whether something is playing. `input-sample` was refused with
`sample-logs-unavailable`. The recorded results are in
[docs/testing/2026-12-07-native-podcasts.md](../testing/2026-12-07-native-podcasts.md).

## Acceptance

For each item, on an awake, unlocked tablet with Homeboard foreground, the
coordinator performs the action in an owned session and records a frame or state
sample before and after; the receipt says what changed and what was restored.
Specifically:

- **Popup tap:** open an episode row's ⋮, tap "Add to queue", and confirm the Up
  next list shows exactly one entry. A popup that disappears before the tap is a
  reported failure, not a pass.
- **Rejected touch:** a bad or stale tap returns an error to the caller and leaves
  the session open for the next frame, up to a limit, then ends it as before.
- **Rotation:** portrait then landscape; the original orientation setting is read
  back after cleanup.
- **Force-stop and reboot:** the receipt shows the process was gone before the
  relaunch, and that ownership, personal-use gating and the default launcher were
  untouched. A reboot waits for the control link to return and reports if it
  does not.
- **Audio focus:** the supplied source takes and releases focus, the receipt
  records both events, and no media volume or default-app setting is changed.
- **Media controls:** the shade opens and closes, the tap lands on the notification
  rather than another app, and a non-Homeboard media notification is not touched.
- **Network drop:** the control link survives, and the app's network is back after
  the stated time even when the session fails.

Do not claim a pass from a keyevent or a tap alone: each needs its after-state
captured. Once these exist, Homeboard will re-run checks 5 to 9 of the podcast
plan and close the remaining hardware items.
