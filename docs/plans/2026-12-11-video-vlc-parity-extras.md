# Video: VLC parity extras

**Status: build items 1 to 3 are built and host-tested (2026‑12‑11, see Build record below); the Cast1 checks in Verification have not been run.** **Decision, Will, 2026‑12‑11: "you can defer playlists for now".** Playlists (§6) are deferred, and so are the two pieces that depend on the queue they build: saved streams (§7) and folder auto-advance (§8). Build order 1 to 3 (the More panel with speed, picture size and audio delay; chapters; the audio-only screen) goes ahead when this plan is approved; the playlist sections stay in this plan as the design to pick up later, and the ⏮ ⏭, Playlist button and Up next card that exist only with a queue are not built with 1 to 3. TODO entry: "[T3] Video: VLC
parity extras" (`TODO.md`, Open). Builds on the [video player](2026-12-10-video-player.md)
(shipped: `VideoPlayerActivity`, `VideoEngine` over libvlc 3.7.2, `VideoStore`) and on the
[play from a phone](2026-12-11-play-from-phone.md) page (Phase 0 and 1 built). Subtitle work
depends on the parked [subtitle investigation](../investigations/2026-12-10-video-subtitles.md).


## Build record (2026‑12‑11)

Built on `main`, host-first, no device used (Cast1 was in use). Each commit builds and passes on its own.

| Item | What was built | Commit |
|---|---|---|
| 1 | Seam: `setRate`, `setPicture` (`VideoPicture` mapped to libvlc scale types), `setAudioDelayMs` (×1000 to microseconds), `chapters`/`setChapter`, `hasVideo`, `meta`, `Listener.onTracksChanged` (ESAdded, ESDeleted); `VideoSteps` stepping rules; `FakePlayback` | `005c7bd` |
| — | Found in passing: `MediaPlayer.getMedia()` retains the Media (bytecode calls `retain()`), but `health()`, sampled every 2 s, and `describe()` never released it, so each file's native Media outlived the next one. Now released. | `038caad` |
| 1 | `VideoStore` schema 2: `video_settings` (picture size and audio delay per video, 500 most recent, normal settings remove the row) | `20e8ed1` |
| 1 | Overlay: icon transport buttons with their name shown above the focused one, Audio and Subtitles merged, `ButtonRow` collapse when the labelled row does not fit, panels at 440 dp, focus returns to the button that opened a panel | `d651c09` |
| 1 | More panel: Speed, Picture size, Audio delay, Reset this video to normal, top-bar badges | `120a763` |
| 2 | Chapters: seek-bar ticks, the playing chapter under the elapsed time, Chapters row and list in More | `305fe3e` |
| 3 | Audio-only screen: detection, cover art (A6 route), tags, codec line, progress, drift and dim | `8b5cbe5` |

Host tests: 95 video tests (59 before), 994 in the whole suite, all passing; `checkTranslations` validates 1 165 English and Thai resources; `lintDebug` reports no errors and no warnings in the files this work touched.

**Where the build differs from the plan above:**

- **No `prefs` table.** Nothing in items 1 to 3 is device-wide (speed lasts the session), and its one user, Play next automatically, waits with playlists. `video_settings` also has no subtitle-delay column yet; it comes with subtitle delay.
- **The row has five buttons:** ⏪10 · ⏯ · 10⏩ · Audio and subtitles · More, about 570 dp. ⏮ ⏭ and Playlist come with playlists. So the Pixel in landscape (855 dp) keeps the labels, and the row collapses to icons only below about 650 dp. The overlay, More panel and narrow mockups were redrawn to match.
- **Settings are saved when the panel closes** (and on stop or when another video opens), not on every step, so a held delay key does not write the database 20 times a second.
- **The chapter list marks the playing chapter with ✓**, as the Audio and subtitles panel does, and OK on a chapter jumps and closes the panel. The chapters mockup was redrawn.
- **Strings:** the delay direction is its own line, `hb_video_sound_later` and `hb_video_sound_earlier`, under the value, instead of `%1$s · sound later`; the badge is `hb_video_badge_audio` ("Audio %1$s"); `hb_video_back10` and `hb_video_forward10` now hold names ("Back 10 s", "Forward 10 s") for the focus label and content description; Speed at 1× reads "Normal".
- **The codec line maps libvlc's codec descriptions**, because `IMedia.Track.codec` is a description ("MPEG AAC Audio", "A52 Audio (aka AC3)", as the Cast1 coverage log shows), not a fourcc.
- **Focus is read from the window** (`getDecorView().findFocus()`) instead of `Activity.getCurrentFocus()`. They are the same on a device, but Robolectric replaces `getCurrentFocus()` with a field of its own, so before this no host test could reach the button-row branch of `dispatchKeyEvent`.
- **Thai strings are drafts by Claude** and need a Thai reader before release.

## Context

Will, 2026‑12‑10: "i want the ability to play video files like vlc does." The player now
opens almost anything, seeks, resumes and switches audio tracks. What a VLC user still
reaches for and cannot find: playlists (M3U and PLS) and saved streams, playing the next file
in a folder, playback speed, picture size (aspect and zoom), audio and subtitle delay,
chapters, a proper screen for music files, and online subtitle search.

First target is Cast1 (`chromecast-test-01`: Chromecast HD, Android 14, 1080p output, a UI
of 960 × 540 dp, D-pad remote with no media keys), then the tablet and the Pixel. The remote
has ▲ ▼ ◀ ▶, OK, Back and Home; there is no Next, Previous or number key on it, so every
action here has to be reachable from the overlay.

## What the code and the AAR offer (checked 2026‑12‑11)

Every API below was read with `javap` from `classes.jar` in
`libvlc-all-3.7.2.aar` (the Gradle cache copy the build uses), and native support was checked
by searching `jni/armeabi-v7a/libvlc.so` for VLC module descriptions. Plugins are linked
statically and their entry symbols are stripped, so a description string shows that code is
present, not that the module is registered: that gap is listed as an assumption where it
matters.

