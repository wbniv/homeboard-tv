# Broadcast a phone video to multiple screens

14 December 2026 · Design and implementation plan · [Interactive phone mockup](2026-12-14-multi-screen-broadcast/index.html)

**Goal:** Will selects a video on the Pixel, chooses several named Nest, Chromecast and paired Homeboard screens, and plays the same video on all of them. He can see each screen's actual state, add or remove one while the others continue, and use group playback controls. This is one video sent independently to several screens, not a claim of synchronized playback. The design builds on [phone-to-Nest](2026-12-14-phone-to-nest.md) and supersedes its Phase 2 detail where they differ. No re-transcoding: the separate [lossless preparation plan](2026-12-14-mkv-conversion.md) governs file support.

## Baseline and evidence

Build 0.1.316 streams to one selected Cast or paired Homeboard screen. Will played a video from the product phone UI on the kitchen Nest. A separate coordinator-owned experiment showed two Homeboard receivers playing one Pixel-hosted fixture during an overlapping interval; it did not implement a user-facing group. `StreamBroadcast` and `StreamBroadcastServers` model independent states and restricted endpoints, but are not connected to `StreamActivity` or `StreamService`. A seek immediately after Cast startup has previously failed. Status on the existing Homeboard phone API identifies the current video by title, which is insufficient to establish ownership when a different playback has the same name.

