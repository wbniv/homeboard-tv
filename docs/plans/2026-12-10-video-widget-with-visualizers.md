# Video widget with the Spectrum analyzer and Oscilloscope

## Context

Will, 2026‑12‑10: "as one of the many tests, i want to see a video widget playing (with audio) AND spectrum
analyzer and oscilliscope widgets", and "seed the video widget's library with our video files samples (the 62) as well
as any new ones you deem worth creating for testing purposes".

So the dashboard gets a **Video widget**: a tile that plays a video inline, with its sound, beside the existing
[Spectrum analyzer](2026-12-08-spectrum-analyzer.md) and [Oscilloscope](2026-12-08-stereo-oscilloscope.md) widgets, and the
two instruments must visibly react to the video's sound. This reverses one line of the
[video player plan](2026-12-10-video-player.md), which rejected "a dashboard tile that plays inline"; this plan supersedes
it, and the full-screen player stays as the expanded view.

Two facts found in the code on 10 December decide the design:

- **The visualizers do not hear libvlc today.** `AudioSignalHub` (the shared layer both widgets read) takes samples
  through `AudioSignalHub.offer(source, pcm, sampleRate, channels, encoding, time)`. Homeboard's own ExoPlayer players
  feed it through `ScopeAudioProcessor` (`HomeboardAudio`: podcasts and alarms). The video player plays through libvlc,
  which is on neither path. A separate `ScopeCaptureService` feeds the hub from *other apps'* playback through Android's
  `AudioPlaybackCapture`, after a one-time screen-capture consent.
- **libvlc's Java API has no audio-sample callback.** Checked on libvlc 3.7.2: `MediaPlayer` offers `setAudioOutput`,
  `setAudioOutputDevice`, digital-output switches and an audio delay, nothing that hands PCM to the app.

The fixture count is **63** today (52 generated, 11 downloaded from the WorldFoundryGDK channel), one more than the 62
Will counted because `level phactory` has since downloaded.

## Approach

**The widget.** A new native widget, `HomeLayout.VIDEO = "widget:video"`, registered like Podcasts.

- *Compact tile.* A poster (the first picture, or a placeholder), the title, Continue watching position and a play mark.
  **OK plays inline with sound; it never autoplays**, because a dashboard that suddenly speaks is a defect. While playing
  it shows the picture with a thin seek bar. OK again pauses; ▲ or the expand action opens the full-screen player.
- *Inline surface.* The tile hosts the engine's `VLCVideoLayout` (`VideoEngine.view`). One video plays at a time across the
  dashboard. Playback holds the screen awake and takes audio focus, so a playing podcast pauses and is not restarted.
- *Hand-off.* Expanding passes the live playback to `VideoPlayerActivity` at the same position; Back returns to the
  dashboard and the tile carries on. No re-open, no rewind.
- *Expanded view and library.* The widget's expanded view is the library from the player plan: videos grouped by folder with
  length, resolution, codec, resume progress and a chip on files that will not play well. Choosing one plays it in the tile.

**Getting the sound to the instruments (the decision, made by a spike).** Four routes; the plan's first verification step
measures them on Cast1 with the stereo test file and picks.

| Route | How | Cost | Catch |
|---|---|---|---|
| **A. System capture** (existing `ScopeCaptureService`) | `AudioPlaybackCapture` hears libvlc's output like any app's | None in the engine; reuses a shipped service | One-time consent; whether it may capture the app's *own* playback is unverified; capture-only audio cannot be equalised ("never present working-looking EQ controls for captured audio") |
| **B. PCM callback from libvlc** | Expose libvlc's native audio-callback API to Java (a small JNI patch to libvlcjni) and call `AudioSignalHub.offer` | A native build step to own | Largest effort; gives true shared-layer parity, so a later EQ and before/after taps work for video too |
| **C. Android `Visualizer`** | Attach to the output mix or libvlc's audio session | Small | Low-resolution FFT and waveform bytes, needs `RECORD_AUDIO`, session access is restricted on recent Android; not PCM |
| **D. Route video audio through ExoPlayer** | Decode audio with ExoPlayer in step with libvlc's picture | Large | Loses libvlc's decoders, which is the point of using it |