| Feature | Java API in libvlc 3.7.2 (verified) | Native side (strings in `libvlc.so`) | Not verified (assumption) |
|---|---|---|---|
| Speed | `MediaPlayer.setRate(float)`, `getRate()` (native methods) | "Audio tempo scaler synched with rate" (scaletempo), `scaletempo_pitch`, option `audio-time-stretch` ("Enable time stretching audio") | **A1** pitch is kept at other speeds by default on Cast1 |
| Picture size | `setAspectRatio(String)`, `getAspectRatio()`, `setScale(float)`, `getScale()`, `setVideoScale(ScaleType)`, `getVideoScale()`; `ScaleType` has `SURFACE_BEST_FIT`, `SURFACE_FIT_SCREEN`, `SURFACE_FILL`, `SURFACE_16_9`, `SURFACE_4_3`, `SURFACE_16_10`, `SURFACE_2_1`, `SURFACE_221_1`, `SURFACE_235_1`, `SURFACE_239_1`, `SURFACE_5_4`, `SURFACE_ORIGINAL`, plus `getRatio()` and `getMainScaleTypes()` | n/a (applied to the Android surface by the Java `VideoHelper`) | **A2** `SURFACE_FIT_SCREEN` crops to fill and `SURFACE_FILL` stretches (VLC for Android's meaning); both work with the subtitle surface off, as it is by default |
| Audio delay | `setAudioDelay(long)`, `getAudioDelay()`; the bytecode passes the `long` unchanged to `nativeSetAudioDelay` | n/a | **A3** the unit is microseconds, as in libvlc's C API `libvlc_audio_set_delay` (not in the repo) |
| Subtitle delay | `setSpuDelay(long)`, `getSpuDelay()` | "Subtitle delay" strings | Blocked: no subtitles are drawn at all |
| Chapters | `getChapters(int title)` returns `Chapter{timeOffset, duration, name}` (public final fields); `getChapter()`, `setChapter(int)`, `nextChapter()`, `previousChapter()`; `getTitles()`, `getTitle()`, `setTitle(int)` | n/a | **A4** `getChapters(-1)` means the current title and offsets are milliseconds (libvlc C API convention) |
| Chapter changes | **None.** `MediaPlayer.Event` has `MediaChanged`, `Opening`, `Buffering`, `Playing`, `Paused`, `Stopped`, `EndReached`, `EncounteredError`, `TimeChanged`, `PositionChanged`, `SeekableChanged`, `PausableChanged`, `LengthChanged`, `Vout`, `ESAdded`, `ESDeleted`, `ESSelected`, `RecordChanged`: no chapter or title event | n/a | The current chapter is worked out from `TimeChanged` and the offsets |
| Playlists | **No `MediaListPlayer` class** in the AAR. `MediaList` exposes only `getCount()`, `getMediaAt(int)`, `isLocked()` and an event listener: **no add or insert from Java**. `IMedia.subItems()`, `parse(int)`, `parseAsync(…)`, `getType()` with `IMedia.Type.Playlist`, `Directory`, `Stream` | "M3U playlist import", "PLS playlist import", "XSPF playlist import", "Directory import", `EXTINF`, `EXTVLCOPT` | **A5** what the shipped player does today with an `.m3u` it is handed (see below) |
| Audio-only | `MediaPlayer.getVideoTracksCount()`; `IMedia.getTrack(i)` with `IMedia.VideoTrack` and `IMedia.AudioTrack{channels, rate}` (already used by `VideoEngine.describe()`); `Event.Vout` with `getVoutCount()` (already dispatched as `Listener.onVideo`); `IMedia.getMeta(int)` with `Meta.Title`, `Artist`, `Album`, `TrackNumber`, `TrackTotal`, `ArtworkURL` | `attachment://` strings (embedded art is reported as an attachment URL, which Java cannot open); configure line: `--disable-goom --disable-projectm`; "visual", "spectrometer", "glspectrum" strings present | **A6** cover art comes from Android's `MediaMetadataRetriever.getEmbeddedPicture()` (a platform API, not libvlc) for MP3, M4A and FLAC on Cast1 |

Facts about the shipped player that this plan changes, read from the code:

- The overlay has five buttons, built in `VideoPlayerActivity.build()`: ⏪ 10 s, Play/Pause,
  10 s ⏩, **Audio** and **Subtitles**. Both of the last two call the same `openPanel()`, which
  lists audio tracks and then subtitles (or "Subtitles are not available on this device yet.").
- The panel is a 520 dp `ScrollView` on the right holding a `LinearLayout` of `TextView`
  options; Back closes it and focus returns to the seek bar (`closePanel` →
  `showOverlay(true)`).
- `onEnded` with output produced forgets the saved place and **closes the screen**; nothing
  plays next.
- The manifest's file filter accepts `audio/*`, `application/x-mpegurl` and
  `application/vnd.apple.mpegurl`, so an `.m3u` or `.pls` opened from a file manager already
  reaches the player. **A5:** libvlc then expands the playlist into sub-items instead of
  playing it, so the screen sees an end with nothing decoded, runs the five forced-demuxer
  retries (`RETRY_DEMUXERS`) and shows **Nothing playable in this file**. This is inferred
  from the code paths, not observed; Verification step 1 checks it first.
- No media permission is declared (`READ_MEDIA_VIDEO`, `READ_MEDIA_AUDIO` are absent), and the
  Videos library is not built, so the app cannot list a folder today.
- `VideoStore` has one table, `positions`, at schema version 1.

## Approach

**One panel frame, four contents; one way to change a value; Homeboard owns the queue.**

- **More panel.** A new **More** button opens the same right-hand panel the tracks use, with
  rows for Chapters, Speed, Play next automatically, Picture size, Audio delay and (once
  subtitles draw) Subtitle delay. No new screen.
- **Steppers.** A value row changes with ◀ ▶ and applies at once, so the person sees the
  effect behind the panel. Preset values (speed, picture size, on and off) move one step per
  press and stop at the ends; delays move in 50 ms steps and auto-repeat when held.
- **A Homeboard queue, not libvlc's.** `PlaylistParser` (plain Java) reads M3U, M3U8 and PLS;
  `PlayQueue` holds the items and the current index; the player opens each item through the
  existing `VideoPlayback.open`, so resume, demuxer retries and the error screen keep working
  per item. Folders, saved streams, and later network shares, DLNA and USB feed the same queue.
- **The seam grows, libvlc stays behind it.** `VideoPlayback` gains `setRate`,
  `setPicture(Picture)`, `setAudioDelayMs`, `setSubtitleDelayMs`, `chapters()`,
  `setChapter`, `hasVideo()` and `meta()`, with Homeboard's own types (`Picture` enum,
  `Chapter` and `Meta` records), so `FakePlayback` covers all of it in host tests.

**Rejected: libvlc's own playlist handling** (open the `.m3u` as a `Media`, `parse()`, then walk
`subItems()`). It would cover XSPF and ASX for free, but a playlist opened from a `content:` URI
reaches libvlc as a bare file descriptor (`VideoEngine.open`), so relative entries have no
folder to resolve against; libvlc passes `#EXTVLCOPT` lines through as media options, which a
downloaded file should not control; parsing happens in native code that host tests cannot
reach; and Java cannot build or edit a `MediaList` anyway (no add method), so a queue mixing a
folder, a playlist and saved streams would need our own model regardless. libvlc's importer
stays available later for XSPF only.

**Also rejected:** a separate settings screen (it hides the picture while you adjust the
picture), and putting Next and Previous on ◀ ▶ holds (holding already seeks faster, per
`VideoKeys.seekStepMs`).

### The overlay and its button row

[![Player overlay with a playlist: Previous and Next, Audio and subtitles, Playlist, More, and the speed badge](2026-12-11-video-vlc-parity-extras/overlay.png)](2026-12-11-video-vlc-parity-extras/overlay.html)

The row becomes: **⏮ · ⏪10 · ⏯ · 10⏩ · ⏭ · Audio and subtitles · Playlist · More**.

- **Transport turns into 56 dp icon buttons** (the shipped button height), with the label
  shown above the focused one ("Back 10 s", "Next: Episode 5"). Eight labelled buttons do not
  fit 880 dp; this row needs about 840 dp, measured on the mockup at true scale.
- **Audio and Subtitles merge into one button**, because they already open the same panel.
- **⏮ and ⏭ appear only when there is a queue**, and **Playlist** only then as well. A single
  file shows ⏪10 · ⏯ · 10⏩ · Audio and subtitles · More.
- **Narrow screens** (the Pixel in landscape is about 855 dp wide): when the labelled row does
  not fit, the text buttons collapse to icons with the same focus labels. Decided by measuring
  the row, not by device type.
- **Badges** in the top bar show anything not at its normal value: `1.5×`, `4:3`,
  `Audio +150 ms`, `3 of 12`. A person who forgot they changed the speed can see why.
- **Chapter marks** are small ticks on the seek bar, and the chapter name sits under the
  elapsed time.

Key map (new rows in bold; everything else stays as `dispatchKeyEvent` has it):

| Where | ◀ ▶ | ▲ ▼ | OK | Back | Media Next / Previous |
|---|---|---|---|---|---|
| Controls hidden | seek (10 s, faster when held) | show controls | play/pause | close player | **next / previous item** |
| Seek bar focused | seek | ▼ to buttons, ▲ stays | play/pause | hide controls | **next / previous item** |
| Button row | move along the row | ▲ to seek bar | press | hide controls | **next / previous item** |
| **More panel, value row** | **step the value** | **move between rows** | **nothing (Reset row: reset)** | **close panel, focus More** | **next / previous item** |
| **More panel, Chapters row** | nothing | move between rows | **open the chapter list** | close panel | next / previous item |
| **Chapter or playlist list** | nothing | move in the list | **jump there** | **back one level** | next / previous item |

Previous follows the common rule: more than 3 s into an item restarts it; within the first
3 s it goes to the previous item. Closing a panel returns focus to the button that opened it
rather than the seek bar (a change from `closePanel` today), so More, ◀, OK reopens it.

How a key is handled once the panel exists:

```mermaid
flowchart TD
  K[Key down] --> ERR{"Nothing-playable<br/>screen up?"}
  ERR -- yes --> B0[Back closes the player]
  ERR -- no --> NP{"Media Next<br/>or Previous?"}
  NP -- yes --> Q["Queue: next item, or<br/>restart / previous item"]
  NP -- no --> PAN{Panel open?}
  PAN -- no --> OV["Shipped overlay rules:<br/>seek, OK, show controls, buttons"]
  OV -- "OK on More" --> MORE["Open More panel,<br/>focus its first row"]
  PAN -- yes --> BK{Back?}
  BK -- yes --> SUB{"In a list?<br/>chapters"}
  SUB -- yes --> UP[Return to the More rows]
  SUB -- no --> CL["Close panel,<br/>focus the button that opened it"]
  BK -- no --> UD{Up or Down?}
  UD -- yes --> MV[Move between rows]
  UD -- no --> LR{"Left or Right<br/>on a value row?"}
  LR -- yes --> KIND{Row kind}
  KIND -- preset --> PS["One step per press<br/>(repeats ignored),<br/>stops at the ends"]
  KIND -- delay --> DS["50 ms per step,<br/>250 ms after 10 repeats,<br/>clamped to plus or minus 5 s"]
  PS --> AP[Apply to the engine now]
  DS --> AP
  AP --> SV["Save by scope:<br/>session, this video, always"]
  SV --> BD[Update the top-bar badge]
  LR -- no --> OKK{OK?}
  OKK -- "list row" --> GO["Jump: chapter<br/>or playlist item"]
  OKK -- "Reset row" --> RS["Back to normal<br/>for this video"]
```

