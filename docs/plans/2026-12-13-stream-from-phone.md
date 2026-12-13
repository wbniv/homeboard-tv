# Stream a video from the phone to the TV, no upload first

**Status: plan for review, 2026‑12‑13. Nothing is built.** Builds on [play from a phone](2026-12-11-play-from-phone.md) (layer 1, upload then play, which exists) and replaces its layer 2 for people who do not want to install anything. The player is the [video player](2026-12-10-video-player.md).

## Why

Will, 2026‑12‑13: "i'd like to be able to STREAM a file from my phone to the dashboard", and, when offered Send and play: "i don't want to 'send and play'. i wanted streaming (from phone) capability". Today the phone page copies the whole file to the TV and then plays it, so a 1.4 GB film means waiting for 1.4 GB. Streaming means it starts in seconds, seeks, and leaves nothing on the TV.

## What changes for people

[![The page and the TV, in its states](2026-12-13-stream-from-phone/stream-states.png)](2026-12-13-stream-from-phone/stream-states.html)

- On **Play on the TV** there is a new first choice, **Stream from this phone**: choose a video, see whether this Wi‑Fi can carry it, tap **Stream to Bedroom TV**. Playback starts in seconds and seeking works.
- **Send and play** stays, below it, for people who want the TV to keep a copy for 24 hours.
- The phone page must stay open with its screen on while the video plays. If it leaves, the TV pauses, says whose phone it is waiting for, and carries on from the same place when the page comes back.

## How it works

A browser cannot be a server, so the TV does the serving and the page answers. The TV opens a small web address that only the TV itself can reach, and gives it to the player as if it were a file. When the player needs a part of the file, the TV asks the phone page for exactly that part over the connection the page already has; the page reads that slice from the file and sends it back; the TV hands it to the player.

```mermaid
sequenceDiagram
    participant P as Phone page
    participant T as TV (editor server)
    participant X as TV loopback proxy
    participant V as Player (libvlc)
    P->>T: POST video-stream/open (name, size, date)
    T->>X: register share, make a one-use path
    T-->>P: shareId
    T->>V: play http://127.0.0.1:PORT/s/TOKEN/name
    P->>T: POST video-stream/next (held, 25 s)
    V->>X: GET Range 0-
    X->>T: need bytes 0-4 MiB
    T-->>P: next: request 7, bytes 0-4194303
    P->>P: file.slice(0, 4194304)
    P->>T: PUT video-stream/data/7 (bytes)
    T->>X: bytes for request 7
    X-->>V: 206 Partial Content (as the bytes arrive)
    V->>X: GET Range 880000000- (a seek)
    X->>T: need bytes 880000000-884194303
    Note over P,V: reads run two at a time, and the proxy keeps 8 MiB read-ahead when reads are in order
```

```mermaid
stateDiagram-v2
    [*] --> Ready: file chosen
    Ready --> Streaming: Stream to TV
    Streaming --> Paused: no request from the phone for 10 s
    Paused --> Streaming: page returns, same name, size and date
    Paused --> Ended: Back on the TV, or Stop streaming
    Streaming --> Ended: Stop, end of file, player closed
    Streaming --> Slow: buffer under 2 s
    Slow --> Streaming: buffer recovers
    Ended --> [*]: share forgotten, path invalid
```

## Decisions

1. **Pull, not push.** The TV asks for ranges; the page never uploads ahead. **Because** seeking, an MP4 with its index at the end, and a player that reads in odd orders all need random reads, and pushing in order cannot give them.
2. **One more listener on the TV, bound to 127.0.0.1 only**, on its own port, with an unguessable path per share and a short life. **Because** the editor's server accepts only JSON of up to 512 KB and is reachable from the network; the player and the proxy are on the same device, so nothing outside needs to reach the proxy.
3. **Slices of 4 MiB, two in flight, 8 MiB read-ahead** when reads are sequential; the proxy keeps at most 32 MiB in memory and nothing on disk. **Because** Cast1 has little memory and Wi‑Fi round trips of 50 to 100 ms make one slice at a time too slow; tuned on Cast1 in step 8.
4. **The editor's server gets enough workers.** The held `next` request is one more per device, and the worker pool was raised to 32 on 2026‑12‑12 (see [live sync](2026-12-12-live-sync-multi-client.md)), which already covers it.
5. **The page keeps the screen on** with the Screen Wake Lock API where the browser has it, and says so when it does not. **Because** a sleeping phone stops answering, and a video is exactly when nobody touches the phone.
6. **Paused, not stopped, when the phone leaves**, for 10 minutes; then the stream ends. **Because** a notification pull-down or a lock screen should not lose the user's place.
7. **The file must still match** (name, size, last modified) when the page returns, or the TV refuses to continue and says why.
8. **One stream at a time.** Starting another, or a link, or Send and play, ends the current one. **Because** the player is single and so is the phone's attention.
9. **Not in this plan:** streaming from a computer's folder, subtitles from the phone, and the Android Share app (layer 2, still planned, for files too big for a browser to keep up with).

