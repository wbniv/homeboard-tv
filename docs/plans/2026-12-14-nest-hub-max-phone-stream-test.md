# Test phone-hosted video on the Nest Hub Max

14 December 2026 · Homeboard TV · basic MP4 experiment passed; MKV follow-up open

## Goal

Find out whether the kitchen Nest Hub Max can fetch a video served by the Pixel
over local HTTP, play it and seek within it. This is a technical experiment for
the [multi-device streaming investigation](../investigations/2026-12-13-casting-to-multiple-devices.md),
not a claim that Homeboard already casts to Nest devices.

Use the coordinator for the complete session. The Pixel serves the file; the
coordinator sends Cast commands; the Nest fetches the file directly from the
Pixel. The Nest is a Cast-only device: it cannot install the Homeboard APK or
provide an Android screenshot through the coordinator.

```mermaid
flowchart LR
    P["Pixel 8 Pro<br/>bounded debug file server"]
    C["Shared coordinator<br/>owns both device jobs"]
    N["Nest Hub Max<br/>Cast default receiver"]
    E["Private evidence<br/>status, timings and receipts"]
    C -->|"launches fixture"| P
    C -->|"Cast load, status, pause, play, seek"| N
    N -->|"HTTP GET and byte ranges"| P
    C --> E
```

## Fixture and setup

- Use a locally generated, non-sensitive MP4 with H.264 video, AAC audio, an
  advancing visible timecode, an audible signal and a duration long enough for
  a seek. Record its container, codecs, dimensions, duration and hash. The
  existing low-resolution 40-minute debug fixture is a candidate; verify its
  properties in the build container before use.
- Check coordinator version, devices, support and queue, and the current command
  policy. The enrolled Nest Hub Max is
  `nest-14cbd06f-a0d2-a5e5-b826-0acf6c04a1e4`; do not infer its current address
  from an old receipt. The coordinator decides admission and recovery.
- Use a frozen, installed debug APK containing `StreamPlaybackProbeActivity`.
  That fixture currently creates two servers and requires two peer addresses;
  configure the server used by the Nest with the Nest's current address as its
  sole allowed peer. Its URL has a fresh random bearer token and expires when
  the activity stops. Keep URLs, QR captures, recipes and raw evidence private.
- Keep the Pixel awake and the fixture in the foreground during the bounded test:
  its current activity closes the servers on stop. Open an owned phone session,
  capture and decode the QR exactly, and confirm that the sender is still in
  the foreground. Do not transcribe the token with OCR. The test uses the
  already installed frozen APK if its content matches; a new build requires the
  normal version bump and `task deploy` workflow.
- Submit a bounded, owned `cast-session` for the Nest with that exact URL and
  `video/mp4`, then use the coordinator's owned Cast controls. The Homeboard
  Task adapter may need a small forwarding mapping for Cast controls; review
  the installed client's interface and policy before adding one. Do not use a
  direct Cast client or raw ADB as a fallback.

## Playback and seek procedure

```mermaid
sequenceDiagram
    participant O as Test operator
    participant C as Coordinator
    participant P as Pixel fixture
    participant N as Nest Hub Max
    O->>C: Check devices and queue
    C->>P: Open owned fixture session
    P-->>O: Private QR with temporary URL
    O->>C: Submit bounded Cast session with URL
    C->>N: Load MP4 in default receiver
    N->>P: Fetch video over HTTP
    O->>C: Status twice, separated in time
    C-->>O: Player state and position
    O->>C: Pause; check status; play
    O->>C: Seek to a known later position
    C-->>O: Applied result and subsequent status
    O->>C: Finish Nest session, then phone session
    C-->>O: Cleanup and verified receipts
```

1. Start the sender and Nest sessions. Preserve their job IDs, frozen APK hash,
   fixture hash and the private evidence directory. The Nest's acceptance of a
   Cast command alone is not evidence of successful playback.
2. Read the owned session's media status at two recorded times. Require a
   `PLAYING` state and position advancement consistent with elapsed time, after
   allowing for startup and buffering. Record actual positions and times.
3. Pause, verify the applied control and a stable paused position, then play and
   verify position advances again. Seek to a known point well inside the fixture;
   record the requested point, the applied control result, the observed position
   after settling and the elapsed time until playback resumes. Repeat once if
   the first observation is ambiguous; report tolerances and delays actually seen.
4. If a person is present, record whether the visible timecode advances and the
   signal is audible. Receiver status does not by itself establish picture or
   sound. Do not claim either from a successful Cast command alone; their absence
   from observation is **unverified**, not a failure.
5. Finish the Nest session, then the phone session; watch both to terminal state
   and export verified evidence. Check cleanup and volume restoration in the
   receipts. If cleanup is unverified, preserve that outcome and let the
   coordinator's recovery proceed.

## Acceptance and outcomes

- [x] A Nest-owned session loads a Pixel-hosted **HTTP** MP4 and reports playing
  with an advancing position; record the observed startup behavior.
- [x] Pause and resume are applied and reflected in status.
- [x] A seek is applied and its observed landing point and resume delay are
  recorded. A seek command accepted without subsequent status is inconclusive.
- [x] Record visual picture and audible sound as confirmed, failed or unverified
  based on actual observation; retain the evidence for the distinction.
- [x] Both jobs finish, receipts and cleanup are verified, and private evidence
  is retained. No receiver APK, household credentials or direct device-control
  fallback is introduced.

### Prerequisite check · 14 December

