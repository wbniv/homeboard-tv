# Add a screen to a video that is already playing

**Status: plan, not built.** It builds on the [multi-screen broadcast plan](2026-12-14-multi-screen-broadcast.md) and replaces its separate "Play on multiple screens" page.

## Why

Will, 2026‑12‑17, while streaming: "i'd like to be able to add the ability to stream that video to additional devices and add them once i've started stream", then "there's an option to change screens already; but i want to add a screen (and later be able to remove it, ofc)".

Today the phone has two separate ways to stream, and which one you start with decides what you can do later:

| | Normal streaming (one screen) | "Play on multiple screens" |
| --- | --- | --- |
| Add a screen while it plays | No. The button is hidden, and the service refuses a group while a stream runs | Yes |
| Remove one screen | No, only Stop | Yes |
| Change screen | Yes, but it stops the video first | No |
| Play an MKV on a Cast screen | Yes, it is prepared first | No, the MKV is sent as it is |
| Survives a missed reply from a Homeboard TV | Yes | No: one failed check stops that screen |
| Choose another video while streaming | Yes | No |

So adding a screen already works, but only for a stream that began on the other page.

## What you will see

[![One screen playing, the Add a screen sheet, and two screens playing](2026-12-17-add-screen-while-streaming/add-screen.png)](2026-12-17-add-screen-while-streaming/add-screen.html)

1. **Add a screen** sits beside **Change screen** on the page you already use.
2. The sheet lists the screens that can join. You can tick more than one. A TV running Homeboard that isn't listed joins by scanning the QR code on its top row.
3. The new screen starts where the video is now. The first screen plays on without a pause. Each screen has its own volume.
4. **Remove** stops that screen only.

Play, pause, skip and the scrubber act on every screen. **Stop** ends them all.

[![A screen joining, two screens that cannot join, and a removed screen](2026-12-17-add-screen-while-streaming/screen-states.png)](2026-12-17-add-screen-while-streaming/screen-states.html)

5. While a screen starts, its row says so. Nothing else changes.
6. A screen that can't join gives the reason and offers **Replace** or **Retry**. The others keep playing.
7. After a removal, **Put it back** stays for 10 seconds. With one screen left, the page is as it was in picture 1, and there is no **Remove**: **Stop** does that job.

**Change screen** stays, and gets better: the new screen starts at the current position, and the old one stops once the new one is playing. It shows only while one screen is playing.

## Approach

**Every stream becomes a list of screens, and one screen is a list of one.** The multi-screen code (`StreamBroadcastRuntime`) runs every stream, and the single-screen code in `StreamService` goes away. Adding a screen then never hands the running video over from one system to another, so the first screen has nothing to notice.

I rejected converting a single stream into a group at the moment you add. It looks smaller, but it needs a takeover for Homeboard TVs and another for Cast, at the one moment when a mistake interrupts what you are watching. It also keeps two systems, and volume already had to be fixed in each of them separately.

```mermaid
flowchart LR
  subgraph Planned
    C1["Stream to a screen"] --> D["One list of screens"]
    C2["Add a screen"] --> D
    C3["Scan another TV's code"] --> D
    D --> E1["Homeboard TV"]
    D --> E2["Cast screen"]
  end
  subgraph Today
    A1["Stream to one screen"] --> B1["Single-screen code"]
    A2["Play on multiple screens"] --> B2["Multi-screen code"]
  end
```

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
  P->>B: load, starting a little ahead (12:12)
  Note over A: plays on, gets no command
  B-->>P: playing at 12:12
  P->>P: compare with Project Room
  alt more than 2 s apart
    P->>B: one jump, to this screen only
  end
