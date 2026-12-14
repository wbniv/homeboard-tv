# Streaming from the Pixel to more than one device: what it would take

13 December 2026 · Homeboard TV · research, nothing built · follows from [stream a video from the phone](../plans/2026-12-13-stream-from-phone.md)

The next Nest Hub Max experiment is specified in the [phone-hosted Cast test plan](../plans/2026-12-14-nest-hub-max-phone-stream-test.md).

Will, 2026‑12‑13: "what about casting from pixel to multiple devices? (multiple chromecasts and/or tablets and/or phone, etc)".

## Short answer

It is a moderate change, not a rewrite, **for devices that run Homeboard**, and a separate piece of work for devices that do not.

- **Homeboard devices (Cast1 today, the tablet and another phone with a small addition):** the phone can serve the same file to several of them at once. The file server already accepts many connections and reads the file in a way several readers can share. What stops it today is three single‑target assumptions in our own code: one allowed address, one token, and one stream state. Fixing those is about one stage of work.
- **Playing in step on several devices** (one film, several rooms) is the hard part. Each player keeps its own clock, so they drift. The control channel gives enough to correct the drift, but how well has **not been measured**, and measuring it is the first thing to do.
- **Devices with no Homeboard** (a Nest Hub, a stock Chromecast with no app, an iPad) cannot take our link at all. They need the Google Cast sender protocol, which accepts far fewer file types: MP4, WebM, MP3 and a few more, **not Matroska (.mkv)**. Most of Will's files are .mkv, so they would need converting first.
- **The phone's network is the likely limit,** not its CPU: every extra viewer is another full copy of the video leaving the phone.

My recommendation is in the last section: fan‑out to Homeboard devices first, with independent playback, then measure sync before promising it.

## What exists today

| Piece | What it does now | What it means for several targets |
| --- | --- | --- |
| `StreamFileServer` | A plain socket server. Every connection gets its own thread (a cached thread pool), and the file is read with positional reads on one open channel, so readers do not disturb each other. | **Several viewers already work at the transport level.** |
| Its client check | `onlyClient` is **one** address: anything else is dropped without an answer. The URL carries **one** token. | One viewer only. Needs an allowed list. |
| `StreamService` | One server, one set of static fields for the TV's address, session, file name, position and length, and one poller. A new stream replaces the old. | One TV only. Needs a list of targets, each with its own state. |
| The target's side | The TV runs a phone link (`/api/video-play`, `video-status`, `video-control`) **only when Home is on screen, and only on a TV** (`armPhoneLink` skips touch devices). | A tablet or phone as a **target** has no link running. It would need a "receive videos" setting. |
| Pairing | The paired web page hands the app **one** TV address and session by an intent. | The app has no list of targets and no way to add one of its own. |
| Stop, idle, keep‑alive | One idle rule, one Stop, one keep‑alive poll (all added on 2026‑12‑13). | Each must become per target. Stop means "stop this device" and "stop all". |

## The devices on hand

| Device | What it is | As a target |
| --- | --- | --- |
| ▭ Cast1 | Chromecast HD, Android 14, Homeboard installed | Works today (it is the test target for everything so far). |
| ▭ Cast2 | Chromecast, Android 14, in the test fleet; the coordinator gates when it is free | Would work once Homeboard is installed on it. Not installed. |
| ▯ Pixel 8 Pro | Android 17 | The sender. |
| ▢ Lenovo Tab P11 Pro | Android 11, in the test fleet (the tablet of "one of each device type") and in the default deploy list | Plays video through the same player screen, which has on‑screen buttons. **Not tried as a target.** The coordinator showed it borrowed by another job when this was written, so the coordinator decides when it is free. Needs the "receive videos" setting. |
| Nest Hub Max | Cast only (no apps) | Cast protocol only. |

## Why the phone's network is the limit

Each viewer pulls its own copy of the file, so the phone's Wi‑Fi uplink carries *N* times the video's bitrate. The access point then sends each copy on to its device, so the air is used twice per copy (phone to access point, access point to the device).

| File | Size and length | Average bitrate |
| --- | --- | --- |
| The Survivor episode Will streamed | 723 MiB over 64 min 45 s (the screen showed 50:22 elapsed and 14:23 left) | **about 1.6 Mbit/s**, worked out from those two numbers |
| The Traitors episode | 2.0 GiB (the length was not recorded, assumed about 55 min) | **about 5 Mbit/s**, an estimate |

So three devices on the Traitors file would ask for about 15 Mbit/s out of the phone, and the same again across the air. That is well inside a healthy Wi‑Fi 5 or 6 link, and not inside a crowded one. **Not measured here:** the phone's real sustained uplink to the access point, its heat, and its battery use while serving several streams. These are the first numbers to collect.

## Could multicast fix that? (Will: "has the industry given up on multicast?")

No, it has not given up, but it lives where someone controls the whole network path, and a home Wi‑Fi is the hardest place for it.

