# Video player

## Context

Will, 2026‑12‑10: "i want the ability to play video files like vlc does", then: "i want
widest format coverage and the ability to just handle whatever is thrown at it (like
vlc)". The goal is VLC's reach, not a media library: any container, codec, audio
format and subtitle format, opened by dropping a file on the device. Will later
clarified that the part he mostly meant was VLC's handling of **incomplete or
mangled files** (cut-off downloads, missing indexes, corrupt stretches, junk at the
front, a wrong extension), and that both are wanted. First slice: a
video file stored on the device, or a URL, played on Cast1 (`chromecast-test-01`).
Will, 2026‑12‑10: "support URLs, too, like VLC". Network shares, DLNA, and 4K are
tracked as their own follow-ons (see **Out of scope**).

Today Homeboard cannot play video. `launcher/app/build.gradle` has
`androidx.media3:media3-exoplayer:1.4.1` and `media3-session` (the podcast player),
no video surface, and the manifest has no activity that accepts a `video/*` file.
ExoPlayer was the first idea and is rejected for video: it plays only what the
device's hardware decoders and its built-in extractors handle, so AC‑3, DTS, AVI,
WMV, VobSub and similar fail, which is the opposite of the stated goal.

Cast1 is a Chromecast HD: Android 14, ABI `armeabi-v7a`, display maximum 1080p, per
`task chromecast:devices` on 10 December. A 4K device exists (`chromecast-test-02`)
and is currently unreachable.

## Approach

**One engine, one player screen, four ways in.**

- **Engine: libvlc, VLC's own engine** (`org.videolan.android:libvlc-all:3.7.2`,
  LGPL‑2.1). It is the newest 3.x whose AAR does not demand a newer `compileSdk`:
  3.7.3 onward declare `minCompileSdk` 36 or 37, and this project builds at 34 on
  Android Gradle Plugin 8.5.2, so a toolchain upgrade would be a separate change.
  3.7.8 (published 2026‑11‑23) is the newest overall; the 4.0 line is early-access
  and is not used. It brings VLC's demuxers and software
  decoders, uses `MediaCodec` hardware decoding where the device offers it and falls
  back to software otherwise. The 3.7.x AARs are around 90 MB for four ABIs (3.7.8: 92.6 MB); the build keeps
  only `armeabi-v7a` and `arm64-v8a` (the fleet is Cast1, Pixel and tablet), and the
  resulting APK growth is measured in Verification step 3, not assumed.
- **What coverage does and does not mean.** Opening any file is expected. Playing it
  *smoothly* on a small SoC is a separate matter: Cast1 cannot software-decode 4K in
  real time, and the player and library say so from measured limits rather than
  guessing (Verification step 2 records them).
- **Player screen: new `VideoPlayerActivity`**, full screen, own controls, drawing
  video into libvlc's `VLCVideoLayout`. D-pad first: ◀ ▶ seek 10 s (holding steps up
  to 30 s, then 60 s), OK play/pause and show controls, ▲ controls, Back hides the
  controls then closes. Media keys (play/pause, fast-forward, rewind) work too.
- **Three ways in, all ending at the same screen:**
  1. **Videos widget**, a new native widget like Podcasts (`HomeLayout.VIDEOS`,
     expanded with `WidgetExpansion`). The tile shows Continue watching; the expanded
     view browses on-device videos from `MediaStore` (`READ_MEDIA_VIDEO`, runtime
     permission on Android 13+) grouped by folder, with duration, resolution, codec
     and a progress bar.
  2. **Open with Homeboard**: `VideoPlayerActivity` accepts `ACTION_VIEW` for
     `video/*` and `audio/*` on `content:` and `file:` URIs (and a catch-all for
     unknown file extensions libvlc can still read), so any file manager, the system
     picker or `adb` can open a file.
  3. **Open a file…**: the system picker (`ACTION_OPEN_DOCUMENT`) for files
     `MediaStore` does not list. Persisted grants appear under Continue watching.
  4. **Open a URL…**, like VLC's "Open network stream": HTTP(S) files, HLS and DASH
     manifests, RTSP and FTP, anything libvlc can open. Typing an address with a TV
     remote is miserable, so the entry is on the paired phone, the same pattern as
     podcast feed entry (`PhoneEditor`), with recent URLs kept under Continue
     watching. `VideoPlayerActivity` also accepts `ACTION_VIEW` on `http`, `https`
     and `rtsp` URIs with a video MIME type, so a link opened from another app plays.
     Resume works for a seekable URL, keyed by the URL. A URL that cannot be reached
     shows the failure reason (refused, 404, timeout, certificate) with Retry.