*Recommendation:* try **A** first because it needs no native work and, if it hears libvlc, ships the feature with a one-time
consent; plan **B** as the proper fix because the confirmed audio scope is "one shared audio-processing path for all
Homeboard-owned audio-producing widgets", and a video player is one. C and D are fall-backs only.

**Decision (Will, 2026‑12‑10): "if we have to fork the library in order to bring its audio into the homeboard-tv audio
subsystem, so be it; if we can integrate properly upstream, do it that way."** So route B is approved, upstream first:
write the binding as an upstream-quality change to VideoLAN's `libvlcjni` (one concern per commit, with its test, stated
effects), propose it there, and consume it from our own fork build until it is released. The fork is the fallback, not the
goal.

**What the spike has already established (10 December, no device needed):**

- The `libvlc.so` Homeboard ships (3.7.2) **exports the native audio-callback API**: `libvlc_audio_set_callbacks`,
  `libvlc_audio_set_format`, `libvlc_audio_set_format_callbacks` and `libvlc_audio_set_volume_callback`, so route B needs
  a Java and JNI binding, not a rebuild of libvlc.
- Upstream `libvlcjni` (master, `libvlc/jni/libvlcjni-mediaplayer.c`) has **no wrapper** for those functions, so the
  binding is new work and an upstream contribution is possible.
- The build container has **no NDK or C compiler**, so the build image needs one (a tracked image change, listed in the
  container registry).
- Callbacks *replace* libvlc's own audio output: libvlc hands the app the samples and the app must play them. That is the
  proper integration, because Homeboard then plays the video's sound through its own `AudioTrack` and the shared chain
  (`HomeboardAudio`: the hub feed, and later the equaliser and before/after taps). It costs audio-video sync work: libvlc
  supplies each buffer's presentation time and the pause, resume, flush and drain callbacks, and Homeboard must honour them.

**Seeding the library.** A debug-only `FixtureInstaller` copies every file in the fixtures (`manifest.tsv`) into the device's
`MediaStore` under `Movies/Homeboard-fixtures`, so the widget's library lists them like any person's videos. It runs on a debug
intent action (`…action.INSTALL_FIXTURES`), skips files already present (name and size), and `…REMOVE_FIXTURES` deletes exactly
what it added. The manifest's expectation column (`play`, `partial`, `broken`, `heavy`) stays test metadata and is never
shown to people. No coordinator file push is needed, and the coordinator's APK limit is gone, so all fixtures can ride in the
debug APK. Seeded: the 63 current files, plus the new ones below.

**New fixtures worth creating.** Generated by `dev/video-fixtures.sh` with `ffmpeg`, deterministic, small. The *oracle* set
gives the instruments a signal with a known answer; the *layout* set stresses the tile; the rest cover seeking and sync.

