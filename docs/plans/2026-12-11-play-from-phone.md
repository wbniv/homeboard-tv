# Video: play from a phone (generic, Pixel first)

**Status: plan for review, 2026‑12‑11. Nothing is built.** TODO entry: "[T4] Video: play
from a phone (generic, Pixel first)" (`TODO.md`, Open). Builds on the
[video player](2026-12-10-video-player.md) and, for its second layer, on the
[control interface](2026-11-20-control-interface.md).

## Context

Will, 2026‑12‑10: "can we play from my pixel? (in a generic way)". The TODO item splits that
into two layers on top of URL playback:

1. **Any phone or computer** sends a file from the paired-phone page: the browser uploads it
   to the TV, then the TV plays it.
2. **An Android phone running Homeboard** adds Share → **Play on Homeboard TV**: the phone
   serves the file over HTTP with Range support, so the TV streams and seeks it with no
   upload.

Both need an unguessable, expiring link, LAN only, and a clear message when the phone sleeps
or leaves. Hardware targets: Cast1 (`chromecast-test-01`, Chromecast HD, Android 14,
`armeabi-v7a`) is the TV; the Pixel (`phone-pixel-8-pro`) is the phone.

## What exists today (read from the code at `5e2e019`)

Every claim below was checked in the source; anything not checked is marked **Assumption**
later in the plan.

| Fact | Where | Consequence for this plan |
|---|---|---|
| The TV's only network listener is the phone editor: NanoHTTPD 2.3.1 on the site-local IPv4 address, port 8765 (then 8765 to 8775), started from Home settings → Configure from phone. | `PhoneEditor.open`, `PhoneEditor.address`, `launcher/app/build.gradle` (`org.nanohttpd:nanohttpd:2.3.1`) | Layer 1 extends this listener. No new library on either side. |
| Pairing: a QR code carries a one-use invitation in the URL fragment; the phone gets a pending token and a 6‑digit code; the TV asks Allow; the token then lives only in the phone tab's memory. 15 min idle expiry, 2 min pending expiry. | `PhoneEditorSession` (`IDLE`, `PENDING`, `request`, `approve`) | Uploads ride on that approved session. No new credential for layer 1. |
| The listener stops whenever Homeboard leaves the foreground. | `MainActivity.onPause` calls `phoneEditor.stop()`; every command checks `phoneForeground()` | Starting `VideoPlayerActivity` ends the phone session. The page cannot show live "now playing" without changing that rule (Question 2). |
| Requests are JSON only, `Content-Length` 2 B to 512 KB, parsed with `Integer.parseInt`, chunked refused, `Connection: close`, 4 worker threads with a queue of 8, socket read timeout 5000 ms. Host and Origin must match. The class comment says "no file server". | `PhoneEditorServer.serve`, `PhoneEditorServer.open` (`start(5000,false)`) | A file body needs its own path ahead of the JSON check, a `long` length, and slices short enough to survive the 5 s read timeout. The TV still never serves a file back. |
| Commands run on the UI thread with an 8 s timeout; podcast search and lookup run on the worker thread instead. | `PhoneEditor.command` | Upload slices are written on the worker thread, like podcast search, never through the UI thread. |
| The phone page is `index.html` plus one script per feature (`podcasts.js`, `timers.js`, …), calling `fetch('/api/'+path)` with `X-Homeboard-Session`. Dark theme, 48 px minimum controls, `role=status` message area, reduced-motion rule. | `assets/phone/index.html`, `editor.js` (`api`), `editor.css` | A new `videos.js` module and strings in `strings.js` (English and Thai). |
| The paired-phone **URL entry** (`PhoneVideos`) named in the video player plan is **not built**: no `PhoneVideos.java`, no video section in `assets/phone/`. | file listing of `launcher/app/src/main/java/com/gathin/tvhome/` and `assets/phone/` | Phase 0 below builds it here unless the video player work lands it first. |
| `VideoPlayerActivity` opens `ACTION_VIEW` with `content:`, `file:`, `http`, `https` and `rtsp` URIs; it is `singleTask` and takes a new URI in `onNewIntent`. | `AndroidManifest.xml` (two `VIEW` filters), `VideoPlayerActivity.onCreate`, `onNewIntent` | Both layers launch the existing player with an explicit intent. |
| The player keys resume by `uri.toString()`, stores the title with it, and logs `open <uri>` at info level. | `VideoPlayerActivity.setSource` (`key = uri.toString()`), `VideoStore.save`, `Log.i(TAG, "open " + uri …)` | A share URL contains its token, so the player needs a separate resume key and must redact the token from logs and storage. |
| libvlc 3.7.2 opens network URLs itself (`new Media(libVlc, uri)`); the only global option set is `--avi-index=3`. | `VideoEngine.options`, `VideoEngine` open path | Range and seeking are libvlc's HTTP access module's job. Reconnect options are unconfigured. |
| Homeboard is one APK (`:app`) and `task deploy` installs it on Cast1, the Pixel and the tablet. It has no `ACTION_SEND` filter and no phone-specific module. | `launcher/settings.gradle`, `AndroidManifest.xml`, `AGENTS.md` | The Share target is a new activity in the same APK. On a TV it is inert (nothing shares video to a TV). |
| The control interface (`ControlHub`, `ControlServer` on port 8780, per-device keys, `_homeboard._tcp` NSD announcement) is **planned, not built**. Stage 1 waits on Will's Decision 1 (may a command take the screen); stage 2, the listener, waits on Decision 3 (plain HTTP or TLS). | `TODO.md` "Control interface stage 1/2"; [control interface plan](2026-11-20-control-interface.md#transports) | Layer 2 needs a way to tell the TV "play this". That way is the control listener (Approach, Question 1). |
| A real phone browser has never reached a TV listener in testing: the coordinator restricts host traffic to enrolled devices, and on-device probes stand in. | `TODO.md` Watch "Phone editor over the real LAN"; [scale acceptance](../testing/2026-11-26-dashboard-scale-acceptance.md#phone-transport-and-isolated-probes) | Pixel ↔ Cast1 reachability is the first hardware step, not an assumption to build on. |
| Storage: `getCacheDir()` and `getExternalFilesDir()` are used elsewhere; nothing measures free space. | `StationMapView`, `Config` | Cast1's free space is **unmeasured**. The plan measures it first. |

## Approach

| Question | Decision | Rejected, in one line |
|---|---|---|
| Layer 1 transport | Extend the phone editor's listener with a resumable upload: `PUT` slices of 8 MiB with `Content-Range`, authenticated by the existing session header. | NanoHTTPD's multipart `parseBody`: it buffers to a temp file of its own choosing, cannot resume, and reports no progress per slice. |
| Layer 1 storage | One app-private folder, `files/sent-videos/`, managed by a new `SentVideoStore`: a space check before sending, at most one finished file and one partial, swept by age. | `getCacheDir()`: Android may evict a multi‑GB cache file between "upload finished" and "play", which would read as a random failure. |
| Layer 1 playback | Play after the upload completes, through the existing `VideoPlayerActivity` with an explicit intent. | Play while uploading: an MP4 with its index at the end cannot start anyway, and a growing file needs a blocking reader that libvlc does not have (Question 4). |
| Layer 2 server | The phone serves exactly one shared file per share from a short-lived NanoHTTPD listener inside a foreground service, with single-range `206` responses. | Upload from the phone app instead: the TODO asks for no upload, and a 3 GB film would need 3 GB on Cast1. |
| Layer 2 "play this" | The phone, once added as a device through the control interface's **Add a device**, sends a new `video.play` command to the control listener with the share URL. | A second, share-only listener on the TV: another standing surface and a third pairing story, which the control interface plan exists to prevent. |
| Layer 2 alternatives | Not used: Google Cast's default receiver (plays outside Homeboard with the Chromecast's narrow format list) and a DLNA renderer (UPnP AVTransport has no authentication). | Both named here so they are not rediscovered. |
| Liveness | The TV probes the share URL with `HEAD` every 5 s while the player is open and classifies failures; it tells the phone when it is done (`DELETE`). | Trusting libvlc's events alone: a dropped HTTP connection may surface as end of stream, and "the film ended" would then be shown when the phone fell asleep. |
| Magnet links | Out of scope here. A shared `magnet:` text is handed to the [magnet sharing](2026-12-10-magnet-sharing.md) feature once it exists; torrent files are never accepted (`AGENTS.md`). | Accepting `.torrent` in the Share target: against the project rule. |