### The More panel

[![More panel: Chapters, Speed, Play next automatically, Picture size, Audio delay, Reset](2026-12-11-video-vlc-parity-extras/more-panel.png)](2026-12-11-video-vlc-parity-extras/more-panel.html)

Rows are grouped by **how long the change lasts**, so the scope is visible without a manual:

| Group | Row | Values | Shown when |
|---|---|---|---|
| — | Chapters | "3 of 12 · The heist ›" | the file has 2 or more chapters |
| Playback | Speed | 0.5×, 0.75×, 1× (Normal), 1.25×, 1.5×, 1.75×, 2× | always |
| Playback | Play next automatically | On, Off | a queue exists |
| This video | Picture size | Fit, Fill screen, Stretch, 16:9, 4:3, 2.35:1, Original size | the file has a picture |
| This video | Audio delay | −5 000 to +5 000 ms in 50 ms steps, with "sound earlier" or "sound later" under the number | the file has sound |
| This video | Subtitle delay | same range | **only once subtitles draw** (`subtitlesAvailable()`) |
| — | Reset this video to normal | resets picture size and delays (and speed to 1×) | anything is not normal |

The panel narrows from 520 dp to **440 dp** (both panels, for consistency), so more than half
the picture stays visible while picture size or delay changes live. At true scale the full set
of rows fits 540 dp without scrolling; the `ScrollView` stays for Thai text and large fonts.
While a panel is open the bottom controls hide and the top bar shrinks to the left of the
panel, keeping the badges in view, so the change is seen on the picture itself.

[![Chapter list inside the More panel](2026-12-11-video-vlc-parity-extras/chapters.png)](2026-12-11-video-vlc-parity-extras/chapters.html)

## Each feature

### 1. Playback speed

- **What you do:** More → Speed, ◀ ▶. The video changes speed at once; the badge shows `1.5×`.
  Times on the seek bar stay in the video's own time (as VLC shows them).
- **Engine:** `setRate(float)`; re-applied after every item opens (on the first `onPlaying`),
  so nothing depends on whether libvlc keeps the rate across `setMedia` (not checked).
- **Pitch (A1):** scaletempo is present and VLC turns time stretching on by default, so voices
  should keep their pitch. Unverified on Cast1; Verification step 4.
- **Persistence:** the current session (the queue): the next item keeps the speed; closing the
  player returns to 1×. (Open question 1.)
- **Limits:** at 2× a 1080p file decodes twice the frames; the existing heavy-file banner
  (`Health.heavy()`) reports dropped pictures, so no new warning is needed.
- **Touch later:** tap ‹ or › beside the value; a tap on the value opens the preset list.

### 2. Picture size (aspect and zoom)

- **What you do:** More → Picture size, ◀ ▶ through Fit, Fill screen, Stretch, 16:9, 4:3,
  2.35:1, Original size. Fit is normal and shows the whole picture.
- **Engine:** one call, `setVideoScale(ScaleType)`, mapped inside `VideoEngine` from
  Homeboard's `Picture` enum: Fit → `SURFACE_BEST_FIT`, Fill screen → `SURFACE_FIT_SCREEN`,
  Stretch → `SURFACE_FILL`, 16:9 → `SURFACE_16_9`, 4:3 → `SURFACE_4_3`, 2.35:1 →
  `SURFACE_235_1`, Original size → `SURFACE_ORIGINAL`. Re-applied after each open. (A2:
  the crop-versus-stretch meaning is VLC for Android's and is confirmed on Cast1 with a
  circle test card, Verification step 5.) VLC's free zoom factors (`setScale`) are left out:
  Fill screen is the zoom people use on a TV, and fewer presets keep ◀ ▶ quick.
- **Persistence:** per video (a wrongly flagged 4:3 file stays fixed next time).
- **Audio-only files:** the row is hidden.

### 3. Audio delay

- **What you do:** More → Audio delay. ◀ makes the sound come earlier, ▶ later, 50 ms a press;
  holding repeats, and after 10 repeats each step is 250 ms. The value reads "+150 ms · sound
  later". Clamped to ±5 s.
- **Engine:** `setAudioDelayMs(ms)` on the seam; `VideoEngine` calls `setAudioDelay(ms * 1000)`
  (A3: microseconds). Re-applied after each open, because the delay belongs to the playing
  input.
- **Persistence:** per video, because a badly muxed file is the usual cause. A fixed lag of
  the whole room (a Bluetooth speaker, a soundbar) is a device-wide offset and a separate
  setting, not in this plan (Open question 2).
- **Test:** host test of the step rule and the ×1000 conversion; on Cast1, `getAudioDelay()`
  round trip plus a flash-and-beep fixture. Proving the sound actually moved needs an audio
  capture route, which the [video widget](2026-12-10-video-widget-with-visualizers.md) spike
  has not yet produced, so step 6 records "audible shift not proven" unless Will listens.

### 4. Chapters

- **What you see:** ticks on the seek bar, the chapter name under the elapsed time, and a
  Chapters row in More ("3 of 12 · The heist ›"). OK opens the list: name and start time per
  chapter, the current one marked; OK jumps there; Back returns to More.
- **Engine:** `getChapters(-1)` once after the length is known (A4), `setChapter(i)` to jump.
  No chapter event exists, so the current chapter is derived from `onTime` and the offsets.
- **Unnamed chapters** read "Chapter 4". DVD titles and menus are out of scope.
- **⏮ ⏭ do not skip chapters** (Open question 3): one meaning per button.

### 5. Audio-only files

[![Audio-only screen: cover art, title, artist, album, track position, codec](2026-12-11-video-vlc-parity-extras/audio-only.png)](2026-12-11-video-vlc-parity-extras/audio-only.html)

- **Today** an MP3 plays sound over a black screen with nothing to look at.
- **Detection:** `hasVideo()` (`getVideoTracksCount() > 0`) checked on `ESAdded` (a new
  `Listener.onTracksChanged`, from an event libvlc already sends) and again 1 s after
  `onPlaying`, so a file whose picture arrives late is not misread.
- **What you see:** cover art on the left; title (`Meta.Title`, else the file name), artist,
  album, "Track 3 of 12" in a queue, and a codec line ("FLAC · 44.1 kHz · stereo" from
  `AudioTrack.rate` and `channels`). The progress bar stays visible; the controls behave as
  for video.
- **Cover art (A6):** `MediaMetadataRetriever.getEmbeddedPicture()` on the same file
  descriptor; else `cover.jpg` or `folder.jpg` beside the file when Homeboard can list the
  folder (§ 8); else a tile with a note symbol and the title's first letter, coloured from the
  name.
- **Screen safety:** the screensaver stays suppressed while playing (shipped rule), so the
  layout drifts a few pixels every minute and dims after 2 minutes without a key; any key
  restores it (Open question 6).
- **Visualiser:** not in this plan. libvlc's goom and projectM are compiled out, and its other
  visual modules are not known to be registered (strings only) or to draw on Android. The
  screen leaves room for Homeboard's own Spectrum analyser once the video widget's libvlc audio
  tap (route B) feeds `AudioSignalHub`.

### 6. Playlists (M3U, M3U8, PLS)

[![Playlist panel: current item, an unreachable item, group headings; Up next card](2026-12-11-video-vlc-parity-extras/playlist.png)](2026-12-11-video-vlc-parity-extras/playlist.html)

**Ways in:**

1. **A playlist file opened with Homeboard** (file manager, picker): already reaches the
   player through `audio/*` and `application/x-mpegurl`; the player sniffs it before handing
   anything to libvlc.
2. **A playlist link on the paired phone** (Play a link, as today): the TV fetches it.
3. **Several links pasted on the phone**, one per line: an ad-hoc playlist in that order. The
   link field becomes a text area; `POST /api/video-play` takes `{urls: [...]}` (at most 200)
   besides `{url}`.
4. **A saved stream** that is a playlist (§ 7).

**Sniffing.** Only names or types that look like playlists are sniffed (`.m3u`, `.m3u8`,
`.pls`, `audio/x-mpegurl`, `audio/mpegurl`, `audio/x-scpls`, `application/x-mpegurl`,
`application/vnd.apple.mpegurl`), so ordinary links still start with no extra round trip. The
first 4 KB decide: `#EXTM3U` with any `#EXT-X-` tag is **HLS**, handed to libvlc as a stream
exactly as today (an `.m3u8` is usually HLS); `#EXTM3U` without them, or plain lines, is an
**M3U**; `[playlist]` is a **PLS**; anything else is played as media. A remote fetch is
HTTP(S) only, up to 5 redirects, 10 s, 2 MB.

**Parsing** (`PlaylistParser`, plain Java, host-tested):

