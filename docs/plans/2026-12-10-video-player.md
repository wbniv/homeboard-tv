# Video player

## Context

Will, 2026‑12‑10: "i want the ability to play video files like vlc does". First
slice: a video file stored on the device, played on Cast1. Every other source VLC
supports, and 4K, is tracked as its own follow-on (see **Out of scope**).

Today Homeboard cannot play video. `launcher/app/build.gradle` has
`androidx.media3:media3-exoplayer:1.4.1` and `media3-session` (the podcast player),
no `media3-ui`, no FFmpeg or libvlc, and the manifest has no activity that accepts a
`video/*` file. Nothing on Cast1 can open a video someone has copied onto it.

Cast1 (`chromecast-test-01`) is a Chromecast HD: Android 14, ABI `armeabi-v7a`,
display maximum 1080p, per `task chromecast:devices` on 10 December. Its hardware
decoders have **not** been recorded yet; Verification step 1 does that before any
format claim is made. A 4K device exists in the fleet (`chromecast-test-02`) but is
currently unreachable.

## Approach

One engine, one player screen, three ways in.

- **Engine: Media3 ExoPlayer, already in the app.** It uses the device's hardware
  decoders, so what plays is exactly what Cast1 can decode. VLC's advantage is its
  bundled software decoders (AC‑3, DTS and so on); a fallback engine is a separate
  follow-on, to be built only when a real file fails, because libvlc is large on a
  32-bit ABI and the FFmpeg extension needs a source build and a licence review.
- **Player screen: new `VideoPlayerActivity`**, full screen, own controls, no
  `media3-ui` `PlayerView`. It adds `media3-ui` only for `SubtitleView`, which
  draws text and bitmap subtitles. D-pad first: ◀ ▶ seek 10 s (holding steps up to
  30 s, then 60 s), OK play/pause and show controls, ▲ controls, Back hides the
  controls then closes. Media keys (play/pause, fast-forward, rewind) work too.
- **Three ways in, all ending at the same screen:**
  1. **Videos widget**, a new native widget like Podcasts (`HomeLayout.VIDEOS`,
     expanded with `WidgetExpansion`). The tile shows Continue watching; the expanded
     view browses on-device videos from `MediaStore` (`READ_MEDIA_VIDEO`, runtime
     permission on Android 13+) grouped by folder, with duration, resolution, codec
     and a progress bar.
  2. **Open with Homeboard**: `VideoPlayerActivity` accepts `ACTION_VIEW` for
     `video/*` on `content:` and `file:` URIs, so any file manager, the system
     picker or `adb` can open a file.
  3. **Open a file…**: the system picker (`ACTION_OPEN_DOCUMENT`) for files
     `MediaStore` does not list. Persisted grants appear under Continue watching.
- **Resume:** `VideoStore` (SQLite, same pattern as `PodcastStore`) records position
  per file, keyed by URI plus size and duration, every 10 s and on pause or stop. A
  file resumes automatically when more than 30 s in and under 95 % done, with a
  five-second **Start over** chip.
- **Tracks:** audio and subtitle menu from ExoPlayer's track groups. A track the
  device cannot decode is listed greyed with the reason. Subtitles: embedded tracks
  only, plus **Add a subtitle file…** through the picker. Sidecar auto-discovery
  needs folder grants and is a follow-on.
- **Honest failure.** Unsupported video: a full-screen explanation naming the codec,
  profile and resolution and what this device decodes, with Back. Unsupported audio:
  the video plays and a banner says there is no sound and why, with Choose audio.
  Both come from `Player.Listener.onPlayerError` and `onTracksChanged`
  (`isSupported`), never from guessing.
- **Behaviour shared with the rest of the app:** playback holds the screen awake and
  must stop Homeboard's own screensaver and idle timer; ExoPlayer takes audio focus
  (`USAGE_MEDIA`, `CONTENT_TYPE_MOVIE`), which pauses the podcast player, and the
  podcast does not restart when the video ends.
- **Fixtures reach Cast1 without a coordinator file push** (it has none). The debug
  build carries a few tiny generated clips as assets and a debug-only action that
  copies them into `Movies/Homeboard-fixtures` through `MediaStore`. The release
  build has none. `dev/video-fixtures.sh` regenerates the clips with `ffmpeg`.

Rejected: a plain dashboard tile that plays inline. Video wants the whole screen and
a remote-first control model, and the Podcasts widget already shows the tile plus
expansion pattern for the library.

Critical files: `launcher/app/build.gradle`, `AndroidManifest.xml`, `HomeLayout.java`
and `MainActivity.java` (widget registration, like `PODCAST`), new
`VideoPlayerActivity`, `VideoLibrary` (MediaStore query), `VideoStore`,
`VideoExpanded` (library UI, like `PodcastExpanded`), `VideoErrors` (maps player
errors to the messages above), and `dev/video-fixtures.sh`.

