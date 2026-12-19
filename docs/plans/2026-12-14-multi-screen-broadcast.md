# Broadcast a phone video to multiple screens

14 December 2026 · Design and implementation plan · [Interactive phone mockup](2026-12-14-multi-screen-broadcast/index.html)

**Goal:** Will selects a video on the Pixel, chooses several named Nest, Chromecast and paired Homeboard screens, and plays the same video on all of them. He can see each screen's actual state, add or remove one while the others continue, and use group playback controls. This is one video sent independently to several screens, not a claim of synchronized playback. The design builds on [phone-to-Nest](2026-12-14-phone-to-nest.md) and supersedes its Phase 2 detail where they differ. Will revoked the no-retranscoding restriction on 14 December; compatible remuxing remains an option, and transcoding may be considered when needed. The [MKV plan](2026-12-14-mkv-conversion.md) describes the current implementation, not a prohibition on future encoding.

**Next step:** [Add a screen to a video that is already playing](2026-12-17-add-screen-while-streaming.md) (plan, 2026‑12‑17) makes every stream use this multi-screen code and replaces the separate group page.

## Baseline and evidence

Build 0.1.316 streamed to one selected Cast or paired Homeboard screen. Will played a video from the product phone UI on the kitchen Nest. The earlier independent-Cast probe exercised two separate direct Cast connections at once, loading a phone-hosted fixture and issuing separate pause, seek and play commands; the basic multi-session feasibility question was already tested. The probe is debug-only and uses deprecated Google Play services Cast v2 APIs, so it did not provide a product workflow or settle ownership, replacement, cleanup, maintenance or real-file acceptance. A separate coordinator-owned experiment showed two Homeboard receivers playing one Pixel-hosted fixture during an overlapping interval. `StreamBroadcast` and `StreamBroadcastServers` model independent states and restricted endpoints; the paired Homeboard group route was later connected in 0.1.329. A seek immediately after Cast startup has previously failed. Status on the existing Homeboard phone API identifies the current video by title, which is insufficient to establish ownership when a different playback has the same name.