| Group | File | What it is for |
|---|---|---|
| Oracle | `oracle_stereo_440_880.mp4` | **The primary test.** 30 s, left 440 Hz, right 880 Hz, burned-in timecode, H.264 and AAC 48 kHz. Spectrum peaks at 440 and 880 Hz; the scope traces differ 2 to 1 |
| Oracle | `oracle_mono_1k.mp4` | 1 kHz in both channels: the traces and peaks coincide |
| Oracle | `oracle_sweep_20_20k.mp4` | A 30 s logarithmic sweep: the peak must travel across the spectrum's whole range |
| Oracle | `oracle_steps.mp4` | 220, 440, 880, 1,760 Hz, 5 s each: the peak follows, and seeking to 12 s must show 880 Hz |
| Oracle | `oracle_silence_then_tone.mp4` | 5 s silence then 440 Hz: the instruments go idle ("No recent signal"), then wake |
| Oracle | `oracle_square_100hz.mp4`, `oracle_click_train.mp4` | Scope shapes and triggering: a square wave, and a click every 100 ms |
| Oracle | `oracle_pink_noise.mp4` | A flat-sloped broadband signal for the spectrum's level scale |
| Oracle | `oracle_full_scale.mp4` | 0 dBFS sine: scales and clipping behaviour |
| Oracle | `oracle_44k1.mp4`, `oracle_96k.mp4`, `oracle_51_surround.mp4` | Other sample rates and a 5.1 mix the hub must down-mix |
| Oracle | `oracle_two_audio_tracks.mkv` | Track A 440 Hz, track B 880 Hz: switching tracks in the player moves the peak |
| Oracle | `oracle_stereo_440_880.flac`, `.mp3`, `.opus` | Audio only: the tile has no picture but the instruments still work |
| Layout | `layout_4x3_320x240.mp4`, `layout_16x9_1280x720.mp4`, `layout_21x9_2560x1080.mp4` | Letterboxing in the tile and full screen (the 21:9 clip is also a load test) |
| Layout | `layout_portrait_720x1280.mp4`, `layout_square_480.mp4`, `layout_tiny_160x120.mp4`, `layout_rotate90.mp4` | Odd shapes and rotation by metadata |
| Sync | `sync_flash_beep.mp4` | A white flash and a 1 kHz beep each second: picture and sound must stay together |
| Sync | `vfr_variable_framerate.mp4` | A variable frame rate stays in time with its audio |
| Seek | `seek_moov_at_end_120s.mp4`, `seek_faststart_120s.mp4` | Two minutes long so seeking and HTTP range requests are real; index at the end and at the front |
| Stress | `stress_10min_240p.mp4` | Ten minutes at low bitrate: resume, long play and memory |

## Diagrams

Which audio reaches the instruments, and by which route:

```mermaid
flowchart TD
  subgraph Homeboard ["Homeboard process"]
    P["Podcast and alarm players<br/>ExoPlayer"] -->|ScopeAudioProcessor| H[("AudioSignalHub<br/>shared layer")]
    V["Video widget and player<br/>libvlc"] -->|"Route B: PCM callback<br/>(needs a JNI patch)"| H
    V -. "Route A: audio output" .-> AO[Android audio output]
  end
  AO -->|"AudioPlaybackCapture<br/>ScopeCaptureService, one-time consent"| H
  H --> S[Spectrum analyzer]
  H --> O[Oscilloscope]
  X["Other apps"] --> AO
```

What happens when someone presses OK on the tile:

```mermaid
sequenceDiagram
  participant Remote
  participant Tile as Video widget
  participant Engine as VideoEngine (libvlc)
  participant Focus as Audio focus / podcast
  participant Hub as AudioSignalHub
  participant Vis as Spectrum + Oscilloscope
  Remote->>Tile: OK
  Tile->>Focus: request focus (podcast pauses)
  Tile->>Engine: open the chosen video, start
  Engine-->>Tile: first picture
  Engine-->>Hub: sound (route A or B)
  Hub-->>Vis: frames of audio
  Remote->>Tile: ▲ (expand)
  Tile->>Engine: hand playback to VideoPlayerActivity
  Remote->>Tile: Back
  Engine-->>Tile: playback returns, same position
```

States of the tile:

```mermaid
stateDiagram-v2
  [*] --> Poster
  Poster --> Opening: OK
  Opening --> Playing: first picture
  Opening --> Failed: nothing playable
  Playing --> Paused: OK
  Paused --> Playing: OK
  Playing --> FullScreen: expand
  Paused --> FullScreen: expand
  FullScreen --> Playing: Back (was playing)
  FullScreen --> Paused: Back (was paused)
  Playing --> Poster: ended
  Failed --> Poster: Back
```

## Cooper design review

Applied the [shared Alan Cooper design filter](/home/will/docs/howtos/alan-cooper-design-filter.md).

