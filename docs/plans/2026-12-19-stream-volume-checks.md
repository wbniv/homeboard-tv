# Phone streaming volume: what is built, the remaining Cast checks, and the reset on a new video

19 December 2026 · Verification plan and one fix · TODO item **Phone streaming volume** ([TODO.md](../../TODO.md)) ·
design: [Volume from the phone](2026-12-14-multi-screen-broadcast.md#volume-from-the-phone)

**Status:** built vs designed written down (below). Six defects are fixed in code with regression tests: the reset on a new video,
Mute and the sliders out of a keyboard's reach, a sound kept for only one of a paired TV's two routes, a keyboard stuck at the bottom of
the page after Stop, a tick lost when the search for screens starts over, and an open list closed by turning the phone. On 0.1.365 steps 4
to 6 and the first Stop of step 8 passed on screen. Step 7 and the second Stop are left: the short key run on 0.1.382. Its first try, on
0.1.368, ended at row 4. Not merged to main until step 7 has passed.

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

## The second finding: Mute cannot be reached with a keyboard

The page was laid out at the Pixel's size in a test and walked with the arrow keys (`StreamKeysTest`, 2026‑12‑19). By position
alone, with no order set:

- **One screen:** Down goes from the volume slider to "Add a screen", past Mute. Left and Right on a slider turn it, so they do not
  lead to Mute either, unless the slider is at its end.
- **Two screens:** Down reaches both Mutes but passes both sliders.

A screen reader is not affected: it goes by the order of the layout, and its volume actions step the slider by 5. For a keyboard or a
switch it breaks the design's accessible volume control, so it is fixed: `StreamActivity.keyOrder` links each screen's controls with
`nextFocus` ids, in the layout's order, every time the rows change. Down from the transport passes each screen's Remove (with two or
more screens), slider and Mute, then "Add a screen", "Change screen" (with one) and "Choose another video"; Up goes back the same way.

Rejected: overriding `focusSearch` on the page. A `ScrollView` that can scroll moves the focus itself and asks only for the ids, so
the order would be lost on exactly the pages that are too long for the screen.

## The third finding: pairing gives one TV two routes, and the sound was kept for only one

Found while merging [pairing](2026-12-19-prefer-homeboard-pairing.md) (0.1.364) on 2026‑12‑19. A paired TV plays in Homeboard when it
is connected and through Cast when Homeboard is not open there, so the same TV is `homeboard:…` one time and `cast:…` another. The
remembered sound was kept under that id: a TV turned down to 30 % through Cast would have played at full volume in Homeboard, and the
other way round. The merge had no conflict here and no test failed.

`ScreenSound.same` now records that the two ids are one screen, and both read and write one sound. `ScreenFinder.screens` calls it
only while the TV is connected, because only then has the TV at that address proved who it is. If both already had a sound, the
Homeboard TV's stands.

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

### Regression tests for the second and third findings

2026‑12‑19, on the merge with pairing (`a69d852` plus the two fixes, now `36fb67f` and `3173aac`), in the build container:

```text
both fixes switched off: StreamKeysTest, ScreenFinderTest, StreamSessionTest -> 9 FAILED
  StreamKeysTest (6): order for one screen, two screens, Thai, a scrolling page, a removed screen; slider then Mute
    one screen: expected [Volume · kitchen, Mute kitchen, Add a screen, ...] but was [Mute kitchen, Add a screen, ...]
  ScreenFinderTest (2), StreamSessionTest (1): "not its own level"
both fixes on: Stream*, *Screen*, Pairing*, Cast* -> 400 tests, 0 failures, 0 errors, 1 skipped; BUILD SUCCESSFUL
```

PASS. TalkBack itself was not run: the test checks that the layout's order is the same order and that nothing overrides it.

### The build for the device steps: 0.1.365

```text
commit 0072f4d (main 8cb6092 + stream-volume), 2026-12-19T09:20:52Z
task check exit 0 · tests 1445, failures 0, errors 0, skipped 2 · 190 classes · lintDebug in the same run
task build exit 0 · versionCode 365
sha256 e4103ce212769cdad411a9c92dc4eb0925293f3f8fb22482dbe3603cf5bc66f5  artifacts/frozen/0.1.365/homeboard.apk
earlier: background check 20261219T074802Z on b542395 (0.1.361): passed, 8 shards and lint, no failures
```

PASS. Frozen, not installed.

### The key run: steps 4–9 without touch

The Pixel must be left alone for the whole run: a person who opens another app ends the session (`G-3d092b880ff4`, 2026‑12‑19
08:57Z: one key was sent, then another app came to the front, and the job ended as `target-process-unverified`, cleanup verified).
Keys go through `task -d ~/chromecast-coordinator chromecast:input:sequence JOB=… KEYS='…'`; `input-hold` is refused in a phone
session. Every row is one sequence, then one frame that is opened before the next row. If the focus is not where the row says,
stop there. Never tick or use Project Room.

| # | Keys | Expected afterwards | Step |
|---|---|---|---|
| 0 | install 0.1.365, start the group, first frame | the job's installed hash is the frozen APK's; "Choose a screen", nothing chosen | 2 |
| 1 | `DOWN` | focus on **Choose a screen** (the first arrow only shows the focus) | – |
| 2 | `CENTER` | the list is open, nothing ticked; note kitchen's row number *n* and the number of rows *m* | – |
| 3 | `BACK` | the list is closed, still nothing chosen: the harmless rehearsal | – |
| 4 | `CENTER` | the list is open again; read *n* and *m* from this frame, not from row 2 | – |
| 5 | `DOWN` × *n* (one fewer if a row already has the focus) | focus on **kitchen** | – |
| 6 | `CENTER` | only kitchen is ticked, Use is enabled | – |
| 7 | `DOWN` × (*m* − *n* + 1), then `RIGHT` | focus on **Use** (Down lands on Cancel) | – |
| 8 | `CENTER` | list closed, "Ready to stream to kitchen" | – |
| 9 | `DOWN` | focus on **Stream to kitchen** | – |
| 10 | `CENTER`, frames until "Playing" | kitchen's row shows slider, percentage and Mute with its icon | 4 |
| 11 | `DOWN`, one at a time, at most 8 | focus on **Volume · kitchen** | – |
| 12 | `LEFT*14` (from 100 %; otherwise one press per 5 %) | the row says 30 %, the slider keeps the focus | 5 |
| 13 | `DOWN` | focus on **Mute** | – |
| 14 | `CENTER` | "Unmute" with the muted icon, "Playing · Muted" | 6 |
| 15 | `CENTER` | "Mute" again, 30 % | 6 |
| 16 | `UP*2` | focus on **Pause** | – |
| 17 | `LEFT*2` | focus on **Stop** | – |
| 18 | `CENTER` | the stream has stopped, no volume controls, kitchen still chosen; the focus lands on **Choose another video** | 8 |
| 19 | `UP`, one at a time, at most 4 (first written as `DOWN`: wrong) | focus on **Stream to kitchen** | – |
| 20 | `CENTER`, frames until "Playing" | the row says 30 %, never 100 % | 7 |
| 21 | `DOWN`, one at a time, at most 8 | focus on **Volume · kitchen** | – |
| 22 | `UP`, then `LEFT*2` | focus on **Stop** | – |
| 23 | `CENTER` | stopped, no volume controls | 8 |
| 24 | finish the group, read its log, `cast:receiver-status` | paused LOAD, `start volume`, PLAY at 30 %; Backdrop, 76 %, not muted | 5, 7, 9 |

The Nest's own volume is read at row 24 and not during play, because the group owns the Nest until it ends. If kitchen's slider
does not start at 100 %, a level is already remembered; that is expected from the second run on.

**Time: 25 min.** About 23 rows at about 30 s (measured: a sequence 15 s, a frame 7 s, the check in between) is 12 min. The
install takes 2 min 30 s with its queueing (it ran 29 s), the group's start 1 min, the two video starts about 1 min each and the
finish with the Nest's read-back 2 min. That is 20 min, plus 5 min for rows that need a second frame.

### The key run's result: `G-b11d7e1ac36a`, 0.1.365

2026‑12‑19 10:08–10:28Z, keys only. Pixel job `J‑49d16c269b24`, Nest job `J‑bd9e3fe59135`.

```text
install    J-94b3ce972f6b  installed_sha256 e4103ce212769cdad411a9c92dc4eb0925293f3f8fb22482dbe3603cf5bc66f5 (the frozen APK)
rows 0-9   as written; n = 1, m = 3; only kitchen ticked; "Ready to stream to kitchen"
row 10     "Playing", slider, 100%, Mute; the Nest reports PLAYING at 0.5 s at 10:21:12Z (preparing took about 75 s)
row 11-12  one DOWN to the slider; LEFT*14 -> 30%
row 13-15  DOWN -> Mute; "Playing · Muted", Unmute, 30% kept; then "Playing", Mute, 30%
row 16-18  UP*2 -> Pause; LEFT*2 -> Stop; stopped, no volume controls, "Continues from 4:18"; the Nest has no app at 10:25:36Z
row 19     the focus was on "Choose another video", below Stream. DOWN: no change. UP (allowed by the coordinator): no change
row 19     second UP refused: "The owned app is not visibly available: device-locked"
10:27:23Z  recording ended; 10:27:52Z cleanup-unverified, recovery-required; readd J-de608d8b28e1 completed, health ready
Nest       J-e76568c20ea2, 10:28Z: Backdrop, level 0.76, muted false, no media
```

| Step | Verdict |
|---|---|
| 2, install 0.1.365 | PASS |
| 4, the row's controls | PASS on screen; the log part is not verified |
| 5, 30 % | PASS on screen; the log part is not verified. The Nest's own volume read 76 % before and after, not during play |
| 6, Mute and Unmute | PASS on screen; the app's log grew by 156 and 152 bytes, exactly the lengths of the expected mute and unmute lines (indirect: the lines themselves were not saved) |
| 7, the next video starts at 30 % | NOT RUN |
| 8, no controls after Stop | first Stop PASS; second Stop NOT RUN |
| 9, after | Nest PASS; the group did not finish cleanly: FAIL |

**What the screen can show.** The percentage and "Muted" are the receiver's own report once a command is confirmed
(`StreamScreens.volumeObserved`). The order paused LOAD, SET_VOLUME, PLAY is not visible in a frame; `CastScreenContractTest` covers it.

**Why it stopped.** The Pixel's lock screen came up at about 10:27:21Z: the app was told it is not visible (10:27:20.8Z), the
recording goes black, and the coordinator then found the phone locked, refused the key and ended the recording. The connection
dropped only afterwards, between 10:27:38Z and 10:27:50Z, while the recording was copied off, and that left the cleanup
unverified. It was not the duration (838 s of 1500 s) and no two commands overlapped. What locked the phone, and why
wireless debugging came back on another port, is not in the records: the phone's system log of that minute was not saved.

**The log proof was never there.** A recording keeps the last 5000 lines asked for with an app filter, and what is left is only
the end: 18 lines (the last 10 s) in `J‑30b4ab3a1bd2`, 41 lines (2 s) in `J‑fba8a247d36f`, both finished normally, and 2 lines
here. It looks as if the 5000 lines are counted before the filter. That is the coordinator's, and is
being filed there.

**How step 7 is judged** (agreed with the coordinating session, 2026‑12‑19). On a device: the first "Playing" frame says 30 %, and the
recording, checked frame by frame from the press on **Stream to kitchen** onward, never shows 100 %. Stop and the finish follow
soon after the start, so that the last seconds of the log may still hold the paused LOAD, the volume and PLAY. If they do not, that part is
recorded as "not verified on a device, covered by tests" and does not hold the merge.

### The fourth finding: after Stop, Up did not leave "Choose another video"

The second finding's fix linked the controls by id while a stream runs and left the links in place when it ended. While a stream is
stopping, "Choose another video" is the only control that is not disabled: the focus goes there, and its way up is then **Stop**. Once the
stream has ended, Stop is disabled and inside the hidden transport. Android still follows such a link, cannot put the focus there, and the focus
stays. "Stream to kitchen" could not be reached again with a keyboard.

`StreamActivity.keyOrder` now runs on every refresh of the page, in every state: it removes the old links first, and links only
what is shown now, counting every parent. Rejected: removing the links only on Stop, because an error, an ended video or a removed screen
hides controls too. `StreamKeysTest` walks the page down and up before a stream, started, paused, with a screen added, with an
error, with a screen that cannot be muted, with a screen removed, stopped, failed and ended.

Final test file on the old code (`0072f4d`) and on the fix, in the build container:

```text
0072f4d: 13 tests, 3 failures
  afterStopUpLeadsBackToStream                    expected Stream to kitchen but was Choose another video
  afterStopUpLeadsBackToStreamWhenThePageScrolls  expected Stream to kitchen but was Choose another video
  theOrderIsRightAfterAnErrorAndAfterTheVideoEnded  after FAILED, up: Choose another video, four times
2f3df7a: 13 tests, 0 failures
```

PASS. It tells more than the phone did: the same happened after a stream that failed.

### The build for the short run: 0.1.368

```text
commit 2f3df7a (the fix is a926dfe), 2026-12-19T11:07:49Z to 11:26:09Z
$ task check   exit 0 · tests 1450, failures 0, errors 0, skipped 2 · lintDebug in the same run
$ task build   exit 0 · versionCode 368
bddb27371e5a7b868062e254fa4073ed4486451ce1f19eb4907c946ae41e7a77  artifacts/frozen/0.1.368/homeboard.apk
```

PASS for step 1. The two skipped tests (`MkvPreparationFixturesTest`, `StreamVideoHarnessTest`) need separately generated videos. Signed with
the same key as 0.1.365, so it installs over it. Steps 2 to 9 are NOT RUN on this build.

### The first short run: `G-03f264f14bf2`, 0.1.368, stopped at row 4

Pixel `J‑15fac20ec6e0`, Nest `J‑94e53e92bba2`, 2026‑12‑19, 16:33 to 16:40Z. The installed hash was the frozen APK's. Nothing was streamed: rows 1
to 3 passed and rows 5 to 12 were not run. The notification shade lay over the page at the start; one approved BACK closed it. The group's
cleanup is verified, and the Nest read Backdrop, 76 %, not muted, before and after.

The recording and the app's log give the order of what went wrong at row 4. Times are the phone's clock:

| Time | What happened | Seen in |
|---|---|---|
| 16:39:03.0 | `CENTER` ticks kitchen: **row 4 passed** | input record, recording |
| about 16:39:14 | every Cast screen leaves the list for 0.1 s and comes back: kitchen unticked, Project Room moved up to second place, focus gone | recording, 132.42 to 132.61 s |
| 16:39:14.9 | the page is made anew in landscape, and the list is closed | log, recording |
| 16:39:44.6 | the page is made anew in portrait | log |

No key was sent between the first line and the last. The phone follows its rotation sensor, so somebody or something turned it; the records do
not say who. They also do not say why Google's Cast search lost the screens for that moment: the kept part of the log starts after it.

### The fifth finding: a search that starts over took the tick away

**Cause.** The list dropped the row of a screen that was not found at that moment, and its tick with it (`Chooser.update`). When the screen came back it
got a new row, unticked and last. Nobody has to touch the phone for this. Rows that change places can also put another screen under a finger. On the page
itself the same moment turned **Stream** off, and a keyboard's focus jumped from it to "Choose other screens".

**Fix.** A Cast screen that the search loses keeps its row in the open list, with its tick, its place and the focus, and reads "Cast · Not answering" until it
is found again. **Use** takes only what is ticked and there. A TV that changes between its Cast and its Homeboard row is one row throughout. On the page, a
chosen Cast screen that was found once stays usable, so **Stream** stays on; a screen that has really gone then fails on its own row, with **Retry**.
Rejected: waiting some seconds before a lost screen is dropped, because any such time is a guess and a longer gap would lose the tick again.

### The sixth finding: turning the phone closed the open list

**Cause.** Android makes a page anew when the phone is turned, and an open list is not part of what the page keeps.

**Fix.** The stream page now stays as it is when the phone is turned, the window is resized, a keyboard connects or the dark theme switches on (`configChanges` in
both manifests): nothing on it is chosen by these. Rejected: writing the list, its ticks and its focus out and reading them back, which needs
the same again for every other list and sheet on the page.

| On the stream page | Turned before the fix | Now |
|---|---|---|
| open list of screens, its ticks, the focus | lost | kept |
| open sheet **Go to a time** and the typed digits | lost | kept; on its side the phone is less tall than the sheet, which scrolls |
| open list of videos in a folder, and other questions | lost | kept (same page, not tested one by one) |
| chosen screens, chosen video | kept | kept |
| **Start over**, chosen before Play | lost | kept, also when Android does make the page anew (new language or text size) |
| a running stream | kept: the service has it | kept, and the focus stays on its control |

Tests, all in `StreamKeysTest`: `aTickItsPlaceAndTheFocusOutlastASearchThatStartsOver`, `useTakesOnlyTickedScreensThatAreThere`,
`theChosenScreenAndTheFocusOutlastASearchThatStartsOver`, `turningThePhoneKeepsTheOpenListItsTicksAndTheFocus`,
`turningThePhoneKeepsARunningStreamAndTheFocus`, `turningThePhoneKeepsTheTypedTimeAndGoCanBeReached`, `aPageMadeAnewKeepsTheScreensTheVideoAndStartOver`.
`StreamFixtureActivityTest.theFixtureTurnsLikeTheStreamPage` holds the fixture page that the device run opens to the same. An older test in
`StreamApprovalLinkTest` expected a turn to make the page anew; it now expects the same page after a turn, and uses a new text size to make it anew.

```text
$ gradlew :app:testDebugUnitTest --tests 'Stream*' --tests ScreenFinderTest
the new tests on the code of 0.1.368, 4 failures:
  aTickItsPlaceAndTheFocusOutlastASearchThatStartsOver          only Bedroom TV was left in the list
  useTakesOnlyTickedScreensThatAreThere                         kitchen came back last
  theChosenScreenAndTheFocusOutlastASearchThatStartsOver        expected Stream to kitchen but was Choose other screens
  aPageMadeAnewKeepsTheScreensTheVideoAndStartOver              Continue from 4:18 is not shown
the code fixed, the manifests not yet, 3 failures:
  turningThePhoneKeepsTheOpenListItsTicksAndTheFocus            the list stays open
  turningThePhoneKeepsARunningStreamAndTheFocus                 the same page
  turningThePhoneKeepsTheTypedTimeAndGoCanBeReached             the sheet stays open
both fixed: 161 tests, 0 failures, 1 skipped
```

PASS.

### The build for the next short run: 0.1.382

```text
commit 031dff2 (the fixes are b0ee99f), 2026-12-19T17:19:03Z to 17:28:56Z
$ task check   exit 0 · tests 1458, failures 0, errors 0, skipped 2 · lintDebug in the same run
$ task build   exit 0 · versionCode 382
e8ab92f752eac220295c782c350fd05f2f2fa053c6bc555c63dea0d6de7ea990  artifacts/frozen/0.1.382/homeboard.apk
```

PASS for step 1. Skipped tests and signing key as for 0.1.368. In the APK's own manifest both `StreamActivity` and `StreamFixtureActivity` have the new
`configChanges`. Steps 2 to 9 are NOT RUN on this build.

### The short key run: what is left

For 0.1.382, the build with all six fixes. The rules of the key run stand (keys only, a frame opened before the next keys, a new file name for
every frame, never Project Room, no keep-awake session). Arrow keys that only move the focus may correct a row, at most four,
with a frame each; never Left or Right on a slider. Kitchen's 30 % is remembered on the phone from the run above.

| # | Keys | Expected afterwards | Step |
|---|---|---|---|
| 0 | install, start the group, first frame | the installed hash is the frozen APK's; nothing chosen | 2 |
| 1 | `DOWN` | focus on **Choose a screen** | – |
| 2 | `CENTER` | the list is open, nothing ticked; read kitchen's row *n* and the number of rows *m* | – |
| 3 | `DOWN` × *n* | focus on **kitchen** | – |
| 4 | `CENTER` | only kitchen is ticked | – |
| 5 | `DOWN` × (*m* − *n* + 1), then `RIGHT` | focus on **Use** | – |
| 6 | `CENTER` | "Ready to stream to kitchen" | – |
| 7 | `DOWN` until there, at most 4 | focus on **Stream to kitchen** (**Start over** may come first) | – |
| 8 | `CENTER`, frames until "Playing" | the first "Playing" frame says 30 %, never 100 %; the focus is on **Stop** | 7 |
| 9 | `CENTER`, at once after that frame | stopped, no volume controls | 8 |
| 10 | `UP` until there, at most 4 | focus on **Stream to kitchen** | fourth finding |
| 11 | finish the group at once, `cast:receiver-status` | finished, cleanup verified; Backdrop, 76 %, not muted | 9 |
| 12 | off the phone: the recording from row 8 on, frame by frame; the log's last lines | the percentage is never 100 %; paused LOAD, `start volume`, PLAY if the log reaches that far | 7 |

**When a frame is not what the row expects,** send nothing, take a second frame, and find the page's state in this table. Go on from that row as long as our
page is in front, the phone is unlocked and nobody is using it: the two frames differ only in what the stream itself changes. A disturbance
then costs a row and not the window. Landscape changes nothing: the states, the rows and the order of the focus are the same, and an arrow scrolls
to a focus that is out of view.

| The frame shows | Go on from |
|---|---|
| page, "Choose the screen to play on", no list | row 1 |
| list open, nothing ticked | row 3, with *n* and *m* read again |
| list open, a row reads "Not answering" | the same state, once a new frame shows kitchen as available |
| list open, only kitchen ticked | row 5, with *n* and *m* read again |
| list open, any other screen ticked | `DOWN` to the buttons, `CENTER` on **Cancel**, never on the ticked row; then row 1 |
| "Ready to stream to kitchen" | row 7 |
| "Ready to stream to" anything else | stop: finish the group and report |
| "Preparing video", "Starting" | row 8: frames only |
| "Playing" | row 9. If it is not the first such frame, the recording gives step 7's answer |
| "Stopping" | row 9: frames only |
| stopped, after "Playing" | row 10 |
| an error on kitchen's row | stop: finish the group and report |
| the notification shade, the same in both frames | one `BACK`, once in the run; then this table again |
| the lock screen, another app, somebody using the phone | stop: finish the group and report |

**Time: 20 min** with the Pixel and the Nest; the group may last 25 min and is finished as soon as row 10 is done. Measured on 0.1.365 and
0.1.368: install 1 min 20 s, the group's start 1 min, a row 35 s, preparing the video 75 s, the end with the Nest's read-back 1 min. An undisturbed run is
about 12 min; the rest is for disturbed rows. Row 8 starts only with 5 min of the group left: that is what rows 8 to 11 need.

**The phone's orientation cannot be held for the run.** The coordinator's `auto-rotate` setting is a job of its own: `TEMPORARY=true` sets it, reads it
back and restores it inside that job, and a phone-cast group has no field for it. Only a lasting change with a second job to undo it would cover the run, and an
interrupted run would then leave the phone changed. With the sixth fix a turn no longer costs anything.

### Checklist

- [ ] **Steps recorded.** Every numbered step above has its raw output and a PASS/FAIL.
- [x] **Tests.** Added or updated, then run where the project runs them (its container, its CI). Record the command and the counts. `task check` on `031dff2`: 1458 tests, 0 failures, 2 skipped.
- [x] **Regression guard.** A fixed bug gets a test that fails before the fix and passes after. All six, recorded above.
- [x] **Baseline failures.** Name any failure that already existed before the change, so nobody takes it for a new one. None.
- [ ] **Generated files fresh.** Run the generator's `--check` or rebuild from a clean tree. Any drift is recorded and its cause is either explained or filed.
- [ ] **Real target.** The change ran where it ships (device, browser, deployed host), not only in a simulation. Record the job or run IDs.
- [ ] **Before and after evidence.** Anything visible has saved captures from both sides, with their paths.
- [ ] **Shared state restored.** Anything changed for the test (settings, selections, a device's mode, test data) is put back and confirmed by reading it back.
- [ ] **Docs.** Every document that describes the changed behaviour is updated in the same change: HOWTO, README, CLAUDE.md, script headers.
- [ ] **TODO.** The item is moved to Done, or marked `[verify T<n>]`, and links this plan. Related items it settles are updated.
- [ ] **Commits.** Only your own files are staged (`git diff --cached` checked). List the commits and push.
- [ ] **Cleanup.** Worktrees, branches, scratch files and test builds are removed, or kept with a reason.

**Not verified:**

- **Step 7 and the second Stop on a device**, and the log part of steps 4 to 6 (see the key run's result).
- **Kitchen against Bedroom on real screens.** Covered by `StreamScreensTest.screenVolumeIsIndependentAndIgnoresStaleReplies`;
  needs Cast1 free as a second screen.
- **The phone's physical volume keys.** The coordinator's interactive session can hold only D-pad keys (`HOLD_KEYS`).
- **A change made by another remote, a failed command, TalkBack, large text and Thai** on the device.
- **Homeboard TVs:** the remembered level and mute, only in tests.