The [Google Android sender guide](https://developers.google.com/cast/docs/android_sender/integrate) and [CastSession reference](https://developers.google.com/android/reference/com/google/android/gms/cast/framework/CastSession) document the current managed Cast session; they do not expose multi-session group management through CAF. The earlier two-device probe demonstrated that separate direct Cast connections can control separate video receivers concurrently, so feasibility is not an open blocker. The [v2 migration guide](https://developers.google.com/cast/docs/migrate_v2/android_sender) recommends CAF and marks `RemoteMediaPlayer` deprecated; using independent v2 connections in the product therefore carries a maintenance/API risk that must be recorded and tested. Google’s audio stream expansion is not proof that a group can show video on multiple displays.

## Design review: Alan Cooper filter

Apply the shared [Alan Cooper design filter](/home/will/docs/howtos/alan-cooper-design-filter.md). Primary profile: Will, using his phone on the household network, wants to start the same video on named screens without repeating file selection and to know which actually play. His successful one-screen playback and request for multiple screens are observed; timing, capability and concurrent use are assumptions to measure. Secondary needs: a household member may take over one screen, the phone can sleep, and a paired Homeboard screen may require fresh approval.

Scenarios: select video and several screens; add Kitchen during playback; remove Bedroom only; retry a failed screen; pause, seek or stop the group; cope with another sender replacing one receiver or the phone losing network. A screen that is busy requires an explicit decision before it is taken over. The chosen file and remaining receivers survive a partial failure. No invented success while waiting for an acknowledgement. List real screen names, with both text and accessible indicators for each state. No addresses, tokens, codec jargon or coordinator concepts in the normal flow.

### Findings and design decisions

| Severity | Current behavior and cost | Proposed response and acceptance |
|---|---|---|
| Blocks goal | The phone has one selected receiver, so Will cannot start the same video on Kitchen and Bedroom together. | Select named screens once and use one explicit **Play on N screens** action. Confirm picture and sound on every selected screen. |
| Blocks goal | The working single-screen app and multi-screen experiment used separate paths. The earlier Cast probe established concurrent connections but was not the product sender. | Reuse the proven independent-connection approach behind the product group controller. Confirm every selected receiver independently reports the loaded media and keep partial failures visible. |
| Substantial risk | Another sender can replace playback; the existing Homeboard check compares titles, so even the same filename can represent someone else's playback. | Bind control and cleanup to an observed playback instance, with atomic conditional controls. Verify same-title replacement leaves the new playback alone. |
| Substantial friction | One slow screen can leave the user unsure whether the others started. | Report each observed state and allow per-screen retry or removal. Exercise one failure while other screens continue. |
| Substantial friction | A receiver can open the Cast screen and still reject or fail the media load; the old sender ignored `LOAD_FAILED` and could wait 30 seconds before showing a generic failure. | Treat Cast load-error messages and `IDLE` with an error reason as a per-screen failure, explain that this display could not play the video, and keep other screens running. Verify the receiver error is captured and reported. |
| Substantial risk | A single shared timeline can suggest every screen is at the same position. | Name its reference screen, show pending and partial seek results, and measure drift without promising synchronization. |
| Substantial friction | Adding or removing a screen could restart or stop the others. | Add at the confirmed reference position; scope Remove to that screen and state the consequence. Test both while the remaining screens play. |
| Substantial risk | Homeboard screens require separate approvals and busy screens may belong to someone else. | Request each screen's approval and an explicit replace decision for busy playback; retain the chosen file and other screens when either is declined. |
| Polish and access | Status conveyed only by color or a small control is hard to use on a phone. | Pair readable status text with indicators, provide accessible names and touch targets, and test TalkBack, large text, rotation and English/Thai. |

**Walkthrough:** On first use Will shares a file, chooses Kitchen and Bedroom, and presses Play; each row advances only on receiver evidence. On a later use he can select a known available screen without entering an address. If Kitchen fails, Bedroom remains playing and Kitchen offers Retry. If another sender replaces Kitchen, the row says Taken over and Stop all leaves that replacement alone. The mockup illustrates these states; its state-switching buttons and example names are demonstration controls, not a working product or usability evidence.

**Review limits:** The mockup now includes busy-screen confirmation, expired approval, adding while paused, queued and failed seeks, the unavailable-position decision, all-screen failure, lost file access and network loss. These are illustrative states and remain to be reviewed with Will, particularly the reference label, partial-result wording and recovery actions. They are not evidence of implementation, playback or usability. The mockup's state switcher demonstrates examples rather than simulating real device sessions.

**Approval acquisition review:** Applying the same [Alan Cooper filter](/home/will/docs/howtos/alan-cooper-design-filter.md), Will needs a clear way to connect a Homeboard screen that is not already in the chooser. The mockup now shows instructions for opening that screen's paired phone page, a checking state, and an identity-change recovery state. The screen is not selectable until its own approval and identity are checked. The chosen file and other screens should survive the round trip where their grants and sessions remain valid; if they do not, explain the loss and let Will choose again. Acceptance must exercise returning from each screen's phone page, two separate approvals, expiry and identity change, rotation, process death and accessible wording. This is a design example, not evidence that the phone workflow is implemented or usable.

**Paired-screen rollout review:** Build 0.1.329 exposes the Homeboard-only group path. The current implementation adds discovered Cast receivers to the same initial chooser and add-screen flow, using one direct connection and restricted media endpoint per receiver. The mixed route remains incomplete until current-source checks and physical multi-Cast/mixed-screen tests confirm independent start, controls, ownership and cleanup.

**Disposition: conditional.** Basic simultaneous Cast feasibility was established by the earlier probe. Product integration, per-screen ownership, secure pairing and physical acceptance remain open until the product sender is exercised on real receivers. Large text, TalkBack, English/Thai, rotation and phone lock are acceptance checks, not assumed outcomes.

## Interaction

See the [interactive mockup](2026-12-14-multi-screen-broadcast/index.html) for selection, startup, playback, failure and removal. It is illustrative, not a device capture.

### Volume from the phone

Will, 14 December: phone volume control is especially important for the Nest and also needed for other screens. Apply the [Alan Cooper filter](/home/will/docs/howtos/alan-cooper-design-filter.md): Will wants to adjust the sound of the named receiving screen without finding its remote; a visible **Volume · Kitchen display** control belongs beside playback controls. Show the actual reported level and mute state, support accessible volume down/up, a slider and mute/unmute, and do not confuse receiver volume with phone speaker volume. Show volume controls only while the selected receiver is connected and supports volume; hide them when unavailable. Reconcile changes made by another remote. Use speaker icons with text labels for Mute and Unmute. Do not silently reset volume when playback starts or stops. Physical volume buttons should follow the Cast SDK's existing behavior and must not cause a second change.

**Implementation record, 0.1.317:** the phone has a volume slider and mute control for its connected Cast screen; the reported receiver level is displayed. Paired Homeboard volume and multi-screen volume remain unimplemented. The Pixel install retry `J‑d7d39dee7e71` verified the APK hash but the overall job failed `install-foreground-changed`; launcher and actual volume behavior remain unverified. Cast1 installation succeeded; the tablet install failed `install-over-foreground`. The source and build exist, but do not count physical volume acceptance until tested.

**Implementation record, 2026‑12‑19 (0.1.351):** the 0.1.317 sentence above is out of date. Per-screen volume is built: every row in SCREENS has its own slider, percentage and Mute/Unmute with speaker icons, for Cast screens (the video's own volume where the receiver has one, else the device's) and paired Homeboard TVs (player volume); controls hide when a screen is not ready or reports no volume. A new video reset a turned-down Cast screen to 100 %; the fix and the remaining device checks are in [the volume checks plan](2026-12-19-stream-volume-checks.md).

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
    B -->|Connect Homeboard screen| H[Open its paired phone page and approve]
    H --> V[Check that screen's identity and approval]
    V -->|Available| B
    V -->|Expired or changed| E1[Explain how to reconnect]
    E1 --> B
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

**Controller work in progress:** `StreamBroadcast` retains the newest absolute seek and play/pause intent while a receiver is connecting or buffering, dispatches them when that receiver reports ready, and marks an undelivered startup seek expired after 30 seconds. A newly added screen inherits the group's last play/pause intent. Snapshots distinguish queued, dispatched, unconfirmed, expired and failed seeks; dispatch alone is never proof of arrival, and an unconfirmed dispatch times out after 20 seconds. Timeouts are evaluated on a snapshot or receiver update; service integration must schedule updates so a quiet screen's expiry becomes visible promptly. Failed receiver callbacks are terminal, and the controller refuses more than eight entries. These paths are unit-tested with a controllable clock; observed-position acknowledgement, per-screen completion, reference selection and service/UI integration remain open.

**0.1.324 controller rollout:** `task check`, the container debug build and `task bundle` passed. Cast1 install/launch J‑4c20e5b063ef and tablet install/launch J‑67bc422d1e1b completed. Pixel install J‑95f410cd2401 failed `transport-unavailable`; coordinator readd J‑e09b76f63652 recovered device health. Retry J‑902a4fc6ecc1 verified the installed APK but failed `install-foreground-changed`. The frozen APK SHA-256 is `067a01399c16a51eeab231ecdf64328d4958d8d52c931ef76a50f8c8d61d6a7f`; receipts and retry evidence are under `artifacts/deployments/0.1.324/`. The original fleet deployment failed for the Pixel; neither install verification nor controller unit tests establish physical multi-screen playback.

**Source and endpoints.** Each receiver gets a fresh unguessable expiring URL, restricted to that receiver's verified local address, with independent source handle, byte-range reads and lifetime. Validate address changes before retrying; do not weaken peer checks for discovery or NAT. Keep bearer URLs and session credentials out of logs, intent extras visible to other apps, crash reports and public screenshots. A selected MKV may be prepared once into a finalized private file, then opened separately for each endpoint; retain it until the last reader closes. Explain incompatible files and tracks without discarding subtitles, HDR or audio silently. Bound storage, file descriptors and capacity, check concurrent reads, and clean temporary output after cancellation, process death and the last reader. The result must never be removed while another target is reading it.

**Homeboard ownership.** Obtain a separate live approval for each target through its own existing pairing flow. Keep credentials out of ordinary preferences, exports and links; bind each to device identity and session expiry, invalidate on revocation, and never treat one approval as authority over another screen. Extend the Homeboard player/phone API with a random, opaque playback instance identifier returned only to an authorized session when a load is accepted. Status returns the active instance identifier without exposing the file URL; controls include the expected instance identifier and are checked atomically at the player at execution time. Refuse stale IDs without stopping or controlling a replacement, even if titles match. Do not rely on `StreamTitle.matches` or a check followed by an unguarded stop. Define authorization, expiration, idempotency, UI-thread ordering and behavior across player restart; test two independent phone sessions and same-title replacement. Only explicitly user-selected screens may be loaded.

**Ownership groundwork, 0.1.321:** the authenticated phone API assigns an opaque identifier to each accepted load; the player reports its current identifier and checks a supplied expected identifier on its main thread immediately before transport or volume actions. The single-screen sender retains the accepted identifier and uses conditional controls and stop, and ignores a delayed control response for an old instance. The ordinary paired phone page can still control the currently open player without claiming broadcast ownership. Container tests cover two separately approved sessions, replacement by the same title, rejected stale seek/stop/mute and the actual player activity receiving a replacement intent. `task check` passed and the APK was built; physical single-screen regression, process death and multi-screen behavior remain unverified. This does not implement receiver adapters or group controls.

**0.1.321 rollout:** `task check`, focused phone/player tests, `task build` through deployment and `task bundle` passed. The frozen APK SHA-256 is `9bec208567544ec315399b0e134e21ec10f46a1d305e063d3e857e65c3671ffd`. Cast1 install/launch job J‑be2b8ab34161 completed. The Pixel's install jobs J‑56c0d691889b and J‑70cbe0fa7677 verified the installed APK but failed `install-foreground-changed`; health was ready and neither is a successful full job. Tablet install J‑271b81e228f8 failed transport; coordinator readd J‑0bf21326b86a recovered it and same-APK retry J‑524e4d3070cf completed with settings restored. Receipts are in `artifacts/deployments/0.1.321/`. None of these results proves actual phone-to-TV playback.

**Paired receiver groundwork:** `HomeboardBroadcastReceiver` uses a separate serial network worker per screen, checks the returned playback identifier for controls and stop, coalesces queued controls, releases its endpoint and reports observed player readiness. Its conditional load reserves the observed player on the main thread; a later takeover invalidates the reservation, and stopping while the load is pending cancels it. Tests exercise isolation, refused busy and changed screens, conditional stop after replacement and the authenticated phone API. At this checkpoint the adapter was not wired into the app. The new player `ready` status is evidence of player readiness, not proof of visible picture or audible sound.

Conditional load and control use distinct API paths so a receiver that lacks them rejects the request instead of ignoring an ownership condition. Reservations expire and recheck the phone's live approval at launch. The existing single-screen paired sender now uses conditional control and volume paths as well; sender and paired receiver must both have the current protocol. Physical regression and authorization-expiry checks remain open.

**0.1.322 rollout:** container `task check`, the debug build and `task bundle` passed. Cast1 install/launch J‑46bf91640be1 and tablet install/launch J‑fc4039cf06c7 completed. Pixel install J‑85bd06184932 verified the installed APK but the overall job failed `install-foreground-changed`; health was ready. The frozen APK SHA-256 is `766810af62adcbd87d4775efd43ee28ecc87d285dbd56c42dc7873330591a856`; receipts are in `artifacts/deployments/0.1.322/`. The fleet deployment command reported failure for the Pixel and does not establish playback acceptance.

**Cast ownership and feasibility.** The earlier two-device probe already demonstrated concurrent independent Cast video sessions; do not repeat that as an unanswered feasibility question. Reuse its direct-connection and per-target-endpoint pattern while auditing current CAF options, deprecated API exposure, licensing, identity, receiver status and maintenance. The product adapter must independently load, observe status, pause, seek, stop and disconnect; correlate its first owned [media session ID](https://developers.google.com/cast/docs/media/messages) with its own load response, verify ownership again for each control, and refuse to stop a different sender's replacement. Test same-title reload, stale callbacks and receiver replacement. Keep the mixed Cast/Homeboard workflow disabled until its real adapter is wired, then test it on devices.

**Candidate review, 14 December:** Google's [session manager](https://developers.google.com/android/reference/com/google/android/gms/cast/framework/SessionManager) exposes the current managed Cast session; its [older Cast API](https://developers.google.com/android/reference/com/google/android/gms/cast/Cast.CastApi) is deprecated. The Apache-2.0 [DigitalMediaServer Cast-API](https://github.com/DigitalMediaServer/Cast-API/tree/d584648058b4711c59b352bfe6d96c4b7c4d6d4c) has independent Java connections, but at that revision its [channel](https://github.com/DigitalMediaServer/Cast-API/blob/d584648058b4711c59b352bfe6d96c4b7c4d6d4c/src/main/java/org/digitalmediaserver/cast/Channel.java) installs a trust-all TLS manager and checks only whether the device-auth reply reports an error; it does not validate the returned chain or signature there. Do not integrate it as-is. [Chromium's protocol documentation](https://github.com/chromium/openscreen/blob/main/cast/docs/protocol_flow.md) describes device authentication after TLS. [chromiacast](https://github.com/pronkproject/chromiacast) describes authenticated receiver connections and has MIT-licensed original code, but is a Rust streaming library: Android integration, exact pinned revision, default-media-receiver controls, license notices and hardware interoperability still require investigation. This review predates the successful independent two-receiver probe recorded above; concurrent Cast video sessions are feasible. The probe result does not settle product ownership, replacement, cleanup or maintenance, and it is not a coordinator playback dependency.

At chromiacast revision [`65a398c7fe1b0b65c5fe9e3455f047eae5b50631`](https://github.com/pronkproject/chromiacast/tree/65a398c7fe1b0b65c5fe9e3455f047eae5b50631), the public [control interface](https://github.com/pronkproject/chromiacast/blob/65a398c7fe1b0b65c5fe9e3455f047eae5b50631/src/control/mod.rs) exposes authenticated connections, receiver status, launch, app stop and mirroring negotiation, but not default-media-receiver load, seek or pause methods. It therefore needs a reviewed media-channel extension and an Android bridge before it can serve this feature; those are unimplemented, and the revision is a research reference rather than a selected dependency.

**Independent Cast probe:** `IndependentCastProbeActivity` was a debug-only feasibility experiment, not the product sender. It used two distinct receiver connections and separate peer-restricted endpoints, correlated each returned media session with its own load, and exercised separate pause, seek and play controls. This established basic concurrent Cast video-session feasibility. It used deprecated Cast v2 APIs; product ownership, busy/replacement behavior, cleanup, current-device reliability and supported API maintenance remained for the real app integration to solve. The coordinator request at [chromecast-coordinator/docs/requests/2026-12-14-phone-cast-multi-device-session.md](/home/will/chromecast-coordinator/docs/requests/2026-12-14-phone-cast-multi-device-session.md) concerns coordinator-owned automated testing across a phone and multiple receivers; the coordinator is not part of playback.

**0.1.323 probe rollout:** `task check`, debug build and `task bundle` passed in containers. Cast1 install/launch J‑7a8bbd1a0e3d and tablet install/launch J‑e3199c38f0ce completed. Pixel J‑1bb14796a17d verified the installed APK but the overall job failed `install-foreground-changed`; device health was ready. The frozen APK SHA-256 is `a202434ed43b79c20335410c8dcf48c3985efc8c1e5c0a270cb4da1131575ad2`; receipts are under `artifacts/deployments/0.1.323/`. The fleet deployment command reported the Pixel job failure. That rollout did not launch the debug probe. The independent two-receiver experiment recorded above is separate evidence that concurrent Cast playback is feasible; these install receipts establish neither product behavior nor cleanup.

**Android lifecycle.** Own discovery only while needed, preserve URI permissions according to their actual grant, and keep the foreground notification and network/file resources for the user's session. Handle screen lock, activity recreation, revoked permissions, connection loss, service stop and process death without inventing recovery. Check the target SDK and foreground-service restrictions at implementation: [Android's timeout rules](https://developer.android.com/develop/background-work/services/fgs/timeout) apply to dataSync services when targeting Android 15 or later. They are not evidence that current target-34 behavior is identical. Do not promise unlimited background playback.

## Build order

**Runtime work in progress:** `StreamBroadcastRuntime` prepares each paired screen's
restricted endpoint on a separate worker, bounds queued preparation, and releases each
source independently after that receiver stops. Removing a screen during preparation
does not cancel the others. `StreamService` can now own this runtime through a
non-exported, in-process binder: a foreground session holds the selected URI grant
and resources until its receiver cleanup completes, with a bounded stop timeout.
Failed conditional stops and ambiguous loads are reported as unconfirmed. The phone
workflow does not use this interface yet. Independent Cast transport, group UI,
timeline and per-screen volume, and physical acceptance remain open. The runtime's
loopback tests are simulations, not evidence of device playback.

**Timeline and volume work in progress:** the group controller retains observed
positions and a named, fresh reference. An addition may join that position and the
current pause intent; if no fresh reference exists, the caller must offer a choice
instead of inventing one. A seek is marked arrived only after the paired screen
accepts it and subsequent position observations satisfy the arrival rule. Each
paired screen independently reports and controls owned-player volume, with command
generations that reject stale replies, bounded pending state and capability-based
visibility. These are internal APIs; the chooser, timeline and volume rows are not
yet exposed by the phone workflow. Tests use simulated receivers and do not prove
physical picture, sound or synchronized playback.

**0.1.327 timeline and volume rollout:** Full container `task check`, focused
controller/receiver tests, debug assembly and release bundle passed. Cast1
J‑e989652b7a3c and Pixel J‑efe06d855223 completed installation of APK SHA-256
`a9c48d4e69e0e6fe1981bdce09c676cdf7126d479f7356125b441586759e8d58`.
The original fleet command failed when tablet J‑c1ea6638b112 could not connect;
coordinator readd J‑679996df2286 recovered it and retry J‑c89cb60e5f3a completed
installation of the identical APK. Original and retry receipts are under
`artifacts/deployments/0.1.327/`. Simulated volume and seek tests are not physical
acceptance, and no group chooser or independent Cast adapter is enabled.

**Approval and identity work in progress:** the paired phone page passes its stable
TV ID with the existing app link. The phone collects separately verified approvals
in process memory, never in the activity's saved state; the activity clears its
retained link and retains the current approval only in memory across rotation.
Read-only status checks verify each ID and approval and refresh expiry without
extending it. A group receiver repeats the check before playback, and its
conditional load carries the ID for the receiving TV to check at request time.
Busy, expired approval, changed identity and takeover now have distinct internal
states for the future chooser and recovery UI. The underlying local HTTP channel
does not authenticate the network cryptographically; this check detects identity
changes but is not protection against an impersonator on the local network. The
multi-screen chooser and physical acceptance remain open.

**0.1.328 approval rollout:** The full container check passed, followed by a
focused approval, identity, phone API and rotation rerun with lint after the final
expired-service case; the release bundle and debug APK built. Container-based
structural checks passed for the phone link and new mockup states. The full
Chromium/WebKit phone test did not run: extracting its Playwright image failed with
`no space left on device`. Cast1 J‑ba04917f36c4 and tablet J‑a248249432f4
completed installation of APK SHA-256
`10b4614979caa18499d5c6275050922116146dfeb6856b67e9b7382478b0cd21`.
Pixel J‑b2be4bd94dc9 verified that installed hash, but its overall job failed
`device-locked` during launcher verification, so the fleet command reported
failure. Receipts are under `artifacts/deployments/0.1.328/`. No physical group
playback, browser visual acceptance or chooser implementation is claimed.

**0.1.329 paired-screen implementation:** The phone can select independently
approved Homeboard screens and a video, start and stop a group, control playback,
and add, remove or retry individual screens. Available receiver volume and mute
are per screen. The service owns the group while the phone UI is away. Focused
controller, service and phone UI tests passed in the build container; the mockup
structural check passed. Physical group acceptance, browser visual review, and
mixed Cast and Homeboard broadcasting remain open. Cast1 J‑14ace8c32800,
Pixel J‑2192f58b1724 and tablet J‑2a3b1c9c9754 installed the same APK
(`4bdcd8ea058b766712b07faf6203137e91d0b4e6f4127ba635eaf123e6383a82`);
receipts are under `artifacts/deployments/0.1.329/`. The full suite is running
in the background; the release bundle was interrupted to prioritize deployment.

**0.1.330 mixed-screen integration:** The chooser discovers Cast routes beside
individually approved Homeboard screens, and supports selecting Cast and
Homeboard targets together or adding a Cast screen during playback. Each Cast
target gets its own direct connection and peer-restricted endpoint. Cast controls
require the first media status correlated to that target's load and a fresh,
unchanged media-session ID; a receiver already running an app is reported busy
until the user chooses Replace. Stop checks receiver status before reporting
success. Per-screen Cast receiver volume is labeled separately from Homeboard
player volume and appears only when the Cast volume API reports support.

The full container `task check` passed, including Android unit tests and lint;
`task build` and `task bundle` passed. `task deploy` installed the same 0.1.330
APK on Cast1, Pixel and tablet. SHA-256:
`3d8b71794576288ddb679e4ad216aaee93b647acdcdfad30e9727ca8d190e283`. Install
jobs J‑9f7f73c7e9a7, J‑3cf54a7c9142 and J‑63958c5892e8 completed; receipts are
under `artifacts/deployments/0.1.330/`. The deploy-started background full check
is still running. No multi-target product playback has yet been physically
verified; the earlier independent Cast probe already established basic
two-session feasibility.

**0.1.331 chooser wording correction:** Updated the entry and active-broadcast
labels from Homeboard-only wording to multiple screens in English and Thai.
`task build`, `task bundle` and the deployment build passed. Cast1 J‑ff2369f70cc9,
Pixel J‑0adb9805e63d and tablet J‑e3ce9e964386 installed the same APK, SHA-256
`b5faf15d160adabffd3988cd69be00b1f6197274fef02613afce1d7610053e1c`; receipts are
under `artifacts/deployments/0.1.331/`. The deploy-started full check is running.
Use 0.1.331 for user-facing acceptance. No simultaneous product playback has
been established by the install receipts.

**15 December coordinator preflight:** The installed coordinator client and
service report 0.1.407 revision `7ce662f4`. The coordinator checkout contains
the public phone + smart-display group implementation at `61275639`, but that
slice excludes Cast1. Homeboard's Task adapter now exposes the group lifecycle;
the first submission attempt was rejected by the installed client as an unknown
operation before a job was created. No receiver or phone state was changed. Full
Pixel + Nest + Cast1 automated acceptance therefore still needs the coordinator
workflow deployed and Cast1 admitted/observed; the earlier two-receiver probe
already established basic concurrent Cast feasibility.

**15 December Nest coordinator run:** The installed coordinator client remains
0.1.407 and does not recognize the new group command, so the same coordinator
service was reached through the coordinator checkout's candidate CLI wrapper.
Group `G-7e7f4c4954b6` admitted Pixel job `J‑99f27ec0e8aa` and Nest observer job
`J‑7ea9ad032ea8`; group evidence was verified and exported to
`/tmp/homeboard-phone-cast-nest-evidence/G-7e7f4c4954b6/`. On the Pixel, Homeboard
opened `StreamActivity`. The coordinator-owned tap opened Android's file chooser,
then refused further input with `target-process-unverified` because the chooser
had displaced Homeboard from the foreground. The group aborted, both members
cleaned up, and coordinator cleanup is verified. No video was selected and
product playback on Nest remains unverified. The Homeboard Task adapter now
forwards `input:tap` coordinates for a future session. This run confirms Nest is
admitted by the coordinator group workflow; Cast1 remains the separate excluded
Android TV-profile device, and the coordinator is only a test-session owner here.

**15 December product playback report (0.1.333):** Will reports that every
selected display showed the Cast receiver icon, but no video appeared and the
receivers returned to their home screens. This is a product playback failure;
receiver launch is not evidence that the media LOAD or video rendering succeeded.
Code review found that `CastBroadcastReceiver` currently ignores `LOAD_FAILED`
messages (it only treats message types containing `ERROR` as failures), so a
receiver rejection can be hidden until the generic 30-second readiness timeout.
The source now recognizes receiver load failures and `IDLE` error/cancel reasons,
logs their bounded error code, and shows a localized per-screen message. Unit
coverage checks the explicit failure messages and the distinction between an
initial `IDLE` response and a finished playback. Full `task check` passed,
including Android unit tests and lint. This identifies and surfaces the failure;
it does not yet establish which media/receiver condition caused the physical
playback failure.

**15 December automated product test limitation:** With 0.1.333 installed on
Cast1 and Pixel, coordinator group `G-4dafda7408fa` admitted the Pixel and Nest.
The Pixel opened `StreamActivity` with the packaged debug fixture URI. The next
in-app tap navigated to `BroadcastActivity`; package, UID, process ID and process
start time stayed the same, but the coordinator's recording guard rejected the
activity-record change as `target-process-changed` before the product Play action.
The Nest observer was cancelled and cleaned up. Pixel job `J‑0dc879574e0a` then
entered `recovery-required`; automatic readd `J‑719eddba3663` connected but
reported `cleanup-unverified` after its `WfTouchScore --cancel` helper exited 137.
Evidence was exported under `/tmp/homeboard-group-G-4dafda7408fa/` and
`/tmp/homeboard-recovery-J‑719eddba3663/`. Do not count this as playback
acceptance or retry Pixel input while the coordinator recovery hold remains.
The debug test route must begin on the group screen so the coordinator can keep
its activity identity stable for the whole test session. A debug-only
`BroadcastFixtureActivity` now opens that screen directly with the packaged
fixture, avoiding the activity transition. It is not in release builds.

**0.1.333 fleet status:** Cast1 J‑d477fadb5dc1 and Pixel J‑d81e30444c8f
completed installation and verification of SHA-256
`c56ad58a8ac8258b154ab8d8ade3933a3ff9b2d8ac90a04f5c259f32eb05b6ee`. Tablet
install J‑8c8ca795a659 remains queued because the coordinator cannot reconnect
to the tablet; owned Readd J‑48fca6a9372f failed `device-not-found-on-network`.

**0.1.334 receiver-failure diagnostics:** Full container `task check` passed
after adding localized Cast load-failure handling, unit coverage for Cast error
messages, and the debug-only fixture entry point. The APK is frozen at SHA-256
`174b99ed21609ff4fd92ccd57190ce01ba93d5d9bad14a343bd8be47226f0f61`.
Cast1 install job `J‑16b2860704f2` verified that exact APK hash, but its
separate launcher-artwork verification ended `launcher-unverified`; do not use
that receipt as foreground acceptance. Pixel install `J‑b6efe8096f54` is held
by recovery-required job `J‑719eddba3663`, and tablet install `J‑9afde0ce614f`
is queued while coordinator control is unavailable. No physical playback test
of 0.1.334 has run. The coordinator-owned group test remains blocked until the
Pixel recovery hold is resolved; preserve its recovery evidence and do not
retry Pixel input.

**15 December invalid Cast status report and 0.1.335 parser hardening:** Will
reports “Invalid Cast playback status” on all three Cast rows. A coordinator
Pixel + Nest fixture session opened to the existing active broadcast state, and
the captured frame showed the same error on kitchen, Project Room and Bedroom
TV before any new Play action. The session therefore confirmed the surfaced
failure state, but did not reproduce a fresh Cast load. Its app-log artifact
contained no Cast receiver exception from the earlier session. The Cast status
parser dereferenced optional `media` metadata; it now treats that field as
optional, logs the caught exception with its stack, and has focused missing
metadata coverage. Container `task check` passed. Pixel install J‑930e1d599249
completed for APK SHA-256
`8febf7dbccb0de43396f92ee826b9440513e60e3d69d9ad69ca2c8060f66eccf` (0.1.335).
Cast1 install J‑5801216e3920 entered `recovery-required` after transport loss
and failed automatic readd J‑56d33cddac30. Nest observer J‑c339d32731c5 entered
`cleanup-unverified` when its 30-second cleanup budget expired waiting for the
group sender; Nest now requires administrator readd. Tablet install
J‑2df4812a3f03 remains queued. No fresh media load was made on 0.1.335; the
remaining acceptance needs coordinator recovery for Cast1 and Nest, then a new
Pixel + Nest run with the exception log captured during the failing status.

**0.1.325 runtime rollout:** Container `task check`, the focused runtime and paired
receiver tests, and release bundle packaging passed. The independent adapter test
loads two separate local endpoints, removes one receiver and verifies that the other
still accepts a seek. Cast1 J‑5deffd3963d1, Pixel J‑448d083003c1 and tablet
J‑d2d44d2bc152 completed installation of the same APK (SHA-256
`c568c38db04033aab20e4c8449a4c25db003a37db43352b189855487a664a862`).
The tablet connection recovered via coordinator readd J‑b58989b1a396 before its
install. Receipts are under `artifacts/deployments/0.1.325/`. The runtime is not
connected to the service or UI in that build, and no physical group playback was tested.

**0.1.326 service ownership:** Full container `task check`, focused receiver and
service lifecycle tests, debug assembly and release bundle passed. The tests cover
pending source preparation, delayed and unconfirmed stops, a stop deadline, late
cleanup and service destruction; they do not establish physical group playback.
Cast1 J‑4c80931370ff, Pixel J‑7e34bc1fc34f and tablet J‑36ca51f6ccce completed
installation of APK SHA-256
`d2adf2d0497afbbfff6d8a9a99c51c7b5f69ea5321f91064f14304dff97f4102`.
The tablet connection recovered through coordinator readd J‑b2e4624db9ca. Receipts
are under `artifacts/deployments/0.1.326/`. The previous 0.1.325 background check
reported a Java/resource mismatch after it read the next build's files mid-edit;
the clean full check above ran after those edits and passed.

1. **Carry forward prior receiver evidence and tighten ownership.** Use the earlier concurrent-Cast probe as feasibility evidence. Compare the current managed-session API and the proven direct connection approach for maintenance and ownership; test load correlation, isolation and receiver replacement in production code. Specify and test Homeboard's per-player ownership ID and conditional controls. Do not commit private URLs, tokens or media.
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

**Multicast volume report, 15 December:** Will reports that volume control worked for Nest in a multi-screen broadcast but did not work for Project Room. The group Cast adapter always sent receiver-level `SET_VOLUME`/mute through Cast API, unlike the single-screen Cast path, which selects media-stream volume when the owned receiver advertises those commands. The adapter now sends media `SET_VOLUME` with the owned media-session ID when supported, reads back the stream's reported level/mute state, and confirms from observed state; receiver-level control remains the fallback. The receiver-level poll cannot confirm a media-stream command. Focused matching logic and full container checks are required before deployment. Nest regression and Project Room audible behavior on the new group build remain physical acceptance items.

**0.1.337 multicast volume rollout:** `task check` and the focused `task broadcast:check` passed. The APK was frozen at SHA-256 `5f65fb13caf6fb4b02da7539997716b20ed91bb282b28304b05805e67c131765` from code commit `209ee96`; the version bump is commit `72b174c`. Coordinator install jobs `J‑10b365ad8acd` (Cast1) and `J‑14d48bc330ec` (Pixel) verified that exact installed hash, then ended `install-foreground-changed`; receipts and foreground evidence are under `artifacts/deployments/0.1.337/`. No corrective input was sent. Tablet install `J‑5c0d239d1472` remains queued while coordinator control is unavailable. This confirms installation on Cast1 and Pixel, not launcher or group-volume behavior. The physical Nest regression and audible Project Room group-volume result still need acceptance on 0.1.337.