## Cooper design review

Applied the [shared Alan Cooper design filter](/home/will/docs/howtos/alan-cooper-design-filter.md).

**Profile and goal.** Observed: Will wants VLC-like playback of video files, starting
with a file already on Cast1, and runs Homeboard on a TV with a remote. Assumptions,
not yet evidence: a small library of personal clips and downloads, one household, a
remote with only D-pad, OK, Back and Home. The goal is to start a file and watch it,
not to manage a media library.

**Scenario.** Someone copies a video onto the device (or opens it from another app).
They open Videos, see it listed with its length and a clear sign if it will not play
properly, press OK, and it plays with sound. They pause, seek with ◀ ▶, change the
audio language or turn subtitles on, press Back, and the next day Continue watching
offers the same place. Recognisable finish: picture and sound, a position that
advances, and a Pause that works.

**Interruption and error.** A podcast was playing: video takes over audio and the
podcast stays paused. The file is deleted or access is withdrawn mid-play: the player
says so and returns to the library without a crash. An unsupported 4K or codec is
flagged in the list before the person tries it, and again, with the reason, if they
do. A silent audio track is announced, not left as an unexplained quiet picture.

**Work that disappears.** No file-type picking, no "open with" app chooser after the
first use, no re-finding the place (resume), no hunting for why there is no sound.

| Severity | Likely behaviour without design → cost | Proposed behaviour and reason |
| --- | --- | --- |
| Blocks goal | A file that cannot be decoded shows a black screen or a generic error | Name the codec and what Cast1 supports; flag it in the list first |
| Blocks goal | Controls that need a touch screen on a TV | D-pad, OK, Back and media keys cover every action |
| Substantial risk | Unsupported audio plays silent video with no explanation | Banner with the reason and a Choose audio action |
| Substantial friction | Re-finding the file and the position each time | Continue watching and automatic resume with Start over |
| Substantial risk | Video and a podcast playing together, or the screensaver starting mid-film | Audio focus pauses the podcast; screen held awake; screensaver suppressed |
| Substantial friction | Permission denied leaves an empty, unexplained list | A No access screen with Allow access and Open a file instead |
| Polish | Long file names crowd the metadata | One-line name with ellipsis; full name in Details |

**Disposition: conditional.** The mockups are reviewable. Which formats Cast1 plays,
real remote key handling, sound and the permission flow on Cast1 stay unverified
until the steps below run on hardware.

## Diagrams

How a video gets from "I want to watch this" to the screen:

```mermaid
flowchart TD
  W["Videos widget<br/>Continue watching"] --> R[Resolve file to a content URI]
  L["Library (MediaStore)<br/>needs READ_MEDIA_VIDEO"] --> R
  V["Open with Homeboard<br/>ACTION_VIEW video/*"] --> R
  P["Open a file…<br/>system picker"] --> R
  L -. permission denied .-> N["No access screen<br/>Allow access / Open a file"]
  N --> P
  R --> A[VideoPlayerActivity prepares ExoPlayer]
  A --> T{Can this device decode it?}
  T -- video unsupported --> E["Error screen:<br/>codec, profile, limit"]
  T -- audio unsupported --> S["Plays, banner:<br/>no sound and why"]
  T -- yes --> Y[Plays, resumes if saved]
  E --> B[Back to library]
```

What happens during playback, in order:

```mermaid
sequenceDiagram
  participant Remote
  participant Activity as VideoPlayerActivity
  participant Player as ExoPlayer
  participant Store as VideoStore
  participant Audio as Audio focus / podcast
  Activity->>Audio: request focus (pauses podcast)
  Activity->>Store: read saved position
  Activity->>Player: setMediaItem, seekTo, prepare
  Player-->>Activity: onTracksChanged (supported?)
  Player-->>Activity: onPlayerError (if undecodable)
  Remote->>Activity: ◀ ▶ OK ▲ Back, media keys
  Activity->>Player: seek, pause, play
  loop every 10 s and on pause or stop
    Activity->>Store: save position
  end
  Remote->>Activity: Back (controls hide, then close)
  Activity->>Player: release
```

Player states:

```mermaid
stateDiagram-v2
  [*] --> Preparing
  Preparing --> Playing: ready
  Preparing --> Failed: unsupported or missing file
  Playing --> Paused: OK or media key
  Paused --> Playing: OK or media key
  Playing --> Buffering: data not ready
  Buffering --> Playing: ready
  Playing --> PlayingSilent: audio track unsupported
  PlayingSilent --> Playing: other audio chosen
  Playing --> Ended: end of file
  Failed --> [*]: Back
  Ended --> [*]: Back
```