- **Encoding:** a BOM wins (UTF‑8, UTF‑16 LE or BE). `.m3u8` is UTF‑8. Otherwise strict UTF‑8,
  and on a malformed byte, windows‑874 (the Thai superset of TIS‑620), then windows‑1252
  (Open question 7). Thai names come through either way.
- **Lines:** CRLF, LF or CR; blank lines and unknown `#` lines skipped; `#EXTM3U` optional.
  `#EXTINF:<seconds> <attributes>,<title>` gives duration (−1 is live), title (commas after the
  first belong to the title) and the IPTV attributes `group-title` (becomes a heading) and
  `tvg-name`; `tvg-logo` is kept but not fetched in this plan. `#EXTGRP:` sets a group;
  `#PLAYLIST:` names the list.
- **`#EXTVLCOPT` is ignored**, never passed to libvlc: a downloaded file must not set engine
  options.
- **PLS:** `FileN`, `TitleN`, `LengthN` (−1 is live), ordered by N, not by line;
  `NumberOfEntries` is not trusted.
- **Limits:** 5 000 entries; extra entries are dropped with a note in the panel header.

**Resolving entries:**

| Playlist came from | Absolute URL | Relative path (`a.mp4`, `sub/a.mp4`, `..\b.mkv`) |
|---|---|---|
| `http(s)` | allowed if its scheme is `http`, `https`, `rtsp`, `ftp`, `udp` or `rtp` | resolved against the playlist URL, spaces encoded |
| `file:` | as above, plus `file:` | resolved against the playlist's folder; `\` read as `/` |
| `content:` (picker, file manager) | as above | needs the folder: a MediaStore lookup by relative path when media permission is granted, or a folder grant that covers it; otherwise **unreachable** |

A playlist from the network **cannot open files on the TV** (`file:` and `content:` entries
are refused), so a link cannot make the TV show what is stored on it. A Windows drive path
(`C:\Music\x.mp3`) is unreachable. Unreachable entries stay in the list, dimmed with the
reason, and are skipped by auto-advance.

**Queue behaviour** (`PlayQueue`, plain Java, host-tested):

- End of an item that produced output (the shipped `producedOutput` rule): forget its saved
  place, save the queue index, open the next item. End of the last item: close, as today.
- An item that fails (error, or nothing decoded after the demuxer retries): a banner "Skipped
  5: Channel 7 HD (nothing playable)" for 5 s, then the next item. **Three failures in a row**,
  or every item failing, stops on a screen listing what failed, with **Try the next item**
  (focused), **Playlist** and **Back**. Dead channels are common in IPTV lists, so one bad
  entry must not stop the list.
- **Up next card** 10 s before the end of an item with a known length: "Up next · 4 of 12 ·
  Episode 4 · starts in 8 s". It takes no focus, so ◀ ▶ still seek; OK pauses the video and
  the countdown; ⏭ plays it now; Play next automatically = Off in More stops the queue at the
  end of the current item.

[![Up next card with the controls hidden](2026-12-11-video-vlc-parity-extras/upnext.png)](2026-12-11-video-vlc-parity-extras/upnext.html)

- **Resume:** each item resumes by its own key, as today. The queue remembers its index per
  playlist key, so reopening offers the shipped resume chip: "Resumed at 4: Episode 4 · 12:34"
  with Start over (item 1 at 0:00).
- **Playlist panel:** "Playlist · 3 of 12" and the source name, then rows of number, title,
  duration (or "Live"), group headings from `group-title`; focus starts on the current row; OK
  plays a row. Long IPTV lists need a recycled list view instead of the `LinearLayout` of
  `TextView`s the track panel uses.
- Shuffle and repeat are not in this plan (see Out of scope).

How a playlist link from the phone plays through to the next item:

```mermaid
sequenceDiagram
  participant Phone as Paired phone page
  participant PV as PhoneVideos
  participant Act as VideoPlayerActivity
  participant Parse as PlaylistParser
  participant Q as PlayQueue
  participant Eng as VideoEngine (libvlc)
  participant Store as VideoStore
  Phone->>PV: POST /api/video-play with a playlist URL
  PV->>Act: start the player with the URL
  Act->>Parse: sniff 4 KB, fetch up to 2 MB
  Parse-->>Act: entries, or HLS stream, or plain media
  Act->>Store: queue index for this playlist
  Act->>Q: build the queue at index 4
  Act->>Store: saved place for item 4
  Act->>Eng: open item 4
  Eng-->>Act: playing
  Act->>Eng: re-apply speed, picture size, audio delay
  Eng-->>Act: time changes, last 10 s shows Up next
  Eng-->>Act: end reached, output produced
  Act->>Store: forget item 4 place, save index 5
  Act->>Q: next
  Q-->>Act: item 5, unreachable items skipped
  Act->>Eng: open item 5
  Eng-->>Act: error, nothing decoded after retries
  Act->>Act: banner Skipped 5, failures in a row = 1
  Act->>Q: next
  Note over Act,Q: Three failures in a row, or the end of the queue, stops
```

### 7. Saved streams

[![Paired-phone page: several links, Save to the TV, the saved list, and errors](2026-12-11-video-vlc-parity-extras/phone.png)](2026-12-11-video-vlc-parity-extras/phone.html)

- **What you do:** on the phone page, **Save to the TV** beside Play on the TV, with a name
  (prefilled from the playlist's `#PLAYLIST:` or the URL's last segment). The list "Saved on
  the TV" shows each with Play, Rename and Delete.
- **Where they live:** on the TV, in `VideoStore` (table `streams`), served to the paired page,
  because the TV is the household's shared device and the phone tab keeps nothing.
- **On the TV itself:** listed in the Videos widget's expanded view once that widget exists
  ([video widget](2026-12-10-video-widget-with-visualizers.md)); until then the phone page is
  the only list (Open question 5).
- **Failure:** a saved stream that no longer answers opens to the shipped URL error with
  Retry; the entry is kept.

### 8. Folder auto-advance

- **When it applies:** a single local file whose folder Homeboard can list: a MediaStore
  item when media permission is granted, a `file:` path, or a document inside a folder grant.
  Not for URLs, phone uploads (app-private, one file) or a picker document without a folder
  grant: those show no ⏮ ⏭.
- **The queue:** every file of the same kind in the folder (videos for a video, audio for an
  audio file), in **natural order** by name: digit runs compare as numbers ("Episode 2" before
  "Episode 10", "S01E09" before "S01E10"), the rest with a Thai `Collator`. Hidden files and
  partial downloads (`.part`, `.crdownload`, `.!qB`) are skipped. The index is the opened
  file, so ⏮ works too. Built in the background after the first frame.
- **End of the folder:** close, no wrap-around.
- **Setting:** Play next automatically, global, default On (Open question 4).
- **Depends on** media permission (the Videos library work) or folder grants (the USB and
  folder grants item). Without either it has nothing to list.

### 9. Subtitle delay (blocked)

`setSpuDelay` exists, but libvlc draws no subtitles on Cast1 or the Pixel. The row stays
hidden until `subtitlesAvailable()` is true, then behaves exactly like Audio delay (50 ms
steps, per video). No design here assumes libvlc drawing; if the subtitle work ends with
Homeboard drawing subtitles itself, the delay becomes an offset in that renderer instead and
the row is unchanged.

### 10. Online subtitle search (blocked, needs a privacy review)

Blocked twice: subtitles do not draw, and searching sends information about what the
household is watching to a third party. Nothing is integrated, and no account or key is
assumed.

- **Options to evaluate** (from general knowledge, not re-checked in this session):
  OpenSubtitles (the service VLC's VLSub extension used; its current REST API needs an
  application key, and downloads need a user account with a daily quota), Subdl, Podnapisi,
  and Jimaku for anime. Addic7ed has no official API.
- **What a search reveals:** the file name or title, a file hash (OpenSubtitles' hash is the
  size plus a checksum of the first and last 64 KB), the language, and the household's IP
  address.
- **Constraints for the review:** opt-in per search, never automatic; the screen says what
  will be sent before sending; no household credentials embedded (AGENTS.md), so who holds the
  application key is Will's call; results are a file attached through the existing
  `addSubtitle` path.
- **Entry point when unblocked:** "Search online…" under Subtitles in the tracks panel.

## The player's states with a queue and settings

```mermaid
stateDiagram-v2
  [*] --> Session
  state Session {
    [*] --> Opening
    Opening --> Playing: first picture or sound
    Opening --> Failed: nothing playable
    Playing --> Paused: OK
    Paused --> Playing: OK
    Playing --> UpNext: 10 s before the end, more in the queue
    UpNext --> Advancing: end reached
    Playing --> Advancing: Next
    Paused --> Advancing: Next
    Failed --> Advancing: in a queue, fewer than 3 failures in a row
    Advancing --> Opening: open the next item
    Playing --> Finished: end, nothing next
    Failed --> Stopped: alone, or 3 failures in a row
  }
  Session --> [*]: Back, Finished or Stopped
  state Settings {
    [*] --> NormalSpeed
    NormalSpeed --> ChangedSpeed: speed stepped
    ChangedSpeed --> NormalSpeed: back to 1x
    --
    [*] --> Fit
    Fit --> OtherSize: picture size stepped
    OtherSize --> Fit: reset
    --
    [*] --> InSync
    InSync --> Delayed: audio delay stepped
    Delayed --> InSync: reset
  }
```