**Profile and goal.** Observed: Will runs Homeboard as a dashboard of instruments and wants to *see and hear* a video while
the Spectrum analyzer and Oscilloscope show its sound; the request is framed as "one of the many tests". Assumption: the
household also simply wants to watch a clip on the dashboard. The goal is a tile that plays on demand and instruments that
agree with what is heard.

**Scenario.** Open Home, the Video tile shows its poster and where it left off. Press OK: picture and sound start in the tile,
the podcast stops, and within a second the analyzer shows peaks and the scope shows waves. Press ▲ to go full screen,
Back to return; nothing restarts. Recognisable finish: the instruments move with the sound and stop when it stops.

**Interruption and error.** The sound cannot reach the instruments (consent declined, route unavailable): the instruments
say so in words rather than sitting empty, and the video still plays. A podcast resuming, an alarm, or Back from full screen
must not leave the tile and the audio out of step. A file that will not play shows the plain "Nothing playable" message in
the tile with Back.

| Severity | Likely behaviour without design → cost | Proposed behaviour and reason |
| --- | --- | --- |
| Blocks goal | Instruments sit idle while the video plays, which reads as broken | Name the reason on the instruments; route A asks for consent once, with a plain explanation |
| Substantial risk | A dashboard that starts speaking on its own | Never autoplay: OK starts playback |
| Substantial risk | Two sources fight (podcast and video, or two videos) | One video at a time; audio focus pauses the podcast; no automatic resume |
| Substantial friction | Expanding restarts the video | Hand the live playback over at the same position and back |
| Substantial friction | Captured sound shown with equaliser controls that do nothing | Show no EQ for captured audio, as the spectrum plan requires |
| Polish | Odd aspect ratios fill the tile badly | Letterbox inside the tile; the layout fixtures check it |

**Disposition: conditional.** Whether any route actually delivers libvlc's sound to the hub is unproven until the spike.

## Mockups

Interactive, self-contained, 1440×810, a three-widget dashboard. States: idle, playing with sound, needing capture
permission, and full screen. [Open the interactive mockup](2026-12-10-video-widget-with-visualizers/index.html).

[![Idle dashboard](2026-12-10-video-widget-with-visualizers/idle.png)](2026-12-10-video-widget-with-visualizers/index.html)

Poster, position and a play mark; the instruments invite sound. Nothing plays by itself.

[![Playing with sound](2026-12-10-video-widget-with-visualizers/playing.png)](2026-12-10-video-widget-with-visualizers/index.html)

The stereo oracle: the left channel peaks at 440 Hz and the right at 880 Hz in the analyzer, and the scope shows the two
waves at a 2 to 1 ratio. The podcast has been paused by the video's audio focus.

[![Needs capture permission](2026-12-10-video-widget-with-visualizers/capture.png)](2026-12-10-video-widget-with-visualizers/index.html)

Route A only: the instruments explain why they are empty and offer the one-time permission.

[![Full screen](2026-12-10-video-widget-with-visualizers/full.png)](2026-12-10-video-widget-with-visualizers/index.html)

The expanded view is the player; Back returns to the dashboard with the video still playing.

## Out of scope

Equalising or processing video sound (only possible on route B and a separate decision), several videos playing at once,
a video widget on the touch layouts before the TV one is accepted, picture-in-picture over other apps, and network or
YouTube sources, which follow the [video player](2026-12-10-video-player.md) items in `TODO.md`.

## Verification