Coordinator 0.1.406 reported Cast status and media as ready on the enrolled Nest.
Read-only status job `J‑2e4f504a2d1e` completed with Backdrop active and no media;
its evidence is under `artifacts/nest-phone-stream-2026-12-14/status/`. The local
debug fixture is H.264 320×240 with AAC audio, 2,400.064 seconds and 54,046,006
bytes (180,148 bit/s); its SHA-256 is
`0b4b8af9fee595feb8797321277b0dc84974abe4f1dad4e65b714dbf88d8fff5`.
The frozen 0.1.313 debug APK contains that fixture.

### Pixel-to-Nest playback · 14 December

Pixel sender `J‑46dd8233274c` and Nest session `J‑f12ed058567f` completed.
The default receiver reported PLAYING at 24.296 and 37.180 seconds. Pause
reported PAUSED at 54.197 seconds and a subsequent status still showed 54.197;
play returned PLAYING. A seek to 300 seconds reported PLAYING at 300, and a
later status reported PLAYING at 311.326. The coordinator returned the seek
result with the receiver playing; the later controlled run below measures an
upper bound for resume. Will confirmed both picture and
sound on the Nest. This does not establish that he observed the timecode.

Both jobs completed with health ready and no surviving owned processes. The Nest
receipt verifies the owned session was absent after cleanup; a separate status
job `J‑38c236306ea5` reported Backdrop and the original 50% unmuted volume. The
Pixel receipt records its temporary screen settings restored. Private receipts,
QR and session evidence remain under `artifacts/nest-phone-stream-2026-12-14/`;
the QR contains an expired bearer URL and must not be published. The test uses
one low-bitrate generated MP4; MKV conversion, sustained high-bitrate playback
and multi-target synchronization remain untested.

Container `task check` passed after fixing a test race in the streaming-server
byte counter assertion: 1,141 JVM tests passed, together with Android lint and
the calendar, cleanup and deployment checks. The earlier full run had failed
that assertion because the client finished reading just before the server
recorded the write; the test now waits for the response thread to finish.

**Timed repeat:** Pixel `J‑48bdf199da7f` and Nest `J‑cf2fd7b799c4` both
completed with health ready and no surviving owned processes. A seek to 300 s
returned PLAYING at 300 after 11.692 s of end-to-end client time; a status
response 19.595 s after dispatch reported BUFFERING at 300. A further status
was still BUFFERING, then the receiver reported no media. The sender process
remained stable at the subsequent sample. Resume was not observed, so neither
the first successful seek nor the repeat establishes reliable seeking or a
resume delay. The cause is unconfirmed; private evidence is in `nest-repeat/`
and `phone-repeat/` under the artifact directory above. The repeat was sent
immediately after session admission, without first establishing sustained
playback, which is a possible confounder for the controlled retry below.

**Seek after established playback:** Pixel `J‑b6eb69bbc993` and Nest
`J‑537eed53ad76` both completed with health ready and no surviving owned
processes. Status first showed PLAYING at 15.813 and then 22.599 seconds. A seek
to 300 seconds returned PLAYING at 300 after 3.381 seconds of client time; the
next status showed PLAYING at 303.415 after 7.170 seconds total. The observed
resume time is therefore at most 7.170 seconds after the command was dispatched,
including coordinator and CLI overhead, not a precise player-only latency.
Private receipts are in `phone-established/` and `nest-established/`. This
successful established-playback seek does not resolve the immediate-seek failure.

Report refused connections, unsupported media, buffering, and coordinator or
cleanup failures separately. If the Pixel server has left the foreground, an
expired URL or connection refusal makes the run inconclusive for Nest HTTP
support. A host-served fixture is a useful separate Cast-control baseline but
does not answer whether the **Pixel-hosted** URL works.

## Follow-up: an actual MKV

After the basic MP4 works, inspect a representative source's streams and receiver
capabilities, and choose a compatible output based on evidence. Remux only when
the existing video and audio codecs are supported; otherwise a transcode is
needed. Test the resulting phone-hosted MP4 and seek, and record conversion time,
resource use and behavior. No conversion library or real-time performance claim
is selected by this plan. If basic MP4 fails, diagnose reachability and receiver
media status before treating conversion as the cause.

## Scope

This experiment checks one Nest and one source. Multi-target sessions, video
groups, synchronization, mixed receiver capabilities and a user-facing picker
remain separate design and implementation work. The test does not establish
support for arbitrary MKV codecs, screen-off operation or other Nest models.

**Repeat on 14 December:** coordinator-owned Pixel fixture job `J‑73c14d37d8d4` and Nest job `J‑bf2fc95f28d5` completed with health ready. The receiver reported PLAYING at 20.46 seconds, accepted a seek to 300 seconds, reported PAUSED at 305.11 seconds and resumed PLAYING. Both jobs completed cleanup; the phone settings were restored and read back. Private evidence is in `artifacts/nest-phone-stream-2026-12-14/retry-phone/` and `retry-nest/`. This was a debug fixture and coordinator Cast controls, not the product phone UI; picture and sound were not independently confirmed in this repeat. It does not resolve the immediate-start seek issue.

**Startup-seek retry, 14 December:** Pixel fixture job `J‑bba078500a46` and Nest job `J‑94739d4be13f`. An early seek was rejected because no single media session was accepting controls; the following receiver status had no media session. The phone job failed `target-left-foreground`, closing the fixture, so this run is inconclusive about the cause of the Nest startup failure and does not establish a playback result. The Nest job completed cleanup; the Pixel settings were restored and read back. Private evidence is in `artifacts/nest-phone-stream-2026-12-14/startup-retry-phone/` and `startup-retry-nest/`.
