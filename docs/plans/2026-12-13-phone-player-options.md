# The TV player's menu on the phone, and a pause from the phone that stays out of the picture

**Status: plan for review, 2026‑12‑13.** One part is already built (below); the rest needs Will's go‑ahead.

## Why

Will, 2026‑12‑13, using the new stream screen: "pause on pixel brings up whole overlay and menu on tv. shouldn't i have the same options available on the pixel itself?" Today any pause, including one pressed on the phone, makes the TV player show its control overlay and its side menu (`onPaused` calls `showOverlay`), covering the picture for someone who is holding the phone and looking at it. And the options that menu holds (audio track, subtitles, speed, picture size, audio delay, chapters) can only be reached with the TV remote.

## What changes for people

[![The player's options on the phone, and the TV after a pause from the phone or from the remote](2026-12-13-phone-player-options/player-options.png)](2026-12-13-phone-player-options/player-options.html)

1. **A pause or play from the phone leaves the picture alone.** The TV shows a small ❚❚ in the top‑right corner (a brief ▶ on play) and nothing else. A pause from the TV remote still opens the overlay and menu, as today, because that is where the person is looking. *Built with this plan.*
2. **A Player section on the phone's Now streaming card,** with the TV menu's own settings and the current value of each: **Audio**, **Subtitles**, **Speed**, **Picture** and **Chapters**.
3. **Each opens a sheet from the bottom** with the choices and a tick on the current one. Audio and Subtitles list the file's tracks (and Subtitles has Off). Speed is chips from 0.5× to 2×. Picture is Fit, Fill, Stretch or Original. Audio delay is a stepper in milliseconds. Chapters lists the file's chapters with their times, and tapping one seeks there with the same ring‑and‑line as the scrubber. **Start over** sits at the foot.
4. **A change applies on the TV at once and the sheet shows what the TV reports back,** so a choice the TV refuses is not left ticked.

Not in this plan, on purpose: volume (the TV's volume belongs to the TV remote and the TV itself), and adding a subtitle file from the phone (the stream server would have to serve a second file; it is a follow‑up).

```mermaid
sequenceDiagram
  participant P as Phone
  participant T as TV phone editor
  participant V as TV player
  P->>T: video-status with detail
  T->>V: tracks, speed, picture, delay, chapters
  T-->>P: the lists and the current choices
  P->>T: video-control audio (track id)
  T->>V: setAudioTrack
  T-->>P: the status again, with the new choice
  P->>T: video-control pause (from the phone)
  T->>V: pause, without the overlay
```

## How

| Piece | Change |
| --- | --- |
| TV `video-status` | An optional `detail` request adds `audio` and `subtitles` (id, name, language), the current track of each, `speed`, `picture`, `delayMs` and `chapters` (start, name) with the current chapter. The phone asks for it when a sheet opens and after each change, not on its once‑a‑second poll. |
| TV `video-control` | New actions `audio`, `subtitle` (a track id, or off), `speed`, `picture`, `delay` and `chapter`, each answering with the status. All map to `VideoPlayback` calls that exist today (`setAudioTrack`, `setSubtitleTrack`, `setRate`, `setPicture`, `setAudioDelayMs`, `setChapter`). |
| TV pause from the phone | `NowPlaying` marks a pause or play that arrives from the phone, and the player shows its small corner icon for that one instead of the overlay. |
| Phone | A Player section and its sheets on the stream screen, from the same status fields. The web page's Play tab (phone page redesign, stage 1) reads the same fields. |

## Verification

### Checklist

- [ ] A pause or play from the phone does not open the TV's overlay or menu, and a pause from the remote still does (unit test on the player)
- [ ] `video-status` with `detail` lists tracks, speed, picture, delay and chapters, and each `video-control` action changes the player and answers with the new choice (unit tests)
- [ ] A refused or out‑of‑range choice moves nothing and says so
- [ ] On Cast1, a clip with two audio tracks and a subtitle file switches both from the phone, and the sheet shows the change
- [ ] Chapters seek with the pending ring
- [ ] Thai strings for everything new
- [ ] Tests run; baseline failures listed; evidence recorded here

**Not verified:** nothing yet.