```

If the video is paused, the new screen opens paused at the same place. The screens are close together but **not in step**: expect an echo if two are within earshot. The aim is within 2 s, and stage 4 measures what we really get.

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
- **A TV that is both** appears once, matched by its network address. It is added as a Homeboard TV if approved, otherwise by Cast.
- Cast2 refused connections on the usual Cast port (8009) on 2026‑12‑17, so it may only be addable by scanning. Stage 4 checks this.

## Stages

1. **Bring the multi-screen code up to the single-screen code.** Nothing visible changes.
   - A missed reply is tolerated the way the single-screen code does it. This also fixes a fault in today's multi-screen page.
   - An MKV is prepared once, the first time a Cast screen needs it, and shared. Other screens play on meanwhile.
   - Load at a position, as above.
   - Choosing another video replaces it on every screen.
   - Carry over the automatic stop when no screen is watching, the faster checks while a jump is on its way, and the skip mark on the TV.
2. **Move every stream onto it, and add the buttons.** `StreamActivity` shows the list, with **Add a screen**, **Change screen**, **Remove** and **Put it back**. `BroadcastActivity` and the single-screen code are deleted. The notification says "Streaming to Project Room and 1 more". English and Thai together.
3. **Scan to add.** Scanning another TV's code during a stream offers to add it.
4. **Check on real screens,** and measure how far apart they are.

Stage 2 does not start until every row in the table above says Yes for the multi-screen code, apart from **Change screen**, which stage 2 itself builds. That way the streaming you use today doesn't lose anything.

Main files: `StreamService`, `StreamActivity`, `StreamBroadcast`, `StreamBroadcastRuntime`, `HomeboardBroadcastReceiver`, `CastBroadcastReceiver`, `BroadcastApprovals`, and on the TV `PhoneVideos` and `VideoPlayerActivity`.

## Your call: should an added screen join with sound?

- **Sound on (what I'd build).** The screen joins at its own volume. Right for another room. In the same room you hear an echo until you mute one.
- **Muted.** No surprise noise in a bedroom, but every added screen then needs a tap on its volume.

Only the new screen's first moment differs, so this is easy to change later.

## Risks

- **This replaces streaming that works.** Will has used the single-screen path on real screens. For the multi-screen path, the record is his report of playing on the Nest and Project Room (2026‑12‑15); no Homeboard TV is recorded playing in a group.
- **Wi‑Fi load.** The phone sends a full copy to each screen, so two screens need twice the bandwidth. The current limit of 8 is untested.
- **An idle Nest may look busy.** The Cast code calls a screen busy when any app is open on it, and the Nest's clock may count as one. Stage 1 checks this.
- **Volume keys.** Today's Cast connection may let the phone's own volume keys control the screen. Stage 1 records what they do now, so stage 2 keeps it.

## Out of scope

- Keeping screens exactly in step, like Google's speaker groups.
- Remembering a set of screens, such as "Upstairs".

## Verification

1. `task broadcast:check` passes, with new tests: a load that carries a position, one missed reply, a shared prepared MKV, and replacing the video on all screens.
2. Test: start on one screen, then add a second. The first screen receives no command at all.
3. Test: remove the second screen. Only that screen is stopped, and the first receives no command.
4. Test: the added screen is refused, busy or never answers. The first plays on, and the row gives the reason.
5. Test: scan a second TV's code while streaming. The stream's own screen is unchanged and the offer to add appears.
6. `task check` passes, English and Thai included.
7. On real screens, stream to Project Room, then add the Nest. The first picture does not pause, and the gap between the two is measured.
8. On real screens, the same with a Homeboard TV added by scanning its code.
9. On real screens, remove the added screen, put it back, then use **Change screen**.
10. On real screens, add a Cast screen while an MKV plays on a Homeboard TV.
11. With two screens playing a high-bitrate file for 10 minutes, neither buffers.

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
- [ ] **Commits.** Only own files staged. List the commits and push.
- [ ] **Cleanup.** Worktrees, branches, scratch files and test builds removed, or kept with a reason.

**Not verified:** nothing has been built or run yet. The "today" table comes from reading the code at `b734021`, not from a device.