Settings are applied again on every Opening → Playing. Speed lives for the session; picture
size and audio delay are loaded per item from `VideoStore`.

## State and persistence (`VideoStore` schema 2)

| Data | Scope | Where |
|---|---|---|
| Position | per item (unchanged) | `positions` |
| Picture size, audio delay, subtitle delay | per video key | new `video_settings(key, picture, audio_delay_ms, subtitle_delay_ms, updated_at)`, kept apart from `positions` because `forget()` deletes a finished video's row; capped at the 500 most recent |
| Speed | the session | memory only |
| Play next automatically | always (device) | new `prefs(name, value)` |
| Queue index per playlist or folder | per playlist key | new `queues(key, item_index, item_key, updated_at)`; `item_key` lets a reordered list still find the item |
| Saved streams | device | new `streams(id, name, url, added_at, played_at)` |

`onUpgrade` from 1 to 2 adds the four tables. No migration code beyond that (no backwards
compatibility before v1). **As built (2026‑12‑11):** only `video_settings(key, picture, audio_delay_ms, updated_at)`; `prefs`,
`queues` and `streams` wait with playlists, and the subtitle-delay column with subtitle delay.

## Strings (English and Thai)

New keys in `homeboard_video.xml` and `values-th/homeboard_video.xml`; Thai drafted here, to
be read by a Thai speaker before release, as for the shipped strings. **As built (2026‑12‑11):** items 1 to 3 added
`hb_video_more`, `_tracks`, `_group_playback`, `_group_this_video`, `_speed`, `_speed_normal`, `_picture`,
`_picture_fit`, `_picture_fill`, `_picture_stretch`, `_picture_original`, `_audio_delay`, `_sound_later` (เสียงช้าลง),
`_sound_earlier` (เสียงเร็วขึ้น), `_badge_audio` (Audio %1$s, เสียง %1$s), `_reset`, `_chapters`, `_chapter_n`,
`_chapter_named` (Chapter %1$d · %2$s, บทที่ %1$d · %2$s), `_item_of`, `_unknown_artist`, `_track_of` (Track %1$s of %2$s,
แทร็ก %1$s จาก %2$s), `_track` (Track %1$s, แทร็ก %1$s), `_mono` (โมโน) and `_stereo` (สเตอริโอ), and changed `_back10` and
`_forward10` to the names "Back 10 s" (ย้อนกลับ 10 วิ) and "Forward 10 s" (ข้ามไป 10 วิ). The rest of the table
waits with playlists and subtitle delay.

| Key | English | Thai |
|---|---|---|
| `hb_video_more` | More | เพิ่มเติม |
| `hb_video_tracks` | Audio and subtitles | เสียงและคำบรรยาย |
| `hb_video_playlist` | Playlist | เพลย์ลิสต์ |
| `hb_video_previous` | Previous | ก่อนหน้า |
| `hb_video_next_named` | Next: %1$s | ถัดไป: %1$s |
| `hb_video_group_playback` | Playback | การเล่น |
| `hb_video_group_this_video` | This video | วิดีโอนี้ |
| `hb_video_speed` | Speed | ความเร็ว |
| `hb_video_speed_normal` | Normal | ปกติ |
| `hb_video_autoplay` | Play next automatically | เล่นรายการถัดไปอัตโนมัติ |
| `hb_video_on` / `hb_video_off` | On / Off | เปิด / ปิด |
| `hb_video_picture` | Picture size | ขนาดภาพ |
| `hb_video_picture_fit` | Fit | พอดีจอ |
| `hb_video_picture_fill` | Fill screen | เต็มจอ (ตัดขอบ) |
| `hb_video_picture_stretch` | Stretch | ยืดเต็มจอ |
| `hb_video_picture_original` | Original size | ขนาดจริง |
| `hb_video_audio_delay` | Audio delay | หน่วงเสียง |
| `hb_video_subtitle_delay` | Subtitle delay | หน่วงคำบรรยาย |
| `hb_video_delay_later` | %1$s · sound later | %1$s · เสียงช้าลง |
| `hb_video_delay_earlier` | %1$s · sound earlier | %1$s · เสียงเร็วขึ้น |
| `hb_video_reset` | Reset this video to normal | คืนค่าปกติให้วิดีโอนี้ |
| `hb_video_chapters` | Chapters | บท |
| `hb_video_chapter_n` | Chapter %1$d | บทที่ %1$d |
| `hb_video_item_of` | %1$d of %2$d | %1$d จาก %2$d |
| `hb_video_up_next` | Up next · %1$s | ถัดไป · %1$s |
| `hb_video_starts_in` | starts in %1$d s | เริ่มใน %1$d วินาที |
| `hb_video_live` | Live | สด |
| `hb_video_skipped` | Skipped %1$s (nothing playable) | ข้าม %1$s (เล่นไม่ได้) |
| `hb_video_queue_failed_title` | These items could not be played | เล่นรายการเหล่านี้ไม่ได้ |
| `hb_video_playlist_empty_title` | This playlist is empty | เพลย์ลิสต์นี้ว่างเปล่า |
| `hb_video_playlist_empty_body` | %1$s has no items Homeboard can read. | %1$s ไม่มีรายการที่ Homeboard อ่านได้ |
| `hb_video_unreachable` | Can't reach this item | เข้าถึงรายการนี้ไม่ได้ |
| `hb_video_folder_hidden` | Homeboard can't see the folder this playlist is in. | Homeboard มองไม่เห็นโฟลเดอร์ของเพลย์ลิสต์นี้ |
| `hb_video_allow_folder` | Allow folder access | อนุญาตให้เข้าถึงโฟลเดอร์ |
| `hb_video_play_reachable` | Play the %1$d that work | เล่น %1$d รายการที่ใช้ได้ |
| `hb_video_resumed_item` | Resumed at %1$d: %2$s | เล่นต่อที่รายการ %1$d: %2$s |
| `hb_video_unknown_artist` | Unknown artist | ไม่ทราบศิลปิน |
| `pvLinksHint` (phone) | One link per line plays them in order. | ใส่ลิงก์บรรทัดละหนึ่งลิงก์ จะเล่นตามลำดับ |
| `pvSave` (phone) | Save to the TV | บันทึกไว้ในทีวี |
| `pvSaved` (phone) | Saved on the TV | ที่บันทึกไว้ในทีวี |
| `pvNotPlaylist` (phone) | The TV couldn't read that playlist: %1$s | ทีวีอ่านเพลย์ลิสต์นั้นไม่ได้: %1$s |

## Mockups

Self-contained, 1440 × 900, inline CSS only. The TV screen is drawn **at true scale**: Cast1's
960 × 540 dp UI at 1.5 px per dp (1440 × 810), with a 90 px caption strip. (The earlier player
mockup drew 1 dp as 1 px, which makes the 520 dp panel look narrower than it is on the TV.)
Focus is the blue ring, as shipped.

- [Overlay](2026-12-11-video-vlc-parity-extras/overlay.html), shown above: a playlist item at
  1.5×, the Next button focused with its label.
- [More panel](2026-12-11-video-vlc-parity-extras/more-panel.html) and
  [Chapters](2026-12-11-video-vlc-parity-extras/chapters.html), shown above.
- [Playlist](2026-12-11-video-vlc-parity-extras/playlist.html) and
  [Up next](2026-12-11-video-vlc-parity-extras/upnext.html), shown above.
- [Audio-only](2026-12-11-video-vlc-parity-extras/audio-only.html), shown above.
- [Phone page](2026-12-11-video-vlc-parity-extras/phone.html), shown above.

[![Empty playlist, folder not visible, three failures in a row, skipped banner](2026-12-11-video-vlc-parity-extras/states.png)](2026-12-11-video-vlc-parity-extras/states.html)

Empty playlist; a playlist whose files Homeboard cannot see (Allow folder access, or play the
links that work); three failures in a row; the Skipped banner during playback.

[![Narrow: the Pixel in landscape, labels collapsed to icons](2026-12-11-video-vlc-parity-extras/narrow.png)](2026-12-11-video-vlc-parity-extras/narrow.html)

The Pixel in landscape (about 855 × 384 dp): the text buttons collapse to icons and the
focused one keeps its label.

## Cooper design review

Applied the [shared Alan Cooper design filter](/home/will/docs/howtos/alan-cooper-design-filter.md).