1. **Audio-tap spike on Cast1.** With `oracle_stereo_440_880.mp4` playing through libvlc, measure each route: does
   `AudioPlaybackCapture` (route A) hear the app's own output and what peaks does it report; does a `Visualizer` (route C)
   attach and what does it return; and is the native callback (route B) reachable (already shown for the exports; the
   remaining question is a working binding). Record what each yields and choose; nothing below is built before this.
   A debug-only probe activity logs `HB_SPIKE route=… peak=… Hz` lines for routes A and C.

   **Control result, 2026‑12‑11 (Lenovo tablet, real speakers, build 0.1.268):** route A works. The system capture heard libvlc's stereo oracle correctly (left 440 Hz, right 880 Hz, about 0.125 each, other tone about 0.0001, 17 steady readings; job J‑462de86600de). Cast1's silence was therefore an artefact of Cast1 having no audio output. `Visualizer(0)` (route C) failed with error −3 on the tablet too. **Consequence:** route A is a working first step for video sound on a device with real audio, with its one-time-per-session consent; route B is still the better design (no consent, Homeboard controls the output and can equalise it) but is no longer the only way, so its priority is a product choice, not a necessity.
   **Caveat added 2026‑12‑11 (Will: "cast1 has no speakers, no audio hardware"):** Cast1 has no audio output, so the results below show only what the routes did on that device; a capture that hears silence and a `Visualizer` that will not initialise may both be artefacts of having no sink. The control on a device with real speakers was not run. Route B is still sound (it needs no output), but the evidence that it is *necessary* is weaker than this paragraph reads.
   **Result (Cast1, build 0.1.249, 10 December 2026): route B.** Route C is unavailable: `Visualizer(0)` fails with "Cannot
   initialize Visualizer engine, error: ‑3" even with the microphone permission granted. Route A connects (the capture service
   starts and the hub receives stereo 48 kHz PCM, about 49,000 frames a second) but **every reading is silence**: level 0.0000
   and 0.0000 at both 440 and 880 Hz on both channels, while libvlc plays the stereo oracle. Why is not yet explained; a control
   with the framework `MediaPlayer` would tell whether capturing the app's own playback works at all, and it is a cheap
   follow-up, not a blocker. Route B's native functions are exported by the shipped library. The decision is **route B**: a
   JNI binding for libvlc's audio callbacks, upstream first, our own fork until it is released (steps: an NDK in the build image;
   the binding with a fake-PCM test; a Homeboard `AudioTrack` output fed by the callback; the hub feed; an upstream change request
   to VideoLAN's libvlcjni). Evidence: [the spike frames](../testing/2026-12-10-video-player.md#5-the-player-screen-on-cast1-builds-0146-to-0148).
2. **Generate and check the fixtures.** `dev/video-fixtures.sh` builds the oracle, layout, sync, seek and stress files.
   Each oracle file's tones are verified on the host by decoding the audio and finding its spectral peaks (440 and 880 Hz
   within 1 %), and `ffprobe` is recorded.
3. **Seed the library.** The installer puts all fixtures (63 current plus the new ones) into `MediaStore`. The widget's
   library lists every one with the right length and resolution; running it again adds nothing; removing it deletes exactly
   what it added.
4. **Unit tests** for the widget's states (poster, opening, playing, paused, full screen, failed), one video at a time,
   audio focus, hand-off position, and a fake engine feeding the hub.
5. **The dashboard test on Cast1.** Place the Video, Spectrum analyzer and Oscilloscope widgets. Press OK on the tile. Frames
   show the timecode advancing, the analyzer peaks at 440 Hz (left) and 880 Hz (right), and the scope's waves at a 2 to 1
   ratio. A debug log line from the hub reports the peak frequencies so the check is numeric, not only visual.
6. **Seeking.** On `oracle_steps.mp4`, seek to 12 s: the peak is at 880 Hz within one second.
7. **Silence.** On `oracle_silence_then_tone.mp4` the instruments show "No recent signal" for the first 5 s, then wake.
8. **Tracks.** On `oracle_two_audio_tracks.mkv`, switch audio track in the full-screen player: the peak moves 440 to 880 Hz.
9. **Hand-off.** Expand and return: the position is continuous within one second and the instruments never go blank.
10. **Coexistence.** Starting the video pauses the podcast and does not restart it afterwards; the hub's source stays correct.
11. **Load.** With three widgets and a 1080p H.264 clip inline, record dropped pictures, CPU and memory on Cast1.
12. **Layout.** Each layout fixture is letterboxed correctly in the tile and full screen (captured frames).

<!--
When the work lands, this section becomes the permanent record: keep each step as written, paste the raw output below
it, then PASS or FAIL.
-->