- **YouTube and other sites, through yt-dlp.** Will, 2026‑12‑10: "support youtube
  urls (there's a program which downloads them, yt-something)". That is **yt-dlp**,
  which turns a page link (YouTube, and about 1,800 other sites such as Vimeo and
  Twitch) into direct media URLs. libvlc cannot do this itself: desktop VLC's YouTube
  script breaks whenever YouTube changes and is not in the Android build, which is why
  yt-dlp, updated constantly, is the maintained route. A `UrlResolver` interface turns
  a page URL into `{title, duration, video URL, optional separate audio URL,
  subtitles, expiry}`; `VideoEngine` plays the video URL and attaches a separate audio
  track with libvlc's `:input-slave` option, because YouTube serves 1080p and above as
  separate video and audio streams. Playback uses the resolved URL and never
  downloads the video. A link is first tried directly; only a page URL that libvlc
  cannot open goes to the resolver. Resolved links expire (hours), so resume and
  Retry resolve again.
  - **First implementation: a small resolver service on the LAN**, a container
    running yt-dlp behind `GET /resolve?url=` (`dev/resolver/`, listed in the
    container registry when it is added). Its address is set once from the paired
    phone page and shown in Videos options. The reason is the coordinator's 64 MiB
    APK cap: yt-dlp on the device needs a Python runtime and ffmpeg, tens of MB per
    ABI, and one APK serves every device, so it cannot fit beside libvlc until the
    cap can be overridden. A service also updates in one place when YouTube changes,
    and works for every device that can reach it.
  - **Later: on-device yt-dlp** (a library such as youtubedl-android that updates
    itself), so the TV works away from home. It needs the size override first.
  - **Honest limits:** extraction breaks when a site changes (the service shows
    "Resolver out of date" and its yt-dlp version), age-restricted, private,
    members-only and region-blocked videos fail with their own reasons, live
    streams play as HLS, and no account login or cookies are stored. This is a
    personal-use feature; YouTube's terms restrict extraction, and the plan does not
    add downloading, playlists or channels.
- **Resume:** `VideoStore` (SQLite, same pattern as `PodcastStore`) records position
  per file, keyed by URI plus size and duration, every 10 s and on pause or stop. A
  file resumes automatically when more than 30 s in and under 95 % done, with a
  five-second **Start over** chip.
- **Tracks:** audio and subtitle menus from libvlc's track lists. Embedded subtitles
  (SRT, ASS/SSA, PGS, VobSub) are selectable; **Add a subtitle file…** attaches one
  through the picker. Sidecar auto-discovery needs folder grants and is a follow-on.
- **Damaged files play.** The default for a mangled file is to play what can be
  recovered, as VLC does, not to refuse it. The engine is configured for resilience:
  error concealment on, a missing or broken AVI index rebuilt without asking (VLC
  would ask; a TV has no good place for that dialogue), resynchronising past junk,
  and detecting the format from the content rather than the file extension, so
  Open with Homeboard and the picker accept any file. The exact libvlc option names
  are confirmed against the 3.7.2 option list during implementation, and each claim
  is tested by a fixture (Verification step 1). When the engine reports corrupt or
  discontinuous data (the `demuxCorrupted` and `demuxDiscontinuity` statistics),
  a quiet chip says "Damaged file: playing what could be recovered" and playback
  carries on. A cut-off file shows its shorter duration or an unknown one and plays to
  its end.
- **Honest failure, only when nothing is playable.** If libvlc finds no playable
  stream at all (an MP4 whose index is missing, a text file renamed `.mp4`, an empty
  file), the screen says so with the file name and the engine's message, and Back. A
  video that opens but is too heavy for the device (measured dropped frames): a notice
  with a choice to keep watching. An audio track that fails to decode: the video keeps
  playing and a banner says there is no sound, with Choose audio. All driven by libvlc
  `MediaPlayer` events (`EncounteredError`, `Buffering`, `ESAdded`) and its statistics.
- **Behaviour shared with the rest of the app:** playback holds the screen awake and
  must stop Homeboard's own screensaver and idle timer; the player requests audio
  focus, which pauses the podcast player, and the podcast does not restart when the
  video ends.
- **Licence.** libvlc is LGPL‑2.1 and ships as dynamically linked `.so` files; the
  app adds the notice and the source offer to its third-party notices (step 4).
- **Fixtures reach Cast1 without a coordinator file push** (it has none). The debug
  build carries generated clips as assets and a debug-only action that copies them
  into `Movies/Homeboard-fixtures` through `MediaStore`. The release build has none.
  `dev/video-fixtures.sh` regenerates the clips with `ffmpeg`.

Rejected: ExoPlayer (above); installing the VLC app and handing off (no Homeboard
resume, audio-focus or Continue watching, and a second UI); a dashboard tile that
plays inline (video wants the whole screen and a remote-first control model).

Critical files: `launcher/app/build.gradle`, `AndroidManifest.xml`, `HomeLayout.java`
and `MainActivity.java` (widget registration, like `PODCAST`), new
`VideoPlayerActivity`, `VideoEngine` (thin wrapper over libvlc so the rest is
testable), `VideoLibrary` (MediaStore query), `PhoneVideos` (paired-phone URL entry), `VideoStore`, `VideoExpanded` (library
UI, like `PodcastExpanded`), `VideoErrors` (maps engine events to the messages
above), and `dev/video-fixtures.sh`.

## Cooper design review

Applied the [shared Alan Cooper design filter](/home/will/docs/howtos/alan-cooper-design-filter.md).

**Profile and goal.** Observed: Will wants VLC's "plays whatever is thrown at it",
starting with a file already on Cast1, and runs Homeboard on a TV with a remote.
Assumptions, not yet evidence: a small library of personal clips and downloads, one
household, a remote with only D-pad, OK, Back and Home. The goal is to start a file
and watch it, not to manage a library, and never to be told "wrong format".

**Scenario.** Someone copies a video onto the device, opens it from another app, or
pastes a URL, including a YouTube link, on their phone.
They open Videos, see it listed with its length, press OK, and it plays with sound.
They pause, seek with ◀ ▶, change the audio language or turn subtitles on, press
Back, and the next day Continue watching offers the same place. Recognisable finish:
picture and sound, a position that advances, and a Pause that works.

**Interruption and error.** A podcast was playing: video takes over audio and the
podcast stays paused. The file is deleted or access is withdrawn mid-play: the player
says so and returns to the library without a crash. A file too heavy for Cast1 (for
example 2160p) is flagged in the list before the person tries it and, if they do,
plays with a notice instead of failing. A damaged file plays what is recoverable and says so; only a file with nothing
playable is refused, and it is explained, not left black.

**Work that disappears.** No file-type picking, no "open with" chooser after the
first use, no re-finding the place (resume), no hunting for why there is no sound.

| Severity | Likely behaviour without design → cost | Proposed behaviour and reason |
| --- | --- | --- |
| Blocks goal | A format the player does not know shows a black screen or a generic error | Use VLC's engine so the unknown is rare; explain the remainder with the file name and engine message |
| Blocks goal | A truncated, corrupt or wrongly named file is refused although most of it is playable | Play what can be recovered, as VLC does; a chip says the file is damaged; refuse only when nothing is playable |
| Blocks goal | Controls that need a touch screen on a TV | D-pad, OK, Back and media keys cover every action |
| Substantial risk | A heavy file stutters with no explanation | List chip before play; notice during play from measured dropped frames |
| Substantial friction | Re-finding the file and the position each time | Continue watching and automatic resume with Start over |
| Substantial risk | Video and a podcast playing together, or the screensaver starting mid-film | Audio focus pauses the podcast; screen held awake; screensaver suppressed |
| Substantial friction | Permission denied leaves an empty, unexplained list | A No access screen with Allow access and Open a file instead |
| Polish | Long file names crowd the metadata | One-line name with ellipsis; full name in Details |

**Disposition: conditional.** The mockups are reviewable. How smoothly each format
plays on Cast1, real remote key handling, sound, APK size and the permission flow stay
unverified until the steps below run on hardware.

## Diagrams

How a video gets from "I want to watch this" to the screen:

```mermaid
flowchart TD
  W["Videos widget<br/>Continue watching"] --> R[Resolve file to a content URI]
  L["Library (MediaStore)<br/>needs READ_MEDIA_VIDEO"] --> R
  V["Open with Homeboard<br/>ACTION_VIEW"] --> R
  P["Open a file…<br/>system picker"] --> R
  U["Open a URL…<br/>entered on the paired phone"] --> R
  R --> Z{A page link,<br/>not media?}
  Z -- yes --> YT["Resolver service runs yt-dlp<br/>returns direct stream URLs"]
  YT -- cannot resolve --> RE["Error: reason,<br/>Retry, resolver status"]
  L -. permission denied .-> N["No access screen<br/>Allow access / Open a file"]
  N --> P
  Z -- no --> A[VideoPlayerActivity starts libvlc]
  YT -- resolved --> A
  A --> T{Did libvlc open it?}
  T -- no --> E["Error screen:<br/>file or URL, engine message,<br/>Retry for a URL"]
  T -- yes --> Y[Plays, resumes if saved]
  Y --> D{Corrupt data?}
  D -- yes --> X["Chip: damaged file,<br/>playing what is recoverable"]
  Y --> H{Dropping frames?}
  H -- yes --> S["Notice: heavy for this device<br/>keep watching"]
  Y --> Q{Audio track failed?}
  Q -- yes --> B["Banner: no sound and why<br/>Choose audio"]
  E --> K[Back to library]
```

What happens during playback, in order:

```mermaid
sequenceDiagram
  participant Remote
  participant Activity as VideoPlayerActivity
  participant Engine as VideoEngine (libvlc)
  participant Store as VideoStore
  participant Audio as Audio focus / podcast
  Activity->>Audio: request focus (pauses podcast)
  Activity->>Store: read saved position
  Activity->>Engine: open media, seek to saved position, play
  Engine-->>Activity: tracks added, buffering, playing
  Engine-->>Activity: encountered error (if it cannot open)
  Remote->>Activity: ◀ ▶ OK ▲ Back, media keys
  Activity->>Engine: seek, pause, play
  loop every 10 s and on pause or stop
    Activity->>Store: save position
  end
  Remote->>Activity: Back (controls hide, then close)
  Activity->>Engine: stop and release
```

Player states:

```mermaid
stateDiagram-v2
  [*] --> Opening
  Opening --> Playing: first frame
  Opening --> Failed: cannot open or demux
  Playing --> Paused: OK or media key
  Paused --> Playing: OK or media key
  Playing --> Buffering: data not ready
  Buffering --> Playing: ready
  Playing --> PlayingSilent: audio track failed
  PlayingSilent --> Playing: other audio chosen
  Playing --> Ended: end of file
  Failed --> [*]: Back
  Ended --> [*]: Back
```

## Mockups

Interactive, self-contained, 1440×810 screen for a 1080p TV. States shown: library,
no access, open a URL, resolving a link, resolver error, playing, audio and subtitle
menu, resume, damaged file, silent audio, nothing playable.
[Open the interactive mockup](2026-12-10-video-player/index.html).

[![Library](2026-12-10-video-player/library.png)](2026-12-10-video-player/index.html)

The library lists on-device videos with duration, resolution, codec and progress. A
chip warns about the file likely to stutter on this device (2160p). Decision made by
Will, 2026‑12‑10: flag problems in the list rather than hide files.

[![Playing, controls shown](2026-12-10-video-player/player.png)](2026-12-10-video-player/index.html)

Controls are D-pad reachable with the key map under the buttons. The 12:34 timecode
stands in for the picture.

[![Audio and subtitles](2026-12-10-video-player/tracks.png)](2026-12-10-video-player/index.html)

Every track in the file is selectable; a subtitle file can be added.

[![Damaged file, playing](2026-12-10-video-player/damaged.png)](2026-12-10-video-player/index.html)

A cut-off or corrupt file plays on, with a chip that says so.

[![Nothing playable](2026-12-10-video-player/error.png)](2026-12-10-video-player/index.html)

Only a file with nothing playable is refused.

[![Silent audio notice](2026-12-10-video-player/silent.png)](2026-12-10-video-player/index.html)

[![Resume](2026-12-10-video-player/resume.png)](2026-12-10-video-player/index.html)

[![No access](2026-12-10-video-player/noaccess.png)](2026-12-10-video-player/index.html)

[![Resolving a link](2026-12-10-video-player/resolving.png)](2026-12-10-video-player/index.html)

A page link, such as YouTube, is resolved by the service first, with the title shown
as soon as it is known.

[![Resolver error](2026-12-10-video-player/resolver-error.png)](2026-12-10-video-player/index.html)

The reason is named (here the service is unreachable) with Retry and the resolver's
status.

[![Open a URL](2026-12-10-video-player/url.png)](2026-12-10-video-player/index.html)

URLs are entered on the paired phone, because a TV remote is a poor keyboard; recent
addresses and a resume position are kept on the TV.

## Out of scope

Everything below has its own item in `TODO.md`, so none of it is lost: on-device
yt-dlp (needs the APK size override), playing a file from a phone (a generic Share and upload route built on URLs), network
shares (SMB and NFS) and DLNA and UPnP servers (libvlc supplies the protocols; the
browse and credential screens are the work), USB and folder grants
with sidecar subtitles, 4K and HDR on the 4K device, touch controls for tablet and
phone, and the VLC parity extras (playlists and saved streams, speed, aspect, delays, chapters,
frame-rate matching, audio-only files, subtitle search).

## Verification

1. **Generate the coverage fixtures** (below, then the **Mangled files** list). `dev/video-fixtures.sh` builds short clips with
   a burned-in timecode and a tone across the matrix: containers (MP4, MKV, AVI, MOV,
   MPEG‑TS, FLV, WMV/ASF, OGV, WebM, 3GP), video (H.264, HEVC, VP8, VP9, AV1, MPEG‑2,
   MPEG‑4 part 2, WMV3, Theora), audio (AAC, MP3, AC‑3, E‑AC‑3, DTS, FLAC, Opus,
   Vorbis, PCM), subtitles (SRT, ASS, PGS, VobSub, an interlaced clip, a
   two-audio-track clip), and a 720p, 1080p and 2160p ladder for H.264, HEVC and VP9.
   `ffprobe` output for each is recorded.
   **Mangled files** (each expected to play its recoverable part unless marked broken):
   a faststart MP4, a fragmented MP4, an MKV and a TS cut off at 60 % (the TS inside a
   packet); an AVI with its index cut off; an MKV with 6 KB of noise written over its
   middle; a TS with a 20 KB zeroed gap; an MP3 and a TS with junk in front; an MP4
   named `.avi` and an MKV named `.mp4`; raw H.264, AAC and AC‑3 streams with no
   container; two TS recordings joined so timestamps jump; and three that must be
   refused with a message: an MP4 whose index was cut off, a text file named `.mp4`,
   and an empty file.
2. **Coverage and limits on Cast1.** In an owned `record` session with
   `APP_LOGS=required`, open every fixture and record: opened or not, picture
   advancing, audio present, hardware or software decode, dropped frames. Save the
   table under `docs/testing/2026-12-10-video-player.md`. The acceptance bar is
   "opens and plays" for every row except those the table marks as too heavy for this
   device, which must be flagged as such, plus: every mangled file plays its
   recoverable part without a crash or hang, shows the damaged chip, and every
   `broken` one shows the nothing-playable screen.
3. **APK size and start-up cost.** Record APK size before and after libvlc with the
   two-ABI filter, the time to first frame for the H.264 fixture, and peak memory.
4. **Licence notice.** The third-party notices contain the libvlc LGPL‑2.1 text and
   source offer; the release APK contains the `.so` files and no fixtures.
5. **Unit tests pass in `task check`:** `VideoStoreTest` (resume rules: under 30 s,
   over 95 %, key mismatch), `VideoErrorsTest` (engine events to messages),
   `VideoKeysTest` (seek steps and key map), `VideoLibraryTest` (MediaStore listing and
   ordering).
6. **Mockup check:** `docker run --rm -v "$PWD:/workspace" -w /workspace mcr.microsoft.com/playwright:v1.59.1-noble node docs/plans/2026-12-10-video-player/check.cjs`
   renders every scene with no overflow and no external request.
7. **Deploy to Cast1** with `task deploy`; run the debug action that installs the
   fixtures; confirm the Videos library lists them with the right durations.
8. **Plays with sound and a moving picture.** Open the H.264 fixture; frames show the
   timecode advancing; pause holds it; the coordinator's media state or audio
   dumpsys shows output. Where no output level is available, record "non-silent
   output not proven" rather than claiming sound.
9. **D-pad seek.** Three ▶ presses move the timecode forward by about 30 s.
10. **Resume.** Stop at about 12 s, reopen: resumes near 12 s with the Start over
    chip; Start over returns to 0.
11. **Tracks.** On the two-audio fixture switch audio and watch the tone change in the
    media state; embedded subtitles (SRT, ASS, PGS) appear in captured frames.
12. **Damaged and broken files.** Open the cut-off, corrupt and mislabelled fixtures:
    each plays what is recoverable, the damaged chip appears, the player never hangs
    and Back always works. The three broken fixtures show the nothing-playable
    screen naming the file and the engine message, and Back returns to the library.
13. **URLs.** Serve the fixtures from the host over HTTP on the LAN (and an HLS
    rendition of the H.264 clip). Enter each URL on the paired phone; it plays on
    Cast1 with advancing timecode. A refused port, a 404 and a bad certificate each
    show their own reason with Retry. A link opened by `ACTION_VIEW` plays. A
    seekable URL resumes.
14. **YouTube and other sites.** Build the resolver container and point Cast1 at it
    from the paired phone. Open a public, stable test video link: it resolves, plays
    with picture and sound (video and audio from separate URLs), seeks, and resumes
    after the resolved link is allowed to expire. Stop the resolver: Videos shows
    "Resolver unreachable" with Retry. Give it a private or region-blocked link: the
    message names the reason. Record the resolver's yt-dlp version.
15. **Permission paths.** Deny `READ_MEDIA_VIDEO`: the No access screen offers Open a
    file instead, and opening a file by picker or `ACTION_VIEW` still plays. Confirm
    the system file picker exists on Cast1; if it does not, record that and change the
    fallback.
16. **Shared behaviour.** Starting a video pauses the podcast player and it stays
    paused after the video ends; the screensaver does not start during playback.

<!--
When the work lands, this section becomes the permanent record: keep each step as
written, paste the raw output below it, then PASS or FAIL.
-->
