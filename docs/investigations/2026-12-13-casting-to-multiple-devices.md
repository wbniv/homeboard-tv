# Streaming from the Pixel to more than one device: what it would take

13 December 2026 · Homeboard TV · research, nothing built · follows from [stream a video from the phone](../plans/2026-12-13-stream-from-phone.md)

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
- Not yet answered: one film in several rooms or different films, and how many at once. Which devices the measurement afternoon uses is the coordinator's call (availability), not a question for Will.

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
- **One conversion can feed every Cast target,** so the cost does not multiply with the number of Hubs. The phone's heat and battery do not go away.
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

1. **Measure first, one afternoon.** With Cast1 and the Pixel: the phone's sustained uplink, its heat and battery over 30 minutes of one and then two streams, and the control channel's round‑trip time and jitter. A **Nest Hub test in the same afternoon**: does it accept a plain `http://` address from the phone, and does a re‑wrapped MP4 of the Survivor file play and seek on it. That is the cheapest way to find out whether the Cast path is real.
2. **Stage 1, fan‑out to Homeboard devices with independent playback.** An allowed list of addresses (or one token per target) on the file server. A list of targets in the service, each with its own state, idle rule, keep‑alive and Stop. A "Stream to" picker with a row per device, each with its own VTR, plus group Play, Pause and Stop. Adding a target by scanning its code with the camera. Tablet and phone as targets as a second step, behind a "receive videos" setting.
3. **Stage 2, Cast targets,** brought forward because Will wants the Hubs: the `Target` interface **with its capabilities report, so the controls show each target's limits**, a Cast sender implementation for play, pause, seek and stop, discovery of Cast devices in the picker, and the MP4 re‑wrap decision from the measurement.
4. **Stage 3, sync, only if the measurements allow it:** the leader, followers and speed‑nudge loop above (Homeboard targets only), with a tolerance shown to the user, and "Same room" and "Different rooms" as honest labels. A Hub in the group would follow by seeks only.
5. **Relay later,** if three or more devices at once becomes a real need, since it moves the load off the phone. Multicast, per the section above, is worth a spike only if sync is the hard part.

## What I could not check

- Real throughput, heat and battery with several streams.
- Sync accuracy between two players: nothing was run, because Cast1 was in use for Will's own pause test and the tablet was borrowed by another coordinator job.
- Whether multi‑device **video** works through Cast groups at all.
- The tablet as a target.
- A real Nest Hub: whether it accepts a plain `http://` address from the phone, and how well a seek behaves on it.
- How to re‑wrap .mkv to MP4 on the phone.

## Sources

- [Google Cast: supported media](https://developers.google.com/cast/docs/media), for containers and codecs per Chromecast generation.
- [Google Chromecast Help: Play media on multiple Google devices](https://support.google.com/chromecast/answer/10012636), for which devices can join multi‑room playback.
- [RFC 9119: Multicast Considerations over IEEE 802 Wireless Media](https://www.rfc-editor.org/rfc/rfc9119), for why Wi‑Fi multicast is lossy and slow, and the fixes.
- [ETSI TR 104 094](https://www.etsi.org/deliver/etsi_TR/104000_104099/104094/01.01.01_60/tr_104094v010101p.pdf) and [Broadpeak at IETF 127](https://datatracker.ietf.org/meeting/127/materials/slides-127-mboned-multicast-adaptive-bit-rate-mabr-solution-footprint-facts-hurdles-and-evolution-02), for multicast adaptive streaming in operator networks.
- In this repository: `StreamFileServer`, `StreamService`, `PhoneEditor.armPhoneLink` (in `MainActivity`), `PhoneEditorSession` and the [stream from the phone plan](../plans/2026-12-13-stream-from-phone.md).