## Layer 1: send a file from the paired-phone page

Works from any phone or computer with a browser, because it is only the existing page with a
new section. The person opens **Configure from phone** on the TV, scans the QR code, accepts
the code, and finds **Play on the TV** on the page, with two entries: **Play a link** (Phase 0,
the planned URL entry) and **Send a video from this phone**.

```mermaid
flowchart TD
  A["TV: Home settings<br/>Configure from phone"] --> B["Phone scans QR,<br/>TV asks Allow"]
  B --> C["Page: Play on the TV"]
  C --> D{"Link or file?"}
  D -- "link" --> L["POST /api/video-play<br/>url"]
  D -- "file" --> E["Choose a video<br/>input type=file"]
  E --> F["POST /api/video-upload/start<br/>name, size, type"]
  F --> G{"Fits on the TV?"}
  G -- "no" --> H["Too big: says how much fits"]
  G -- "yes" --> I["PUT 8 MiB slices<br/>Content-Range, session header"]
  I --> J{"All bytes received?"}
  J -- "connection lost" --> K["Paused: Continue sending<br/>partial kept 1 h"]
  K --> I
  J -- "yes" --> M["TV: SentVideoStore<br/>marks file complete"]
  M --> N["TV starts VideoPlayerActivity<br/>explicit intent, resume key"]
  L --> N
  N --> O["Player in front: the session stays<br/>(Decision 2 reversed)"]
  O --> P["Page: Playing on TV, pause, play, stop,<br/>send another"]
```

### The upload protocol

All on the existing listener, all behind the existing Host, Origin and session checks:

| Request | Body | Answer |
|---|---|---|
| `POST /api/video-upload/space` | `{}` | `{maxBytes}`, shown before a file is chosen. (Added while building.) |
| `POST /api/video-upload/start` | JSON `{name, size, type, lastModified}` | `{uploadId, offset, fits, maxBytes}`. `offset` is non-zero when a partial with the same name, size and `lastModified` exists, so a dropped upload resumes. Refuses while another upload is running. |
| `PUT /api/video-upload/<uploadId>` | Raw bytes, `Content-Type: application/octet-stream`, `Content-Range: bytes a-b/size`, at most 8 MiB | `{offset}`. `a` must equal the stored offset, otherwise `409` with the real offset. Chunked bodies refused. |
| `POST /api/video-upload/status` | `{uploadId}` | `{offset, size, state}` for a page that reloaded. |
| `POST /api/video-upload/cancel` | `{uploadId}` | Deletes the partial. |
| `POST /api/video-play` | `{uploadId}` or, Phase 0, `{url}` | Answers `{ok}`, then starts the player once that answer has been written and the connection closed (`PhoneEditorServer.afterResponse`, run from NanoHTTPD's `closed` callback); the session then ends with `onPause`. One endpoint serves both, so there is no separate `/api/video-url`. |

Details that follow from the current server:

- The `PUT` path is matched **before** the 512 KB JSON gate, parses `Content-Length` as a
  `long`, and copies straight from `request.getInputStream()` to the file on the worker
  thread. Each slice holds one of the 4 workers for a few seconds at most, so status polls
  still get through.
- Each slice counts as activity (`session.authorized(token, true)`), so a long upload does not
  hit the 15 min idle limit.
- 8 MiB keeps a slice well inside the 5000 ms read timeout on a working link and makes resume
  cheap. **Assumption:** Cast1 receives at several MB/s over Wi‑Fi; Verification step 2
  measures it, and the slice size changes if it does not.
- The page uses `XMLHttpRequest`, because `fetch` reports no upload progress.
- The TV never serves the file back. The "no file server" property of `PhoneEditorServer`
  stays true.
- The page cannot keep the phone awake: the Screen Wake Lock API needs a secure context, and
  a plain-HTTP page on a `192.168…` address is not one. The page says so plainly ("Keep this page open until the
  video is on the TV") and resumes after the phone wakes.

### Space, limits and clean-up on the TV

**Assumption:** a Chromecast HD has 8 GB of storage with a few GB free after system and apps;
Cast1's real figure is unknown until Verification step 1 records it.

- **What fits:** `StorageManager.getAllocatableBytes` for the data volume, minus a 128 MiB
  reserve (Decision 9; the plan first said 1 GiB, which left Cast1 nothing) so the TV keeps working. The page shows the figure before a file is chosen ("Up
  to 2.1 GB fits on this TV right now"). On `start`, `allocateBytes` claims the space, which
  may clear other apps' caches as Android allows; if it fails, the answer is "too big" with
  the figure.
- **One at a time:** one upload in progress per TV, one finished file kept. A new upload
  deletes the previous finished file once it starts.
- **Kept for resume:** the finished file stays up to 24 h so Continue watching can resume it
  the same evening, then a sweep deletes it (Question 3). A partial is deleted after 1 h
  without progress.
- **Sweep:** on app start and when the phone editor opens: delete partials older than 1 h,
  finished files older than 24 h, and anything in the folder that is not tracked.
- **Names and resume (as built):** each file lives at `sent-videos/<key>/<name>`, where
  `<key>` is 16 hex characters of SHA‑256 over the cleaned name and the size, and `<name>` is
  the person's file name with control characters and path separators removed, at most 120 characters.
  The path is therefore stable for the same file, so the player's existing resume (keyed by
  URI) resumes a re-sent copy, and the player's title (the last path segment) is the person's
  file name. This replaces the planned `sent:` resume-key extra for layer 1, so layer 1 needs
  no change to `VideoPlayerActivity`. The extension is a hint; libvlc detects the format from
  content.

### What the TV shows during layer 1

While receiving, a one-line label sits under the phone-connected dot at the top right of
Home: "Receiving `holiday.mp4` from the phone · 45 %" (`MainActivity.phoneReceiving`; the
QR panel is already closed by then, so the label replaces the planned panel line). The person
can keep using Home. When it completes, the player opens on its own with the file's name as
its title. The "Sent from your phone" label waits for the player change in Phase 4, because
`VideoPlayerActivity` was being edited by another agent when this was built. If someone presses Home or opens another app mid-upload, the session ends
as it does today; the partial is kept for 1 h and the page offers **Continue sending** after
the TV's editor is opened again.

## Layer 2: Share → Play on Homeboard TV

```mermaid
flowchart TD
  A["Phone: any app's Share sheet<br/>video or audio file"] --> B["Play on Homeboard TV<br/>ShareToTvActivity"]
  B --> C{"A TV added on this phone?"}
  C -- "none" --> D["Add a TV: shows the steps<br/>(control interface Add a device)"]
  C -- "one or more" --> E["TVs found by NSD<br/>_homeboard._tcp"]
  E --> F{"Phone on Wi-Fi with<br/>a site-local address?"}
  F -- "no" --> G["Join the TV's Wi-Fi"]
  F -- "yes" --> H["PhoneShareService starts<br/>foreground, notification"]
  H --> I["Phone server on its LAN address<br/>/s/token/name"]
  I --> J["POST video.play to the TV<br/>device key, URL, title, size"]
  J --> K{"TV accepts?"}
  K -- "refused" --> L["Notification says why,<br/>share ends"]
  K -- "done" --> M["TV: VideoPlayerActivity<br/>libvlc fetches with Range"]
  M --> N["TV probes HEAD every 5 s"]
  N --> O["Player closes: DELETE share,<br/>phone stops serving"]
```

### How the phone reaches the TV

The phone must tell the TV a URL, and the TV has no standing way in today. The control
interface plan already designs that way: an opt-in listener on port 8780, devices added on the
TV with a code and an Allow question, per-device keys, a device list with Remove, rate limits,
and an NSD announcement of `_homeboard._tcp` with the TV id and name. The phone running
Homeboard becomes one more device ("Will's Pixel"), added once. Layer 2 then adds one verb:

`video.play {url, title, size, mime, shareId, from}`, class **navigation** (it takes the
screen, so Decision 1 governs it). The TV accepts it only when:

- the URL scheme is `http`, the host is a private IPv4 address and **equals the requesting
  device's source address**, so a device can only ask the TV to fetch from itself and the TV
  never becomes a fetcher for other hosts on the LAN;
- the path has the share shape `/s/<43 base64url characters>/<name>`;
- `size` is present and positive, or `0` for a source that cannot seek (see below).

On success the TV starts `VideoPlayerActivity` with the URL, a resume key (`share:` plus
device id, name and size), the label "From Will's Pixel", and the probe settings. It never
adds the URL to recent URLs, because it dies with the share.

### The phone side

All new, in the same APK, active only on a phone or tablet:

- `ShareToTvActivity`: exported, `ACTION_SEND` for `video/*` and `audio/*` with
  `EXTRA_STREAM`; label **Play on Homeboard TV**. It chooses the TV (skipped when only one is
  added and found), forwards the stream URI's read grant to the service in the start
  intent's `ClipData` with `FLAG_GRANT_READ_URI_PERMISSION`, and finishes. A shared
  `text/plain` that is an `http(s)` link is sent as a link (the URL path); a `magnet:` link is
  left to the magnet feature; anything else is refused with a message.
- `PhoneShareService`: foreground service with a notification ("Playing `holiday.mp4` on
  Living room TV", **Stop**), a partial wake lock and a Wi‑Fi lock while sharing. Type
  `dataSync` (`FOREGROUND_SERVICE_DATA_SYNC`), since the phone transfers data and plays
  nothing. Homeboard targets API 34, so Android 15's 6 h daily cap on `dataSync` for apps
  targeting 35 does not apply yet; the next target bump must revisit this.
- `PhoneShareServer`: NanoHTTPD bound to the phone's site-local IPv4 Wi‑Fi address only
  (the same selection as `PhoneEditor.address`), on an ephemeral port.
- `TvDirectory` and `TvClient`: NSD discovery and the control-interface client, sharing the
  device key store the Add a device flow creates.

The service opens the URI once with `openAssetFileDescriptor(uri, "r")` and keeps the
descriptor for the share. Each request reads with positional reads (`FileChannel.read(buffer,
position)`), because two concurrent ranges on one descriptor would otherwise fight over its
shared offset. **Assumption:** the forwarded grant lets a service open the URI after the
activity has finished; Verification step 9 checks it on the Pixel with Files, Photos and a
Downloads item.

### Range

- `GET` and `HEAD` only, only the share's own path. `Accept-Ranges: bytes`, `Content-Type`
  from `ContentResolver.getType`, `Content-Length` from the descriptor.
- One range per request: `bytes=a-b`, `bytes=a-` and `bytes=-n` give `206` with
  `Content-Range`; a range past the end gives `416` with `Content-Range: bytes */size`; a
  multi-range header is answered with `200` and the whole body, which RFC 9110 permits.
- A source whose length is unknown (a pipe, not a file) is served whole with `Accept-Ranges:
  none` and `video.play` carries `size: 0`; the TV then says "This video can't be skipped
  through because the phone can't jump within it" and plays from the start (Question 5).
- At most 4 concurrent connections per share; libvlc opens a new range per seek.

### The share link

`http://<phone-ip>:<port>/s/<token>/<name>`, where `name` is the sanitised display name so
libvlc and `VideoText.displayName` see a sensible last segment.

| Property | How |
|---|---|
| Unguessable | 32 bytes from `SecureRandom`, base64url (43 characters), compared in constant time as `PhoneEditorSession.equal` does. |
| Single purpose | One token, one file, `GET` and `HEAD` only, nothing else served. `DELETE` on the same path ends the share. |
| Pinned to the TV | Requests are accepted only from the address the phone sent `video.play` to. If NSD reports a new address for the same TV id during a share (a DHCP change on the TV), the pin moves with it. |
| LAN only | Bound to the phone's site-local IPv4 address; requests from non-private addresses dropped; never bound on mobile data or a VPN interface; no relay, no cloud, no port mapping. |
| Expiring | Ends at the first of: the TV's `DELETE` when its player closes; **Stop** in the notification; 10 min without a request from the TV (its probe runs every 5 s while the player is open, so this means the TV is gone); 12 h after the share started; a change of the phone's network. |
| Revoked cleanly | After Stop the listener answers `410 Gone` for 60 s, so the TV can say "stopped on the phone" rather than guess, then closes. The token is in memory only; the process dying revokes it. |
| Not stored | The TV keeps the token only in the running player; the resume key and logs never contain it (see Player changes). |

**DHCP changes.** The TV's address changing mid-share: the pin follows NSD, and the probe's
next success moves playback on. The phone's address changing: the URL host is dead; the
phone ends the share with "Wi‑Fi changed, sharing stopped" and the TV shows the phone went
away; sharing again resumes at the saved place because the resume key does not depend on the
URL. Re-pointing the TV to the phone's new address automatically is Phase 6 polish.

### Sequence

```mermaid
sequenceDiagram
  participant U as Person
  participant P as Phone: Homeboard
  participant S as Phone: share server
  participant T as TV: control listener
  participant V as TV: player and libvlc
  U->>P: Share, Play on Homeboard TV
  P->>S: start, token, bind LAN address
  P->>T: POST video.play, device key, URL, size
  T->>T: check URL host equals sender address
  T->>V: start player with URL and resume key
  T-->>P: done
  V->>S: GET Range bytes=0-
  S-->>V: 206 Partial Content
  U->>V: right three times on the remote
  V->>S: GET Range bytes=N-
  S-->>V: 206 from N
  loop every 5 s while the player is open
    V->>S: HEAD share URL
    S-->>V: 200
  end
  Note over P,S: phone screen off, Wi-Fi drops
  V->>S: HEAD share URL
  S--xV: timeout, three times
  V->>V: pause, show phone isn't answering
  Note over P,S: phone back on Wi-Fi
  V->>S: HEAD share URL
  S-->>V: 200
  V->>S: GET Range from saved position
  U->>V: Back, player closes
  V->>S: DELETE share URL
  S-->>V: 204
  P->>U: notification, Finished on Living room TV
```

### Share session states

```mermaid
stateDiagram-v2
  [*] --> Starting: Share chosen
  Starting --> Refused: TV said no, or no Wi-Fi
  Starting --> Serving: video.play done
  Serving --> Streaming: TV fetching
  Streaming --> Serving: TV paused, probes only
  Serving --> Streaming: TV fetching again
  Streaming --> Unreachable: TV probes stop for 30 s
  Unreachable --> Streaming: TV fetching again
  Unreachable --> Ended: 10 min without the TV
  Streaming --> Ended: TV sent DELETE
  Serving --> Ended: TV sent DELETE
  Streaming --> Stopping: Stop pressed
  Serving --> Stopping: Stop pressed
  Stopping --> Ended: 60 s answering 410
  Serving --> Ended: phone network changed or 12 h
  Streaming --> Ended: phone network changed or 12 h
  Refused --> [*]
  Ended --> [*]
```

### When the phone sleeps, leaves, or stops sharing

The TV's probe sees one of four outcomes, and each maps to its own words. Three failures in
a row (15 s) count as a failure; while libvlc still has buffered video it plays on under a
quiet banner, and when it runs dry the full panel appears and playback pauses with the
position saved.

| What happened | What the TV sees | What the TV shows | What the phone shows |
|---|---|---|---|
| Stop pressed on the phone | `410 Gone` | "Will's Pixel stopped sharing `holiday.mp4`." **Close** (focused), **Keep waiting** | Notification gone; a toast "Stopped" |
| Homeboard on the phone killed | Connection refused | "Homeboard on Will's Pixel is no longer sharing. Share the video again to carry on from 42:10." **Close**, **Keep waiting** | Nothing (the process is gone) |
| Phone asleep, out of range or off this Wi‑Fi | Timeout or no route | "Will's Pixel isn't answering. It may be asleep or off this Wi‑Fi. Trying again…" with a countdown; recovers on its own when the probe succeeds. **Close**, **Try now** | On return: notification back to "Playing on Living room TV" |
| Link no longer valid (pin moved, 12 h passed) | `403` or `404` | "This share has ended. Share the video again from the phone." **Close** | Notification gone |
| Film finished | libvlc end of stream at the known length, probe still `200` | "Finished" chip, then the player closes as it does for any file; `DELETE` sent | "Finished on Living room TV", then gone |

**Assumption:** with a foreground service, a partial wake lock and a Wi‑Fi lock, a Pixel with
its screen off keeps serving through Doze. Android exempts foreground-service processes from
Doze's network restrictions, but whether the Pixel keeps the radio responsive for a 2 h film
is measured, not assumed (Verification step 11). If it fails, the fallback is asking for the
battery-optimisation exemption (Question 6).

## Player changes shared by both layers

Layer 1 needs none of these (see Names and resume); they are built with layer 2 in Phase 4.

- **Resume key extra** (`EXTRA_RESUME_KEY`): when present, `VideoStore` keys by it instead of
  `uri.toString()`, so neither a token URL nor an app-private path is stored, and a re-share or
  re-send resumes.
- **Source label extra**: "From Will's Pixel" or "Sent from your phone" under the title, on
  the Opening screen and in the controls.
- **Log redaction**: the `open <uri>` info line and any error text print `/s/…/<name>`
  instead of the token.
- **Share probe**: a small `ShareWatch` owned by the player runs the `HEAD` probe, classifies
  the result, drives the banner and panel above, and sends `DELETE` in `onDestroy`
  (best effort, 2 s timeout).
- **libvlc reconnect**: whether libvlc 3.7.2's HTTP module offers a usable reconnect option
  (VLC has had `http-reconnect`) is checked against the 3.7.2 option list during Phase 4, the
  same way the video player plan confirms its options; the probe and reopen-at-position work
  without it.

## Security and privacy

- **Nothing leaves the LAN.** No cloud service, relay, account, push channel or telemetry in
  either layer. Both listeners bind only to a site-local IPv4 address and drop non-private
  sources.
- **No new credentials for layer 1**: the upload uses the phone editor's TV-approved session
  and inherits its Host, Origin, same-origin and expiry rules.
- **One credential per phone for layer 2**: the control interface's device key, created after
  Allow on the TV, listed and removable there. The share token is a capability for one file
  for one TV, short-lived and in memory.
- **The TV cannot be steered at other hosts**: `video.play` URLs must point back at the device
  that sent them.
- **Plain HTTP**, as for the phone editor and the control interface (its Decision 3): someone
  sniffing the home network during a share could read the token and fetch the same file while
  the share lives. Pinning to the TV's address makes casual reuse fail; it does not stop an
  attacker who can spoof addresses on the LAN. This is the same posture as the rest of
  Homeboard's local surfaces, stated so it is a choice, not an oversight.
- **Minimal retention**: the TV keeps one sent file for at most 24 h, never the share token;
  the phone keeps nothing after a share.
- **Android 16+ local network permission**: the phone editor plan records the coming
  permission for apps targeting API 37. When Homeboard targets it, the phone asks at the first
  Share, not at install. Homeboard targets 34 today.

## Accessibility and the D-pad and phone UX

- **TV, remote only.** Every TV state has a default focus and works with D-pad, OK and Back:
  the "isn't answering" panel focuses **Close** only after the automatic retries end, so a
  stray OK during a short Wi‑Fi blip does not close the film. Text at the player's existing
  sizes, never colour alone (an icon and words for each state), content descriptions for
  TalkBack.
- **Phone page.** The file chooser is a real `<input type=file>` behind a labelled 48 px
  button; progress is a `<progress>` with `aria-valuetext` ("45 percent, about 2 minutes
  left"), announced in the existing live region at 25 % steps, not every tick; errors appear
  in the existing `role=status` area next to the action that fixes them; the layout holds at
  320 px; reduced motion stops the progress shimmer. English and Thai strings.
- **Share target.** One clear label, a TV chooser only when there is a real choice, and a
  notification with a single **Stop** action that a screen reader announces with the file
  and TV names.

## Failure states

| Situation | Layer | What the person sees |
|---|---|---|
| File larger than the TV can hold | 1 | Before sending: "`film.mkv` is 3.4 GB; this TV has room for 2.1 GB." Choose another, or use Share from Homeboard on Android, which needs no space. |
| Upload interrupted (phone slept, Wi‑Fi blip) | 1 | "Sending paused at 38 %." **Continue sending**; the partial waits 1 h. |
| TV editor closed mid-upload (Home pressed, TV off) | 1 | "The TV closed the connection. Open Configure from phone on the TV, then Continue sending." |
| Another upload already running | 1 | "The TV is receiving another video. Wait for it or cancel it on that phone." |
| Nothing playable after upload | 1, 2 | The player's existing nothing-playable screen with the name. |
| No TV added on this phone | 2 | Share target opens **Add a TV** with the steps on the TV. |
| TV not found on this network | 2 | "Living room TV isn't on this Wi‑Fi right now." |
| Phone on mobile data only | 2 | "Join the same Wi‑Fi as the TV to play on it." |
| TV refuses (`not_on_home`, `busy`, `limited`, control off) | 2 | The notification names the reason in the control interface's words. |
| Phone sleeps, leaves, stops | 2 | The table above. |
| Source cannot seek | 2 | Plays from the start with "can't skip through" notice. |

## Cooper design review

Applied the [shared Alan Cooper design filter](/home/will/docs/howtos/alan-cooper-design-filter.md).

**Scope and baseline.** The paired-phone page at `5e2e019`, the `VideoPlayerActivity` screens
in the video player plan's mockups, Android's Share sheet, and the control interface's Add a
device flow. Platforms: Cast1 with a remote; the Pixel's Chrome and Share sheet; any laptop
browser.

**Profile and goal.** Observed: Will has a video on his Pixel and wants it on the TV now,
without copying files around or typing addresses with a remote. Assumptions, not evidence:
the household also has visitors with iPhones or laptops (hence layer 1), and films run up to
2 to 3 hours. The goal is "it's playing on the TV", never "manage files on the TV".

**Scenarios.** Ordinary: Share → Play on Homeboard TV → it plays; seek with the remote.
Variation: a guest's iPhone uses the page to send a short clip. Interruption: the phone sleeps
or walks out of range mid-film; the TV explains and recovers on its own. Finish: the film
ends, the phone's notification goes away, nothing is left on the TV after a day.

| Severity | Likely behaviour without design → cost | Proposed behaviour and reason |
|---|---|---|
| Blocks goal | The TV stops with a generic error or "Ended" when the phone sleeps | Probe-based states that name the phone and what to do; automatic recovery |
| Blocks goal | A big file fails after minutes of uploading because the TV is full | The space check before the first byte, with the figure |
| Substantial risk | A share link works for anyone, forever | 256-bit token, pinned to the TV, ended by Stop, `DELETE`, idle and 12 h limits |
| Substantial friction | The page loses a 1 GB upload on a Wi‑Fi blip | Resumable slices; **Continue sending** |
| Substantial friction | Re-finding the place after a re-share | Resume key independent of the URL |
| Substantial risk | Sent files fill the TV over months | One file kept, 24 h sweep |
| Polish | A long file name crowds the TV title | One line with ellipsis, as the player already does |

**Disposition: conditional.** The mockups are reviewable. Pixel ↔ Cast1 reachability,
Cast1's free space and Wi‑Fi throughput, the Pixel's behaviour with the screen off, and URI
grant lifetime are unverified until the steps below run on hardware. Layer 2's entry depends
on the control interface's Decisions 1 and 3.

## Mockups

Self-contained, 1440×900, inline CSS only. States: empty, loaded, error and narrow on the
phone page; the Share entry, TV chooser, sharing status and its errors on Android; and the
TV's receiving, preparing, buffering, phone-went-away, link-ended and done states.

[![Paired-phone page: empty, file chosen, sending, playing on the TV](2026-12-11-play-from-phone/phone-page.png)](2026-12-11-play-from-phone/phone-page.html)

The page's new section, left to right: empty (how much fits), a file chosen, sending with
progress, and what the page shows while the TV plays (it stays connected: pause, play, stop, send another).

[![Paired-phone page errors and the narrow layout](2026-12-11-play-from-phone/phone-page-errors.png)](2026-12-11-play-from-phone/phone-page-errors.html)

Too big for the TV, sending paused with Continue sending, the TV closed the connection, and
the 320 px layout.

[![Android Share sheet entry, TV chooser and sharing status](2026-12-11-play-from-phone/share-sheet.png)](2026-12-11-play-from-phone/share-sheet.html)

Play on Homeboard TV in the Share sheet, the TV chooser (only with two TVs), the sharing
notification and status, no TV added, and not on Wi‑Fi.

[![TV states: receiving, preparing, buffering, phone went away, ended, done](2026-12-11-play-from-phone/tv-states.png)](2026-12-11-play-from-phone/tv-states.html)

The TV's states for both layers, with the remote's default focus marked.

## Test plan

### Host-testable with fakes (`task check`, `task phone:check`)

| Test | What it proves | Fake |
|---|---|---|
| `RangeHeaderTest` | `a-b`, `a-`, `-n`, past-the-end `416`, multi-range → `200`, empty file, malformed headers | none (pure parser) |
| `PhoneShareServerTest` | Real NanoHTTPD on loopback: `206` bytes match, `HEAD`, wrong token `404`, wrong source `403`, `410` for 60 s after Stop, idle expiry, 4-connection cap, concurrent ranges stay correct | byte-array source, injectable clock and source-address check |
| `ShareTokenTest` | Length and alphabet, constant-time compare, redaction helper | none |
| `SentVideoStoreTest` | Space rule with reserve, one-file policy, sweep ages, partial resume offset, name sanitising, resume key | fake allocatable bytes, fake clock, temp folder |
| `PhoneVideosUploadTest` | Upload path on `PhoneEditorServer`: session and Origin required, octet-stream only, `Content-Range` continuity and `409`, chunked refused, lengths over 2 GB parsed, session closed mid-upload → `403`, resume after a new session | fake `Host`, loopback client |
| `ShareWatchTest` | Probe outcomes `200`/`410`/refused/timeout/`403` → states; three-failure threshold; recovery; `DELETE` on close | fake prober, fake clock |
| `VideoPlayVerbTest` | URL host must equal sender, private range, `http` only, path shape, `size` rules | fake request source (needs `ControlHub` from control stage 1) |
| `phone-video-check.cjs` in `task phone:check` | Page states in Chromium and WebKit: chooser, progress text, paused/continue, errors, 320 px, no external request | a fake upload server in the script |
| Mockup check, like the video player's `check.cjs` | Every mockup renders without overflow or external requests | Playwright container |

### On hardware (through the coordinator only, never direct)

Cast1 is the TV and the Pixel is the phone; every device step is a submitted coordinator
job, as the Chromecast how-to requires. A real phone **browser** reaching a TV listener has
never passed in this project (coordinator host-traffic restriction), so the browser leg uses
an on-device client on the Pixel, like the existing debug `PhoneEditorProbeActivity`, plus one
manual run by Will with Chrome. The numbered steps are under **Verification**.

## Build order

| Phase | Work | Size (estimate) | Depends on |
|---|---|---|---|
| 0 | `PhoneVideos` URL entry: page section, `POST /api/video-play` with a URL, player launch after the answer. (The resume-key and source-label extras and log redaction moved to Phase 4.) | S to M, about 300 lines with tests | Video player (landed) |
| 1 | Layer 1: `SentVideoStore`, upload endpoints, `videos.js` and strings (English, Thai), TV panel progress line, hand-off, sweep | M to L, about 800 lines with tests | Phase 0 |
| 2 | Layer 1 on hardware: storage and throughput, Pixel on-device client upload, Will's Chrome run | S | Phase 1, coordinator |
| 3 | Layer 2 phone side: `ShareToTvActivity`, `PhoneShareService`, `PhoneShareServer` with Range and token, notification, `TvDirectory` | L, about 900 lines with tests | Phase 0 (resume key) |
| 4 | Layer 2 TV side: `video.play` verb, `ShareWatch`, the player's share states, `DELETE` on close; the player's resume-key and source-label extras and log redaction (moved from Phase 0) | M, about 500 lines with tests | Control interface stages 1 and 2 (listener, Add a device) |
| 5 | Layer 2 on hardware: Pixel ↔ Cast1 scenarios | M | Phases 3 and 4 |
| 6 | Polish, only if Will wants it: re-point after the phone's address changes, copy-first for sources that cannot seek, a "Keep on TV" choice | S each | Phase 5 |

**Status 2026‑12‑11:** ~~Phase 0~~ and ~~Phase 1~~ are built and host-tested (`SentVideoStoreTest`, `PhoneVideosTest`, `dev/video-phone-check.cjs`; run them with `task video:send-check`). Phase 2 is the runbook below and has not run. Phases 0 to 2 have no outside dependency. Phase 3 can be built and
host-tested in parallel, but cannot play anything until Phase 4's listener exists.

## Decisions

Will, 2026‑12‑11: "as u recommend". Every open question below is decided as recommended,
and this plan is the contract.

| # | Decision |
|---|---|
| 1 | Build layer 1 now. Layer 2 waits for the control interface's listener; control interface stage 2 is **not** pulled forward. |
| 2 | ~~The phone page does not stay connected during playback; it ends with "use the remote".~~ **Reversed 2026‑12‑11** after Will's first Pixel run: "disconnected after playing once". See [Phone page stays connected while the TV plays](#phone-page-stays-connected-while-the-tv-plays). |
| 3 | The TV keeps the most recent sent file for 24 h, then deletes it. |
| 4 | No playing while uploading; the TV plays when the upload is complete. |
| 5 | A phone source that cannot seek plays from the start with a notice. |
| 6 | Ask for the battery-optimisation exemption only if the screen-off test (step 11) fails. |
| 7 | A shared video follows the control interface's Decision 1. |
| 8 | Audio files go through the same flows. |
| 9 | Will, 2026‑12‑11, after Phase 2 step 2: the free-space reserve is **128 MiB**, not 1 GiB ("#1 but also i'm sure we can free up space by deleting unused apps"). Cast1 showed allocatable 638 783 488 bytes of a 4.67 GB data partition, so 1 GiB left nothing; with 128 MiB and Will's app removals it takes up to 724 MB (18:53). Commit `a8fb027`. |

## Phone page stays connected while the TV plays

**TODO entry:** "Phone page stays connected while the TV plays" (`TODO.md`). Will, 2026‑12‑11, after the
first real Pixel run: **"disconnected after playing once"**. Every further video needed Configure from phone, a new
code and Allow, because `MainActivity.onPause` stopped the listener as soon as the player took the screen. This
reverses Decision 2.

**Decided: the listener and the paired session live while any Homeboard screen is in front (Home or the player),
because the player is Homeboard's own screen started by the phone, and Homeboard leaving the screen is still the
moment nothing on the TV is attached to the phone.** Rejected: a foreground service (a standing listener and
notification with nothing on screen to show for it, plus battery and Play-policy cost, for no gain over the screen
rule); a separate narrow now-playing link (a second credential and listener, the thing the control interface plan
exists to avoid).

**When the listener stops (all of these, each enough on its own):**

| Event | Why it ends |
|---|---|
| The phone taps Done (`/api/stop`) or the TV's Stop | Someone said so |
| 15 min without an action from the phone | The existing idle rule. Reading what plays (`/api/video-status`, polled every 2 s) does **not** count as activity, like `/api/status`; sending, playing, pause, play and stop do |
| No Homeboard screen is in front | `HomeboardScreens` counts activity starts and stops; when the last one stops (Home key, another app over Home or over the player), the session ends. `MainActivity.onStop` checks the same rule |
| Home's activity is destroyed | `MainActivity.onDestroy` stops it |
| The TV's network address changes | The existing 5 s check |

So the listener never runs with nothing of Homeboard on the screen, and an unattended phone drops off 15 min after
its last action whatever the page polls. The exposure is unchanged: unencrypted, LAN only, the same pairing code and
Allow, the same Host and Origin checks; what is new is only that the session survives Homeboard's own player. Battery
and wake: the listener is idle between requests and the TV is already awake while the player runs.

**What the page shows.** A "Playing on <TV>" or "Paused on <TV>" card at the top with the title, a progress bar,
"0:12 of 1:00", **Pause** or **Play**, and **Stop on the TV**, read every 2 s while the page is open
(`/api/video-status`, `/api/video-control`, through `NowPlaying`, which the player attaches to while it is open). The
link and file cards stay below, so another video can be sent at any time; after a send the file card says "Sent
<name>. The TV keeps it for 24 hours so you can carry on later." When the session has ended the page says
"Disconnected from <TV>. The TV ends the connection when Homeboard leaves its screen or after 15 minutes without use
from this phone. Open Configure from phone on the TV to reconnect." A send cut off by a 403 now names all three
causes instead of only "Someone pressed Home". Editing the dashboard from the phone still needs Home in front: those
requests answer "TV unavailable or busy" while the player is up, as before.

[![Paired-phone page: empty, file chosen, sending, playing with controls](2026-12-11-play-from-phone/phone-page.png)](2026-12-11-play-from-phone/phone-page.html)

**Tests:** `HomeboardScreensTest` (a fake player launch over Home does not end the session; Home key from the player
does), `PhoneVideosTest` (a send after a play works; status polls do not keep an idle phone attached, actions do, and
15 min after the last action the session ends; now playing reads and controls a fake player),
`NowPlayingPlayerTest` (the real player screen attaches, obeys pause, play and stop, and detaches when closed), and
`dev/video-phone-check.cjs` (the page's now-playing card, controls, and a second send).

### Separate finding: a page left over from an earlier listener

Will's first send on 2026‑12‑11 failed with "The TV stopped this connection … 0%", one to two minutes after the
first Allow, with the TV on Home and no video played; his page had been loaded before Configure from phone was
reopened (the coordinator's Remote session had expired and Home had closed). Reading `PhoneEditor` and
`PhoneEditorServer`: each opening makes a new `PhoneEditorSession` with new random invitation and token, usually on
the same port (the saved one). A page paired with the earlier listener therefore holds a token the new one has never
seen, and the new listener refuses it cleanly: `/api/status` answers `expired` (the page's 10 s poll then shows
"Editing access ended … reconnect"), any action answers 403, and the old QR invitation answers 422 "Invitation
expired; scan the current QR code". A send that starts before the next poll gets the 403, which is exactly the "TV
stopped this connection" card; reconnecting (code 471207) fixed it, as expected. Cause, as far as the code shows:
the listener restart, not a stale-state bug. No token or editing state can carry over. Accepting the old page would
mean persisting tokens across listener lifetimes, which the phone editor plan rejects; refusing it is right. The
page's 403 text now names "Configure from phone was opened again" among the causes.
`PhoneEditorRestartTest` pins it: a restarted listener on the same port answers `expired` and 403 to the old token,
422 to the old invitation, and accepts a fresh pairing. Not proven on the device: there is no TV log from that run.

## Open questions for Will

1. ~~**How should the phone tell the TV to play (layer 2)?**~~ Decided 2026‑12‑11 as recommended (Decision 1). Options: (a) wait for the control
   interface's listener (stages 1 and 2) and add `video.play` to it; (b) pull stage 2 forward
   now, scoped to Add a device plus `video.play`, which also forces your Decisions 1 and 3
   from that plan; (c) a share-only listener or a TV that browses for phones, both a second
   way in with their own pairing. **Recommendation: build layer 1 now, and (a) for layer 2,
   switching to (b) only if you want the Pixel route before the control interface is
   otherwise scheduled.** Not doing layer 2 at all is also coherent: layer 1 covers any
   phone, at the cost of an upload and TV space.
2. ~~**Should the phone page stay connected while the video plays?**~~ Decided 2026‑12‑11 as recommended (Decision 2). Today the phone session
   ends whenever Homeboard leaves the screen, which the player does. Keeping a narrow "now
   playing" link (pause, stop, position) would be the first exception to that rule.
   **Recommendation: no for now.** The page ends with "Playing on Living room TV, use the
   remote"; revisit with the touch-controls item.
3. ~~**Keep the sent file?**~~ Decided 2026‑12‑11 as recommended (Decision 3). **Recommendation: keep the most recent one up to 24 h** so you can
   resume it the same evening, then delete; never build a library of sent files. The
   alternative, delete when the player closes, saves space but loses resume.
4. ~~**Play while still uploading?**~~ Decided 2026‑12‑11 as recommended (Decision 4). **Recommendation: no**, play when complete; revisit only if
   step 2 shows uploads are slow enough to matter.
5. ~~**A phone source that cannot seek**~~ Decided 2026‑12‑11 as recommended (Decision 5). (a pipe from some apps). **Recommendation: play from the
   start with a notice** for now; add copy-to-phone-first only if real sharing apps hit it
   (step 9 records which do).
6. ~~**If the Pixel stops serving with the screen off**~~ Decided 2026‑12‑11 as recommended (Decision 6)., may Homeboard ask Android to exempt it
   from battery optimisation? **Recommendation: only if step 11 fails**, and then only at the
   moment of the first Share, with the reason.
7. ~~**Should a shared video start at once, or ask on the TV first?**~~ Decided 2026‑12‑11 as recommended (Decision 7). For a phone you have
   already added: **Recommendation: start at once** with "From Will's Pixel" shown, consistent
   with the control interface's recommended answer to Decision 1. If Decision 1 is "never take
   the screen", `video.play` answers `not_on_home` while another app is in front, and the
   phone says so.
8. ~~**Audio files too?**~~ Decided 2026‑12‑11 as recommended (Decision 8). The player already accepts `audio/*`. **Recommendation: yes**, same
   flow, no extra screens.

## Out of scope

iPhone or desktop "share" apps (layer 1 covers them through the browser); playlists or
sharing several files at once; casting the phone's screen; DLNA, SMB and other network
shares (their own TODO items); YouTube and other sites (resolver item); magnet links (the
magnet sharing plan); touch remote controls on the phone page (Question 2).

## Phase 2 hardware runbook (prepared 2026‑12‑11, not run)

Phases 0 and 1 are built and host-tested (`task video:send-check`). Nothing below has run on a
device. Every device step goes through the coordinator as the Chromecast how-to requires;
none may run while another agent holds Cast1. Each step maps to a numbered Verification
step.

1. **Install.** `task deploy` with the commit that carries Phases 0 and 1 (Cast1, the Pixel
   and the tablet get the same frozen APK). Record the version code.
2. **Storage figure (step 1).** Open Home on Cast1 (a passive app-logs job is enough): the
   app-start sweep logs `HB_SENT sweep removed=<n> allocatable=<bytes>`. The same line
   appears each time Configure from phone opens. Record the bytes beside `dumpsys
   diskstats` from a passive job. Expect allocatable to be Android's figure less the 1 GiB
   reserve; if it is under 2 GB, raise it with Will before anyone sends a film.
3. **Reachability (precondition for steps 5 and 6).** The coordinator restricts host
   traffic to enrolled devices, so the browser leg needs a phone on the household Wi‑Fi.
   Will opens Configure from phone on Cast1, scans the QR code with the Pixel's camera and
   accepts the code with the remote. If the page never loads, stop and record the network
   result: the phone cannot reach the TV there.
4. **A link (Phase 0).** On the paired page: ▶ Play on the TV → paste the H.264 fixture's
   LAN URL (served from the host as in the video player plan's step 13) → Play link. Expect
   the page to show "Playing on <TV>", Cast1's player to open with the file name and an
   advancing timecode, and the phone session to end. Repeat with a `magnet:` link and a
   YouTube page: each shows its own message and nothing plays.
5. **A file (step 5).** Will repeats the pairing, chooses a 200 MB fixture in Chrome on the
   Pixel, and presses Send and play. Expect: the Fits line before sending; on Cast1 the
   "Receiving … · n %" label under the phone dot; on completion the player opens with the
   file name. Record the MB/s the page shows (step 2's throughput figure). Then a 1 GB
   fixture the same way.
6. **Interruptions (step 6).** During a 1 GB send, turn the Pixel's Wi‑Fi off at about 40 %:
   the page shows Sending paused; Wi‑Fi on, Continue sending resumes from the TV's offset.
   During another send, press Home on Cast1: the page shows The TV stopped this connection;
   reopen Configure from phone, pair, Continue sending completes.
7. **Kept file and clean-up (step 7).** Send the same file again within the day: it plays
   at once (no upload) and resumes where it stopped. Choose a file larger than the logged
   figure: the page refuses it before sending. The 24 h and 1 h ages are host-tested
   (`SentVideoStoreTest`); on Cast1 confirm only that the folder holds one entry after a
   second, different file is sent (an app-files listing from a passive job, if the
   coordinator offers one; otherwise record it as not observable).
8. **Explicit file intent.** Steps 5 to 7 also prove that the explicit `file:` intent to
   `VideoPlayerActivity` passes Android's file-URI exposure check (same package) and that
   libvlc opens a percent-encoded path, including a Thai file name. If the player refuses
   the file, switch the launch to a `FileProvider` `content:` URI.

Not built and needed before this can be automated: a debug on-device client on the Pixel
(like `PhoneEditorProbeActivity`, but in the phone's copy of the APK and pointed at Cast1's
address) so steps 5 to 7 can run as coordinator jobs without Will's hands.

### Phase 2 results on Cast1 (2026‑12‑11)

The Pixel was not used: it is Will's personal phone and he was using it, so nothing drove
it (coordinator's instruction). Cast1 was exercised by the debug `SentVideoProbeActivity`
(commit `0727cfe`), which pairs with Cast1's own phone listener over its LAN address
([http://192.168.4.61:8765](http://192.168.4.61:8765)) as a phone would, and sends the same requests the page sends.
It proves the TV side on the hardware: listener, storage, slices, resume, the hand-off and
libvlc opening the file. It does not prove a phone's browser or Wi‑Fi speed. Every check
job ends `failed: runtime-log-failure` because Cast1's log buffer still holds an older
`SubtitleLogProbeActivity` crash from 01:13 (another investigation); each job's own lines
are clean and its evidence and logcat exported normally.

1. ~~**Install.**~~ 0.1.263 to 0.1.268 deployed to Cast1 with `HB_FIXTURES=1
   HB_ABIS=armeabi-v7a task deploy DEVICE=chromecast-test-01`; the final run used 0.1.268,
   which carries the committed 128 MiB reserve (`a8fb027`). (0.1.265 and 0.1.267 reported
   `install-foreground-changed`, but the next check job found the frozen APK installed and
   reused it.)
2. ~~**Storage figure.**~~ Raw lines (`HB_SENT_PROBE: STORAGE …`):

    ```text
    17:52 J-ca991089be83 (0.1.264): allocatable=638783488 usable=872353792 free=880742400 total=4671406080 reserve=1073741824
          SPACE maxBytes=0 (0 MB) · STORAGE_BLOCKED · 1 MB refused before any byte
    18:53 J-823f8716c2e8 (0.1.268): allocatable=855703552 usable=1089273856 free=1097662464 total=4671406080 reserve=134217728
          SPACE maxBytes=724558609 (724 MB)
    ```

    **FAIL, then fixed.** With the planned 1 GiB reserve Cast1 could take nothing: Android's
    allocatable figure (639 MB of a 4.67 GB data partition) already leaves out Android's own
    margin, and the reserve on top took the rest. Will chose 128 MiB (Decision 9 below);
    with it and the space his app removals freed, Cast1 takes up to 724 MB now. Clips fit,
    films do not; films need layer 2.
3. **Reachability (Pixel to Cast1).** Not run: needs Will (instructions below).
4. ~~**A link (Phase 0).**~~ **PASS** on Cast1 through the on-device client,
   J‑8f62b68ccdd7 (0.1.263):

    ```text
    17:41:28.172 HB_SENT_PROBE: refused magnet:?xt=urn:btih:abc as videoUrlScheme
    17:41:28.243 HB_SENT_PROBE: refused https://www.youtube.com/watch?v=abc as videoUrlPage
    17:41:28.317 HB_SENT_PROBE: refused http://user:secret@192.168.4.25:8099/x.mp4 as videoUrlPassword
    17:41:28.387 HB_SENT_PROBE: LINK_PASS play answered {"ok":true}; the player should open http://192.168.4.25:8099/real_MFUa0ZCAS50.mp4
    17:41:28.966 HB_PLAYER: open http://192.168.4.25:8099/real_MFUa0ZCAS50.mp4 start=0 demux=null
    17:42:35.470 HB_PLAYER: ended at=64750 length=65109 … displayed=1942, lost=0, … playedAudio=1401
    ```

    The answer reached the client 0.6 s before the player opened, as `afterResponse`
    intends. The phone-browser half of this step needs Will.
5. **A file.** TV side **PASS** on 0.1.268 (production reserve), J‑823f8716c2e8; the
   phone-browser half and real Wi‑Fi speed need Will:

    ```text
    18:53:52.157 HB_SENT_PROBE: THROUGHPUT 64 MiB in 2.69 s = 25.0 MB/s (on-device client, not Wi-Fi)
    18:53:53.289 HB_SENT_PROBE: TOO_BIG refused 724549633 bytes, maxBytes=724549632
    18:53:54.392 HB_SENT_PROBE: receiving label: Receiving ทดสอบ วิดีโอ seek_faststart_120s.mp4 from the phone · 32%
    18:53:54.468 HB_SENT_PROBE: RESUME 409 offset=1000000 matches 1000000
    18:53:54.844 HB_SENT_PROBE: KEPT re-send answered complete with the same id
    18:53:54.911 HB_SENT_PROBE: SENT_PASS play answered {"ok":true}; the player should open ทดสอบ วิดีโอ seek_faststart_120s.mp4
    18:53:55.486 HB_PLAYER: open file:///data/user/0/net.biohack.homeboard.debug/files/sent-videos/c74889b84343d000/%E0%B8%97…%20seek_faststart_120s.mp4 start=0 demux=null
    18:55:56.988 HB_PLAYER: ended at=119703 length=120000 … displayed=2991, lost=0, … playedAudio=5625, lostAudio=0
    ```

    Earlier runs agree: J‑4f489a5c3d62 44.5 MB/s, J‑e831fd08f6d2 43.0 MB/s,
    J‑ed089b15816e 23.0 MB/s for 64 MiB into the TV. The device writes far faster than
    a phone's Wi‑Fi will deliver, so storage is not the bottleneck.
6. **Interruptions.** The 409-and-continue path passed above. The Wi‑Fi-off and Home-pressed
   cases need Will (instructions below).
7. ~~**Kept file and clean-up.**~~ **PASS** for the kept re-send (above) and for "a new
   upload replaces the finished file": the 18:53 throughput upload removed the Thai file
   kept from the 18:25 run, so the re-send had to upload again. The 24 h and 1 h ages
   are host-tested only.
8. ~~**Explicit file intent.**~~ **PASS**: the explicit `file:` intent to
   `VideoPlayerActivity` raised no `FileUriExposedException`, and libvlc opened the
   percent-encoded Thai path and played it to the end (above). No `FileProvider` needed.

**Apps removed from Cast1 during the run.** While a coordinator Remote session
(J‑c95cf002d81e) was reading app sizes in Settings, Will removed apps on purpose with the
physical remote; his presses and the session's Up/Down presses interleaved on the same
screen. Package lists from inspect J‑4fa349953218 (18:28) and J‑89257fe71b69 (18:40)
differ by seven packages, all removed:

| Package | App | Size in Settings |
|---|---|---|
| `net.biohack.homeboard.dashboardproof` | Homeboard 4K Dashboard Test | 11.22 MB |
| `org.worldfoundry.adventatl` | Tide Harbour spike | 10.95 MB |
| `org.worldfoundry.adventspk` | Tide Harbour spike | 7.72 MB |
| `org.worldfoundry.game.aquarium` | World Foundry Aquarium Screensaver | 27.45 MB |
| `org.worldfoundry.nativetests` | WF Native Tests | 2.90 MB |
| `org.worldfoundry.wf_game` | Cat-Boom! (assumed from the list position) | 7.24 MB |
| `org.worldfoundry.wf_game.qbert` | WF Q*bert | 32.95 MB |

Allocatable space went from 638.8 MB (17:52) to 855.7 MB (18:53). Lesson kept for
later runs: read storage through the probe or inspect, never by navigating Settings, since
a person may be using the physical remote.

### Pixel steps that need Will (about two minutes)

Nothing here can be driven by the coordinator without taking over Will's phone.

1. On Cast1, with the TV remote: open Homeboard's menu → **Configure from phone**. A QR
   code appears.
2. On the Pixel, point the camera at the QR code and open the link. On the TV, press OK on
   **Accept** when the code matches.
3. On the phone page tap **▶ Play on the TV**, paste
   [http://192.168.4.25:8099/real_MFUa0ZCAS50.mp4](http://192.168.4.25:8099/real_MFUa0ZCAS50.mp4) into **Video address**, tap **Play link**.
   Expect: the page says "Playing on …", the TV plays the clip. (Steps 3 and 4.)
4. Repeat 1 and 2, tap **▶ Play on the TV** → **Choose a video**, pick any video under
   700 MB from the Pixel, tap **Send and play**. Note the MB/s the page shows. Expect: the
   "Receiving … %" label on the TV, then the player. (Step 5.)
5. Optional, step 6: during a send, turn the Pixel's Wi‑Fi off for five seconds and back on,
   then tap **Continue sending**.

## Verification

1. **Cast1 storage.** Coordinator passive job records `dumpsys diskstats` and the debug log
   line `SentVideoStore allocatable=<bytes>` on Cast1. Record free and allocatable bytes;
   adjust the reserve if Cast1 has under 2 GB to give.
2. **Throughput.** From the Pixel's on-device client, upload a 200 MB and a 1 GB fixture to
   Cast1 through the phone editor; record MB/s and time; confirm each slice completes inside
   the read timeout.
3. **Unit and page tests pass** in `task check` and `task phone:check`: the tests in the
   host-testable table, raw output pasted.
4. **Mockup check:** a `check.cjs` in this plan's bundle renders every mockup with no overflow
   and no external request, in the Playwright container.
5. **Layer 1 end to end on Cast1.** Upload the H.264 fixture from the Pixel's on-device
   client: TV panel shows progress; on completion the player opens with "Sent from your
   phone"; picture advances. Then Will repeats it once with Chrome on the Pixel and records
   the result.
6. **Layer 1 interruptions.** Turn the Pixel's Wi‑Fi off at about 40 %: page shows Sending
   paused; on again → Continue sending resumes from the stored offset (log shows the `409`
   check passing at the right offset). Press Home on the TV mid-upload: page says the TV
   closed the connection; reopen the editor, Continue sending completes.
7. **Layer 1 limits and clean-up.** A fixture larger than the allocatable figure is refused
   before any byte; after a fake-clock advance in a debug action of 24 h the finished file is
   gone and the folder is empty.
8. **Reachability.** Pixel → Cast1 port 8780 and Cast1 → Pixel share port both connect on the
   household LAN. If client isolation blocks either, stop and record it: layer 2 cannot work
   on that network.
9. **Grant and seekability.** On the Pixel, share from Files, Photos (a local item and a
   cloud-only item) and Downloads; record for each whether the service can open the URI after
   the activity finished and whether the descriptor is seekable.
10. **Layer 2 end to end.** Coordinator starts `ACTION_SEND` with a fixture's content URI into
    `ShareToTvActivity` on the Pixel; Cast1 plays it with "From Will's Pixel"; three ▶ presses
    move the timecode about 30 s and the phone's log shows the matching `Range` requests;
    Back on the TV → phone log shows `DELETE`, the notification shows Finished, and a probe to
    the share URL is refused.
11. **Phone asleep.** Share a 30 min fixture, turn the Pixel's screen off; record whether
    playback reaches the end with no "isn't answering" panel.
12. **Phone leaves and stops.** Pixel Wi‑Fi off for 60 s mid-play: TV shows "isn't answering"
    within 15 s plus buffered time, then resumes at the saved place when Wi‑Fi returns. Stop
    on the phone: TV shows "stopped sharing" (the `410` path). Force-stop Homeboard on the
    Pixel: TV shows "no longer sharing" (the refused path).
13. **Nothing stored.** After steps 10 to 12, `VideoStore` on Cast1 has no row whose key or
    title contains a token, and Homeboard's log lines show `/s/…/` only.

<!--
When the work lands, this section becomes the permanent record: keep each step as
written, paste the raw output below it, then PASS or FAIL.
-->

## Phase 2 on the real Pixel browser (2026‑12‑11 20:00 to 20:07)

First run of the phone-browser half, by Will on his Pixel 8 Pro with the TV side driven through the coordinator. Raw evidence: the Pixel's own screenshots
(`docs/diagnostics/chromecast-capture-J-61e2743ea37c`, `J‑c74c87ad7c1d`, `J‑94810010efdd`, git-ignored) and Cast1 frames under `docs/diagnostics/pixel-setup/`.

| Step | Result | Evidence |
|---|---|---|
| Reachability, Pixel to Cast1 | **PASS** | The Pixel loaded the pairing page at Cast1's address and port over the home Wi‑Fi; the page showed "Start editing" |
| Pairing (code, Allow) | **PASS**, twice | TV codes 949102 then 471207; Will confirmed the first matched; Allow pressed on the TV |
| Send a file, TV shows progress | **PASS** | Cast1 showed "Receiving PXL_20261127_130945662.mp4 from the phone · 93%" |
| Play after the upload | **PASS** | The Pixel page showed "Playing on Bedroom TV · 8c39" and Will watched it play |
| Play a link from the phone | **not tried** | Will did not try it (his words: "i didn't try") |
| Real Wi‑Fi upload speed | **not measured** | The page does not show a speed after completion; the file's size was not recorded. The whole send took under a minute (Allow at about 20:05:40, label gone by 20:06:35) |
| Interruption: Wi‑Fi off and Continue | not run | |

**Finding, from Will: "disconnected after playing once".** The phone page disconnects when the video starts, as Decision 2 specified ("use the remote"), and
sending anything more means doing Configure from phone, a new code and Allow again. Separately, after the first pairing (code 949102, Allow at about 20:02:17), a send showed "The TV stopped this connection … 0% … is on the TV" about one to two minutes later. **Nothing had played before it, and Will had not tried a link**, so the cause is not established: the TV was on Home, the only key sent to it was Allow, and the Pixel's page had been loaded before the TV's listener was restarted (a stale page against a new listener instance is a candidate). Reconnecting (code 471207) made the send work. No TV log was available. In practice this is
the roughest part of the experience: one video per pairing. **This reverses the tradeoff in Decision 2.** Tracked as its own item in `TODO.md`
("Phone page stays connected while the TV plays").

**Operational notes for anyone repeating this.** A coordinator Remote session on Cast1 ends after a few minutes without input, which closes Home and stops the
pairing page: keep it alive with a frame capture every 30 s (`dev/` has no tool for this yet). A text QR (Unicode half blocks) of the address works for the Pixel.