- **Where it still wins.** Pay‑TV and IPTV operators send one copy that every set‑top box receives. The DVB project standardised adaptive streaming over multicast as DVB‑MABR (BlueBook A176), and ETSI published implementation guidelines in December 2024 ([ETSI TR 104 094](https://www.etsi.org/deliver/etsi_TR/104000_104099/104094/01.01.01_60/tr_104094v010101p.pdf)). A broadcast‑industry paper I found says it is "standardised but not widely deployed". A Broadpeak talk at IETF 127 reports large live events (Euro 2024 among them) with 85 % of 27 million sessions served from multicast, but its slides do not say whether that was the DVB standard or a vendor variant ([slides](https://datatracker.ietf.org/meeting/127/materials/slides-127-mboned-multicast-adaptive-bit-rate-mabr-solution-footprint-facts-hurdles-and-evolution-02)).
- **Why it lost on the open internet and at home.** The internet never routed multicast between networks, so content delivery networks and plain unicast won. On Wi‑Fi specifically, [RFC 9119](https://www.rfc-editor.org/rfc/rfc9119) explains the problem: multicast frames get no acknowledgement and are never retransmitted, they go out at the slowest rate any associated device needs (so one weak device slows the stream for everyone), and a packet loss of 5 % or more "is not uncommon", which is fatal for video.
- **The fixes exist and vary by access point.** The RFC lists converting multicast to unicast at the access point, retrying multicast frames (802.11aa group‑cast retries, left to the implementation) and Directed Multicast Service. Several consumer and prosumer access points offer "multicast to unicast" as a setting. I have not checked this home's access point, which would be the first thing to look at.
- **What it would mean here.** libvlc, the engine inside Homeboard's player, can play a multicast address, so the receiving side is not the obstacle. The costs are on the sending side and in what you give up: the phone would have to cut the file into a live stream on the fly (the .mkv files would need re‑wrapping), and a multicast stream is *live*, so there is **no per‑device pause or seek**. Everything is in lock‑step by construction, which is exactly the sync problem solved, and exactly the VTR per device that Will asked for gone. Android phones and tablets also drop most multicast in Wi‑Fi power save unless the app holds a multicast lock (from Android's documentation as I recall it, not re‑checked for this report).
- **The useful part is the access point's conversion.** With multicast‑to‑unicast on, the phone sends **one** copy to the access point and the access point makes the *N* copies for the devices. That keeps the phone's uplink at 1× while the downlink stays at *N*×, which is what the relay option below does in software, without any of the live‑stream limits.

So multicast is a good fit for "one film in several rooms, everyone in lock‑step, on a network I control", and a poor fit for per‑device control. It is worth a spike only if sync turns out to be the hard part.

## Options

```mermaid
flowchart TB
  subgraph A["A. Fan-out: the phone serves every device"]
    P1["Pixel<br/>serves the file"] --> T1["Cast1"]
    P1 --> T2["Cast2"]
    P1 --> T3["Tablet"]
  end
  subgraph B["B. Relay: send once, play many"]
    P2["Pixel<br/>sends once"] --> H["A hub on the LAN<br/>(a TV, or the desktop)"]
    H --> U1["Cast1"]
    H --> U2["Cast2"]
    H --> U3["Tablet"]
  end
  subgraph C["C. Cast protocol for devices without Homeboard"]
    P3["Pixel<br/>Cast sender"] --> N["Nest Hub or stock Chromecast<br/>MP4, WebM, MP3 only"]
  end
```

| Option | What it gives | Cost and risk | Rough size |
| --- | --- | --- | --- |
| **A. Fan‑out** (same file, independent players) | Everything in the app works per device: VTR, scrubber, player options. The phone is the one source of truth. | The phone's uplink and battery carry *N* copies. The phone must stay on Wi‑Fi until the last viewer finishes. | One stage. T3 to T4. |
| **A2. Fan‑out with sync** | The same film in several rooms, kept within a few hundred milliseconds. | Needs the drift measured and a correction loop. Same‑room listening would still hear echo. | T4 plus an experiment. |
| **A3. Different files to different devices** | Two people watch two films. | Several servers or paths at once, and the uplink is the limit. The service becomes multi‑stream. | T4. |
| **B. Relay** | The phone sends once and may leave. The hub carries the fan‑out. | A hub to build and trust. The existing "send a copy" path already moves a file to one TV, so it could seed the first target, but a 2 GB film copied to every TV is slow and takes TV storage. | T4. Later. |
| **C. Cast protocol** | Reaches devices that run no apps. | A second player protocol. Fewer formats, so .mkv needs converting. No Homeboard features (our VTR, subtitles, audio tracks, player options). | T4, separate. |
| Screen mirroring | Works with anything. | Re‑encodes the whole screen. Poor for video and for battery. Not recommended. | Not planned. |

## Keeping several players in step

Each player has its own clock and its own buffering, so two TVs started together drift apart, by small amounts at first and then more. What the control channel offers today:

- **Position:** each target reports it once a second, and every 300 ms while a seek is in flight.
- **Seek:** an absolute seek is exact, but it makes a visible jump and re‑buffers.
- **Speed:** the player can run a little fast or slow (it already has a speed control, and the [player options plan](../plans/2026-12-13-phone-player-options.md) exposes it). A follower that runs 2 to 3 % faster or slower closes a gap without a jump.

A correction loop would be: pick a leader, poll everyone, compute each follower's offset from the leader (corrected for the time each answer took), nudge the speed to close it, and fall back to a seek if the gap is large. That is a known technique, and it is **an engineering estimate here, not a measurement**, that a good result is a few hundred milliseconds: the poll's round trip over Wi‑Fi and the clock's own resolution are the limits.

```mermaid
sequenceDiagram
  participant P as Phone (leader clock)
  participant A as Cast1
  participant B as Cast2
  loop every second
    P->>A: video-status
    A-->>P: position, answered after a measured delay
    P->>B: video-status
    B-->>P: position, answered after a measured delay
  end
  P->>P: offset of each from the leader, corrected for the delay
  P->>B: speed 1.02 (closing a 400 ms gap)
  Note over P,B: a gap over about 2 s is closed with a seek instead
```

## Google Cast, checked against Google's own pages

- **File types.** The [Cast media page](https://developers.google.com/cast/docs/media) lists these containers: MP2T, MP3, MP4, OGG, WAV and WebM. **Matroska is not among them.** It lists the video codecs per Chromecast generation: first and second generation, H.264 High profile to level 4.1 and VP8; third generation, H.264 to level 4.2; Chromecast Ultra adds HEVC and VP9, and the page warns HEVC is not supported inside Transport Stream. (The copy I could fetch was in Hebrew, machine‑translated from the English page, so the lists are the reliable part and the wording is not.) Receivers can test support at runtime with `canDisplayType()`.
- **Several devices at once.** Google's help page [Play media on multiple Google devices](https://support.google.com/chromecast/answer/10012636) says multi‑room playback works across speakers, displays, Pixel Tablets (in Hub mode) and streaming devices including Chromecast and Chromecast with Google TV, and that it plays "music or other media". It says nothing about **video** sync quality or limits. I found no developer documentation on multi‑device video sessions, so that is **unverified**. An older third‑party article says speaker groups did not work with video Chromecasts. The two conflict, and I cannot resolve them from here.

## What a phone or tablet would need to be a target

1. A **"receive videos" setting** that starts the same phone link a TV starts on its own. Today `armPhoneLink` skips every touch device, on purpose.
2. A player screen that is comfortable by touch. The player has on‑screen buttons, but it was built for a remote control and has not been tried on the tablet.
3. A way to **find and pair targets from the Pixel app**. Today the web page hands over one TV. For several, the app should keep its own list and add a target by scanning that device's code with the camera.

## Will's answers (2026‑12‑13)

- **Targets:** "any homeboard platform that can support this", and "ideally nest hub, yes!". So Chromecasts, the tablet and phones that run Homeboard, **and** the Nest Hubs.
- **Viewing and count:** "all the things that are possible/feasible/enjoyable to use". Support one film in several rooms, different films on different devices, and combinations of groups and independent viewers where practical. Do not pick an arbitrary fixed number of viewers as the product goal: establish supported combinations and limits from measurements, and explain limits when they are reached. Synchronization, concurrent Cast sessions and conversion capacity remain unverified, not promises.
- Which devices a measurement uses is the coordinator's call (availability), not a question for Will.

### What that means for the design

- A playback session owns a source, its targets and their playback state; multiple sessions can exist at once. A device has one active playback session at a time, and moving it to another session is explicit. A session may group several viewers of the same source, while other devices watch different sources independently.
- Give each device its own status and controls, and offer group controls for the same-source session. Independent playback and synchronized playback are distinct choices; a group may only claim synchronization to the accuracy actually measured. Mixed Homeboard and Cast targets expose their available capabilities and limitations.
- Separate files or incompatible output profiles can require separate conversion pipelines. Even one source shared by several targets can need multiple outputs or restarts if they need different formats or seek independently. A shared conversion helps only when the source, output requirements and timing are compatible.
- Measure a useful range of source bitrates, resolutions, device counts and simultaneous conversions. Include mixed viewing, adding and removing targets, independent controls, failure of one device, screen-off operation, long playback, heat, battery and network contention. Report the tested envelope; warn or decline additional work with a clear reason when resources are insufficient. No fixed concurrent-device limit or synchronization quality is established yet.

## What the Nest Hub changes

A Nest Hub runs no apps, so it can never take our link. The only way in is the Google Cast sender protocol, so Cast stops being a last, optional step and becomes the second target type.

| | Homeboard target (Cast1, tablet, phone) | Cast target (Nest Hub, Nest Hub Max, stock Chromecast) |
| --- | --- | --- |
| How the phone drives it | Our own link (`video-play`, `video-status`, `video-control`) | The Cast sender API from the phone app (Google Play services), then play, pause and seek on the receiver |
| Who fetches the file | The target, from the phone's file server | The same: the receiver fetches an HTTP address on the phone. **Not tested** that a Hub accepts a plain `http://` address on the LAN, though Google lists progressive download as supported |
| Containers and codecs | Whatever libvlc plays, so .mkv works | [Google's media page](https://developers.google.com/cast/docs/media): MP4, WebM, MP3, WAV, OGG, MP2T. **No Matroska** |
| Video limits | Cast1: up to the hardware | **Nest Hub: H.264 High to level 4.1 at 720p/60, VP9 to 4.0 at 720p/60. Nest Hub Max: the same at 720p/30** |
| Features | VTR, scrubber, player options, subtitles, audio tracks | Play, pause, seek and stop, plus whatever the default receiver offers. Our overlays and options sheets are not available |
| Sync | The correction loop above | Position is readable and a seek is exact, but no speed nudge is known to be available: **unverified** |

### Real-time conversion on the phone (Will: "well, real-time transcoding?")

Two different jobs, with very different costs:

- **Re-wrapping** puts the same video and audio into an MP4 without re-encoding. An x264 .mkv with AAC or AC‑3 audio (the Survivor file) needs only this. Light on CPU and battery.
- **Transcoding** re-encodes. Needed only when the stream itself is unsupported on the target: HEVC on a Hub, 1080p on a 720p Hub, or an audio codec outside Google's list. The Pixel has hardware encoders, so real time is plausible, but heat and battery are **unmeasured**.

Ways to do it, all **unverified here**:

| Option | Why | Open question |
| --- | --- | --- |
| libvlc on the phone | Already in the app for the TV player; can convert and serve a stream over HTTP | Whether the phone's build ships it for the Pixel's CPU |
| Android Media3 | Transformer uses MediaCodec and supports fragmented MP4; its [muxer documentation](https://developer.android.com/reference/androidx/media3/transformer/InAppFragmentedMp4Muxer.Factory) describes pipe output | Live input, receiver playback, speed and the APIs available in our Media3 version need testing |
| A bundled FFmpeg | Broad container and codec support | FFmpegKit was retired, but its official source-only successor and community builds exist; see the [research note](2026-12-13-ffmpegkit-retirement-and-successors.md) |

FFmpegKitNext exists, so Will does not want a replacement-wrapper project. The
[research note](2026-12-13-ffmpegkit-retirement-and-successors.md) records the
retirement, successor, licensing and comparison checks. No conversion option has
yet been validated for this casting workflow.

Costs that follow whichever is chosen:

- **A converted live stream is not a file.** Seeking means restarting the conversion at the new point, so the scrubber waits a moment. Cutting the output into on-demand segments (HLS) fixes it at the price of more to build.
- **One conversion may feed several Cast targets** when their output format and playback timing are compatible. Independent seeks, different files or different receiver requirements can require separate outputs or conversions; their cost is unmeasured.
- **Homeboard targets never need this:** libvlc plays .mkv as it is.

#### The controls must show the limit (Will: "UI controls should reflect this limitation (until HLS implemented, if it's implemented)")

Each target reports what it can do, and every control is drawn from that, so a limit is visible instead of discovered by tapping. This is one rule for all target types, not a special case for converted streams.

| Capability | Values | Where it shows |
| --- | --- | --- |
| Seek | **instant** (a file on a Homeboard target), **restarts** (a converted stream: a moment's wait), **none** (a live source) | The scrubber and the notification's seek bar |
| Skip back and forward | instant or restarts, as for seek | The ◀◀ and ▶▶ keys |
| Speed, subtitles, audio tracks, picture, chapters | yes or no per target | The player-options sheet shows only what the target has; a Cast receiver shows none of them |
| Pause | yes | Always |

What each state looks like:

- **Seek instant:** as built today, with the ring and the line that stay until the target arrives.
- **Seek restarts:** the scrubber stays draggable but is **marked** (a small "restarts" tag on the track, a different thumb), and on release it says "Restarting at 40:08…" and shows the wait as a pending state, which the existing arrival rule and 20 s failure guard already handle. Nothing is hidden, and nothing looks instant when it is not.
- **Seek none:** the scrubber is a read-only position bar, the skip keys are greyed with the reason ("live conversion"), and the notification omits its seek action, so the lock screen shows no seek bar either.
- **A group takes the lowest common ability:** a Hub in the group makes the group's seek "restarts" and its options sheet empty, and the picker says why per row.

When on-demand segments (HLS) exist, the same target reports "instant" and nothing else in the UI changes. That is the point of driving the controls from the report: the limit is a value, not a branch in each screen. In the code, `StreamTransport.keys` already takes what is available and returns which keys to offer; it grows to take the target's capabilities, and its test grows with it.

Two things follow:

- **The two Hubs are 720p screens.** A 480p x264 episode like the Survivor file is within their limits. A 1080p file is not, and would need a smaller copy.
- **.mkv needs a conversion step for Cast targets.** Most x264 .mkv files with AAC or AC‑3 audio can be re‑wrapped into MP4 without re‑encoding, which is quick. **How to do that on the phone is the open question**: Android's own muxer writes finished files, not a stream a Hub can start playing at once. Options are re‑wrapping the whole file first (a wait and phone storage), or a bundled library that re‑wraps on the fly (size, licence, battery). I have not tried either. Files already in MP4 go straight through.

The design consequence is good for the work already planned: a `Target` interface in the service with two implementations (a Homeboard one over `LocalHttp`, a Cast one over the sender API), so the notification remote, the scrubber and the Stop button drive either kind, one row per device.

## Recommendation

### Measurement start — 13 December, 14:50–14:55 Bangkok

This is a baseline, **not** the requested streaming measurement. Coordinator
0.1.395 completed an owned Pixel connection check (`J‑a353b62d2d2a`), inspection
(`J‑3be9ec91b08c`) and battery sample (`J‑0bb8b886566e`). The battery sample at
14:53:51 was **38%, discharging, 37.6 °C**. Its inspection reported a momentary
Wi-Fi transmit link rate of 81 Mbit/s; this is a negotiated link rate, **not** a
sustained application throughput measurement. The Pixel and Cast1 current-screen
captures (`J‑de762b82d1fa`, `J‑3f4dc805084d`) showed their home screens, so no
streaming workload can be attributed to these readings. The Pixel is returned to
personal ownership between jobs; a disconnected inventory label then does not
contradict its successful owned jobs.

The Nest Hub Max completed an owned Cast status job (`J‑16ca2fdc2644`): it
authenticated and reported Backdrop, with no media session. This supersedes the
old assumption that the earlier certificate fence necessarily still blocks the
device; it does **not** establish HTTP media playback or seeking. The tablet was
owned by another coordinator job, and Cast2 had a personal-use hold. Raw receipts,
inspection and captures are private under `docs/diagnostics/casting-measurement-2026-12-13/`.

**Still to measure:** the one- and two-stream 30-minute workloads, actual bytes
per second, stalls, thermal and battery change, control-channel round trips and
jitter, and Nest HTTP playback and seek. The present `StreamFileServer` permits
only one target address, and `StreamService` replaces the active stream, so a
valid two-target run needs a bounded test sender or the multi-target implementation
and coordinator-owned sessions on all involved devices. The Nest check additionally
needs a receiver-reachable phone-hosted HTTP fixture and owned Cast session.
Do not treat these baseline readings or a separate host-served URL as those tests.

**Next playback experiment:** first run one actual MP4 from the Pixel through the
existing `StreamFileServer` to Cast1's `VideoPlayerActivity`, then add the tablet
with a separate, explicitly authorized server instance for the same fixture.
The production service currently owns just one target, so the two-server setup
is a measurement harness, not multi-target product support. Use a bounded,
debug-only fixture with a visible advancing timecode and audio, retain each
server's per-client address restriction and random URL, and obtain the URLs
through an owned coordinator session. Capture both players at several points and
record position advancement, errors and stalls as well as sender bytes and
battery/temperature. Do not count two successful HTTP downloads as playback.
After a short successful run, use an appropriately long fixture for separate
one- and two-target 30-minute soaks; screen-off behavior requires its own
coordinator-supported procedure and must not be inferred from an awake run.

**Follow-up, 15:14–15:16:** debug-only synthetic TCP probe 0.1.297 transferred
96,100,864 bytes from Pixel to Cast1 over 43.011 seconds (about 17.9 Mbit/s
averaged over the interrupted connection). Cast1's `J‑33d937305a70` finished its
job window before the intended 65-second read completed, so its log reports a
socket failure; this is not a completed or sustained test and is not video
playback. Phone sender `J‑1a77d86c0b13` completed with its keep-awake settings
restored; the previous foreground pop-up was not exported, so the coordinator
returned the phone to Home. At the end the sender logged 34% battery and 40.1 °C;
this was not a continuous streaming soak and cannot be compared as one. A repeat
`J‑2ff1c1cd27cc` was cancelled before grant when coordinator maintenance paused
new jobs: its sender would have expired before Cast1 became available. The
repeat needs both jobs coordinated again after maintenance. At 15:25 the
coordinator still reported grants paused, with Cast1 in another job; no test
job remains queued or running. Private evidence:
`docs/diagnostics/casting-measurement-2026-12-13/network-one-attempt/`.

The 0.1.297 install succeeded on Cast1 and the tablet. The Pixel install job
`J‑e3e5c70422ed` reported `install-foreground-changed` after verifying the APK;
its deployment result is failed and its foreground was preserved. A subsequent
coordinator check reused the installed APK. The debug probe is bounded, sends only
generated bytes, requires a temporary token and admits only the selected peer;
two connections to the same Cast1 do not establish two-device capacity.

**Resume the synthetic probe:** the debug-only
`StreamNetworkProbeActivity` is present in the frozen 0.1.297 APK. Check device
addresses and the coordinator queue again. Create private recipes with a fresh
32-hex-digit secret: sender mode on the Pixel with Cast1's address as `peer`,
receiver mode on Cast1 with the Pixel's address as `peer`, the same port and
secret, and 65 measurement seconds. A phone recipe must omit `input_script`
(the coordinator rejects that TV-only helper for phones); use a Cast1 capture
event and collect its `logcat.txt` as the byte-count oracle. Give the receiver
at least 180 seconds, including its possible 90-second sender wait, and start the
sender as the receiver is admitted. A completed 65-second result requires
`RECEIVER_END` with `failures=0`, its elapsed time and byte count; a successful
coordinator receipt alone does not prove this. Repeat with `connections=2` only
while the same owned sender remains active. Check actual timings and the sender
deadline; if coordination or another job breaks the window, discard that run.
The temporary recipes from this attempt are under `/tmp/homeboard-stream-network-probe/`;
they include an expired token and must not be committed or reused as credentials.
These maximum-rate generated-byte tests are a short network-capacity probe, not
a 30-minute screen-off video soak, independent receivers, control RTT or a Nest
playback test. Those still need their own measurements.

**Repeat, 15:37–15:42:** two completed 65-second synthetic transfers, both to
Cast1, used the same Pixel sender on 0.1.297. With one connection,
`J‑7e19ca0052e1` received 191,486,416 bytes in 65.034 s (**23.56 Mbit/s**).
With two concurrent connections, `J‑f388d203f354` received 209,779,000 bytes in
65.066 s (**25.79 Mbit/s combined**; 101,959,472 and 107,819,528 bytes per
connection). Both logs report `failures=0`. These are separate runs at maximum
load, with one receiver device, not the capacity of two TVs or a guarantee about
video playback. Sender `J‑39736cac4d4d` was stopped by its owner after both
receivers finished; the coordinator restored and read back its temporary phone
settings. Receipts and logs are in private `network-rerun-one/`,
`network-rerun-two/` and `network-rerun-sender/` directories alongside the
earlier evidence.

**Tablet follow-up:** debug build 0.1.298 supports two explicitly allowed peers.
The tablet's owned check `J‑6cb01bf03922` received **941,207,240 bytes in
65.005 s**, approximately **115.84 Mbit/s**, with one connection and zero probe
failures. The tablet was plugged in (100%; reported battery temperature 35.7 °C
at start and 35.6 °C at end). This is a maximum-rate synthetic transfer, not a
video test or a battery-drain measurement. Evidence is private under
`network-two-devices-tablet/`.

The intended simultaneous Cast1 + tablet run did **not** complete: Cast1 check
`J‑fc9a94b7c2d2` and Pixel sender job `J‑f4a7ce107d9b` ended `worker-crash`
during coordinator work. The Pixel's automatic recovery `J‑acc920990ad7`
completed and verified restoration of its temporary screen settings. Cast1's
first automatic recovery `J‑287487f2b7e6` reported `cleanup-unverified`: the
previous foreground was not restored; a later retry also reported `worker-crash`.
Cast1 remains fenced pending coordinator recovery. At the same time the host's
root filesystem reported 100% used, with roughly 219–495 MiB available; an I/O
error was observed, but its cause is not established. Do not infer simultaneous
throughput from the tablet result. Receipts and recovery evidence are private
under `network-two-devices-*/`. After approval, 585 MiB of regenerable
`launcher/app/build/intermediates` were removed; frozen APKs and evidence were
retained. Available host space rose to about 2.9 GiB, including other concurrent
changes, but Cast1 remained fenced at 16:05 with another automatic recovery
scheduled. Wait for the coordinator to finish recovery before repeating the
two-device test.

**Retry requested at 16:06:** coordinator checks `J‑305b8391800b` (Cast1),
`J‑09408cc422ae` (tablet) and `J‑4db62694688a` (Pixel sender) were accepted and
queued. Cast1 awaited its automatic readd; the other two were held by shared
transport recovery. After another unsuccessful recovery and a 14-minute backoff,
all three were cancelled by their owner **before grant**, because independently
admitted jobs could otherwise miss their shared measurement window. They produced
no new measurement. The failed
restore attempted to start the former `VideoPlayerActivity` with a component but
without an intent URI; the activity's source immediately finishes when its URI is
missing. This is a concrete likely explanation for the persistent foreground
recovery failure, not proof that the earlier disk I/O error had the same cause.
The saved video and its playback position were not restored. Preserve the fence;
do not drive the devices outside the coordinator to force it clear.

1. **Measure first, one afternoon.** With Cast1 and the Pixel: the phone's sustained uplink, its heat and battery over 30 minutes of one and then two streams, and the control channel's round‑trip time and jitter. A **Nest Hub test in the same afternoon**: does it accept a plain `http://` address from the phone, and does a re‑wrapped MP4 of the Survivor file play and seek on it. That is the cheapest way to find out whether the Cast path is real.
2. **Stage 1, Homeboard devices with independent playback.** Support several sessions and files, plus fan-out of one file: authorized target access and per-session/per-target state, idle rules, keep-alive and Stop. A "Stream to" picker shows each device and its VTR; same-source groups get Play, Pause and Stop. Add targets by scanning a code. Tablet and phone as targets are a second step, behind a "receive videos" setting. Stage delivery can be incremental, but different films and mixed sessions remain in scope.
3. **Stage 2, Cast targets,** brought forward because Will wants the Hubs: the `Target` interface **with its capabilities report, so the controls show each target's limits**, a Cast sender implementation for play, pause, seek and stop, discovery of Cast devices in the picker, and the MP4 re‑wrap decision from the measurement.
4. **Stage 3, sync, only if the measurements allow it:** the leader, followers and speed‑nudge loop above (Homeboard targets only), with a tolerance shown to the user, and "Same room" and "Different rooms" as honest labels. A Hub in the group would follow by seeks only.
5. **Relay later,** if three or more devices at once becomes a real need, since it moves the load off the phone. Multicast, per the section above, is worth a spike only if sync is the hard part.

## Recent measurements and open checks

**Two-receiver 30-minute baseline, 0.1.308 (14 December):** Pixel sender
`J‑be7cc8da7210`, Cast1 `J‑da610a7d3f18` and tablet `J‑f028692017c0` played
the same 40-minute, 320×240 H.264/AAC fixture (about 0.18 Mbit/s) using two
peer-restricted debug servers. Cast1's first and last captured video frames
span **1,819 seconds**, from 00:47:32 to 01:17:51; tablet video captures span
1,864 seconds, from 00:46:56 to 01:18:00. Periodic captures show video on both
throughout the shared interval, with the expected ten-minute counter resets.
They cannot rule out short stalls or establish sync accuracy or audio quality.

The phone reported 34%, discharging, at 35.6 °C near the beginning and 48%,
charging, at 38.4 °C near the end. Will says he plugged it in near the end.
Because power status changed, these do not
measure battery drain. By the final sender sample, both servers had each sent
approximately 54.6 MB, and neither had an active request: the receivers had
read ahead to the end of the roughly 54 MB file. Thus this is not 30 minutes
of sustained network throughput or a representative high-bitrate film test.
The tablet refused scoped log reads; its captured frames were used instead.
After the captures spanned 30 minutes, the sampling loop was stopped deliberately
before its scheduled final iteration; its `result.txt` says incomplete for that
reason. The three coordinator jobs completed, and phone/tablet screen settings
were restored. Private evidence is under `soak-308-two-{sender,cast,tablet}/`
and `soak-308-two-retry-live/`; the initial frames are in the diagnostics
directory as `soak-308-{cast-two-retry-start,tablet-retry-start}.png`.

**One-receiver 30-minute baseline, 0.1.308 (14 December):** Pixel sender
`J‑f7ebe2ebbde3` and Cast1 `J‑556421f251fe` completed a 30-minute observation of
a 40-minute 320×240 H.264/AAC fixture (about 0.18 Mbit/s). Seventeen receiver
frames span 1,875 seconds; the visible video counter advanced through the test,
with its expected ten-minute resets. All 16 scheduled paired process samples
and frames succeeded. The phone displayed 37% and 36.1 °C early, and 36% and
36.2 °C around 16 minutes; the final battery reading was not preserved, so this
is not a full-run battery delta. The player buffers ahead, so sender byte counts
are not a measurement of sustained Wi-Fi capacity. Periodic frames cannot exclude
short stalls or verify audio. Coordinator cleanup restored the phone's screen
settings. The first two-receiver attempt was stopped at setup when the tablet refused
a scoped log read; the retry used frames as described above. Private evidence is
under `soak-308-one-{sender,cast,live}/` and `soak-308-two-live/`.

**Paired playback captures, 0.1.307:** Pixel sender `J‑e27db13618a1`, Cast1
`J‑4c584e0f3d14` and tablet `J‑5001656c9b98` ran the same two-minute MP4 through
two peer-restricted debug servers. Two pairs of captures, taken on the common
coordinator host clock 15–16 seconds apart, show both players advancing: Cast1
from about 54 to 70 seconds and tablet from about 42 to 58 seconds. The two
captures within each pair were taken about 0.9 and 1.4 seconds apart respectively.
This establishes playback on both receivers during the same short interval;
two snapshots per device do not rule out intermittent stalls, measure sync, or
establish sustained throughput. All jobs completed and the coordinator restored
the phone and tablet settings. Private receipts, frames and capture timestamps
are under `overlap-307-{sender,cast,tablet}/`.

**Real-video retry, 0.1.307:** Pixel sender `J‑94b076b5fe7b` served the
120-second MP4 using two peer-restricted `StreamFileServer` instances. Cast1
`J‑7b5b410e5136` showed advancing burned-in timecodes of approximately 11, 14
and 19 seconds; tablet `J‑483af2e2e477` showed approximately 29 and 40 seconds.
The device jobs overlapped, and all three coordinator sessions completed with
the phone and tablet settings restored. This demonstrates actual playback on
both receivers in one sender session; these separated screenshots alone do not
establish continuous simultaneous playback, sync accuracy, audio, stalls or
endurance. It is a debug harness, not multi-target product support. Evidence is
private under `playback-307b-{sender,cast,tablet}/`.

An earlier 0.1.307 attempt displayed error screens on both receivers; Cast1's
log recorded a refused connection. The sender had left the foreground and its
debug activity closes its servers on stop. Receipts are under `playback-307-*`.

**QR handoff and short playback retry, 0.1.305:** Pixel sender `J‑8c4a99b03d64`
displayed a QR code that decoded to both exact per-peer URLs. Cast1
`J‑a08c1a82b729` and tablet `J‑ba214fc10ec2` both ended with
`target-left-foreground` before captures; an early-capture Cast1 retry
`J‑d0148c4dd2fa` had the same result. The bundled fixture was only three seconds
long, which could explain the early exit but does not establish its cause or prove
playback. The sender completed and its temporary settings were restored. Private
evidence is in `playback-305-{sender,cast,tablet,cast-early}/`. A previously
generated 120-second MP4 has replaced the debug fixture, and the shared 0.1.307
APK contains those exact bytes. The tablet install succeeded, but the Pixel's
install and retry (`J‑526d6236218f`, `J‑bfa29dd77f17`) were refused because
Homeboard remained foreground; the coordinator-owned Home action restored the
previous foreground on cleanup. Cast1's installation is queued behind another
owner's job. Playback on the longer fixture is still pending.

**QR handoff preparation, 0.1.305:** the debug-only sender now displays a QR
code containing its two temporary receiver URLs, to avoid transcription errors.
The debug build and fast deployment checks passed. The identical APK was installed
on the Pixel (`J‑96b27a581e60`), tablet (`J‑385d3127bbb4`) and Cast1 (retry
`J‑26d272cc250a`); Cast1's initial install was refused because Homeboard was in
the foreground. The Pixel fixture session `J‑01751c491410` failed `device-locked`
before a frame could be captured; the coordinator restored its temporary screen
settings. Thus neither QR decoding nor playback has yet been verified. Private
receipts are in `qr-305-locked/` and `install-305-cast1/` under the diagnostics
directory. Retry when the phone is unlocked, and preserve the URLs as private
credentials while the fixture is running.

**First real-video harness attempt, 0.1.303:** the Pixel hosted a short MP4
using two instances of `StreamFileServer`, each restricted to one receiver.
Cast1 `J‑5e433a2e15d6` and tablet `J‑dcc317449d6c` both displayed the player
error screen. Cast1's log shows HTTP 404: the case-sensitive random URL was
copied from a screenshot using OCR, which confused token characters. A tablet
retry `J‑aae231e3ed62` also displayed an error; its record evidence did not
include the player log, so its precise cause is unconfirmed. Cast1's retry was
cancelled while queued behind another device job, before the sender's limited
session could expire. The sender and tablet sessions completed with their
temporary device settings restored. This is **not** a playback result: the
fixture URLs must be transferred exactly, without OCR, before repeating.
Private evidence: `docs/diagnostics/casting-measurement-2026-12-13/playback-303-{cast,tablet-first,tablet-retry}/`.

**URL handoff retry, 0.1.304:** the debug sender was changed to repeat its
temporary URLs in its private process log. Four coordinator live samples during
sender job `J‑a8e49fdb9a42` did not capture those lines, so no receiver jobs
were launched on this attempt. The sender job completed and its test-session
settings were restored. The URL handoff remains unresolved; a live process
sample cannot be assumed to include an earlier or periodic log message.

**Verified concurrent synthetic transfers, 0.1.302:** Pixel sender
`J‑ab629f9edeca` recorded two active writers for 60.913 s and approximately
865,468,416 bytes during that interval, or **113.67 Mbit/s aggregate**. The
overlap byte count is approximate because writes can cross its boundaries.
Cast1 `J‑c09d2bda4f26` received 68,840,896 bytes in 65.125 s (8.46 Mbit/s);
tablet `J‑b9fc044c8814` received 872,884,808 bytes in 65.005 s (107.42 Mbit/s).
Both receivers reported zero failures. These individual rates cover their full
transfer windows, not exactly the overlap interval, and cannot simply be added
as an exact concurrent measurement. The sender's connection-reset messages
occurred as the receivers closed their completed transfers. The coordinator
completed all three jobs and restored the phone and tablet session settings.
The sender screenshot and log both preserved the overlap result. This establishes
short synthetic two-receiver unicast throughput, not real-video playback,
30-minute thermal or battery behavior, or control-channel latency. Private
evidence: `docs/diagnostics/casting-measurement-2026-12-13/network-302-{cast,tablet,sender}/`.

**Retry with retained overlap display, 0.1.301:** the probe now retains its
overlap duration and approximate byte count on its final screen, so the
coordinator screenshot can preserve the measurement even when logcat omits the
marker. The build was installed on Cast1, the Pixel and the tablet. Cast1 check
`J‑94e90818890e` was queued behind another owner's screensaver test and cancelled
before admission; the required overlap was therefore not measured. Tablet check
`J‑da3058c5ace1` completed one 65.006-second transfer of 1,083,561,568 bytes
(133.35 Mbit/s), with zero receiver failures. Pixel sender `J‑c085e4ca1715`
was cancelled after the tablet finished, and the coordinator verified restoration
of its temporary settings. The tablet's settings were also restored. These are
synthetic single-receiver results, not video playback or a validated overlap
display. Private evidence is under `docs/diagnostics/casting-measurement-2026-12-13/network-301-{tablet,sender}/`.
Repeat the three-device test when all three devices can be admitted together.

**Three-device retry after Cast1 became available:** all three coordinator checks
completed on 0.1.300. Cast1 `J‑dda0c1948fd3` received 54,624,352 bytes in
65.035 s (6.72 Mbit/s), and tablet `J‑0103b1ea1d51` received 877,961,496 bytes
in 65.003 s (108.05 Mbit/s); each reported zero probe failures. The Pixel sender
`J‑dcf86c7c7329` completed and restored its temporary settings. However, the
exported sender log did not contain its overlap markers, so overlapping transfer
and a combined rate are **not verified**. Private receipts and logs are under
`docs/diagnostics/casting-measurement-2026-12-13/network-300b-{cast,tablet,sender}/`.
The test harness needs to retain and export the sender's overlap result reliably
before a rerun can establish it.

**Overlap-instrumented retry, 0.1.300:** tablet check `J‑c89d1d0a24ea`
received 1,059,017,968 synthetic bytes in 65.006 s (130.33 Mbit/s), with zero
 probe failures. Cast1 check `J‑fc13b41e4e8f` waited on device recovery and was
cancelled before admission after the sender finished. Pixel sender
`J‑bba2b6820225` completed and the coordinator restored its temporary settings.
Its captured log has no overlap marker; the tablet result alone does not show
two-device overlap.
Private evidence: `docs/diagnostics/casting-measurement-2026-12-13/network-300-tablet/`.

**Later retry, 0.1.299:** Cast1 `J‑f4c94e972001` received 101,125,424 bytes
in 65.145 s (12.42 Mbit/s); tablet `J‑e7dad33c9620` received 971,914,976
bytes in 65.007 s (119.61 Mbit/s). Both report zero probe failures. Both used
the same Pixel sender `J‑58b2d9c70bfa`, stopped by its owner after the receiver
checks; the coordinator verified restoration of the phone's temporary settings.
The tablet and Cast1 log clocks differ, and their actual transfer-window overlap
was not established. These are synthetic per-receiver results, not a verified
simultaneous aggregate or a video test. Private evidence is in
`docs/diagnostics/casting-measurement-2026-12-13/network-299-{cast,tablet,sender}/`.

- Real throughput, heat and battery with several streams.
- Sync accuracy between two players: nothing was run, because Cast1 was in use for Will's own pause test and the tablet was borrowed by another coordinator job.
- Whether multi‑device **video** works through Cast groups at all.
- The tablet as a target.
- Nest Hub: a Pixel-hosted HTTP MP4 played with picture and sound, and pause, resume and one five-minute seek worked. An immediate-seek repeat buffered and lost media; diagnose that result, measure the seek resume delay and test a representative MKV-derived file. See the [Nest playback record](../plans/2026-12-14-nest-hub-max-phone-stream-test.md#pixel-to-nest-playback--14-december).
- How to re‑wrap .mkv to MP4 on the phone.

## Sources

- [Google Cast: supported media](https://developers.google.com/cast/docs/media), for containers and codecs per Chromecast generation.
- [Google Chromecast Help: Play media on multiple Google devices](https://support.google.com/chromecast/answer/10012636), for which devices can join multi‑room playback.
- [RFC 9119: Multicast Considerations over IEEE 802 Wireless Media](https://www.rfc-editor.org/rfc/rfc9119), for why Wi‑Fi multicast is lossy and slow, and the fixes.
- [ETSI TR 104 094](https://www.etsi.org/deliver/etsi_TR/104000_104099/104094/01.01.01_60/tr_104094v010101p.pdf) and [Broadpeak at IETF 127](https://datatracker.ietf.org/meeting/127/materials/slides-127-mboned-multicast-adaptive-bit-rate-mabr-solution-footprint-facts-hurdles-and-evolution-02), for multicast adaptive streaming in operator networks.
- In this repository: `StreamFileServer`, `StreamService`, `PhoneEditor.armPhoneLink` (in `MainActivity`), `PhoneEditorSession` and the [stream from the phone plan](../plans/2026-12-13-stream-from-phone.md).