**Scope and baseline.** The player overlay, its panels, the phone page's Play on the TV
section; source at `41a0e06`; Cast1 first, then the tablet and the Pixel.

**Primary profile and goal.** Observed: Will wants VLC's behaviour on the TV, uses a D-pad
remote, has public videos of his own and test fixtures, and sends links from the Pixel.
Assumptions: the household also has music folders, an IPTV-style M3U or two, and the
occasional badly synced download. The goal is to keep watching or listening with the fewest
presses, not to configure a player.

**Scenarios.**

- *Ordinary:* a folder of episodes. Episode 1 ends, Up next counts down, episode 2 starts;
  the next evening the resume chip offers episode 3 at 12:34.
- *Variation:* a lecture at 1.5×: More, ◀ ▶ twice, Back; the badge shows 1.5×, and the next
  lecture in the list keeps it.
- *Variation:* a 4:3 file stretched wide: More → Picture size → 4:3, and next time it opens
  at 4:3 without asking.
- *Interruption:* an IPTV list with dead channels: each dead one is skipped with a banner; after
  three in a row the screen lists what failed instead of spinning.
- *Failure:* a playlist sent from the phone whose files sit beside it on a USB stick the TV
  cannot see: the screen says so, offers Allow folder access, and plays the links that work.
- *Finish:* picture and sound play, the next item starts on its own, and the setting the
  person changed is visibly in force.

**Findings.**

| Severity | Current or likely behaviour → cost | Proposed behaviour → reason |
|---|---|---|
| Blocks goal | An `.m3u` opened today most likely shows "Nothing playable in this file" (A5) → a valid playlist looks broken | Sniff and expand playlists before libvlc sees them |
| Blocks goal | The end of a file closes the player → every episode needs the remote and the library | Folder and playlist queues with Up next |
| Substantial friction | No speed, picture size or delay controls → the person leaves for another app | One More panel with live steppers |
| Substantial risk | A changed speed or delay is invisible later → "why is this fast?" | Badges in the top bar while anything is not normal |
| Substantial risk | A remote playlist could point the TV at its own files | Network playlists may only list network entries |
| Substantial friction | Music plays over a black screen → no idea what is playing | Audio-only screen with art and track details |
| Substantial friction | One dead IPTV channel stops the list | Skip with a banner; stop only after three in a row |
| Polish | Audio and Subtitles are two buttons for one panel → a wasted slot | One button |
| Polish | Back from a panel lands on the seek bar → the person re-finds More | Focus returns to the opener |

**Proposed framework.** The mockups above; the key-handling flow, the playlist sequence and
the state diagram in this plan. Changes apply live and are undone the same way (◀ ▶, or
Reset this video to normal); no confirmation dialogs.

**Acceptance.** Verification steps 3 to 13 below. The time budgets in them are hypotheses
until measured on Cast1.

**Disposition: conditional.** A1 to A6 are unverified on hardware; folder auto-advance has
nothing to list until media permission or folder grants land; subtitle delay and online
subtitle search are blocked.

## What depends on what

```mermaid
flowchart LR
  P1["1-3 More panel:<br/>speed, picture size, audio delay"] --> P2[4 Chapters]
  P1 --> P3[5 Audio-only screen]
  P1 --> P4["6 Playlists:<br/>parser, queue, panel, Up next"]
  P4 --> P5[7 Saved streams]
  P4 --> P6[8 Folder auto-advance]
  LIB["Videos library<br/>media permission"] --> P6
  USB["USB and folder grants<br/>(TODO item)"] --> P6
  USB --> REL["Relative playlist entries<br/>from content: files"]
  P4 --> REL
  WID["Video widget<br/>expanded view"] --> P5TV[Saved streams listed on the TV]
  P5 --> P5TV
  TAP["Video widget audio tap<br/>(route B)"] --> VIS[Visualiser on the audio-only screen]
  P3 --> VIS
  SUBS["Subtitles drawn<br/>(parked)"] --> P9[9 Subtitle delay]
  SUBS --> P10["10 Online subtitle search<br/>plus privacy review"]
  SMB["Network shares, DLNA<br/>(TODO items)"] -. "feed the same queue" .-> P4
```

Other TODO items, so this plan does not collide with them: **network shares** and **DLNA**
hand their browse results to `PlayQueue` as a folder source; **USB and folder grants** supply
the folder access that § 6 and § 8 need; **touch controls** add tap targets (‹ › beside each
value, rows already tappable) and gestures, not a different panel; **4K** is unaffected
except that 2× on a 4K file will be heavy; the **YouTube resolver** will resolve page links
inside a playlist the same way it resolves a single link.

## Build order

| Order | Work | Size | Depends on |
|---|---|---|---|
| 1 | Seam additions (`setRate`, `setPicture`, `setAudioDelayMs`, `hasVideo`, `meta`, `onTracksChanged`), `FakePlayback` updates, the More panel with steppers, badges, focus-returns-to-opener, button row with icon buttons and narrow collapse, `VideoStore` schema 2 (`video_settings`, `prefs`), strings | M, about 600 lines with tests | nothing |
| 2 | Chapters: ticks, name under the time, list | S to M, about 250 | 1 |
| 3 | Audio-only screen: detection, art, metadata, drift and dim | M, about 350 | 1 |
| 4 | **Deferred (Will, 2026‑12‑11).** Playlists: `PlaylistParser`, `PlayQueue`, sniffing and fetch, Playlist panel (recycled list), ⏮ ⏭, Up next, skip and stop rules, queue resume, phone multi-link | L, about 1 100 | 1 |
| 5 | **Deferred with 4.** Saved streams: `streams` table, phone endpoints and list | M, about 400 | 4 |
| 6 | **Deferred with 4.** Folder auto-advance: folder sources (MediaStore, `file:`, tree), natural sort | M, about 350 | 4, plus media permission or folder grants |
| 7 | Subtitle delay | S, about 80 | subtitles drawn |
| 8 | Online subtitle search | M to L | subtitles drawn, privacy review, Will's decision on the key |

1 first because it is cheap, used constantly, and builds the panel and stepper that 2, 3 and
4 reuse. Playlists are the largest piece and carry the riskiest assumption (A5), which
Verification step 1 tests before any of it is built.

## Test plan

**Host, `task check` (Robolectric with `FakePlayback`):**

| Test | Covers |
|---|---|
| `VideoKeysTest` (extended) | delay step sizes per repeat count; preset rows ignore repeats; Media Next and Previous |
| `VideoPlayerActivityTest` (extended) | More opens with focus on its first row; ◀ ▶ step speed and stop at the ends; values re-applied after a second item opens; badges appear and clear; Back from a list returns to More, then closes and focuses More; ⏮ ⏭ and Playlist hidden without a queue; end of an item advances; a failed item shows Skipped and advances; three failures stop; audio-only layout when `hasVideo()` is false; chapter list jumps through `setChapter` |
| `VideoStoreTest` (extended) | per-video picture and delay restored for the same key only; survive `forget()`; 500-row cap; queue index and `item_key` lookup; saved streams CRUD; upgrade from 1 to 2 keeps positions |
| `PlaylistParserTest` (new) | plain and extended M3U; `#EXTINF` duration, title with commas, `group-title`; CRLF, LF, CR; UTF‑8 BOM and UTF‑16; Thai names in UTF‑8 and windows‑874; relative paths with `..`, backslashes and spaces; Windows drive paths unreachable; PLS out of order and `Length=-1`; HLS detected and not parsed; empty playlist; 5 000-entry and 2 MB caps; `#EXTVLCOPT` ignored; network playlist with `file:` entries refused |
| `PlayQueueTest` (new) | next, previous with the 3 s rule, end of queue, unreachable skipped, failure counting, resume by `item_key` after reordering |
| `FolderQueueTest` (new) | natural order with digits and Thai; kind filter; partial downloads skipped |
| `PhoneVideosTest` (extended) and `dev/video-phone-check.cjs` | `{urls: [...]}` up to 200; saved stream endpoints; session and Origin checks as for the existing endpoints |

**On Cast1, through the coordinator only**, with new fixtures from `dev/video-fixtures.sh`: a
4:3 and a 2.35:1 test card with a circle, an MKV and an MP4 with four named chapters, a
flash-and-beep sync clip, an MP3 with embedded art and a FLAC without, three short clips
named for natural order, an M3U (relative and absolute, Thai names), a PLS, and an M3U with
one dead entry. Steps are in Verification.

## Open questions for Will

**Will's answers, 2026‑12‑11:**

