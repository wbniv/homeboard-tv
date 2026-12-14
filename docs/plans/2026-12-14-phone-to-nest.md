# Play a phone video on a Nest or Chromecast

14 December 2026 · Draft for Will's review · [Visual review and mockups](2026-12-14-phone-to-nest/index.html)

## Goal and evidence

From Homeboard on the Pixel, choose a video, select a Nest Hub or Chromecast, and play, pause, seek and stop from the same familiar phone screen. Continue supporting the paired Homeboard TV and tablet. Phase 1 adds a Nest as a selectable destination; Phase 2 adds simultaneous broadcasting to multiple selected destinations, including mixed Nest and Homeboard devices. Preserve existing multi-device behavior throughout.

The 14 December [phone-to-Nest test](2026-12-14-nest-hub-max-phone-stream-test.md) proved that the kitchen Nest can fetch a Pixel-hosted HTTP MP4. Will confirmed picture and sound; pause and resume worked, and seeking after established playback advanced past 5:00 within 7.17 seconds end-to-end. A seek sent immediately after startup led to buffering and loss of the media session on one repeat. Do not claim reliable immediate seeking or broad format support on that evidence.

## Design review: Alan Cooper filter

Apply the [shared design filter](/home/will/docs/howtos/alan-cooper-design-filter.md).

- **Scope and baseline:** Android phone's existing StreamActivity and StreamService. Today the destination is a paired Homeboard device; the Nest experiment is coordinator-only and is not a product feature.
- **Primary profile and goal:** Will, using a Pixel near his TV or kitchen Nest, wants to put a selected video on a named screen and control it without entering addresses or pairing a Nest with Homeboard. Observed: the Nest can play the generated MP4. Will says multi-device broadcasting is already supported; identify and preserve that existing behavior before changing it. The reviewed native `StreamService` currently holds one server and target, while the debug harness demonstrated concurrent receivers; reconcile the existing user-facing path and implementation before making assumptions.
- **Scenarios:** choose a file and destination; select the existing Homeboard target; discover and select the kitchen Nest; play and control it; switch targets intentionally; recover from an unavailable target, unsupported file, connection drop or a receiver already playing something. Stop ends only the session this phone owns.
- **Findings:** the paired-TV-only path blocks the Nest goal; add a clearly named destination picker. Pretending that a request has played before receiver confirmation misleads; show connecting, buffering, playing, paused and failure from receiver status. Requiring the viewer to understand codecs is friction; describe what can be played and why a particular file needs conversion. The immediate-seek failure is a release blocker until understood or safely handled.
- **Framework:** [mockups](2026-12-14-phone-to-nest/index.html) cover selection, connecting, playback and failures. Retain the common scrubber and transport controls; show the selected destination prominently. A Cast route is not a Homeboard pairing and must not interrupt a different receiver session without an explicit user action.
- **Acceptance:** the complete flow must work on the real Pixel and Nest, existing Homeboard TV/tablet paths must still pass, and interruption, accessibility, Thai, orientation, phone sleep and receiver state must be checked. Timing targets are hypotheses until measured.
- **Disposition:** conditional pending the Cast dependency/device-discovery spike, reliable startup seeking and real-device tests. Phase 2 includes simultaneous broadcasting; synchronized playback, MKV support and full format coverage require separate evidence.

## Intended interaction

1. Open the phone's existing video screen. The previously selected paired Homeboard screen remains available, and **Change** opens a destination chooser with the paired screen and discovered Google Cast devices, labeled by their real names.
2. Choose one destination, then choose an on-phone video. Either order is allowed. Show an explicit **Play on Kitchen display** action, rather than starting on a different screen merely because it was selected.
3. After Play, show **Connecting**, then **Buffering** where reported. Only show **Playing** when receiver status confirms it. Display the filename, destination, current time, shared scrubber and transport controls. If the receiver is opening, disable or safely queue seek until playback readiness is established; test the startup-seek failure rather than silently dropping an action.
4. Pause, resume, seek and stop send requests to the selected destination and reconcile the UI with its actual status. A failed or slow seek stays visible as pending, then explains failure; it must not fabricate arrival. Keep the sender's foreground service and file access alive while playing, including screen-off where Android permits it.
5. Selecting another destination during playback offers **Play there** and **Cancel**, stating that playback on the current owned session will stop. Preserve the selected file if connection or transfer fails. Disconnect, denied access, unreachable phone and unavailable destination receive actionable explanations. Never stop an unrelated session as cleanup.

```mermaid
flowchart TD
  A[Choose video] --> P[Choose destination]
  P -->|Paired Homeboard| H[Homeboard playback path]
  P -->|Nest or Chromecast| C[Connect Cast session]
  H --> R[Play and shared controls]
  C --> B[Load supported media]
  B -->|Receiver confirms| R
  C -->|Unavailable or busy| E[Explain and retry or choose another]
  B -->|Unsupported or load fails| E
  R -->|Pause / resume / seek| S[Wait for receiver status]
  S -->|Confirmed| R
  S -->|Failure or timeout| E
  R -->|Stop| F[End owned session and release file]
  R -->|Phase 2: add screen| M[Select multiple destinations]
  M --> G[Independent sessions and per-screen status]
  R -->|Change destination| Q[Confirm transfer or cancel]
  Q -->|Transfer| P
```