The [Google Android sender guide](https://developers.google.com/cast/docs/android_sender/integrate) and [CastSession reference](https://developers.google.com/android/reference/com/google/android/gms/cast/framework/CastSession) document the current managed Cast session; they do not establish a supported way to maintain multiple simultaneous independent Cast video sessions. The [v2 migration guide](https://developers.google.com/cast/docs/migrate_v2/android_sender) recommends CAF and marks `RemoteMediaPlayer` deprecated. Treat independent Cast as an engineering spike, not an already chosen API or proven blocker. Google’s audio stream expansion is not proof that a group can show video on multiple displays.

## Design review: Alan Cooper filter

Apply the shared [Alan Cooper design filter](/home/will/docs/howtos/alan-cooper-design-filter.md). Primary profile: Will, using his phone on the household network, wants to start the same video on named screens without repeating file selection and to know which actually play. His successful one-screen playback and request for multiple screens are observed; timing, capability and concurrent use are assumptions to measure. Secondary needs: a household member may take over one screen, the phone can sleep, and a paired Homeboard screen may require fresh approval.

Scenarios: select video and several screens; add Kitchen during playback; remove Bedroom only; retry a failed screen; pause, seek or stop the group; cope with another sender replacing one receiver or the phone losing network. A screen that is busy requires an explicit decision before it is taken over. The chosen file and remaining receivers survive a partial failure. No invented success while waiting for an acknowledgement. List real screen names, with both text and accessible indicators for each state. No addresses, tokens, codec jargon or coordinator concepts in the normal flow.

### Findings and design decisions

| Severity | Current behavior and cost | Proposed response and acceptance |
|---|---|---|
| Blocks goal | The phone has one selected receiver, so Will cannot start the same video on Kitchen and Bedroom together. | Select named screens once and use one explicit **Play on N screens** action. Confirm picture and sound on every selected screen. |
| Blocks goal | A group needs independent Cast connections, but the existing managed Cast session has not proven that capability. | Prove two independent Cast video sessions first. Do not advertise combinations the app cannot actually connect. |
| Substantial risk | Another sender can replace playback; the existing Homeboard check compares titles, so even the same filename can represent someone else's playback. | Bind control and cleanup to an observed playback instance, with atomic conditional controls. Verify same-title replacement leaves the new playback alone. |
| Substantial friction | One slow screen can leave the user unsure whether the others started. | Report each observed state and allow per-screen retry or removal. Exercise one failure while other screens continue. |
| Substantial risk | A single shared timeline can suggest every screen is at the same position. | Name its reference screen, show pending and partial seek results, and measure drift without promising synchronization. |
| Substantial friction | Adding or removing a screen could restart or stop the others. | Add at the confirmed reference position; scope Remove to that screen and state the consequence. Test both while the remaining screens play. |
| Substantial risk | Homeboard screens require separate approvals and busy screens may belong to someone else. | Request each screen's approval and an explicit replace decision for busy playback; retain the chosen file and other screens when either is declined. |
| Polish and access | Status conveyed only by color or a small control is hard to use on a phone. | Pair readable status text with indicators, provide accessible names and touch targets, and test TalkBack, large text, rotation and English/Thai. |

**Walkthrough:** On first use Will shares a file, chooses Kitchen and Bedroom, and presses Play; each row advances only on receiver evidence. On a later use he can select a known available screen without entering an address. If Kitchen fails, Bedroom remains playing and Kitchen offers Retry. If another sender replaces Kitchen, the row says Taken over and Stop all leaves that replacement alone. The mockup illustrates these states; its state-switching buttons and example names are demonstration controls, not a working product or usability evidence.

**Review limits:** The mockup now includes busy-screen confirmation, expired approval, adding while paused, queued and failed seeks, the unavailable-position decision, all-screen failure, lost file access and network loss. These are illustrative states and remain to be reviewed with Will, particularly the reference label, partial-result wording and recovery actions. They are not evidence of implementation, playback or usability. The mockup's state switcher demonstrates examples rather than simulating real device sessions.

**Disposition: conditional.** The mockup and workflow below are suitable for implementation review, but multi-Cast connection feasibility, per-screen ownership, secure pairing and physical acceptance remain open. Large text, TalkBack, English/Thai, rotation and phone lock are acceptance checks, not assumed outcomes.

## Interaction

See the [interactive mockup](2026-12-14-multi-screen-broadcast/index.html) for selection, startup, playback, failure and removal. It is illustrative, not a device capture.

### Volume from the phone

Will, 14 December: phone volume control is especially important for the Nest and also needed for other screens. Apply the [Alan Cooper filter](/home/will/docs/howtos/alan-cooper-design-filter.md): Will wants to adjust the sound of the named receiving screen without finding its remote; a visible **Volume · Kitchen display** control belongs beside playback controls. Show the actual reported level and mute state, support accessible volume down/up, a slider and mute/unmute, and do not confuse receiver volume with phone speaker volume. Show volume controls only while the selected receiver is connected and supports volume; hide them when unavailable. Reconcile changes made by another remote. Use speaker icons with text labels for Mute and Unmute. Do not silently reset volume when playback starts or stops. Physical volume buttons should follow the Cast SDK's existing behavior and must not cause a second change.

**Implementation record, 0.1.317:** the phone has a volume slider and mute control for its connected Cast screen; the reported receiver level is displayed. Paired Homeboard volume and multi-screen volume remain unimplemented. The Pixel install retry `J‑d7d39dee7e71` verified the APK hash but the overall job failed `install-foreground-changed`; launcher and actual volume behavior remain unverified. Cast1 installation succeeded; the tablet install failed `install-over-foreground`. The source and build exist, but do not count physical volume acceptance until tested.

For multiple screens, each row has its own named volume control; changing Kitchen must not change Bedroom. Do not invent a single group percentage or equalize different devices. If a command fails, show the failure and refresh the actual receiver value. Preview single-screen and per-screen controls in the [mockup](2026-12-14-multi-screen-broadcast/index.html), including the absence of controls for unsupported or disconnected screens. Test Cast receiver volume/mute through the existing session, and individually approved Homeboard device media volume through its authenticated phone API; verify external-volume changes, lost connection, unsupported device, large text, TalkBack, English/Thai and touch on the Pixel and receivers. Cast volume may affect the receiver's overall output and other content; clearly name the target. TV-to-external-amplifier behavior is device-dependent. The feature remains unverified until real devices are checked.

```mermaid
flowchart LR
    A[Choose a screen] --> B[Show reported screen volume]
    B --> C[Adjust or mute named screen]
    C --> D{Receiver confirms?}
    D -->|Yes| B
    D -->|No or unavailable| E[Explain and refresh actual state]
    E --> B
```

1. Open the existing phone streaming screen or share a video to Homeboard. **Choose screens** lists discovered Cast screens and Homeboard screens with individually approved, current phone sessions. A screen may appear by both routes; keep routes distinguishable and avoid silently adding both. Screen names are examples in the mockup; show the actual names. Keep single-screen use as simple as today.
2. Select one or more screens; selections are a draft until **Play on N screens**. Screen and file may be selected in either order. A previously selected screen can be shown if currently known; stale or expired approval is labeled and must be renewed. Adding a Homeboard screen requires its own approval, never another TV's token. Explain any busy receiver and obtain an explicit choice to replace its playback before issuing a load.
3. Start independently. Each row reads **Connecting**, **Buffering**, **Playing**, **Paused**, **Couldn't play**, **Disconnected**, or **Taken over**, based on observed receiver state. A successfully submitted request is not yet Playing. Show a partial result immediately and retain failed rows with **Retry** and **Remove**. The selection is retained if all fail.
4. A shared scrubber, play/pause, skip and **Stop all** act on ready, owned screens. The named reference screen provides the displayed timeline; its position is not a claim about the other screens. If the reference goes away, choose another ready screen and label it. Send an absolute target to each eligible screen; show pending, per-screen results and partial failures. A screen that is still starting is not sent a seek until ready: queue the newest target, including pause intent, with a bounded deadline; report if it cannot be applied. Never silently claim all screens arrived.
5. **Add screen** uses the same chooser. During playback, start the addition at the latest confirmed reference position and apply the current play/pause intent once it is ready; if the reference position is unknown, offer **Start at beginning** or **Cancel** rather than guess. Existing screens continue. **Remove** explicitly states that only that screen stops. If playback has been replaced by another sender, release our resources without stopping the replacement. **Stop all** stops only still-owned playback and releases endpoints; report any unconfirmed stop.
6. If the connection, approval, source grant, service or phone process disappears, show an honest disconnected or unknown state. A failed operation can be retried while its session is valid. Stop clears the active stream and releases its file/locks; the selected file stays available only while its URI grant remains valid. Never automatically restart a receiver after process death or an unrelated sender takes over.

```mermaid
flowchart TD
    A[Choose a video] --> B[Choose one or more named screens]
    B --> C{Screen already playing something?}
    C -->|Yes| Q[Choose whether to replace it]
    C -->|No| P[Play on selected screens]
    Q -->|Replace| P
    Q -->|Cancel| B
    P --> S[Start independent connections and file endpoints]
    S --> R[Show observed status for each screen]
    R -->|Add| B
    R -->|Remove one| M[Stop only owned playback on that screen]
    M --> R
    R -->|Pause play or seek| G[Send to ready owned screens]
    G --> R
    R -->|One fails| E[Show reason and retry; others continue]
    E --> R
    R -->|Stop all| X[Stop owned playback and release all resources]
```

## Architecture and decisions

```mermaid
flowchart LR
    UI[Phone UI] --> S[Foreground StreamService]
    S --> B[Broadcast controller]
    B --> H[Homeboard receiver adapter per screen]
    B --> C[Cast receiver adapter per screen]
    B --> F[Per-screen restricted file endpoints]
    H --> T[Individually approved Homeboard sessions]
    C --> D[Nest and Chromecast receivers]
    F --> T
    F --> D
```

The coordinator is for authorized automated device testing only; it is not a dependency or transport in the product. Both adapters live on the phone and use the LAN. Keep the existing single-screen flow usable throughout development; do not display group selection until every advertised target combination has a real adapter.

**Controller.** A foreground-service-owned broadcast has a generation ID, source lease, group play/pause intent and a map of entries keyed by stable discovered device identity plus route. Each entry owns its own receiver adapter, endpoint, independently authenticated session, status, errors, observed position and command generation. `StreamBroadcast` is a candidate, but currently has no lifecycle orchestration, timeline, pairing or real adapters. Serialize group state on one executor; never block it on network calls. Each target has bounded independent I/O and timeouts so a slow or failed screen cannot prevent other controls, cleanup or UI updates. Ignore late responses from removed/replaced generations. Limit concurrent screens and command queues with an explicit tested limit; avoid silent truncation. Expose immutable snapshots to the activity and notification; notification Stop all uses the same path. Lifecycle cancellation closes only resources belonging to that generation.

**Source and endpoints.** Each receiver gets a fresh unguessable expiring URL, restricted to that receiver's verified local address, with independent source handle, byte-range reads and lifetime. Validate address changes before retrying; do not weaken peer checks for discovery or NAT. Keep bearer URLs and session credentials out of logs, intent extras visible to other apps, crash reports and public screenshots. A selected MKV may be losslessly prepared once into a finalized private file, then opened separately for each endpoint; retain it until the last reader closes. No video or audio encoding. Reject or explain incompatible files and tracks without discarding subtitles, HDR or audio silently. Bound storage, file descriptors and capacity, check concurrent reads, and clean temporary output after cancellation, process death and the last reader. The result must never be removed while another target is reading it.

**Homeboard ownership.** Obtain a separate live approval for each target through its own existing pairing flow. Keep credentials out of ordinary preferences, exports and links; bind each to device identity and session expiry, invalidate on revocation, and never treat one approval as authority over another screen. Extend the Homeboard player/phone API with a random, opaque playback instance identifier returned only to an authorized session when a load is accepted. Status returns the active instance identifier without exposing the file URL; controls include the expected instance identifier and are checked atomically at the player at execution time. Refuse stale IDs without stopping or controlling a replacement, even if titles match. Do not rely on `StreamTitle.matches` or a check followed by an unguarded stop. Define authorization, expiration, idempotency, UI-thread ordering and behavior across player restart; test two independent phone sessions and same-title replacement. Only explicitly user-selected screens may be loaded.

**Cast ownership and feasibility.** First build a disposable Android spike that discovers two named physical Cast receivers and runs two independent connections concurrently, with no additional server and no direct-device test fallback. Evaluate an officially supported API first. If a compatible maintained library or independent protocol adapter is needed, pin its exact version/source and audit licensing, device identity/authentication, receiver status and ownership semantics, cleanup, Android compatibility and maintenance. Do not silently replace CAF with deprecated APIs or an unreviewed TLS implementation. Record candidates, evidence and the selected approach before product wiring. The adapter must independently load, observe status, pause, seek, stop and disconnect; preserve the receiver app session and [media session ID](https://developers.google.com/cast/docs/media/messages) from the actual load, verify ownership again for each control, and refuse to stop a different sender's replacement. Test same-title reload, stale callbacks and a receiver replacement. If the spike cannot demonstrate this, keep multi-Cast unavailable and record the exact limitation; do not present a mock connection as a working group. Single Cast plus independently approved Homeboard targets remains a separate testable combination, not a substitute for the requested multi-Cast outcome.

**Android lifecycle.** Own discovery only while needed, preserve URI permissions according to their actual grant, and keep the foreground notification and network/file resources for the user's session. Handle screen lock, activity recreation, revoked permissions, connection loss, service stop and process death without inventing recovery. Check the target SDK and foreground-service restrictions at implementation: [Android's timeout rules](https://developer.android.com/develop/background-work/services/fgs/timeout) apply to dataSync services when targeting Android 15 or later. They are not evidence that current target-34 behavior is identical. Do not promise unlimited background playback.

## Build order

1. **Prove receiver connections and ownership.** In a bounded spike, compare the documented Cast options and any candidate adapter; test two independent Cast devices, isolation and receiver replacement. In parallel with implementation sequencing, specify and test Homeboard's per-player ownership ID and conditional controls. Do not commit private URLs, tokens or media.
2. **Independent runtime.** Implement the controller, receiver adapters and per-target endpoint ownership; reuse and extend the existing broadcast classes where appropriate. Provide explicit per-screen states, bounded retry/timeout, partial failure, stale-callback rejection, URI and lifecycle cleanup. Integrate it into `StreamService` behind the existing one-screen route first; verify no regression before enabling group UI.
3. **Group phone workflow.** Update `StreamActivity`, device approval/selection, accessible per-screen list and group transport based on the mockup. Support add/remove, reference timeline, queued startup seek, retry, partial failure, busy-screen confirmation and Stop all. Update notification, English and Thai together. Do not store transient authorization in ordinary saved UI state.
4. **Measure and deploy.** Use `task build-image` as needed, `task check`, `task build`, `task bundle`, and the versioned `task deploy` fleet workflow. Use complete coordinator-owned automated sessions; a user-led end-to-end test can directly exercise the ordinary product flow. Record each separately. Do not claim simultaneous picture/sound, synchronization or endurance from a mock or isolated transfer test.

## Acceptance

- Unit/integration: two Cast fakes and two independently approved Homeboard fakes; mixed group, separate endpoint tokens/peers and concurrent ranged reads; join/add/remove; one timeout or rejected load; retry; group controls; newest queued seek and paused state; slow peer isolation; stale callbacks and command generations; same-title replacement and conditional stop; expiry/revocation; service recreation; low space, inaccessible file, process death and complete cleanup. Verify that unrelated sessions are not controlled or stopped.
- Physical: Pixel + kitchen Nest + Cast1 and separately Pixel + two paired Homeboard receivers, then mixed targets. Confirm simultaneous picture and sound on each, pause/resume, forward/back seek after readiness, add at observed position, remove without affecting others, take over one screen, reconnect, Stop all and resource cleanup. Measure position drift and network behavior; report each result rather than promise synchronization. Use Cast2 only if a second Chromecast is specifically needed.
- Context: lock/unlock the Pixel; notification controls; Wi-Fi loss and restoration, device loss and session replacement; inaccessible or unsupported file; per-device approval expiry, screen rotation, large text, TalkBack, English/Thai, and no accidental token disclosure. Confirm existing single-screen Cast and Homeboard behavior.
- Review artifacts: completed spike and dependency/security findings, reproducible container results, numbered APK/source/hash, coordinator receipts where applicable, private evidence and user observations. Record remaining failures in this plan and TODO.

**Will, 14 December:** show mute/unmute icons, and show volume controls only when the named screen can actually be controlled. The next build incorporates these changes. Cast2 may be selected via Google Cast or paired Homeboard; only the Cast route currently has volume code. Actual Cast2 volume behavior remains unverified.

**0.1.318 build:** the phone control includes volume slider, reported level and mute/unmute with speaker icons for selected Cast receivers and individually paired Homeboard screens. Controls are hidden when unavailable. The Homeboard phone API uses the Android media stream, so actual TV and external audio-system behavior needs testing; volume on future multi-screen groups remains unimplemented. The focused phone API tests cover authorization, valid commands and input bounds. Device rollout and real-volume acceptance are separate.

**0.1.318 verification:** `task check` passed, including the complete Android unit suite and lint. Pixel and Cast1 installs completed. Tablet `J‑cc99bd7be37c` and Cast2 `J‑e56a5f6688cd` failed `install-over-foreground`; Cast2 retry `J‑375f14567918` failed the same way. Exported receipts are under `artifacts/deployments/0.1.318/`. Neither failed install changed its device. No physical volume-control acceptance has been performed.

**Cast2 retry:** `J‑f3429205f3e4` verified the installed 0.1.318 APK hash. Its separate foreground launcher verification remains queued during personal use; installation and launcher verification are distinct. The physical volume flow has not yet been verified. Private receipt: `artifacts/deployments/0.1.318/cast2-final-evidence/`.

**Paired Cast2 volume, 14 December:** Will reports that the phone slider immediately resets and the sound stays unchanged, including when trying mute. The phone refresh can overwrite an in-flight change with an older reported value. The receiver currently controls Android `STREAM_MUSIC`; whether that command is accepted or changes this HDMI audio path has not been established. Diagnose both command delivery and actual output, show pending and failure truthfully, and verify picture/sound and volume on the physical device before calling this fixed.

**Cast2 diagnosis:** Read-only coordinator inspection `J‑342caf08e6d9` completed with health ready; private evidence is under `artifacts/diagnostics/cast2-volume-inspect/`. Android audio logs recorded Homeboard STREAM_MUSIC set-volume and mute requests at the time of Will’s test, so the phone-to-TV command path reached AudioManager. Its audio dump reports `mUseFixedVolume=false` but HDMI device `0x400` is in `mFullVolumeDevices`, with STREAM_MUSIC routed to HDMI and the HDMI volume at 25/25. Thus the app-wide `isVolumeFixed()` check did not detect that this output uses full-volume behavior. This supports the output-path explanation; it does not prove the separate phone refresh race. Investigate player-level volume/mute for the Homeboard video player as a controlled fallback, preserving no-transcoding and testing passthrough, audio track changes, lifecycle, restoration and limits. Do not change device-wide HDMI/CEC configuration. Validate actual audible volume and mute with Will.

**Player-volume fix:** The paired Homeboard path controls the open video player’s software playback volume rather than Android system volume; labels distinguish playback volume from Cast receiver volume. Mute stores the previous nonzero player level for Unmute; a player that cannot report volume does not advertise controls. The phone holds the requested slider position while the command is pending, ignores older poll responses and reports failures. The original media is not re-encoded. This is a proposed fix until the numbered build and audible Cast2 checks pass; passthrough and track changes also need validation.

**0.1.319 rollout:** `task check` passed, including Android tests and lint. Pixel, Cast1 and tablet installation jobs completed; Cast2 job `J‑870b989ab54d` verified the identical installed APK, with foreground launcher verification queued during personal use. The focused `PhoneVideosTest` passed the player-volume and authenticated API checks. This does not establish that libvlc volume works audibly on Cast2 or with passthrough; user-led acceptance remains open.

**User-led Cast2 acceptance:** Will reported that volume and mute work from the Pixel with paired Homeboard playback on 0.1.319. This confirms the basic audible controls; unmute restoration, passthrough, other audio formats, Cast/Nest volume and lifecycle cases remain to be verified.

**Built-in Project Room Cast receiver:** Will reports that the controls appear but do not change the TV sound. He clarified that this is the TV’s built-in Cast interface, separate from the HDMI Chromecast (Cast2). The earlier Cast2 HDMI full-volume finding does not establish the cause here. A later passive Pixel capture showed the Project Room Cast session disconnected and the stream ended; it did not capture the failed command or receiver status. The current phone implementation uses Cast receiver-level `CastSession.setVolume` and `setMute`; Google also exposes media-stream volume through `RemoteMediaClient`, which is a candidate to test when the receiver advertises support, not yet an established fix. Compare acknowledgments, receiver-level and stream-level state, and actual sound without silently affecting unrelated sessions. Preserve Nest behavior and do not claim success before a user-led audible test. Private capture: `artifacts/diagnostics/project-room-phone/`.

**Built-in Project Room volume, user-led diagnosis:** Will reports that the phone’s receiver-volume value stays changed but the TV sound does not change. Trial a distinct Cast media-stream volume and mute path when the active, owned receiver session advertises both commands; display its reported playback volume and process command acknowledgments. Keep receiver-level controls as the fallback where stream controls are unavailable, including when no media is active. Preserve session ownership and existing Nest behavior; do not set both levels or claim the trial works until Will hears the result on Project Room. The TV’s built-in receiver is separate from Cast2’s HDMI Homeboard player.

**0.1.320 trial:** Cast playback uses the media stream’s volume and mute when the current owned media advertises both commands. It waits for receiver status after the command and times out with an error; receiver-level controls remain the fallback otherwise. Pixel, Cast1 and tablet installs completed; `task check` and the focused capability/ownership test passed. Actual Project Room sound, capability selection and the Nest regression remain unverified. The Cast2 Homeboard player-volume fix remains separate.

**Project Room user acceptance:** Will reported that the 0.1.320 playback-volume trial works on the TV’s built-in Project Room Cast receiver. This is user-led confirmation of the reported volume issue; detailed mute/unmute, device capability, Nest and interruption regression checks remain open.
