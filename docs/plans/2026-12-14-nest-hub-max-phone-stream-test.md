# Test phone-hosted video on the Nest Hub Max

14 December 2026 · Homeboard TV · planned experiment; not yet run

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

- [ ] A Nest-owned session loads a Pixel-hosted **HTTP** MP4 and reports playing
  with an advancing position; record the observed startup behavior.
- [ ] Pause and resume are applied and reflected in status.
- [ ] A seek is applied and its observed landing point and resume delay are
  recorded. A seek command accepted without subsequent status is inconclusive.
- [ ] Record visual picture and audible sound as confirmed, failed or unverified
  based on actual observation; retain the evidence for the distinction.
- [ ] Both jobs finish, receipts and cleanup are verified, and private evidence
  is retained. No receiver APK, household credentials or direct device-control
  fallback is introduced.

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