## Architecture and implementation stages

1. **Spike discovery and lifecycle.** Evaluate the official [Google Cast Android sender framework](https://developers.google.com/cast/docs/android_sender/integrate), its standard route picker, MediaRouter and Default Media Receiver. Pin a compatible dependency only after a container build and a Pixel test; Google Play services availability and behavior on other Android devices must be checked. Use the platform Cast session rather than the developer coordinator as the end-user transport. The coordinator remains the owner of test sessions only. Define a small receiver adapter and fake it in tests; keep the existing Homeboard adapter independent. Do not require a custom receiver or publish a receiver site for this stage.
2. **Serve and load one compatible file.** Adapt `StreamFileServer` to the chosen Cast receiver's actual network address, preserving its random, short-lived, peer-restricted URL, Range handling and scoped file permissions. Prove how the sender gets the receiver address from the selected route; do not weaken the peer restriction or put the bearer URL in logs. Validate network isolation, source MIME and receiver support. Load a compatible H.264/AAC MP4 with its real filename and check receiver status before reporting playback. Investigate early seeking and gate controls on actual readiness, including failure and timeout.
3. **One chooser and controls.** Add the picker and state model, retaining the paired Homeboard path and current shared scrubber. Bridge Cast position, duration, pause, resume, seek, stop and errors through the same UI contract. Handle repeated seeks, route disconnect, service restart, network loss, phone sleep, an existing receiver session and explicit destination switching. Follow Android foreground-service, discovery permission and notification requirements for the actual target SDK; verify before choosing exact declarations.
4. **Formats, separately gated.** Start with directly supported media and honest rejection for unsupported sources. An actual MKV is a required follow-up test case tracked in [TODO](../../TODO.md): inspect its video, audio and subtitle tracks; remux only when codecs are already supported by the receiver; transcode otherwise. Play and seek the result from the phone on the Nest. Record conversion time, storage, battery/heat, licensing and failure behavior; preserve a reproducible description without committing a private video. Compare viable on-device conversion approaches, startup time, resource use and cancellation before choosing one. Do not advertise arbitrary MKV or high-bitrate playback until a representative real file has been tested. Google's [supported-media list](https://developers.google.com/cast/docs/media) depends on receiver and codecs, not filename alone.
5. **Phase 2 — simultaneous broadcasting.** Inventory and preserve the existing multi-device behavior and reuse its working mechanisms. Extend the chooser to select multiple named Homeboard and Cast targets, then start the selected video on each. Maintain independent receiver sessions, peer-restricted serving, per-target connection/playback/error status and per-target removal; stopping one must not stop the others. Define group controls and make partial failures visible. Validate the tested receiver and network capacity; do not promise synchronized playback without measuring it. Different simultaneous videos and groups also need explicit acceptance before they are advertised.

## Acceptance and verification

- Container checks: unit tests for adapter state, destination choice, receiver acknowledgments, startup seek, queued/repeated seeks, failure and cleanup; existing Homeboard phone/TV streaming tests; build, lint and translations. Use the pinned project container workflow.
- Physical Pixel + Nest: discover the named Nest; choose a compatible file; connect, confirm picture and sound; pause, resume, seek forward/back, repeat seeks, stop and verify receiver cleanup. Repeat startup-seek and record its behavior and latency. Confirm the phone screen can lock while streaming and the notification can stop the owned session.
- Phase 2 physical Pixel + Nest + Homeboard targets: start the same file on multiple selected screens, confirm picture and sound independently, add/remove a target without stopping others, test one target failing, group controls and session cleanup. Preserve currently supported multi-device flows. Measure throughput and drift; make no synchronization guarantee without evidence.
- Physical Pixel + Cast1 and tablet: existing paired Homeboard playback and controls still work; switching targets requires the described confirmation and preserves the selected file.
- Errors and context: no Cast device, inaccessible file, unsupported media, network interruption, receiver replacement by another sender, permission refusal, service restart, touch targets, TalkBack labels, large text, English/Thai and rotation. Verify no token leaks in logs or public evidence.
- Use coordinator-owned sessions, device/queue checks, evidence and normal versioned `task deploy`; the coordinator owns admission, personal use and recovery. Retain private evidence and report observed results separately from mocked or simulated checks.

## Open decisions for review

- **Phase 2:** simultaneous broadcasting to multiple selected screens, preserving existing multi-device behavior. Verify the current mechanism and test mixed targets. Synchronized playback is not promised until measured.
- Will accepted directly compatible files for the first release and asked that a representative MKV conversion be retained as a follow-up test case; it is tracked in TODO.
- A phone may discover multiple devices with similar names. Verify whether Google's standard Cast chooser can be presented alongside the existing Homeboard choice without inventing duplicate or misleading entries.
