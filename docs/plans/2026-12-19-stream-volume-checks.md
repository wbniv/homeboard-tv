# Phone streaming volume: what is built, the remaining Cast checks, and the reset on a new video

19 December 2026 · Verification plan and one fix · TODO item **Phone streaming volume** ([TODO.md](../../TODO.md)) ·
design: [Volume from the phone](2026-12-14-multi-screen-broadcast.md#volume-from-the-phone)

**Status:** built vs designed written down (below); the reset on a new video is fixed in code with regression tests;
installed on the Pixel as 0.1.361. The device steps 4–8 have not run: the Pixel has been stuck in coordinator recovery
since 2026‑12‑19 07:52Z (step 4).

## Built vs designed

What the design asks for ([Volume from the phone](2026-12-14-multi-screen-broadcast.md#volume-from-the-phone)) against
what the code on `main` (0.1.351, `719d799`) does. Paths are under `launcher/app/src/main/java/com/gathin/tvhome/`.

| Requirement (Will, 2026‑12‑14) | Built | Where |
|---|---|---|
| Show the actual reported level and mute state | Yes: the row shows what the screen last reported, never a guess; a pending change shows its target until the screen confirms it | `CastScreen.observeVolume`, `reportDeviceVolume`; `StreamActivity` row (`shown`) |
| Slider, accessible down/up | Slider (`SeekBar`, 0–100) with a content description "Volume · *name*"; TalkBack's scroll actions step it by 5 | `StreamActivity` row |
| Mute/Unmute with speaker icons and text | Yes: `ic_stream_volume_on`/`_off` beside "Mute"/"Unmute", named for TalkBack ("Mute Kitchen display") | `StreamActivity` row |
| Per-screen controls; Kitchen must not change Bedroom | Yes: one row per screen, each command goes to that screen's receiver with its own generation | `StreamScreens.volume`, `StreamScreensTest.screenVolumeIsIndependentAndIgnoresStaleReplies` |
| No single group percentage | Yes: there is none | — |
| Hide controls for unsupported or disconnected screens | Yes: the volume part of a row shows only while the screen is ready and reports a volume; an ended, failed or taken screen loses it | `StreamScreens.update`, `statuses`; `StreamActivity` (`show(sound, …)`) |
| Reconcile changes made by another remote | Yes: every status the screen sends replaces the shown value unless our own command is pending | `StreamScreens.volumeObserved` |
| A failure is shown and the real value refreshed | Yes: "Could not change volume. Try again." on the row; the next status shows the real value | `StreamScreens.volumeObserved` (`failed`), `StreamActivity` |
| Unmute restores the previous level | Yes for both kinds of volume: mute changes only the mute flag, so the level is kept | `CastScreen.volume`; `ScreenContractTest.volumeAndMute` |
| Physical volume buttons follow the Cast SDK and never cause a second change | The phone's keys reach only Homeboard's own `MediaSession` (`VolumeProvider`, 5 % a press, each unmuted screen from its own level); no Cast SDK session is open (`CastLink` uses a direct connection), so nothing else reacts to the keys | `StreamService.showVolumeKeys`, `changeVolume`; `StreamServiceTest.theVolumeKeysTurnOnlyScreensThatHaveTheirSoundOn` |
| Do not silently reset volume when playback starts or stops | **No** — see the finding below | — |
| Which volume a Cast row controls | The video's own volume (Cast media `SET_VOLUME`) when the receiver advertises it, the device's otherwise (0.1.320 trial, which Will confirmed on Project Room) | `CastScreen.volume`, `observeVolume` |
| Paired Homeboard screens | The open player's software volume through the authenticated phone API (0.1.319, confirmed by Will on Cast2) | `HomeboardScreen.volume` |

The TODO item still said "per-screen volume for multi-screen broadcasting remains unimplemented"; that is out of date:
every screen row has had its own slider, percentage and Mute since the multi-screen work (0.1.327, seen again on 0.1.351).

## The finding: a new video plays at full volume on a screen that was turned down

On 2026‑12‑19 at 03:00Z (group `G‑7a894de9e698`) the kitchen row was set to 7 % during play 2; on play 3 (a new load, same
screens) it showed 100 %, and the Nest's own volume stayed 76 % throughout (`cast:receiver-status` before and after).

**Cause, read from the code.** A Cast receiver's video volume belongs to the media session, and every LOAD makes a new one
at 1.0 (100 %). Nothing on the phone carries the level to the next load:

1. When every screen has ended, `StreamService.look` finishes the stream, so the next video makes a new `StreamSession`
   that starts each screen with `StreamSession.add`, which knows nothing of the last stream's volume.
2. Inside one stream, `StreamSession.play` (another video for the same screens) did carry the level, but only from
   `status.volumeAvailable`, which `StreamScreens.update` clears as soon as a screen ends. A screen whose video ended
   (the usual case for "play the next one") therefore started the next video at 100 % too.

**Verdict.** This breaks "do not silently reset volume when playback starts or stops": someone who turned the kitchen down
gets full volume on the next video. That needs no product decision, so it is fixed (below).

**Is 100 % "the actual reported level" while the Nest is at 76 %?** Yes, of the thing the slider controls: the receiver
reports the video's own volume as 100 %, and the sound is 76 % of the device's output times that. It is honest but easy to
misread, because the row does not say that it is the video's volume. That is wording on a visible surface, and a real
choice between two volumes, so it is put to Will (below) and not changed here.

### The fix: each screen starts at the sound it was last left at

```mermaid
flowchart TD
    A[Screen starts a video] --> B{"Sound known for this screen?<br/>this stream, else remembered"}
    B -->|No| P[LOAD and play as before]
    B -->|Yes, 100 % and not muted| P
    B -->|Yes, lower or muted| Q[LOAD paused]
    Q --> R[SET_VOLUME level and mute on the new media session]
    R --> S{Status shows it?}
    S -->|Yes| T[PLAY]
    S -->|Not within 10 s| U{Was mute asked?}
    U -->|Yes| V[Stop: Could not mute this screen]
    U -->|No, only a level| W[PLAY at the receiver's own level, logged]
```

```mermaid
sequenceDiagram
    participant Phone as Phone (CastScreen)
    participant Nest as Kitchen Nest (Default Media Receiver)
    Phone->>Nest: LOAD autoplay=false
    Nest-->>Phone: MEDIA_STATUS PAUSED, volume 1.0
    Phone->>Nest: SET_VOLUME level 0.07
    Nest-->>Phone: MEDIA_STATUS PAUSED, volume 0.07
    Phone->>Nest: PLAY
    Nest-->>Phone: MEDIA_STATUS PLAYING, volume 0.07
    Note over Phone: the row appears at 7 %, and the Nest never played a moment at 100 %
```

- **Remembered per screen** (`ScreenSound`, new): the video volume and mute a screen was last heard with, keyed by its
  stream id (`cast:<device id>`, or the Homeboard TV's id), kept in the app's private preferences so it outlives the
  stream and the app process. Only the video's own volume is remembered; a device's volume keeps itself.
- **What is remembered:** a change the screen reports after it started (our command confirmed, or another remote). The
  sound a screen starts with is not written back, so an added screen that joined muted (Will, 2026‑12‑17) does not make
  the next video on it start muted.
- **Where it is used:** every way a screen starts (first screen, the next video, Retry, Add a screen, Change screen, Put
  back) asks first for the sound it had in this stream (kept on the row even after it ended), then the remembered one.
  Add a screen still joins muted, at the remembered level, so Unmute gives the level the user chose and not 100 %.
  Change screen still starts with sound (Will, 2026‑12‑17).
- **Cast:** the video is loaded paused, given its level (and mute) on the new media session, then played: the
  mechanism that already keeps an added screen silent (`CastScreen.quiet`), generalised to a level. A screen without its
  own video volume ignores the level.
- **Homeboard TVs:** the existing after-start restore (`StreamScreens.restoreLevel`) gets the remembered level too; a
  user's own change cancels a restore that has not happened yet. A TV that starts muted gets its level back on our Unmute;
  an unmute on the TV itself stands. A Homeboard TV reports mute as level 0, which is never remembered as its level.
- **A device's own volume is never given back** (a Cast screen without a video volume): it keeps itself, and somebody may
  have turned it down between two videos.
- **Logged:** `HomeboardCast` logs each reported volume change and each command, so device runs have the receiver's own
  numbers in the app log, not only in frames.

**Remembered mute (decided here as the safe default).** A screen the user muted starts the next video muted, with the row
saying Muted and one tap to Unmute. Quieter is the safe side; Will can reverse it.

**Rejected:** controlling the device's own volume instead (it is never reset by a load, and it is the 76 % the Nest
reports). It does not change the sound on Project Room's built-in receiver (Will, 2026‑12‑14, the reason for the 0.1.320
trial), and it changes the Nest's volume for everything else too: alarms, the Assistant, other apps.

No screen looks different, so this fix has no mockup: the row is the same; only the number it starts at changes.

## Question for Will: which volume should a Cast row name?

The row's slider is the video's own volume (needed for Project Room); the Nest's own volume (76 % today) is a second
control that the row neither shows nor changes. Options:

1. **Keep one slider, the video's volume, and say so** — the row's percentage reads e.g. "Video 7 %", and the TalkBack
   label "Video volume · Kitchen display". Smallest change; it does not show the 76 %.
2. **Show the device's volume beside it** — "Video 7 % · Nest 76 %", the second number read-only. Clearer about why 100 %
   can still be quiet, at the cost of a busier row.
3. **Two sliders** (video and device) — full control, but the device slider changes alarms and the Assistant too, and
   does nothing on Project Room.

**Recommendation: 1.** With the reset fixed, the video volume is what the user set; naming it removes the confusion, and
it stays one control per screen as the design asks. Until Will chooses, nothing changes on screen.

## Verification

Device steps use the coordinator only (`task chromecast:*`, [Chromecast how-to](../how-to/chromecast.md)): the Pixel
`phone-pixel-8-pro` and the kitchen Nest; Cast2 is under Will's personal-use hold and is not used. Frames from the Pixel
can hold Will's notifications and stay private (`docs/diagnostics/`, gitignored; evidence under `~/tmp`).

1. Unit and contract tests: `task check` passes, including the new regression tests
   (`CastScreenContractTest.aScreenStartsAtTheVolumeItWasLeftAtAndNeverLouder`, `…aMutedScreenStartsMutedAtItsLevelAndUnmutesToIt`,
   `…aScreenWithoutAVideoVolumeIgnoresTheLevel`; `StreamSessionTest.theNextStreamStartsAScreenAtTheVolumeItWasLeftAt`,
   `…theNextVideoKeepsTheVolumeOfAScreenWhoseVideoEnded`, `…aScreenThatJoinedMutedIsNotRememberedMuted`;
   `StreamScreensTest.aScreenRemembersOnlyChangesAfterItStarted`, `…muteReportedAsLevelZeroKeepsTheLevelForUnmute`,
   `…ourUnmuteGivesTheLevelBackAndAnUnmuteOnTheScreenStands`, `…aDevicesOwnVolumeIsNeverGivenBack`).

    Focused run first (2026‑12‑19, container, `:app:testDebugUnitTest` on the seven stream classes), counts from the JUnit XML:

    ```text
    BUILD SUCCESSFUL in 11m 51s
    StreamServiceTest 15 0 0
    HomeboardScreenContractTest 14 0 0
    StreamActivityTest 13 0 0
    StreamScreensTest 20 0 0
    CastScreenFailureTest 5 0 0
    CastScreenContractTest 39 0 0
    StreamSessionTest 15 0 0
    total 121 failures 0 errors 0 skipped 0
    ```

    The same tests with only the new behaviour switched off (a throwaway worktree at `b542395`: `startSound` returns null,
    `startLevel` is −1, a user's change does not cancel a restore), so the new tests catch the bug:

    ```text
    CastScreenContractTest > aScreenStartsAtTheVolumeItWasLeftAtAndNeverLouder FAILED
    CastScreenContractTest > aMutedScreenStartsMutedAtItsLevelAndUnmutesToIt FAILED
    StreamScreensTest > aUsersChangeCancelsAVolumeNotYetGivenBack FAILED
    StreamSessionTest > aScreenThatJoinedMutedIsNotRememberedMuted FAILED
    StreamSessionTest > theNextVideoKeepsTheVolumeOfAScreenWhoseVideoEnded FAILED
    StreamSessionTest > theNextStreamStartsAScreenAtTheVolumeItWasLeftAt FAILED
    77 tests completed, 6 failed
    ```

    The full suite (the `check:background` that `task deploy` starts, the same Gradle tests and lint as `task check`) is recorded below.
2. Deploy the fix to the Pixel (`HB_FIXTURES=1 HB_ABIS=arm64-v8a task deploy DEVICE=phone-pixel-8-pro`); the installed
   SHA-256 in `apk-installations.json` equals the frozen input.

    ```text
    Deployment 0.1.361 on phone-pixel-8-pro: succeeded; J-7eb580fd7ae2
    "input": "6a4684db3b86117fbcce6a705333c50e15e729946831e96c83f86a3e1d84593b.apk", "status": "verified",
    "installed_sha256": "6a4684db3b86117fbcce6a705333c50e15e729946831e96c83f86a3e1d84593b"
    ```

    PASS. Built from `b542395`, which includes main's Dolby build (`8b28651`). 0.1.360 (`J‑b510c3c94a54`) was installed before
    that merge and not tested; 352 to 359 were skipped because three other worktrees were queued to bump from 351.
3. Before: `task chromecast:cast:receiver-status DEVICE=nest-14cbd06f-a0d2-a5e5-b826-0acf6c04a1e4` records the Nest's
   app, device volume and mute.

    ```text
    {"job": "J-7ca0160bfeb8", "observation": {"applications": [{"app_id": "E8C28D3C", "display_name": "Backdrop"}],
     "volume": {"level": 0.7599999904632568, "muted": false}, "media": []}}
    ```

    PASS.
4. Start a phone-cast group on `StreamFixture_LongH264Aac` with the Nest; play on Kitchen only. A frame shows the Kitchen
   row with slider, percentage and Mute with its speaker icon; the app log has the receiver's reported video volume.

    ```text
    G-ffa51ce194d5: recovery-required
      phone-pixel-8-pro · J-f9bf58f54892 · recovery-required · cleanup-unverified
      nest-14cbd06f-a0d2-a5e5-b826-0acf6c04a1e4 · J-94572cebfff5 · cancelled · owner-cancelled
    step 6 (tap "Use"): 'Device touch helper did not complete', exit_code 137, reason touch-content-unavailable
    timeline: INJECT,2 … ABORT,app-content-unavailable … CANCEL,270134286,0
    ```

    NOT RUN: no video was started. Both finger edges of the tap on **Use** were accepted. The coordinator's touch helper then
    checked the page once more, after the finger was up, found the chooser closing and aborted. Its cancel was rejected, because no
    finger was down, and that marks the phone as needing recovery. The automatic readd (`J‑4c54146ba37a`) failed too. Will approved
    a restart (`J‑dd064b36fe67`). The Nest read back unchanged (`J‑38f37df53eb5`: Backdrop, 76 %, not muted).

    Second try, 2026‑12‑19 08:02Z, with the installed build confirmed as 0.1.361 (sha256 `6a4684db…593b`, exact match):

    ```text
    G-2be9aa17a221 · phone J-d9f37640b01f · recovery-required · cleanup-unverified
    08:06:57Z frame: chooser open, only kitchen ticked
    TRACE,2 / ANCHOR,395880,1797667619547 / ABORT,app-content-changed,395947     (no INJECT line)
    CANCEL_STAGE,connect / CANCEL_STAGE,inject / CANCEL,397418,0
    ```

    NOT RUN: no video was started. This time no touch was injected: the chooser had already closed at the helper's first check, and
    kitchen had not been applied. The app process and activity were the same afterwards, and no command in the job's log closes a
    dialog. What closed it is not established. The rejected cancel put the phone in recovery again. The shared fault is the
    coordinator's: it sends a cancel when its own trace shows no finger down.
5. Set Kitchen to about 30 % with the slider. The frame and the log show the receiver's reported level near 30 %;
   `cast:receiver-status` shows the Nest's own volume unchanged.
6. Mute: the row says Unmute with the muted icon and "Muted"; the log shows muted. Unmute: the level comes back to the
   value of step 5 (unmute restores the previous level).
7. Stop, then play the video again (a new stream on the same screen). The log shows LOAD paused, SET_VOLUME at the step 5
   level, then PLAY, with no PLAYING status at 100 %; the row shows the step 5 level. (Regression for the finding.)
8. Let a screen end or stop it: its row loses the volume controls (hidden when unavailable).
9. After: finish the group inside its duration; `cast:receiver-status` shows the Nest as found in step 3.

### Checklist

- [ ] **Steps recorded.** Every numbered step above has its raw output and a PASS/FAIL.
- [ ] **Tests.** Added or updated, then run where the project runs them (its container, its CI). Record the command and the counts.
- [ ] **Regression guard.** A fixed bug gets a test that fails before the fix and passes after.
- [ ] **Baseline failures.** Name any failure that already existed before the change, so nobody takes it for a new one.
- [ ] **Generated files fresh.** Run the generator's `--check` or rebuild from a clean tree. Any drift is recorded and its cause is either explained or filed.
- [ ] **Real target.** The change ran where it ships (device, browser, deployed host), not only in a simulation. Record the job or run IDs.
- [ ] **Before and after evidence.** Anything visible has saved captures from both sides, with their paths.
- [ ] **Shared state restored.** Anything changed for the test (settings, selections, a device's mode, test data) is put back and confirmed by reading it back.
- [ ] **Docs.** Every document that describes the changed behaviour is updated in the same change: HOWTO, README, CLAUDE.md, script headers.
- [ ] **TODO.** The item is moved to Done, or marked `[verify T<n>]`, and links this plan. Related items it settles are updated.
- [ ] **Commits.** Only your own files are staged (`git diff --cached` checked). List the commits and push.
- [ ] **Cleanup.** Worktrees, branches, scratch files and test builds are removed, or kept with a reason.

**Not verified:**

- **Steps 4–8 on the fixed build.** They need the Pixel out of recovery.
- **Kitchen against Bedroom on real screens.** Covered by `StreamScreensTest.screenVolumeIsIndependentAndIgnoresStaleReplies`;
  needs Cast1 free as a second screen.
- **The phone's physical volume keys.** The coordinator's interactive session can hold only D-pad keys (`HOLD_KEYS`).
- **A change made by another remote, a failed command, TalkBack, large text and Thai** on the device.
- **Homeboard TVs:** the remembered level and mute, only in tests.