| # | Answer | Effect |
|---|---|---|
| 1 | "i guess, don't know" | Take the recommendation: a speed change lasts the session. |
| 2 | "makes sense" | Audio delay is per video. |
| 3, 4, 7, 8 | Not asked | They only matter with playlists, which Will deferred; they stay open for then. |
| 5 | "why?" | Moot while playlists wait. Reason, for later: a D-pad remote is a poor keyboard, and the only TV-side place to manage saved streams would be the Videos widget, which does not exist yet, so a TV list would be thrown away. |
| 6 | "would be nice to tie the audio stream to the screensaver, no?" | Yes, in principle: ship drift and dim now, and add an audio-reactive screensaver once libvlc's audio can reach the shared audio layer. See the note below. |
| 8 | "why?" | Moot while playlists wait. Reason, for later: a playlist fetched from the network could list `file:` or `content:` entries that point at files on the TV, so a hostile or hijacked list would make the player open them. The rule limits a network playlist to network entries. |
| 9 | "yup" | The shipped button row becomes icon buttons, with Audio and Subtitles merged. |
| 10 | "yup" | Online subtitle search stays parked. |

**Note on 6, the audio-reactive screensaver.** Homeboard already has its own screensaver (`ScreensaverActivity`, `ScreensaverDream`) and widgets that
react to sound (Spectrum analyzer and Oscilloscope, fed by `AudioSignalHub`). What is missing is the sound itself: the system audio tap does not hear libvlc on
Cast1 (the [audio-tap spike](2026-12-10-video-widget-with-visualizers.md)), and the native binding that would give the hub libvlc's audio (route B) is not built. So
the audio-only screen ships with drift and dim, and an audio-reactive screensaver mode becomes a follow-on that depends on route B. How the two could fit together is researched in [Audio and the screensaver](../investigations/2026-12-11-audio-and-the-screensaver.md): a screensaver scene can read the same audio layer; the first step needs no route B.

Each says what changes; not doing it is always an option.

1. **How long should a speed change last?** (a) the session: the rest of the playlist keeps
   it, closing the player resets to 1×; (b) per video, saved with its place; (c) always.
   **Recommendation: (a)**, because a remembered speed surprises the next viewer on a shared
   TV, and the badge makes (a) visible. (b) suits lectures; it is one column if wanted.
2. **Audio delay per video only, or also a device-wide offset** for a Bluetooth speaker or
   soundbar? **Recommendation: per video now**; a device-wide offset belongs with the sound
   settings and only if a lag is actually observed.
3. **Should ⏮ ⏭ skip chapters when there is no playlist?** **Recommendation: no**: one meaning
   per button; chapters are one OK away in More.
4. **Play next automatically: on by default?** Changes whether the end of a file in a folder
   starts the next one. **Recommendation: on**, with the Up next card as the warning and the
   switch in More.
5. **Saved streams on the TV before the Videos widget exists?** (a) phone page only until the
   widget's expanded view lists them; (b) a temporary list somewhere on Home now.
   **Recommendation: (a)**: (b) is a screen built to be thrown away.
6. **Audio-only screen: drift and dim after 2 minutes?** The alternative is to let the
   screensaver start during music. **Recommendation: drift and dim**, which keeps the track
   visible and protects the panel.
7. **Legacy playlist encoding:** after UTF‑8 fails, windows‑874 (Thai), then windows‑1252.
   **Recommendation: yes**; the order only matters for old files without a BOM.
8. **Network playlists may not open files on the TV.** **Recommendation: keep this rule**; it
   costs nothing for real IPTV and web playlists.
9. **Transport as icon buttons, Audio and Subtitles merged.** Changes the shipped row.
   **Recommendation: yes**; the alternative is keeping text buttons and moving Playlist into
   More, one press further away.
10. **Online subtitle search: keep parked**, and when subtitles draw, decide the service and who
    holds its key after a privacy review. **Recommendation: keep parked.**

## Out of scope

