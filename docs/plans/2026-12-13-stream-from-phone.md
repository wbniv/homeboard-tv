# Stream a video from the phone to the TV: the app serves it, the phone can sleep

**Status: implementation and device acceptance in progress, 2026‑12‑13.** Builds on [play from a phone](2026-12-11-play-from-phone.md): layer 1 (send, then play) exists; this is its layer 2, made the main path for Android. The player is the [video player](2026-12-10-video-player.md).

**Future Cast conversion, 13 December:** The single-TV streaming scope below is
unchanged. The [multi-device casting investigation](../investigations/2026-12-13-casting-to-multiple-devices.md)
considers remuxing and transcoding for Cast targets such as Nest Hubs. FFmpegKit's
official source-only successor, FFmpegKitNext, exists, so Will does not want a new
replacement wrapper project. When conversion is explored, compare it with libvlc
and Media3 and measure the actual phone and receiver behavior before selecting a
dependency. The [FFmpegKit research](../investigations/2026-12-13-ffmpegkit-retirement-and-successors.md)
records the retirement, successor, distribution requirements and proposed checks.

**Future multiple-device scope, 13 December:** Will wants all viewing arrangements
that prove feasible and enjoyable: the same film in several rooms, different films
on different devices, and combinations of groups and independent viewers. The
[casting investigation](../investigations/2026-12-13-casting-to-multiple-devices.md#what-that-means-for-the-design)
tracks session ownership, controls, capability limits and the measurements needed
to determine practical capacity. There is no assumed device count or unverified
sync promise. This remains future work beyond the single-TV scope below.

**Measurement update:** a short synthetic test confirmed concurrent Pixel
transfers to Cast1 and the tablet for 60.913 s, at approximately 113.67 Mbit/s
combined. This establishes network behavior under that workload, not video
playback or 30-minute battery and thermal performance. Real-video playback,
endurance, control latency and the Nest HTTP playback and seek check remain open;
see the [measurement evidence](../investigations/2026-12-13-casting-to-multiple-devices.md#recent-measurements-and-open-checks).

## Why

Will, 2026‑12‑13: "i'd like to be able to STREAM a file from my phone to the dashboard", then "i don't want to 'send and play'", and about a first draft that needed the phone page open with its screen on: "not what i'm looking for... what can we do about that?". Today the page copies the whole file to the TV first. A web page cannot do better: a browser suspends a page's scripts and network when the screen locks, and a wake lock only keeps the screen on, never off. So the sender has to be the app.

## What changes for people

[![The page, the app, the notification, and the TV](2026-12-13-stream-from-phone/stream-states.png)](2026-12-13-stream-from-phone/stream-states.html)

- On **Play on the TV**, on Android, there is a new first choice: **Stream a video from this phone**. It opens the Homeboard app (already on the Pixel) with this TV's address and session. The app needs no new pairing.
- In the app, choose a video from the phone's own picker, see whether this Wi‑Fi can carry its bitrate, tap **Stream to Bedroom TV**.
- The TV starts playing within seconds and seeks. A notification (Pause, Stop) shows the phone is serving; the screen can be off and other apps can be used.
- **Send and play** stays for iPhones, other browsers, and for when the TV should keep a copy.
- Later (phase 3): Share → **Play on Homeboard TV** from Photos or Files, with no page at all.

## How it works

The phone serves the file; the TV plays an ordinary web address. Nothing about the TV's player changes: it already plays `http` links and the editor already has `/api/video-play`. What is new is all on the phone.

```mermaid
sequenceDiagram
    participant G as Phone page (Chrome)
    participant A as Homeboard app (phone)
    participant S as App's file server
    participant T as TV (editor server)
    participant V as TV player
    G->>A: intent: TV address + session token
    A->>A: choose a video (system picker)
    A->>S: start foreground service, serve the file on the Wi‑Fi address
    A->>T: POST video-play {url: http://PHONE:PORT/TOKEN/name}
    T->>V: play the link
    V->>S: GET Range 0-
    S-->>V: 206 (reads that range of the file)
    V->>S: GET Range 880000000- (a seek)
    S-->>V: 206
    V-->>T: playback ends, or Back
    T->>A: (the app notices no requests for 2 minutes, or Stop)
    A->>S: stop service, forget the address
```

```mermaid
stateDiagram-v2
    [*] --> Chosen: video picked
    Chosen --> Serving: Stream to TV
    Serving --> Idle: TV not asking for 30 s (paused or Wi‑Fi lost)
    Idle --> Serving: TV asks again
    Idle --> Ended: 2 minutes with no request, or Stop
    Serving --> Ended: Stop, or the TV says it is done
    Ended --> [*]: service stops, address invalid
```

## Decisions

1. **The app serves; the TV pulls.** A foreground service runs a small HTTP server (NanoHTTPD, already in the project) on the phone's Wi‑Fi address, with `Range` support. **Because** the TV's player already does ranged HTTP, seeking and reading an MP4 index from the end come for free, and nothing is uploaded.
2. **Hand-off from the paired page, not a second pairing.** The page passes the TV's address and its session token to the app in an explicit Android `intent:` link naming the app's package (the TV reports the package name in its state, because debug and release differ). **Because** the page has already paired and the user has already pressed Allow; a custom `homeboard://` link would let any other app that registers the same scheme read the token, an explicit-package intent cannot be.
3. **An unguessable path and a single reader.** The address is `/TOKEN/name` with 18 random bytes; only the TV's IP address may read it (checked on every request); one file at a time; a new stream ends the old one. **Because** the server listens on the Wi‑Fi, unlike the TV's loopback.
4. **Foreground service, `dataSync` type, with a Wi‑Fi lock.** Android 14 requires a type; the notification carries Pause and Stop. **Because** a screen-off phone throttles Wi‑Fi unless something holds it, and a notification is the honest sign that the phone is serving.
5. **Stops by itself.** When the TV has not asked for 2 minutes, when the user stops it, or when the file is finished and the TV closes. It never keeps serving a file in the background. **Because** that would be a standing open file on the Wi‑Fi.
6. **Check the Wi‑Fi first.** The app reads the file's bitrate and times a test read against the TV's link before starting, and warns when the headroom is under 2 times. **Because** a stall is the failure users will actually meet.
7. **No change to the TV for phase 1.** `/api/video-play` already plays an `http` link and `/api/video-status` already reports it. A small tag "Streaming from {phone}" and a clearer message when the phone stops answering come in phase 3.
8. **Not in this plan:** iPhone (no app; Send and play remains), streaming to several TVs, and subtitles from the phone.

## Where it lives

| Piece | File | What it does |
|---|---|---|
| Range file server | new `StreamFileServer` | NanoHTTPD on the Wi‑Fi address; `GET` and `HEAD` with a `Range` over a `ParcelFileDescriptor`; token path; only the TV's address |
| Service | new `StreamService` | foreground service; Wi‑Fi lock; the notification with Pause and Stop; the 2 minute idle stop |
| Screen | new `StreamActivity` | the app's screen above: TV name, choose, bitrate check, start, status; also the target of the intent link |
| Page | `videos.js`, `strings.js` | the Android button that builds the intent link; EN and TH; the fallback text |
| TV state | `PhoneEditor` state | adds the app's package name |
| TV player | `VideoPlayerActivity` (phase 3) | the "Streaming from {phone}" tag and the paused wording |
| Tests | new `StreamFileServerTest`, a browser check for the page | range correctness and the IP and token rules on the JVM; the page's button in a browser |

## The phone's stream screen, second pass (2026‑12‑13)

From Will's use of the first build on his Pixel: "'Stream again' is weird phrasing", "i'm streaming one video and 'choose a video' button is still showing, but doesn't work", "i feel like there needs to be some separation between (choose new video) and the current video controls", "add icons to choose and stream buttons", "consider better layout / wrapping", and "should we also add note about ok to 'turn off' phone?".

[![The stream screen: ready, streaming, stopped](2026-12-13-stream-from-phone/stream-screen.png)](2026-12-13-stream-from-phone/stream-screen.html)

1. **The chosen video is one card.** Its heading says what state it is in: "Selected video" before the stream, "Now streaming" during it. The file name gets its own line (two lines at most, cut in the middle so the start and the extension both show), and the size sits under it, with "118 MB sent" added while streaming. The Stream button and the scrubber and VTR keys live inside this card, because they act on this video.
2. **The note is a card of its own inside it**, in readable text and with the one useful sentence first: "OK to turn this phone's screen off or switch apps: the video keeps playing. Keep the phone on this Wi‑Fi until it ends."
3. **Choosing another video is apart from the current one:** below the card, past a divider, under the heading "Play something else". It was shown dimmed and dead while streaming; now it works, and picking a video switches the stream at once (the old stream's file server and poller go, the new one starts, and the TV plays the new address).
4. **"Stream again" is gone.** The button always reads "Stream to Bedroom TV", with a cast icon; the status line above it says what happened ("Stopped. The TV closed the video."). Both Choose buttons carry a video‑library icon.

## The stream notification as a remote (2026‑12‑13)

Will, looking at the notification on his Pixel during a long pause test: "can we add (some?) vtr controls there? instead of just Stop word", then "can they be exposed on the lock screen (optionally, based on system settings, ofc)". Today the notification is a title, a sentence and the word **Stop**. The phone is usually locked or in a pocket while a film plays, so the notification is the remote.

[![The notification today, the proposed one, and the lock screen](2026-12-13-stream-from-phone/stream-notification.png)](2026-12-13-stream-from-phone/stream-notification.html)

1. **Expanded:** the file name, "Streaming to Bedroom TV · 8c39", a **seek bar** with the elapsed and remaining time (Android draws it from the media session, on Android 13 and later), and four round keys: ■ stop (small, set apart, red), ◀◀ back 10 s, ❚❚ or ▶, and ▶▶ forward 30 s.
2. **Collapsed:** the same three playback keys where there is room.
3. **On the lock screen:** Android shows media controls there for an app that publishes a media session, and the buttons work while the phone is locked. **Whether they show is the user's own system setting** (media on the lock screen, and the notification's lock‑screen setting); the app never overrides either. **Seen on the Pixel (Android 17, 2026‑12‑13):** the system draws this as its **media card**, above the notifications and on the lock screen, and the card shows the session's title (the file name) whatever the notification's visibility is, as every media app's does. So the file name is visible on a locked screen wherever the user's own media-on-lock-screen setting allows media, and that setting is the control. The notification keeps a private visibility with a public version for the case where the card is not shown. **The card draws its buttons from the media session, not from the notification:** with rewind, fast-forward and a notification Stop it showed only pause, so back 10 s, forward 30 s and stop are now custom actions on the session.

[![The media card on the Pixel with back, forward, stop and pause, 0.1.299](2026-12-13-stream-from-phone/stream-notification-pixel-0.1.299.png)](2026-12-13-stream-from-phone/stream-notification-pixel-0.1.299.png)

**Confirmed on the Pixel (0.1.299, 2026‑12‑13 18:15):** the card shows ◀◀ back, ▶▶ forward, ■ stop and a large ❚❚ pause around a wavy seek bar. **Will, 2026‑12‑13 (18:2x): "the buttons work"**, so the keys act on the TV. The lock-screen card shows the same four keys (screenshot 18:19). The card's bar fell back to the old position after a drag, because the card was refreshed only on the next poll; since 0.1.302 a seek or skip refreshes it at once and the card shows the target as buffering until the TV arrives. **Will, 2026‑12‑13 (20:0x): "fixed"**, and the in-app stop key, now a plain square (a red one read as record), "good too". The card's bar stays the system's wavy style while playing and flat while paused, which the app cannot change.

**How:** `StreamService` publishes a `MediaSession` (a title, the length, a playback state with the TV's real position and whether it is playing, buffering while a seek is on its way) and a media‑style notification over it. The session's callbacks (play, pause, seek, rewind, fast‑forward, stop) call the same functions as the screen's keys, so the notification, the lock screen, a headset button and the screen all drive one thing, and the scrubber's pending ring shows the same targets. A small plain‑Java class maps the TV's state to the session's state and allowed actions, and is unit tested.

## Build plan

| Phase | What | Tier | Checks |
|---|---|---|---|
| 1 | `StreamFileServer` and `StreamService` with a plain Android file picker, the page's intent button, the app screen | T4 | JVM tests for ranges, token and IP rules; steps 1 to 4 below |
| 2 | Bitrate check, Pause and Stop in the notification, the idle stop, Thai | T3 | steps 5 to 7 |
| 3 | Share target (Share → Play on Homeboard TV), the TV's tag and paused wording | T3 | step 8 |
| 4 | Cast1 with the Pixel, a 3 minute test video and a long film | T5 | steps 6 to 9 |

## Verification steps

1. JVM: the file server answers `Range: 0-`, `a-b`, `-n` and no `Range` exactly; `HEAD` gives `Content-Length`; a wrong token or another client address is refused.
2. JVM: two overlapping reads do not mix bytes; closing a read midway does not stop the other.
3. Pixel and Cast1: tap **Stream a video from this phone** in the page; the app opens on the right screen with the TV named; no new Allow is asked.
4. Pixel and Cast1: choose a 3 minute test video and start; it plays on the TV within 3 s; seek forward, back, and to the end.
5. Pixel: switch the screen off for 2 minutes during playback; playback does not stall; the notification stays.
6. Pixel: press Stop in the notification; the TV says the phone stopped answering, and the address no longer works from another device.
7. Pixel: turn Wi‑Fi off for 20 s and on; the TV pauses and carries on, or says it lost the phone.
8. Pixel: Share a video from Photos to **Play on Homeboard TV**; it starts the same way.
9. Pixel and Cast1: stream a film of 1 GB or more; record the start time, stalls and battery used over 30 minutes.

### Checklist

- [ ] **Steps recorded.** Every numbered step above has its raw output and a PASS/FAIL.
- [ ] **Tests.** Added or updated, then run where the project runs them. Record the command and the counts.
- [ ] **Regression guard.** A fixed bug gets a test that fails before the fix and passes after.
- [ ] **Baseline failures.** Name any failure that already existed before the change.
- [ ] **Generated files fresh.** n/a unless a generator changes.
- [ ] **Real target.** The Pixel and Cast1, job IDs recorded.
- [ ] **Before and after evidence.** Phone and TV captures with paths.
- [ ] **Shared state restored.** Anything changed for the test is put back and read back.
- [ ] **Docs.** The play-from-phone plan and the page's help text are updated.
- [ ] **TODO.** The item is moved to Done or marked `[verify T<n>]`, and links this plan.
- [ ] **Commits.** Only your own files are staged; list the commits.
- [ ] **Cleanup.** Scratch files and test builds removed, or kept with a reason.

**Not verified:** nothing yet; this is the plan.

## Risks

- **Wi‑Fi.** A high-bitrate file over busy Wi‑Fi stalls whatever the sender; the bitrate check warns, it cannot fix.
- **Phone vendors.** Some Android builds kill foreground services aggressively; the Pixel does not, others may. Step 5 is the test, and the notification is the user's way to see it.
- **A file on the phone is exposed on the Wi‑Fi** for the time it is served. Hence the unguessable path, the TV-only address check, one file, and the automatic stop.
- **Android versions.** Foreground service types and notification permission differ by version; phase 1 targets the Pixel (Android 17) and Android 14 as on the tablet, and is checked on both.
- **The browser-only version** (the TV asks the page for byte ranges) was drawn first and dropped: it needs the page open and the screen on, which is what Will did not want. Its design is kept in the scratch notes if iPhone ever needs it.

## Proposed TODO line

`- [T4] **Video: stream a file from the phone to the TV (the app serves it, no upload)** — Will, 2026‑12‑13: "i want streaming (from phone) capability", phone free to sleep. See [plan](docs/plans/2026-12-13-stream-from-phone.md).`