## Where it lives

| Piece | File | What it does |
|---|---|---|
| Share registry and proxy | new `VideoStreamProxy` | loopback HTTP/1.1 server; answers `HEAD` and `GET` with `Range`; turns each read into a request for the phone; read-ahead; cancels cleanly when the player seeks away |
| Routes | `PhoneVideos` | `/api/video-stream/open`, `next` (held), `data/<id>` (raw bytes), `close`, `status` |
| Player hand-off | `PhoneVideos.play`, `VideoPlayerActivity` | plays the proxy address like any other link; shows "Streaming from {phone}" and the paused state |
| Phone page | `videos.js`, `strings.js` | choose, measure, stream; the pull loop with `File.slice`; wake lock; progress; paused and ended states; English and Thai |
| Fake TV for checks | `dev/phone-live-fixture.cjs` (extended) | a range-asking fake so the page is tested in a browser without a TV |

## Build plan

| Phase | What | Tier | Checks |
|---|---|---|---|
| 1 | TV: `VideoStreamProxy` and routes, with a fake phone in JVM tests | T4 | tests: ranges are exact, parallel reads, a seek cancels the old read, a stalled phone times out and pauses, bad tokens refused |
| 2 | Phone page: Stream UI and pull loop, with the fake TV | T3 | a browser check: the file's bytes come back in the order asked; leaving and returning resumes |
| 3 | Player: hand-off, overlay, paused state, Thai | T3 | JVM and a screenshot of each TV state |
| 4 | Cast1 with the Pixel: a 3 minute test video, then a long film | T5 | the steps below |

## Verification steps

1. JVM: a fake phone serves a 20 MiB buffer; ten random `Range` reads through the proxy return exactly the right bytes, and two reads at once do not mix up.
2. JVM: while a read is waiting for the phone, the player seeks away; the old request is dropped and the phone is told.
3. JVM: the phone stops answering for 10 s; the proxy reports "paused" and the player is paused, not failed.
4. Browser (fake TV): choose a file, stream; every byte range the fake asks for is answered from the file; a second tab cannot read the proxy address.
5. Browser: close the tab and reopen with the same file; streaming resumes at the same place; with a different file it refuses.
6. Cast1, Pixel: stream a 3 minute test video; it starts in under 3 s; seek forward, back, and to the end.
7. Cast1, Pixel: press Home on the Pixel for 5 s and return; the TV pauses and resumes at the same place.
8. Cast1, Pixel: stream a 1 GB or larger film; measure start time, stalls and the buffer; settle slice size and read-ahead (decision 3).
9. The TV shows "Streaming from {phone}" while playing, and the paused screen when the phone has gone; screenshots saved next to this plan.

### Checklist

- [ ] **Steps recorded.** Every numbered step above has its raw output and a PASS/FAIL.
- [ ] **Tests.** Added or updated, then run where the project runs them. Record the command and the counts.
- [ ] **Regression guard.** A fixed bug gets a test that fails before the fix and passes after.
- [ ] **Baseline failures.** Name any failure that already existed before the change.
- [ ] **Generated files fresh.** n/a unless a generator changes.
- [ ] **Real target.** Cast1 with the Pixel, job IDs recorded.
- [ ] **Before and after evidence.** TV and phone captures with paths.
- [ ] **Shared state restored.** Anything changed for the test is put back and read back.
- [ ] **Docs.** The play-from-phone plan and the phone page help text are updated.
- [ ] **TODO.** The item is moved to Done or marked `[verify T<n>]`, and links this plan.
- [ ] **Commits.** Only your own files are staged; list the commits.
- [ ] **Cleanup.** Scratch files and test builds removed, or kept with a reason.

**Not verified:** nothing yet; this is the plan.

## Risks

- **Throughput.** A high-bitrate file over busy Wi‑Fi stalls. The page measures the link before starting and warns; there is no way around the physics. Layer 2 (a phone app serving the file) does no better on the same Wi‑Fi, but does not depend on a page staying open.
- **Browsers sleep pages.** iPhone Safari is the worst; the wake lock helps but is not a promise. The paused state and Continue are the answer, not a hidden retry.
- **Memory on Cast1.** 32 MiB of read-ahead plus libvlc's own cache; measured in step 8 before the numbers are fixed.
- **A player that reads oddly.** Some containers read the index from the end, then jump about. The pull design handles it, at the price of an extra round trip per jump.
- **Large files in the page.** `File.slice(...).arrayBuffer()` reads only the slice, so a 10 GB file does not fill the phone's memory.

## Proposed TODO line

`- [T4] **Video: stream a file from the phone to the TV (no upload first)** — Will, 2026‑12‑13: "i want streaming (from phone) capability". Range pull through a loopback proxy on the TV. See [plan](docs/plans/2026-12-13-stream-from-phone.md).`
