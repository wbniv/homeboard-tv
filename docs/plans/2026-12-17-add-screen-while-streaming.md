# Add a screen to a video that is already playing

**Status: stages 1 to 3 built and merged to `main`, 2026‑12‑18 (build 0.1.344); not yet tried on real screens** (stage 4). **Continue where it stopped** is built too and not yet tried on a phone. **Go to a time** is built too (Will chose it on 2026‑12‑18), and not yet tried on a phone; bookmarks are not built. It builds on the [multi-screen broadcast plan](2026-12-14-multi-screen-broadcast.md) and replaces its separate "Play on multiple screens" page.

## Why

Will, 2026‑12‑17, while streaming: "i'd like to be able to add the ability to stream that video to additional devices and add them once i've started stream", then "there's an option to change screens already; but i want to add a screen (and later be able to remove it, ofc)".

Today the phone has two separate ways to stream, and which one you start with decides what you can do later:

| | Normal streaming (one screen) | "Play on multiple screens" |
| --- | --- | --- |
| Add a screen while it plays | No. The button is hidden, and the service refuses a group while a stream runs | Yes |
| Remove one screen | No, only Stop | Yes |
| Change screen | Yes, but it stops the video first | No |

So adding a screen already works, but only for a stream that began on the other page. The two ways differ in many smaller things too, listed under [One set of features](#one-set-of-features).

## What you will see

[![One screen playing, the Add a screen sheet, and two screens playing](2026-12-17-add-screen-while-streaming/add-screen.png)](2026-12-17-add-screen-while-streaming/add-screen.html)

1. **Add a screen** sits beside **Change screen** on the page you already use.
2. The sheet lists the screens that can join. You can tick more than one. A TV running Homeboard that isn't listed joins by scanning the QR code on its top row.
3. The new screen starts where the video is now, **muted**, so it never echoes the one you are watching. **Unmute** is on its row, and each screen has its own volume. The first screen plays on without a pause.
4. **Remove** stops that screen only.

Play, pause, skip and the scrubber act on every screen. **Stop** ends them all.

[![A screen joining, two screens that cannot join, and a removed screen](2026-12-17-add-screen-while-streaming/screen-states.png)](2026-12-17-add-screen-while-streaming/screen-states.html)

5. While a screen starts, its row says so. Nothing else changes.
6. A screen that can't join gives the reason and offers **Replace** or **Retry**. The others keep playing.
7. After a removal, **Put it back** stays for 10 seconds. With one screen left, the page is as it was in picture 1, and there is no **Remove**: **Stop** does that job.

[![The time under the scrubber, the keypad, and a time past the end](2026-12-17-add-screen-while-streaming/jump-to-time.png)](2026-12-17-add-screen-while-streaming/jump-to-time.html)

8. Tapping the time under the scrubber opens **Go to a time**.
9. Digits fill in from the right, as on a microwave: 3, 1, 0, 7 is 31:07. **Go** moves every screen there, like the scrubber.
10. A time past the end says how long the video is, and **Go** stays off.

**Change screen** stays, has an icon like the other buttons, and gets better: the new screen starts at the current position, and the old one stops once the new one is playing. The new screen has its sound on, because it takes over from the old one. The button shows only while one screen is playing.

## Approach

**Refactor first: every stream becomes a list of screens, and one screen is a list of one.** Two streaming systems become one, then Add and Remove are built on it once. Adding a screen then never hands the running video over from one system to another, so the first screen has nothing to notice.

I rejected converting a single stream into a group at the moment you add. It looks smaller, but it needs a takeover for Homeboard TVs and another for Cast, at the one moment when a mistake interrupts what you are watching. It also keeps two systems, and volume already had to be fixed in each of them separately.

### The refactoring

Will, 2026‑12‑17: "sounds like some refactoring is called for?" Yes. Almost everything exists twice:

| Job | Single screen | Multiple screens | After |
| --- | --- | --- | --- |
| The phone page | `StreamActivity` | `BroadcastActivity` | `StreamActivity` |
| Finding screens | `CastDestinations` | A second search in `BroadcastActivity`, and `BroadcastApprovals` | `ScreenFinder`, which uses `ScreenApprovals` |
| Play, pause, jump, stop | Inside `StreamService` | `StreamBroadcast`, `StreamBroadcastRuntime` | `StreamScreens` (the list) inside `StreamSession` |
| Talking to a Homeboard TV | Inside `StreamService` | `HomeboardBroadcastReceiver` | `HomeboardScreen` |
| Talking to a Cast screen | Inside `StreamService`, by Google's managed session | `CastBroadcastReceiver`, by a direct connection | `CastScreen` |
| The file and MKV preparation | Inside `StreamService` | The file only | `StreamSource` |
| Notification and lock screen controls | One set | Another set | One set |

It shows in the code: `StreamService` asks which system is running in 14 places, `StreamActivity` reaches into 28 of its members, and `StreamBroadcastServers` is used only by tests.

Afterwards `StreamService` only keeps the stream alive with the phone locked. The page, the notification and the lock screen all read one description of the stream (`StreamState`), so they can't disagree.

```mermaid
flowchart TD
  P["StreamActivity<br/>the one phone page"] -->|"add, remove, pause, jump"| S["StreamSession<br/>one video, its list of screens"]
  N["Notification and<br/>lock screen"] -->|"pause, jump, stop"| S
  S -->|"StreamState"| P
  S -->|"StreamState"| N
  K["StreamService<br/>keeps it alive"] --> S
  F["ScreenFinder"] -->|"what can be added"| P
  S --> H["HomeboardScreen<br/>one per TV"]
  S --> C["CastScreen<br/>one per Cast screen"]
  H --> O["StreamSource<br/>the file, or the prepared MKV"]
  C --> O
```


### One set of features

Will, 2026‑12‑17: "sounds like some refactoring and feature normalization and harmonization is called for?" Merging the code is half of it. The other half is that a feature works the same **however many screens are playing** and **whichever kind of screen it is**.

| Feature | One Homeboard TV | One Cast screen | Multiple screens | After, everywhere |
| --- | --- | --- | --- | --- |
| Picking a video | Folder, file or Share | Folder, file or Share | File only, or the one already chosen | Folder, file or Share |
| Choosing another video while streaming | Yes | Yes | No | Yes, on every screen |
| MKV | Plays | Prepared first | Sent to Cast as it is | Plays, or is prepared first |
| A file the screen can't play | Tries it | Says so before starting | Fails on the screen | Says so before starting when the phone can tell, otherwise on that screen's row |
| Screen is already playing something else | Replaced without asking | Replaced without asking | Asks first | Asks first |
| Missed replies | Waits about 2 minutes | Ends the stream | Stops that screen | Row says it isn't answering, waits 2 minutes, then offers **Retry** |
| Quick taps on skip | Add up | Add up | Ignored while a jump is under way | Add up |
| Watching a jump arrive | Checked every 0.3 s | Checked every 0.3 s | Every 1 to 2 s | Every 0.3 s |
| Video ends, or nobody is watching | Stops by itself | Stops by itself | Runs until you press Stop | Stops by itself |
| Back, forward and Stop on the phone's media card | Yes | Yes | Not offered | Yes |
| Volume and mute | Yes | Yes | Yes, per screen | Yes, per screen |
| Size and amount sent | Shown | Shown | Not shown | Shown |

**The rule behind it:** a screen says what it can do, and the page follows that. Nothing asks "is this a Cast screen?" or "is this a group?". These differences stay, because they are real:

- Homeboard TVs play more file types, and draw the skip mark over the picture.
- Homeboard TVs need this phone's approval. Cast screens don't.

**One visible change to normal streaming:** the phone asks before it replaces something else that is playing. Someone may be watching it. It never asks about your own stream, so choosing another video stays one tap.

**One set of words.** Today the page says device, screen, destination, group and broadcast for the same things. It will say **screen**, and **streaming**, and nothing else, in English and the same way in Thai. The page title becomes "Stream to a screen". Each state has one wording: Starting, Preparing, Playing, Paused, Not answering, Couldn't play, Ended.

### Joining at the right place

Today an added screen loads from the start and then jumps, so it shows the opening of the video and lands late by however long it took to load. Instead, the load itself carries the position:

- **Homeboard TV:** `/api/video-play-conditional` takes a new `positionMs`, and the player opens there.
- **Cast:** the `LOAD` message carries `currentTime`, which the protocol already has.

```mermaid
sequenceDiagram
  participant P as Phone
  participant A as Project Room (playing)
  participant B as Bedroom TV (new)
  P->>A: where are you?
  A-->>P: 12:09
  P->>B: load muted, starting a little ahead (12:12)
  Note over A: plays on, gets no command
  B-->>P: playing at 12:12, muted
  P->>P: compare with Project Room
  alt more than 2 s apart
    P->>B: one jump, to this screen only
  end
```

If the video is paused, the new screen opens paused at the same place. The screens are close together but **not in step**, so two with sound on in the same room echo. That is why an added screen joins muted. The aim is within 2 s, and stage 4 measures what we really get.

### Joining muted

Will, 2026‑12‑17, about the echo: "when adding new screens, they should come up muted. this does not apply to change screens".

| How a screen starts | Sound |
| --- | --- |
| **Add a screen**, or scanning a TV's code to add it | Muted |
| **Retry** or **Replace** on a screen you added | Muted |
| **Put it back** | As it was when you removed it |
| **Change screen** | On |
| Starting a video, on one screen or several | On, as today |

Muted means silent from the first moment, not a burst of sound and then silence:

- **Homeboard TV:** `/api/video-play-conditional` also takes `muted`, and the player opens silent. This is the player's own volume, so the TV's volume is untouched and the next video has its sound.
- **Cast:** the video loads paused, its sound is muted, and only then does it play. This mutes the video, not the device.
- **A Cast screen that can't mute a video by itself** has the whole device muted before loading instead. Its earlier setting is put back when you unmute, remove the screen or stop, so a Nest is never left silent.

If a screen can't confirm that it is muted, it doesn't start. Its row says so and offers **Retry** and **Play with sound**.

**Unmute** returns to the screen's own volume, and moving its volume slider unmutes it too.

### A screen's life

```mermaid
stateDiagram-v2
  [*] --> Preparing: MKV for a Cast screen
  [*] --> Starting
  Preparing --> Starting
  Starting --> Playing
  Playing --> Paused
  Paused --> Playing
  Starting --> CannotPlay: refused, busy or timed out
  Playing --> NotAnswering: missed replies
  NotAnswering --> Playing: answers again
  NotAnswering --> CannotPlay: gone too long
  CannotPlay --> Starting: Retry or Replace
  Playing --> [*]: Remove or Stop
  CannotPlay --> [*]: Remove
```

### Which screens can be added

- **Cast screens** are found on the network by themselves.
- **Homeboard TVs** need this phone's approval, which lapses after 15 minutes unused, so an earlier one is often gone. Scanning the code on the TV's top row gives a new one. If you scan while a video is playing, the phone asks **Add Bedroom TV to this video?** Today that scan silently points the page at the other TV instead.
- **TVs approved before** stay listed after the app is closed or Android ends it: the phone remembers each TV's id, name and address, never its approval, so they come back as "Approval expired" until scanned again. At most eight are kept; a new one replaces the one approved longest ago, and a different TV answering at a remembered TV's address replaces it ([remembered TVs](2026-12-18-stream-screens-remembered.md)).
- **A TV that is both** appears once, matched by its network address. It is added as a Homeboard TV if approved, otherwise by Cast. Either way the row has the Homeboard TV's name; a Cast name that differs follows in the row's second line: "Cast · Available · Project Room". A Cast screen with no Homeboard TV at its address keeps its Cast name.
- **A screen that cannot decode the video** says so instead of being offered: a Cast screen whose model Google lists without the video's codec, such as the kitchen Nest Hub Max with an H.265 video, reads "Can't play H.265 video" and cannot be ticked. A screen nobody is sure about, every Homeboard TV among them, is offered as before ([screens that cannot play](2026-12-18-screens-that-cannot-play.md)).
- Cast2 refused connections on the usual Cast port (8009) on 2026‑12‑17, so it may only be addable by scanning. Stage 4 checks this.

### Asked for while this was being built

Will, 2026‑12‑17. The first two were typed into another session and passed on:

- "update plan: add option to jump to specific time": **Go to a time**, above.
- "let's add an icon to the change screen button, too, eh?": done in the pictures above.
- On **Change screen** stopping the video first: "that seems ok as long as it continues playing (from the same point) on the chosen screen to change to". It continues from the same point, and the old screen plays until the new one does, so a change that fails loses nothing.

### The page fits one phone screen

Will, 2026‑12‑18, looking at the page on his Pixel with one screen playing: "how does this not all fit on one screen? (and i have a realatively large screen)". The page needed 1036 dp and the phone gives it 790. The drawing test had used a 915 dp page, so it never showed.

[![The old page on the Pixel; the new one there with one screen and with two; two screens at the iPhone 12's size, in English and in Thai](2026-12-17-add-screen-while-streaming/page-fit.png)](2026-12-17-add-screen-while-streaming/page-fit.png)

| What took the room | Now |
| --- | --- |
| A 90 dp strip for the scrubber, kept free for the time bubble | 48 dp. The bubble is drawn above the strip while a finger drags |
| 10 dp above and below every line of text | 3 dp inside the cards |
| 12 dp between the cards, 40 dp above the page | 8 dp, and 10 dp |
| The page title above a card that says the same | Hidden while streaming |
| The "OK to turn this phone's screen off" note in the middle of the card | At the end of the page |
| A "Play something else" heading and a divider for one button | Gone. **Choose another video** stands alone |
| Large transport keys and 54 dp buttons | 64, 52 and 48 dp keys; 48 dp buttons |

A test now measures the page at two sizes, in English and Thai, with one screen and with two: Will's Pixel (384 x 790 dp) and a screen the size of an iPhone 12's (390 x 763, asked for the same day: "check size on iPhone 12, too"; the app itself is Android only). In English the page needs 680 dp with one screen and 738 with two on the Pixel, and 685 and 743 at the iPhone's size; Thai needs a little less. With three screens the page scrolls.

### Continue where it stopped

Will, 2026‑12‑18: "if i decided to stop (or maybe it's paused, doesn't really matter), and for whatever reason the app/phone connection is broken and/or app is quit. i want to resume playback when i reconnect/return and play the same video". This is the "where you stopped" half of idea B below. Built the same day.

[![The selected video says where it continues from, with Start over beside it](2026-12-17-add-screen-while-streaming/continue.png)](2026-12-17-add-screen-while-streaming/continue.png)

1. Stream a video, then stop it, pause it and close the app, or walk out of the Wi‑Fi.
2. Choose the same video again. The card says **Continues from 1:25:47**.
3. **Stream to …** starts it there, with sound. **Start over** beside the time starts it from the beginning, and **Continue from 1:25:47** changes that back.

```mermaid
flowchart TD
    play["The video plays"] -->|"every 5 seconds, and at Stop"| keep["The phone writes down where it is"]
    keep --> gone["Stop, a closed app, or no Wi‑Fi"]
    gone --> again["The same video is chosen again"]
    again --> known{"Is a place written down?"}
    known -- "no" --> zero["Starts from the beginning"]
    known -- "yes" --> ask["Continues from 1:25:47, or Start over"]
    ask -- "Stream to …" --> there["The screens open at 1:25:47"]
    ask -- "Start over" --> zero
```

| Rule | Why |
| --- | --- |
| The place is written while the video plays, at most every 5 seconds, and at once at **Stop** | A closed app or a lost Wi‑Fi gives no warning, so waiting for a stop would lose it |
| A video is known by its name and size | The place survives moving the file, and two files with one name don't share it |
| The first 30 seconds and the last minute mean "start over" | A video barely begun or watched to the credits should not ask |
| The place is not moved until a screen has got to it | A TV that could not start there, such as one with an older Homeboard, plays from the start and would otherwise wipe it out |
| Choosing another video during a stream also continues that video from its place | One rule for every start. There is no **Start over** on that path; drag the scrubber back |
| The 40 most recent videos are kept | The list must not grow for ever |

The TV has taken a start position since stage 2, for a screen that joins. A Homeboard TV older than 0.1.342 ignores it and plays from the beginning.

**Not built:** a "Continue watching" shortcut that also remembers the file and the screen, so that returning takes one tap. Today the video is chosen again by hand.

### Decided: Go to a time, not bookmarks

Will, 2026‑12‑17, on **Go to a time**: "and/or maybe a way to bookmark and then click to resume from bookmark? make mockups and we'll see". So neither this nor **Go to a time** is built until he has chosen.

[![Bookmarks while playing, choosing where to start, and bookmarks in the Go to sheet](2026-12-17-add-screen-while-streaming/bookmarks.png)](2026-12-17-add-screen-while-streaming/bookmarks.html)

| Idea | What it gives | What it costs |
| --- | --- | --- |
| **A. Bookmarks on the page** | One tap saves this moment, one tap goes back to it. Yellow marks on the scrubber | A row of the page, always there |
| **B. Start from** | A video you stream again offers where you stopped, your bookmarks, or the beginning | The phone has to remember, for each video, where it stopped |
| **C. In the Go to sheet** | Bookmarks and the keypad in one place, and the page stays as it is | Two taps to save or use a bookmark |

**2026‑12‑18:** the "where you stopped" part of B is built, see **Continue where it stopped** above. Bookmarks themselves are still undecided.

**2026‑12‑18, Will chose Go to a time** ("go to a time"), after this recommendation: with **Continue where it stopped** built, the main use of a bookmark is covered; **Go to a time** opens from the time under the scrubber, so it adds no row to a page that was just made to fit one phone screen, and it stores nothing. Bookmarks are not built. If they are missed later, they go inside the Go to sheet (**C**), so the page still does not change.

The recommendation before that choice, kept for the record: they combine. I would build **B** with **A**: "resume from bookmark" needs B, and A is the quickest way to make one. The keypad can then wait until somebody misses it.

Bookmarks would be kept on the phone, for each video by its name and size, so they survive closing the app and moving the file.

## Stages

1. **Refactor into one system with one set of features.** No new buttons. Each step is its own commit, with the app working after it:
   1. Write tests from the feature table, before moving any code: each row, for a Homeboard TV and for a Cast screen. The same tests run against both.
   2. `StreamSource`: one place for the file. An MKV is prepared once, the first time a Cast screen needs it, and shared.
   3. `HomeboardScreen` and `CastScreen`: each takes over the better half of its two versions. Missed replies, jumps and busy screens then behave the same on both.
   4. `StreamSession` and `StreamState`: every stream runs here, including choosing another video, quick skips, and stopping by itself.
   5. `ScreenFinder`: one search, and a TV that is both Homeboard and Cast appears once.
   6. Delete the single-screen code, `CastDestinations` and `StreamBroadcastServers`. The word "broadcast" goes from the names.
   7. One set of words, English and Thai.
   8. Install it and repeat today's streaming on real screens.
2. **Add and remove, done right.** `StreamActivity` has shown the list since stage 1 (see the note below). This stage finishes it, with **Add a screen**, **Change screen**, **Remove**, **Put it back** and **Unmute**. Screens load at a position, and muted, as above. English and Thai together.
3. **Scan to add.** Scanning another TV's code during a stream offers to add it.
4. **Check on real screens,** and measure how far apart they are.

**Changed while building, 2026‑12‑17:** stage 1 merges the two phone pages as well, because the page had to be rewritten to read `StreamState` anyway. So stage 1 already has **Add a screen** and **Remove** on the normal page and deletes `BroadcastActivity`; its added screens still join with sound, from the start and then jump, as on the old page. The Google SDK calls for Cast sit alone in `CastLink`, so the same tests (`ScreenContractTest`) run against both kinds of screen. Missed replies are one rule for both (`Patience`): 5 s until the row says so, 2 minutes until the screen is given up.

Stage 2 does not start until step 8 passes, and every row of the feature table matches its last column. That way the streaming you use today doesn't lose anything, and if something breaks we know it was the refactor.

**Will, 2026‑12‑18:** "implement stage 2 now, i suppose", before step 8 had been done. So stages 2 and 3 are built on a stage 1 that has not been checked on real screens. Stage 1 is on its own as build 0.1.341 (commit `df5d0ee`; its frozen build is in `artifacts/deployments/0.1.341`), so a fault can still be traced to one stage or the other.

**Will, 2026‑12‑18:** "merge to main", before stage 4. Both branches are on `main` at merge `7dcbf90`; the try-out on real screens is still open and now runs from `main`.

On the TV, stage 2 changes `PhoneVideos` and `VideoPlayerActivity`. Everything else is on the phone.

### First real screens together, 2026‑12‑18 (0.1.349)

Will streamed a 47‑minute H.265 MP4 from the Pixel to **Project Room** (Cast2, over Cast) and added **Bedroom TV · 8c39** (Cast1, as a Homeboard TV after scanning its code): both played, the added one muted, as designed (coordinator screenshot J‑fc9d23bdd18b, 20:57). Adding **kitchen** (the Nest Hub Max) failed with "This screen couldn't play this video". The Hub has no H.265 decoder (see [the MKV record](../testing/2026-12-18-nest-mkv-conversion.md)), so the failure is expected; the page should have said why before trying. By eye, the two playing screens were less than 1 s apart (Will: "yes, less than 1 second difference"); not measured with an instrument.

## Risks

- **This replaces streaming that works.** Stage 1 changes every row where the last column differs from today. Will has used the single-screen path on real screens. For the multi-screen path, the record is his report of playing on the Nest and Project Room (2026‑12‑15); no Homeboard TV is recorded playing in a group.
- **An older Google connection for every Cast stream.** Google's managed Cast session handles one screen at a time, so several screens need the direct connection, which Google marks as deprecated. Today, only the multi-screen page depends on it. Afterwards all Cast streaming does, so if Google removes it, Cast streaming needs a replacement.
- **Wi‑Fi load.** The phone sends a full copy to each screen, so two screens need twice the bandwidth. The current limit of 8 is untested.
- **An idle Nest may look busy.** The Cast code calls a screen busy when any app is open on it, and the Nest's clock may count as one. Stage 1 checks this.
- **Volume keys.** Today's Cast connection may let the phone's own volume keys control the screen. Stage 1 records what they do now, so stage 2 keeps it.
- **Muting too late.** Volume on a Homeboard TV has only been changed while a video was already playing. Stage 2 starts by checking that the player can open silent.

## Out of scope

- Keeping screens exactly in step, like Google's speaker groups.
- Remembering a set of screens, such as "Upstairs".

## Verification

1. `task stream:check` passes, with new tests: every row of the feature table on both kinds of screen, a load that carries a position, a load that starts muted on each kind of screen, one missed reply, a shared prepared MKV, and replacing the video on all screens.
2. Test: start on one screen, then add a second. The first screen receives no command at all.
3. Test: **Add a screen** starts muted, and **Change screen** starts with sound. A screen that cannot confirm the mute does not start. A device that was muted as a whole gets its earlier setting back after Unmute, Remove and Stop.
4. Test: **Go to a time** turns typed digits into the right position, refuses a time past the end, and moves every screen.
5. Test: remove the second screen. Only that screen is stopped, and the first receives no command.
6. Test: the added screen is refused, busy or never answers. The first plays on, and the row gives the reason.
7. Test: scan a second TV's code while streaming. The stream's own screen is unchanged and the offer to add appears.
8. `task check` passes, English and Thai included.
9. On real screens, stream to Project Room, then add the Nest. The first picture does not pause, the Nest makes no sound until it is unmuted, and the gap between the two is measured.
10. On real screens, the same with a Homeboard TV added by scanning its code.
11. On real screens, remove the added screen, put it back, then use **Change screen**.
12. On real screens, add a Cast screen while an MKV plays on a Homeboard TV.
13. After stage 1, on real screens: stream to a Homeboard TV, to the Nest and to Project Room, one at a time. Play, pause, jump, volume, an MKV, choosing another video, the lock screen controls and Stop all match the last column of the feature table.
14. With two screens playing a high-bitrate file for 10 minutes, neither buffers.
15. Test: the place is written while the video plays, kept through a stop and a destroyed service, and the same video starts there; a video near its start or its end, or one sent to start over, starts from the beginning.
16. On the phone and a real screen: stream a video for a few minutes and stop it. Choose it again: the card says where it continues from, and the screen opens there with sound. Repeat after force-closing the app in the middle of the video.
17. Test: with one screen and with two, the page fits 384 x 790 dp and 390 x 763 dp without scrolling, in English and Thai.

### Checklist

- [ ] **Steps recorded.** Every numbered step above has its raw output and a PASS/FAIL.
- [ ] **Tests.** Added or updated, then run in the container. Record the command and the counts.
- [ ] **Regression guard.** The missed-reply fault has a test that fails before the fix and passes after.
- [ ] **Baseline failures.** Name any failure that already existed before the change.
- [ ] **Generated files fresh.** Any drift is recorded and explained.
- [ ] **Real target.** Ran on real screens. Record the job or run IDs.
- [ ] **Before and after evidence.** Captures of the phone page from both sides, with their paths.
- [ ] **Shared state restored.** Volumes, selections and device modes put back and read back.
- [ ] **Docs.** The how-to pages, README and the broadcast plan match the new page.
- [ ] **TODO.** The item is moved to Done or marked `[verify T<n>]`, and related items are updated.
- [x] **Commits.** Only own files staged. Stage 1 ends at `df5d0ee`, stages 2 and 3 at `00fe997`; merged with `main` at `7dcbf90` (one conflict, a `TODO.md` line) and pushed, 2026‑12‑18. The whole app unit suite and lint passed on the merged tree: `./gradlew :app:testDebugUnitTest :app:lintDebug`, 1310 tests, 0 failures, 1 skipped.
- [x] **Cleanup.** Worktrees `stream-one-system` and `stream-add-screen` and both branches (local and remote) removed, 2026‑12‑18. Kept, in the main checkout's ignored `artifacts/`: the frozen builds 0.1.339 to 0.1.344, the full-suite results under `background-check/` and the `stream-join` run, because the results above cite them. The 0.1.342 launch check still queued for Cast2 was cancelled as out of date; the 0.1.344 one stays queued behind the personal-use hold.

**Results so far, 2026‑12‑18** (build container; steps 9 to 14 need real screens and are open):

```text
focused run: 348 tests completed, 1 failed (StreamActivityTest, an old expectation: the word "Bedroom" is now also in the Put it back bar)
after correcting that test: StreamActivity, page drawings, both contract suites and lintDebug: BUILD SUCCESSFUL
```

| Step | Covered by |
| --- | --- |
| 1 | `ScreenContractTest` on both kinds of screen, `StreamSourceTest`, `StreamSessionTest` |
| 2 | `aJoiningScreenStartsALittleAheadAndTheFirstIsSentNothing`, `theFirstScreenStartsWithSoundAndAnAddedOneJoinsWithout` |
| 3 | `aJoiningScreenStartsAtThePlaceAndMakesNoSoundUntilItIsUnmuted`, `aScreenThatCannotBeMutedIsNotLeftPlaying`, `aDeviceMutedForAJoinGetsItsSoundBackWhenTheScreenLeaves` |
| 4 | Built 2026‑12‑18: see **Go to a time** below |
| 5, 6, 7 | `StreamActivityTest`, `StreamSessionTest`, `StreamScreensTest` |
| 8 | The full suite has not run on this code yet |

**On Cast1, 0.1.343, 2026‑12‑18.** This computer played the part of the phone (`dev/stream-join-e2e.cjs`), so this proves the TV's half and not the phone's:

```text
$ task e2e FEATURE=stream-join DEVICE=chromecast-test-01
ok   connected with the code on the top row
  round 1: muted at its first answer; opened at 260 s, running 2554 ms after the request
  round 2: muted at its first answer; opened at 280 s, running 806 ms after the request
  round 3: muted at its first answer; opened at 300 s, running 592 ms after the request
  round 4: muted at its first answer; opened at 320 s, running 639 ms after the request
  round 5: muted at its first answer; opened at 340 s, running 609 ms after the request
ok   5 times the TV opened the video at its place, and muted from its first answer
ok   unmute brought the sound back, at 3%
ok   a video opened without muted has its sound, though the one before was muted
ok   stop closed the player
RESULT: PASS
```

- A joining screen starts cold, as round 1 does. Three cold starts took 2.1, 2.6 and 2.6 s, so the 3 s head start leaves a Homeboard TV well inside the 2 s aim. A Cast screen is not measured yet.
- The first run failed, and found an older fault: a video that replaced another on a Homeboard TV stood still at its start, because the player's second request for the sound paused it. Fixed in 0.1.343 with a regression test, so **Choosing another video** was less of a "Yes" for a Homeboard TV than the table says.

**0.1.344, 2026‑12‑18: the page that fits, and Continue where it stopped** (steps 15 and 17; step 16 is open).

```text
$ dev/container.sh run ./gradlew --no-daemon :app:testDebugUnitTest --tests 'com.gathin.tvhome.Stream*' --tests 'com.gathin.tvhome.*ScreenContractTest' --tests 'com.gathin.tvhome.ScrubberViewTest' :app:lintDebug
BUILD SUCCESSFUL in 4m 39s        (140 tests, 0 failures)
stream page, phone, en, 1 screen(s): needs 680 dp of 790
stream page, phone, en, 2 screen(s): needs 738 dp of 790
stream page, phone, th, 1 screen(s): needs 667 dp of 790
stream page, phone, th, 2 screen(s): needs 725 dp of 790
stream page, iphone12, en, 1 screen(s): needs 685 dp of 763
stream page, iphone12, en, 2 screen(s): needs 743 dp of 763
stream page, iphone12, th, 1 screen(s): needs 673 dp of 763
stream page, iphone12, th, 2 screen(s): needs 730 dp of 763

the same fit test on the old page (63e047d's parent):
StreamPageLooksTest > oneOrTwoScreensFitThePhoneWithoutScrolling FAILED     en, 1 screen(s): the page needs 1036 dp

$ task check:status
{"version_code": "344", "commit": "a5982b6", "dir": "artifacts/background-check/20261218T011202Z", "status": "passed", "failures": []}
```

| Step | Result |
| --- | --- |
| 15 | PASS: `StreamResumeTest` (8), four tests in `StreamServiceTest`, one each in `StreamSessionTest` and `StreamActivityTest` |
| 16 | Open: nobody has stopped and continued a video on the phone yet |
| 17 | PASS, numbers above. The iPhone 12 size failed first (two screens needed 765 dp of 763) and passes after the gaps between cards went from 12 to 8 dp |

Installed 0.1.344: the phone (J‑774002a9e61b, after a reconnect), Cast1 (J‑82668cd237a2, launch verified) and Cast2 (J‑2a9993707c5f: the installed file's hash matches; its launch check is held by personal use).

**Go to a time, 2026‑12‑18** (steps 4 and 17; not built into a release yet, and not tried on the phone).

The time under the scrubber is dotted-underlined and opens a sheet from the bottom: the time typed so far as h:mm:ss with its untyped places dimmed, the screens it moves and the video's length, a keypad with delete beside 0, and **Cancel** and **Go**. Five digits reach 9:59:59, so a video over an hour is typed the same way (1, 3, 1, 0, 7 is 1:31:07). As on a microwave, a pair above 59 still counts (9, 9 is 1:39), and a sixth digit is ignored. **Go** sends the scrubber's own `seek`, so Homeboard and Cast screens, one or several, all move. The time's touch area is 48 dp but rises 12 dp into the scrubber's strip, below its track, so the page grew by 12 dp, not 24.

```text
$ task stream:check
BUILD SUCCESSFUL in 2m 26s        (282 tests, 0 failures, 0 skipped)
stream page, phone, en, 1 screen(s): needs 693 dp of 790
stream page, phone, en, 2 screen(s): needs 750 dp of 790
stream page, phone, th, 1 screen(s): needs 680 dp of 790
stream page, phone, th, 2 screen(s): needs 738 dp of 790
stream page, iphone12, en, 1 screen(s): needs 698 dp of 763
stream page, iphone12, en, 2 screen(s): needs 755 dp of 763
stream page, iphone12, th, 1 screen(s): needs 685 dp of 763
stream page, iphone12, th, 2 screen(s): needs 742 dp of 763
go to a time, en-phone-goto: needs 443 dp of 790
go to a time, th-phone-goto: needs 444 dp of 790
go to a time, en-iphone12-goto: needs 446 dp of 763
go to a time, th-iphone12-goto: needs 447 dp of 763
$ task check
first run: lintDebug FAILED, StreamActivity.java:673: Call requires API level 28 (current min is 26): android.view.View#setAccessibilityHeading [NewApi]
after guarding that call with Build.VERSION.SDK_INT >= 28:
BUILD SUCCESSFUL in 5m 7s        (1319 tests, 0 failures, 1 skipped; lint clean)
```

| Step | Result |
| --- | --- |
| 4 | PASS: `StreamGoToTest` (6: digits from the right, the hour as a fifth digit, delete, past the end refused, an unknown length refuses nothing, a lone 0 and a pair above 59) and `StreamActivityTest.goToATimeMovesEveryScreenAndRefusesATimePastTheEnd` (2:00 in a 1:30 video says "This video is only 1:30 long" and Go sends nothing; 1:07 sends `seek:67000` to both screens; Cancel sends nothing), with `oneScreenIsNamedInGoToATime` |
| 17 | PASS, numbers above. The page with the tappable time still fits at both sizes in both languages, and the sheet, with the longer "only … long" line showing, fits under it. Drawn as `launcher/app/build/reports/stream-page/<en or th>-<phone or iphone12>-goto.png` |

Still needs the phone: tapping the time, typing and **Go** on a real screen or two, and TalkBack reading the keypad.

**Seen on the phone, 0.1.343, 2026‑12‑18, 07:18 and 07:44:** two screenshots show the page streaming an MKV to "Project Room · 0d19", Playing, at 1:25:47 and then 1:52:20. That is the phone's side only; nobody recorded what the TV showed.

**Not verified:** the phone streaming to any real screen, how far apart two screens really are, MKV on Cast beside a Homeboard TV, the phone's volume keys, the lock screen card, and two screens' worth of Wi‑Fi. The 3 s head start for a joining screen is a guess until it is measured. The "today" columns come from reading the code at `b734021`, not from a device.