Shuffle and repeat (cheap on `PlayQueue` once it exists; ask first); XSPF, ASX and WPL
playlists (libvlc's XSPF importer is present for later); free zoom factors and crop presets;
equaliser (`setEqualizer` exists; Homeboard has its own EQ plan); DVD titles and menus;
IPTV logos and EPG; frame-rate matching; A–B repeat and frame stepping; a visualiser on the
audio-only screen (waits for the audio tap); fetching artwork from the internet.

## Verification

Steps 2 and 3 ran on the host on 2026‑12‑11 (output below). Steps 1 and 4 to 8 need Cast1 and have not
been run; the runbook after the list prepares them. Steps 9 to 13 wait with playlists. When a step runs it
keeps its wording and gets its raw output and PASS or FAIL.

1. **A5 first (before building playlists).** On Cast1 through the coordinator, open an `.m3u`
   fixture of two clips with the shipped player and capture `HB_PLAYER` log lines: record
   whether it plays, ends at once with the demuxer retries, or shows Nothing playable.
   (Informational now that playlists are deferred.)
2. **Host tests pass:** `task check` with the tests in the Test plan.

    ```
    $ dev/container.sh run ./gradlew --no-daemon :app:testDebugUnitTest :app:lintDebug
    Validated 1165 English/Thai Homeboard resources
    BUILD SUCCESSFUL in 3m 36s
    # per-class counts from build/test-results: VideoPlayerActivityTest 47, VideoStoreTest 16,
    # VideoTextAndKeysTest 15, VideoStepsTest 9, VideoEngineTest 7, VideoButtonRowTest 1
    all 994 fail 0 err 0 video 95
    # lint-results-debug.txt: 0 errors; no warnings in the files this work touched
    ```

    PASS (for build items 1 to 3; the playlist tests in the Test plan wait with playlists).
3. **Mockup check:** `CHROME=/usr/bin/google-chrome node docs/plans/2026-12-11-video-vlc-parity-extras/check.cjs`
   renders every mockup to its PNG with no overflow, no clipped panel and no external request
   (or run it in the Playwright image, as the other bundles do).

    ```
    $ CHROME=/usr/bin/google-chrome node docs/plans/2026-12-11-video-vlc-parity-extras/check.cjs
    mockups rendered: overlay, more-panel, chapters, playlist, upnext, audio-only, states, narrow, phone
    ```

    PASS.
4. **Speed.** On the H.264 timecode fixture at 0.5×, 1.5× and 2×, the burned-in timecode
   advances at that rate over 20 s of wall time (±5 %); record dropped pictures at 2×; record
   pitch by ear (A1) or "pitch not proven".
5. **Picture size.** Each preset on the 4:3 and 2.35:1 circle cards: the circle stays round for
   Fit, Fill screen and Original size, and stretches for Stretch (A2), from captured frames.
6. **Audio delay.** `getAudioDelay()` returns the set value in microseconds after +150 ms (A3);
   the flash-and-beep clip shifts audibly, or record "audible shift not proven".
7. **Chapters.** The MKV and MP4 chapter fixtures list four named chapters with the right start
   times (A4); OK on chapter 3 lands within 1 s of its start in the captured timecode.
8. **Audio-only.** The MP3 shows its art, title and artist; the FLAC shows the generated tile and
   its codec line; no black screen; the layout has drifted after 60 s.
9. **Playlist from a file.** The M3U fixture installed with the fixtures plays item 1, then item
   2 with no key; Thai titles render; the dead entry shows Skipped and the list continues.
10. **Playlist from the phone.** A playlist URL served from the host and three pasted links each
    play in order on Cast1; a 404 playlist shows its reason on the phone page.
11. **Next and Previous.** ⏭ moves to the next item; ⏮ within 3 s goes back one item, after 3 s
    restarts the item; the Playlist panel opens on the current item and OK plays another.
12. **Queue resume.** Stop during item 2 at about 40 s, reopen the playlist: the chip offers item 2
    at about 0:40, Start over returns to item 1 at 0:00.
13. **Folder auto-advance** (once media permission or folder grants exist): three clips named
    for natural order play 1, 2, 10 in that order.

Steps 9 to 13 wait with playlists.

### Cast1 runbook for build items 1 to 3 (prepared 2026‑12‑11, not run)

Through the coordinator only, as the [Chromecast how-to](../how-to/chromecast.md) requires; record `HB_PLAYER` log lines with
each step. The new player logs `audio only: <uri>` when the audio-only screen appears.

- **Install.** `task deploy` (it bumps the version, builds and installs on Cast1, the Pixel and the tablet).
- **Fixtures.** `dev/video-parity-fixtures.sh ~/tmp/parity-fixtures` (host `ffmpeg`, under a minute) writes `card_4x3.mp4`,
  `card_235x1.mp4`, `chapters.mkv`, `chapters.mp4` (four named chapters at 0, 15, 30 and 45 s), `sync_flash_beep.mp4`,
  `audio_art.mp3` (tags and an embedded cover), `audio_noart.flac` (Thai title, no cover), and `clip_a.mp4`, `clip_b.mp4`
  with `two.m3u`. Serve them on the LAN with `cd ~/tmp/parity-fixtures && python3 -m http.server 8099`.
- **How each opens.** Video fixtures: the paired phone page, Play a link, `http://<host>:8099/<file>`. `audio_art.mp3`: Send a
  video from the phone page instead, because cover art is read only from a local file (a sent file plays as `file:`); a
  link plays it with the generated tile. Step 1: Play a link to `two.m3u`.
- **Keys** (step 4 onwards): ▲ shows the controls, ▼ to the buttons, ▶ ▶ ▶ to More, OK; in the panel ▲ ▼ choose a row and ◀ ▶
  change it; Back closes the panel.
- **Per step, what to capture:** step 4, a frame at the start and after 20 s at each speed (timecode) plus the dropped
  pictures from the `Health` numbers in the `ended` log line (let the clip play to its end); step 5, a frame per preset on both cards (is the circle round or an ellipse?); step 6,
  the delay can only be heard (Cast1 has no audio output, so its capture proves nothing), so record "audible shift not proven" unless someone listens;
  step 7, a frame of the chapter list (four names), then a frame after OK on The heist (timecode about 0:30); step 8, a frame
  of the audio screen for each file, then one after 61 s (drifted) and one after 2 minutes without a key (dimmed).
- **Not covered on the host:** the libvlc behaviour behind A1 to A4 and A6, the real focus ring and label positions on a
  1080p panel, and whether `Fill screen` and `Stretch` look the way their names say.

## Cast1 results, build 0.1.269 (2026‑12‑11 20:29 to 20:50)

The committed parity build (ff67108 plus docs) installed on Cast1 from a clean checkout and driven through a coordinator Remote session over HTTP fixtures from
`dev/video-parity-fixtures.sh`. Frames are under `docs/diagnostics/parity/` (git-ignored). Each remote key call takes several seconds, so a 59 s clip can end
before a long key path finishes: send the whole path in one `remote-sequence` call.

| Step | Result | Evidence |
|---|---|---|
| Icon transport, merged "Audio and subtitles" button, More button | **PASS** | `p1-controls.png`: Back 10, Pause, Forward 10 as icons, labelled text buttons fit at 1080p |
| Chapters: ticks on the seek bar, name under the time | **PASS** | Ticks at 0:15, 0:30, 0:45; "Chapter 1 · Opening" at 0:08, "Chapter 2 · Arrival" at 0:23, "Chapter 3 · The heist" at 0:37, "Chapter 4 · Credits" at 0:59 |
| Chapters list in More, jump (A4) | **PASS** | List shows four names with 0:00, 0:15, 0:30, 0:45 and ✓ on the playing one; OK on "The heist" landed at 0:31 (burned-in timecode 32.0 s) in Chapter 3; focus returned to the More button |
| Speed 2× | **PASS** | Badge "2×" in the top bar; the panel gained "Reset this video to normal"; burned-in timecode 31.72 s then 50.52 s over 9.22 s of wall time = 2.04× (tolerance ±5 %) |
| Speed 0.5× and 1.5×, dropped pictures, pitch (A1) | not run | |
| Picture size: forced 16:9 on a 4:3 card (A2) | **PASS for the stretch case** | `na-down.png`: badge "16:9", the circle is drawn as a wide ellipse; Fit keeps it round (`pic-6.png`). The other presets (Fill screen, Original size, 4:3 and so on) were not cycled |
| Audio delay (A3) | not run | Cast1 has no audio output; audible only |
| Audio-only screen (step 8), dim after 2 minutes | not run | |
| Play next automatically, playlists (A5) | deferred | |

**Bugs found.**
1. **The "No sound" banner steals focus from the More panel.** With the silent-audio banner showing, Down from Speed made the focus ring vanish and Right changed nothing
   (`focus-test.png`: ring on Speed after Up, none after Down, Picture size still "Fit"). The banner's "Choose audio" button sits faintly behind the panel between the two rows;
   the same panel on an audio-free copy of the card navigates normally. Likely cause: the banner's button stays focusable under an open panel. Fix: hide or disable the banner
   (and the heavy-video notice) while a panel is open, with a test that a Down in the panel reaches Picture size with the banner visible.
2. **A video whose audio cannot be played freezes on its first frame on Cast1.** `card_4x3.mp4` (mono 44.1 kHz AAC) showed "No sound: the audio track could not be played" and the picture
   stayed at timecode 00:00:00.040 through seven captures about 30 s apart, while `chapters.mp4` (with audio) played normally. Cast1 has no audio output, so this may be an artefact of no sink,
   but a stalled picture is worse than silence: libvlc should keep the picture going. To check on the tablet, which has speakers.
3. **Minor:** after Up then Down in the controls, no transport button showed a focus ring in two frames (the ring does show on More after a panel closes). Not reproduced in isolation.

### Bug 1: fixed (`3aa100c`)

**Cause, confirmed in the code.** `showPanel()` hid the bottom controls but left the banner (No sound, heavy file) and the resume
chip visible and focusable under the panel. `moveFocus` searches the whole window, and the banner's **Choose audio** button sits
between the Speed and Picture size rows (it spans the screen 110 dp from the top, under a panel that draws over it), so Down
from Speed landed on it, out of sight; Right then went to `moveFocus` instead of a value row and changed nothing. A second route
did the same: `sample()` could raise a banner while a panel was open, and `showBanner()` called `showOverlay()`, which made the
bottom buttons visible again under the panel. The Audio and subtitles panel and the chapter list go through the same
`showPanel()`, so they had the same fault.

**Fix.** While any panel is open, the banner and the resume chip are hidden; a notice raised meanwhile is held; `showOverlay()`
never brings the bottom controls back under a panel and never moves focus to the seek bar. When the panel closes, the banner comes
back, the chip comes back only if its five seconds are not over, and focus returns to the button that opened the panel (Choose
audio, when the banner opened the tracks panel).

**Regression tests** (`VideoPlayerActivityTest`), the first failing before the fix with "Down from Speed must reach Picture size,
not the banner's button": No sound banner showing, More, Down reaches Picture size and Right sets Fill screen, banner back after
Back; Choose audio opens the tracks panel, Down stays in the list, Back restores the banner with focus on Choose audio; the
chapter list keeps focus with the banner showing, and the banner stays away when Back returns to More; a heavy-file notice and a
pause raised while More is open neither show the notice nor bring the buttons back, and the notice appears on Back; the Start over
chip steps aside for a panel and returns within its time.

### Bug 2: what the host can and cannot say (no playback change)

**The control points away from audio.** The frames of the audio-free copy, `card_4x3_na.mp4`, show the burned-in timecode at
**00:00:00.000** in both `na-open.png` and `na-down.png`, the card with audio at 00:00:00.040 in `f1.png` to `f3.png`. Remote
keys were sent between the two `na` captures, so they are most likely seconds apart (the capture times are not recorded). If so,
the card's picture froze **without any audio track**, and the No sound banner is a second symptom, not the cause.

**What else differs.** `ffprobe` on the served files: both `card_4x3.mp4` and `chapters.mp4`, which played, carry the same audio
(AAC LC, 44.1 kHz, mono, from the same `sine` source). The video differs: the card is 960×720 at 53 kb/s (a still grid with only
the timecode changing, so almost every frame is a tiny P frame), `chapters.mp4` is 1280×720 at 2.9 Mb/s. A Cast1 hardware-decoder
problem with this near-static stream is a candidate, not a finding.

**Why the banner appeared.** It needs `timeMs > 3000` and `playedAudio == 0`, so libvlc's clock advanced past 3 s while the picture
stood still and no audio buffer was played. That fits pictures being decoded late or not at all as well as an audio sink that never
starts (Cast1 has no audio output).

**Experiment to settle it, in this order** (tablet or Cast1, through the coordinator):

1. Play `card_4x3_na.mp4` to its end and keep the `HB_PLAYER` `ended` line: its `Health` numbers say how many pictures were
   decoded (`decodedVideo`), shown (`displayed`) and dropped (`lost`). Two frames 5 s apart show whether the timecode moves.
2. The same with software decoding: the player's diagnostic extra `software=true` (`VideoEngine.hardwareDecoding = false`).
   If the picture moves in software and not in hardware, it is a MediaCodec problem with this stream.
3. `card_4x3.mp4` on the tablet, which has speakers: if it plays there with sound, the Cast1 freeze is the decoder or the missing
   sink, not the file.

**What the player could do, once the evidence says which.** If the audio sink is what stalls the clock: when the No sound banner
fires and `displayed` stops rising, switch the audio track off (`setAudioTrack(-1)`, libvlc's "Disable", already offered in Choose
audio) or reopen at the current place with the media option `:no-audio`, so the picture runs on the system clock; say so in the
banner. If the hardware decoder stalls: reopen at the current place with hardware decoding off for this file, the same retry
pattern as the forced demuxers, and remember it per video in `video_settings`. Neither is built: both change playback for every
file that trips them, so they wait for the experiment.