## Mockups

Interactive, self-contained, 1440×810 screen for a 1080p TV. States shown: library,
no access, playing, audio and subtitle menu, resume, silent audio, unsupported file.
[Open the interactive mockup](2026-12-10-video-player/index.html).

[![Library](2026-12-10-video-player/library.png)](2026-12-10-video-player/index.html)

The library lists on-device videos with duration, resolution, codec, progress, and an
amber chip on files that will not play properly (the 2160p HEVC 10-bit clip, and the
DTS track with no sound). Decision asked of you: is flagging in the list the right
level, or should unsupported files be hidden?

[![Playing, controls shown](2026-12-10-video-player/player.png)](2026-12-10-video-player/index.html)

Controls are D-pad reachable with the key map under the buttons. The 12:34 timecode
stands in for the picture.

[![Audio and subtitles](2026-12-10-video-player/tracks.png)](2026-12-10-video-player/index.html)

An unsupported track is listed greyed with the reason; embedded subtitles are
selectable; a subtitle file can be added.

[![Unsupported file](2026-12-10-video-player/error.png)](2026-12-10-video-player/index.html)

[![Silent audio notice](2026-12-10-video-player/silent.png)](2026-12-10-video-player/index.html)

[![Resume](2026-12-10-video-player/resume.png)](2026-12-10-video-player/index.html)

[![No access](2026-12-10-video-player/noaccess.png)](2026-12-10-video-player/index.html)

## Out of scope

Everything below has its own item in `TODO.md`, so none of it is lost: network shares
(SMB and NFS), DLNA and UPnP servers, URLs and streams, USB and folder grants with
sidecar subtitles, a fallback decode engine, 4K and HDR, touch controls for tablet and
phone, and the VLC parity extras (playlists, speed, aspect, delays, chapters,
frame-rate matching, audio-only files, subtitle search).

## Verification

1. **Record Cast1's decoders.** Run the debug-only dump action on `chromecast-test-01`
   in an owned `record` session with `APP_LOGS=required`; save the `MediaCodecList`
   video and audio decoders (codec, profile, maximum size) under
   `docs/testing/2026-12-10-video-player.md`. Nothing below claims a format works
   before this list says it should.
2. **Generate fixtures.** `dev/video-fixtures.sh` builds short clips with a burned-in
   timecode and a tone: H.264/AAC MP4, HEVC/AAC MKV with two audio tracks and an
   embedded SRT, VP9/Opus WebM, H.264 with a DTS or AC‑3 audio track, and a 2160p HEVC
   10-bit clip. `ffprobe` output for each is recorded.
3. **Unit tests pass in `task check`:** `VideoStoreTest` (resume rules: under 30 s,
   over 95 %, key mismatch), `VideoErrorsTest` (error and unsupported-track messages),
   `VideoKeysTest` (seek steps and key map), `VideoLibraryTest` (MediaStore listing and
   ordering).
4. **Mockup check:** `docker run --rm -v "$PWD:/workspace" -w /workspace mcr.microsoft.com/playwright:v1.59.1-noble node docs/plans/2026-12-10-video-player/check.cjs`
   renders every scene with no overflow and no external request.
5. **Deploy to Cast1** with `task deploy`; run the debug action that installs the
   fixtures; confirm the Videos library lists them with the right durations.
6. **Plays with sound and a moving picture.** Open the H.264 fixture; frames show the
   timecode advancing; pause holds it; the coordinator's media state or audio
   dumpsys shows output. Where no output level is available, record "non-silent
   output not proven" rather than claiming sound.
7. **D-pad seek.** Three ▶ presses move the timecode forward by about 30 s.
8. **Resume.** Stop at about 12 s, reopen: resumes near 12 s with the Start over
   chip; Start over returns to 0.
9. **Tracks.** On the two-audio fixture switch audio and watch the tone change in the
   media state; embedded subtitles appear in a captured frame; the unsupported audio
   track is greyed with its reason; the silent-audio banner shows.
10. **Unsupported video.** The 2160p HEVC 10-bit clip shows the error screen naming
    codec and limit, and Back returns to the library with no crash.
11. **Permission paths.** Deny `READ_MEDIA_VIDEO`: the No access screen offers Open a
    file instead, and opening a file by picker or `ACTION_VIEW` still plays. Confirm
    the system file picker exists on Cast1; if it does not, record that and change the
    fallback.
12. **Shared behaviour.** Starting a video pauses the podcast player and it stays
    paused after the video ends; the screensaver does not start during playback.
13. **Release build.** The release APK contains no fixtures and no debug action.

<!--
When the work lands, this section becomes the permanent record: keep each step as
written, paste the raw output below it, then PASS or FAIL.
-->
