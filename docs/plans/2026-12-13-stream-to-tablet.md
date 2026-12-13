# Stream to a tablet

**Status: shared receiver available after tablet phone-pairing; tablet playback acceptance pending.** Will wants every source that can be streamed from the phone to the TV to work the same way on the tablet. The tablet is a destination alongside the TV, not a separate, reduced streaming feature.

## Outcome and scope

From the Pixel, choose the Lenovo tablet wherever a TV is currently offered and stream from every source that the existing phone-to-TV flow supports. Preserve the same source choices, playback and recovery behavior on both destinations; adapt controls to touch and screen size. Confirm the actual source inventory in code and the [phone streaming plan](2026-12-13-stream-from-phone.md) at implementation time, including file sharing and any other implemented entry points. Do not claim planned or unsupported sources already work. A source added later must work on both destinations, or explicitly explain a device-specific limitation.

The [multi-device investigation](../investigigations/2026-12-13-casting-to-multiple-devices.md) identifies that the current receiver link is only armed on TV devices. The tablet already has the video player but has not been verified as a streaming target. Synthetic network throughput is not proof of video playback. Independent streams to several targets and synchronization are separate work; this plan requires choosing either one tablet or one TV for a stream and must not regress TV use.

## Experience and design filter

Applying the [shared Alan Cooper design filter](/home/will/docs/howtos/alan-cooper-design-filter.md): the provisional primary user wants to watch a chosen video on the device at hand without learning a second workflow. Connect the phone to the tablet using its Home code, choose a supported source on the tablet’s page, and see playback start. Show the selected destination and connection state; offer the same play, pause, seek, stop and recovery options as for TV where the source supports them. On the tablet use touch-accessible controls, readable sizing, TalkBack labels, English and Thai, and preserve the player's existing Back behavior. A disconnected sender should produce a clear retry or return path, retaining useful position where possible. The phone must be able to find and send to the tablet. Reuse the existing phone-to-TV connection experience for the tablet; whether a separate approval or pairing step is actually needed is an open implementation question, not a decided requirement. Avoid repeated setup and preserve the same ease of use as the TV.

Before implementation, make screen mockups for destination selection, tablet approval, playing and disconnected states, and update the workflow diagram below to match the chosen design. Walk through first use, repeat use, interrupted playback and accessibility against the shared filter. Do not introduce a new widget; if one becomes necessary, its plan must include richer full-screen content and restore behavior.

```mermaid
flowchart LR
  A[Scan tablet or TV Home code] --> B[Open connected device page]
  B --> C[Choose a supported source]
  C --> F[Start playback]
  F --> G[Control playback on phone or destination]
  G --> H{Connection interrupted?}
  H -- Yes --> I[Explain and offer recovery]
  H -- No --> J[Stop or finish]
```

## Device connections

```mermaid
flowchart LR
  S[Phone: choose source and destination] -->|paired control| T[TV: Homeboard player]
  S -->|paired control| L[Tablet: Homeboard player]
  S -->|media stream| T
  S -->|media stream| L
```

Only the connected destination receives a stream in this plan. The inventory will determine the actual transport for each supported source.

## Implementation sequence

1. Inventory each actual phone-to-TV source and its entry, pairing, transport, lifecycle, controls and error paths. Make a parity matrix in the implementation record, including sources that are only planned. Identify any dependencies on TV-only UI, address or lifecycle assumptions.
2. Design an explicit tablet receive mode using the existing phone-to-TV connection and receiver infrastructure where feasible. Determine what authorization the existing flow actually needs and apply it consistently to the tablet. Scope network exposure to the intended session, expire or revoke access, avoid exposing tokens in logs, and stop listeners and release resources when the session ends. Verify Android background, screen-lock and process lifecycle behavior rather than assuming a TV foreground rule applies to a tablet. No household credentials are embedded.
3. Generalize destination discovery, selection and command handling without duplicating source adapters. Route tablet playback through the existing player and retain per-destination state. Preserve TV behavior and support repeat connections, cancellation, unavailable targets and sender disconnects. Do not promise source format support beyond what the receiver can actually play.
4. Complete the touch design and state handling, then update user guidance and the source parity matrix. Keep magnet sharing consistent with the [magnet plan](2026-12-10-magnet-sharing.md); no direct torrent-file sharing.

## Acceptance

- Each currently working phone-to-TV source is exercised from the Pixel to the Lenovo tablet, and compared with the same source on Cast1. Record source, file or URL fixture, expected controls, actual result and any limitations; future sources are tracked separately.
- On the tablet, initial and repeat connection, any applicable rejection, disconnect, retry, seek, pause, resume, stop and end-of-media work or show an actionable, accurate failure. Test screen lock, app backgrounding, network loss and sender departure; verify resource cleanup and no unexpected access after session end.
- Touch, landscape/portrait, large text and TalkBack controls are usable. TV remote operation and existing TV streaming remain intact.
- Run the project's containerized checks and build. Deploy a newly numbered identical build with `task deploy`; follow the coordinator devices, queue, complete job and evidence workflow for Pixel, tablet and Cast1. Record physical results and restoration separately from automated checks. Do not treat a synthetic transfer or install as playback acceptance.

## Decisions and remaining evidence

Receiver discovery and any authorization details depend on the current implementation inventory. The Chromecast coordinator is not a product component, connection method, or runtime dependency. The separate shared-device test workflow is mandated by the project contributor instructions; no coordinator is involved in ordinary use. Measure actual source coverage and LAN reachability before committing to a transport design; investigate failures without direct-device fallback. The plan does not require a separate tablet app, conversion service, synchronized multi-room playback or a new dashboard widget. Any limitation discovered for a particular source or device must be recorded and resolved or explicitly accepted before claiming parity.

## Implementation design review

The merged tablet phone-pairing change exposes the same `PhoneVideos` endpoints as TV, including direct URL, phone-served streaming and send-then-play. The phone opens the stream activity from the connected device's page; it does not select from a separate device list. Keep that familiar flow: scan the tablet's Home code, open **Play on device**, then choose a source. The same player and control endpoints are used for TV and tablet. The browser preview illustrates the connected state and the existing playback workflow; retain the current layouts and make destination wording device-neutral in English and Thai. The diagram above describes connection from the paired page rather than an unbuilt device picker. Verify the actual tablet lifecycle and playback before claiming parity.

**Implementation record, 2026-12-13:** tablet pairing commit `cbe5473` already starts the same phone editor and video receiver on the tablet. Its URL, copied-file and phone-served-file paths share the TV implementation; the Android app link carries the connected device address, session and name. The streaming and video-page text now describes either destination in English and Thai. Browser fixtures exercise a tablet-named destination. Physical tablet playback and lifecycle/rotation acceptance remain open; source inspection and browser fixtures do not establish those results.
