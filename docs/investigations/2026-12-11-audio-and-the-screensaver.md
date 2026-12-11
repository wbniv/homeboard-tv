# Audio and the screensaver: ways they could fit together

11 December 2026 · Homeboard TV · research, nothing built · follows from question 6 of the [VLC parity extras plan](../plans/2026-12-11-video-vlc-parity-extras.md)

Will, 2026‑12‑11, on the audio-only screen: "would be nice to tie the audio stream to the screensaver, no?" And, asked to go further: "it needs research on how they COULD fit together". This page is that research. It reads the code as it is today, lists the ways sound and a screensaver can be joined, says what each needs and what could go wrong, and recommends an order. It builds nothing. What was checked in the repository is marked **verified**; everything else is marked **assumption** or **not measured**.

## Short answer

They fit together well, and most of the plumbing exists. The screensaver is a small, view-based "scene" contract, run in Homeboard's own process by two hosts. The audio layer is a process-wide singleton (`AudioSignalHub`) that the Spectrum analyzer and Oscilloscope widgets already read. A screensaver scene can read the same hub.

Three things decide how far it goes:

1. **Whose sound.** Homeboard's own players (podcast, timer sound) already feed the hub. The video player's engine, libvlc, does not, and neither does an audio-only file played in it. That needs the planned native binding ("route B"), which is not built. Other apps' sound needs a one-time screen-capture consent.
2. **A handoff bug waiting to happen.** When the screensaver starts, `MainActivity` pauses and switches the hub off. A scene must switch it back on, or it sees silence.
3. **The start rule ignores sound.** Home's idle timer starts the screensaver even while a podcast plays. So today the screensaver can cover a screen that is playing music, with nothing connecting the two.

The recommended first step needs no route B: a reactive scene that listens to Homeboard's own playback.

## How the pieces work today

### The screensaver (verified)

- **Scene contract.** `ScreensaverScene` has three calls, `start`, `stop` and `release`. A `ScreensaverRegistry.Entry` carries a `SceneFactory` that builds the scene inside an empty full-screen `FrameLayout` from the saved `HomeLayout`. The registry's comment says a better bundled screensaver later is "one more row placed first", with no change to the settings screens.
- **Two hosts, one process.** `ScreensaverActivity` runs Home idle, Preview and "Show now". `ScreensaverDream` is the Android screensaver service, used when Android runs Homeboard's screensaver everywhere. Both call `ScreensaverRegistry.entry(entry).scene.create(...)`. The manifest gives the dream service no `android:process`, so it shares the app process and the hub with everything else.
- **Built-in entries today:** Clock and Home background. Options are an enum (`BACKDROP`, `BACKDROP_DIM`, `SHOW_CLOCK`, `DIM`). Other Android screensaver apps are listed too, but Android runs them: they have no scene, and Homeboard cannot hand them anything. The [companion contract](../plans/2026-11-26-screensaver-companion-contract.md) says why: "Android gives apps no way to start another app's screensaver".
- **Starting.** `MainActivity.scheduleScreensaver()` asks `ScreensaverIdle.decide(..., homeBusy())`. `homeBusy()` covers overlays, editors, moving and resizing widgets and the phone panel. **It never looks at audio.** The shipped video player keeps the screen on, so the screensaver does not start over video; that is a rule of the player, not of the screensaver.
- **Ending.** Any key ends an idle or "now" screensaver; a ringing timer or alarm ends it too. `onPause` finishes the activity.

### The audio layer (verified)

- **`AudioSignalHub.INSTANCE`**: a bounded ring (16,384 frames per channel) that takes PCM16 or float, mono or stereo, 8 to 192 kHz. A busy reader drops visualisation data and never audio.
- **Two sources.** `HOMEBOARD` is a read-only processor (`ScopeAudioProcessor`) inside every player built by `HomeboardAudio.create`, which today means `PodcastService` and `KitchenTimerSound`. `SYSTEM` is `ScopeCaptureService`: Android's `AudioPlaybackCapture` through a screen-capture consent that is attended and never remembered.
- **Gates.** `offer(...)` drops samples unless the hub is `foreground`, has at least one subscriber (`viewers`), and the offering source is the selected one. A widget subscribes while it is shown and draws at about 30 Hz (15 Hz, or 2 Hz with reduced motion). `ScopeSpectrum` runs a Hann FFT at 1,024 to 4,096 points and reduces it to 32 bands, in double precision.
- **Where the gates are set (verified, and the trap):** `MainActivity.onResume` sets `foreground = true`. `MainActivity.onPause` sets `foreground = false`, clears the hub and calls `ScopeCaptureService.releaseIfUnused`, which stops the system capture 1.5 s later if there are no viewers or the hub is not in the foreground.

```mermaid
flowchart LR
    P["Podcast and timer sound<br/>(ExoPlayer, in process)"] -->|"HOMEBOARD tap<br/>works today"| H[("AudioSignalHub<br/>process-wide")]
    V["Video player and audio-only files<br/>(libvlc)"] -. "route B: native PCM callback<br/>decided, not built" .-> H
    O["Other apps' sound"] -->|"SYSTEM capture<br/>one-time consent"| H
    V -. "did not work on Cast1 (no audio output):<br/>Visualizer error -3, capture heard silence" .-x H
    H --> W["Spectrum and Oscilloscope widgets<br/>(on Home)"]
    H -. "NEW: reactive scene" .-> S["Screensaver scene<br/>ScreensaverActivity or ScreensaverDream"]
    H -. "NEW, optional" .-> A["Audio-only player screen<br/>(parity plan, item 3)"]
    classDef ok fill:#dff5e1,stroke:#2e7d32;
    classDef gap fill:#fff3cd,stroke:#b58900;
    classDef new fill:#e3f0ff,stroke:#1565c0;
    class P,H,W,O ok;
    class V gap;
    class S,A new;
```

### What libvlc can and cannot give (from the 10 December spike; read the caveat first)

**Caveat (Will, 2026‑12‑11: "cast1 has no speakers, no audio hardware"):** the spike ran on Cast1, which has no audio output. What was verified is only what those two routes did *on that device*: the log lines below. It does not show that they fail on a device with a real audio output. Without a sink, Android may route playback to a null output, which would explain a capture that connects and hears silence, and may also explain a `Visualizer` that cannot initialise. So "dead end" below means "did not work on Cast1", not "cannot work". **Control run on 2026‑12‑11 on the Lenovo tablet (Android 11, real speakers; Will heard the tones):** the system capture (route A) heard libvlc's output correctly: left channel 440 Hz at 0.125 with 880 Hz at 0.0001, right channel 880 Hz at 0.125 with 440 Hz at 0.0001, steady across 17 one-second readings (job J‑462de86600de, `artifacts/spike-tablet-A/logcat.txt`, build 0.1.268). So Cast1's silence was down to Cast1, which has no audio output, and system capture **does** work for libvlc on a device with real audio. `Visualizer(0)` still failed with error −3 on the tablet (the microphone permission was not refused), so that failure is not a no-speaker artefact; the likely reason is an Android restriction on the output-mix Visualizer, **not verified here**. Route B does not depend on this: it takes the sound from libvlc before any output, so it works on every device, and it gives Homeboard control of the output. What the caveat weakens is the evidence that route B is *necessary*, not that it is sound.

The [Video widget plan](../plans/2026-12-10-video-widget-with-visualizers.md) records the spike on Cast1 (build 0.1.249):

- `Visualizer(0)` fails with error −3, even with the microphone permission (on a device with no audio output; cause not established).
- The system capture connects and delivers 48 kHz stereo, but every reading is silence while libvlc plays. **Not explained**; a control with the framework `MediaPlayer` was suggested and not run.
- Decision: **route B**, a JNI binding for libvlc's audio callbacks (upstream first, our own fork until released), then a Homeboard `AudioTrack` output fed by the callback, then the hub feed. The native functions are exported by the shipped library. An NDK is installed on this PC's Android SDK; whether the build image has one is not checked.
- The parity plan found libvlc's own visualisers are compiled out (`--disable-goom --disable-projectm`).

Route B has a side benefit that matters here: once Homeboard owns the audio output of the video player, the same Homeboard sound processing (equaliser) that podcasts get could apply to it too. That is a separate decision.

## Three things "tie" could mean

| Reading | What it is | Needs PCM? |
|---|---|---|
| **Visuals follow the sound** | The screensaver draws bars, a scope or a glow that moves with the music | Yes |
| **Behaviour follows the sound** | The screensaver starts, waits or changes scene depending on whether sound is playing | Only a yes/no, which the hub already has (`Frame.live`) |
| **The screensaver says what is playing** | A "now playing" scene with art, title and artist | No: metadata only |

These combine. The recommendation below starts with the first because it is what "tie the audio stream" most plainly says and what the existing instruments already do.

## The ways to fit them together

| | Option | What it adds | Needs | Cost (estimate) | Main risk |
|---|---|---|---|---|---|
| **A** | **Reactive built-in scene(s)**: a Spectrum or Scope entry in `ScreensaverRegistry` that reads the hub | Music-visualiser screensaver chosen like any other | The foreground and viewer handoff (below); Homeboard-source sound works now | M, about 400 lines | CPU and redraw cost on Cast1; handoff |
| **B** | **"React to sound" option** on the Clock scene: a faint band or glow under the clock that moves with sound | Gentle, in the spirit of the existing glow; no new choice to make | A, and a new `Option` | S to M | Distracting on a clock |
| **C** | **Now-playing scene**: art, title, artist | Useful when sound is on and nothing is on screen | Track info from the player (own players: known; other apps: Android media sessions, which need notification access, **not checked**) | S to M | Another permission for other apps |
| **D** | **Audio-aware policy**: (i) do not start while sound plays; (ii) start the reactive scene if sound is live; (iii) one scene that fades between normal and reactive as `Frame.live` changes | Fixes today's odd case (screensaver over a playing podcast) | `homeBusy()` or the scene choice reads the hub | S for (i), M for (ii) and (iii) | Surprise: a screensaver that stops starting |
| **E** | **Host a scene inside the audio-only player screen** (the contract takes any container) | The player screen itself becomes the visualiser after idle; playback never leaves the player | Parity plan item 3; route B for libvlc sound | M | Two idle timers (player and Home) |
| **F** | **A feed for external screensaver apps** (bands, not PCM, over a bound service) | Other apps' screensavers react to sound | A new contract and a permission | L | Speculative; opens a data path out of the app; no known app wants it |
| **G** | **Move playback into a service** so a separate `ScreensaverActivity` can run over the player | Lets Home idle cover the player | A foreground service for libvlc | L | Large; E gets the same result without it |

### The handoff, step by step (verified, and what has to change)

Today's behaviour when the idle screensaver starts while a podcast plays:

```mermaid
sequenceDiagram
    participant Pod as PodcastService (ExoPlayer)
    participant Hub as AudioSignalHub
    participant Main as MainActivity
    participant SS as ScreensaverActivity + scene
    Pod->>Hub: PCM, offered continuously
    Main->>Main: idle timer fires (homeBusy ignores audio)
    Main->>SS: start
    Main->>Hub: onPause: foreground = false, clear()
    Main->>Main: releaseIfUnused in 1.5 s
    Note over Hub: offers are dropped: not foreground, and no viewers
    SS->>Hub: NEW: foreground = true, subscribe()
    Hub-->>SS: frames flow again
    SS->>Hub: NEW: unsubscribe() on stop
    SS->>Main: any key ends it, then onResume sets foreground = true
```

Two details to keep right, both verified in the code above:

- The new scene must raise `foreground` and subscribe **before** `releaseIfUnused` fires 1.5 s after the pause, or a running system capture is stopped and its consent is lost, because consent is never persisted. For Homeboard's own source there is no capture service, so only the two flags matter.
- When the scene stops it must give both back, and `MainActivity.onResume` already sets `foreground` for Home. Nothing else is shared.

**Assumption (not tested):** the hub behaves the same when read from `ScreensaverActivity` as from a widget on Home. The code says it should; one small probe on Cast1 would prove it, with sound from a podcast, and would also measure the cost of the next point.

## Constraints that apply to any option

- **Cast1 is weak.** The existing code shows it: `ClockScene` steps its glow 16 times over 8 s because animating it per frame "redrew the full-screen gradient ~480 times". A reactive scene should draw in a small area or with simple shapes, at 15 Hz, and reuse `ScopeSpectrum` rather than add another transform. The FFT and draw cost on Cast1 are **not measured**.
- **Motion and comfort.** `ScopeWidgetView` already has a reduced-motion mode that slows its drawing to 2 Hz. A screensaver in a living room should do the same and should never strobe. As a general rule (not from this repository), content should not flash more than three times in any second; slow bars and glows stay far inside that.
- **Any key ends it.** The activity consumes every key and ends on the first key-up; a reactive scene must not need input. The dream is non-interactive by design.
- **Alarms.** A ringing timer or alarm already ends a screensaver; nothing here changes that.
- **Formats.** The hub accepts mono and stereo only; a 5.1 file would show "format unavailable" until route B downmixes it.
- **Idle with sound.** A screen that stays lit all night for music is a power and panel-life question, which the parity plan answers for the player with drift and dim after 2 minutes. A reactive screensaver should dim the same way.
- **External screensaver apps** can never take part without F, because they run in their own process and Android controls them.

## Getting libvlc's sound to the hub (the one hard part)

This only matters for the video player and for audio-only files played in it. Podcasts and timer sound already work. Ways considered:

| Route | State | Verdict |
|---|---|---|
| **B. Native callback, Homeboard output** | Decided on 2026‑12‑10; not built; native symbols present | The route. Also lets Homeboard's equaliser apply to video sound |
| System capture of the app's own output | Connects; heard silence on Cast1, which has no audio output; cause unknown | **Works on a device with real audio** (tablet control, 2026‑12‑11); needs the screen-capture consent each time |
| `Visualizer` on the output mix | Fails with error −3 on Cast1 and on the tablet | Dead end on both devices tried |
| A second, analysis-only decode of the same file in parallel | Not tried | Possible for local files and wasteful: double CPU on Cast1, drifts from what is heard, useless for streams. **Assumption: not worth it** |
| libvlc's own spectrum or visualiser filters | Compiled out of this build | Dead end without a custom libvlc |

So: **audio-only and video screensavers can already use system capture (route A) on a device with real audio, at the cost of a consent prompt each time; route B removes the prompt and the dependence on capture, and gives Homeboard control of the output.** The screensaver itself uses Homeboard's own sound only, so it needs neither. Everything about podcasts and timers, and the whole screensaver side, can be built and proven now.

## Recommended order

**Status:** accepted on 2026‑12‑11 with the decisions above. Step 2 uses Homeboard's own sound only. Work is tracked in `TODO.md` ("Audio-reactive screensaver").

1. **Probe the handoff on Cast1 (small).** A debug-only scene that subscribes and logs frame counts while a podcast plays and the idle screensaver is up. It proves the foreground and viewer handoff and gives the first FFT and draw cost numbers. No visible change.
2. **Option A with Homeboard's own sound.** A reactive Spectrum entry, with reduced motion and the same dimming as the player. It needs no route B and gives the screensaver its first sound-aware scene. Then, when the probe's numbers allow, B as a gentle option on the Clock.
3. **Option D(i) or D(iii).** Decide what the screensaver does when sound is playing (see the question below). It is small once A exists.
4. **After route B:** video sound and audio-only files reach the hub, so A works for them with no screensaver change; add E so the audio-only screen can host the same scene itself after idle.
5. **Option C** (now playing) whenever the metadata is wanted; it does not depend on the rest.
6. **Do not build F or G** unless a real need appears.

## Will's answers, 2026‑12‑11

| # | Answer | Decision |
|---|---|---|
| 1 | Not asked separately; his answer to 2 implies it | Visuals first: build the reactive scene (option A), then D(iii) |
| 2 | "a" | The idle screensaver keeps starting while music plays, and shows the reactive scene (D(ii)) |
| 3 | "sure, i guess" | A calm default style, with the Spectrum analyzer and Oscilloscope as additional choices |
| 4 | "only homeboard-tv, yes" | The screensaver reacts only to Homeboard's own sound. No system capture and no consent prompt for the screensaver |
| 5 | "sure. why is this even a question to me? seriously!!" | Follow Android's animation setting, as the widgets do. This was a convention and should not have been asked; it is now decided, not a question |

The questions as asked follow, kept for the reasoning behind each.

## Questions for Will

1. **Which reading first?** Visuals that move with the music (A and B), the screensaver's behaviour (D), or now-playing information (C). **Recommendation: visuals first (A), with D(iii) next.**
2. **Should the idle screensaver start at all while music plays?** Today it does. (a) Keep, and show the reactive scene (D(ii)); (b) never start while sound plays (D(i)), like video; (c) leave as is. **Recommendation: (a).** It is what "tie the audio stream to the screensaver" asks for, and (b) throws away the screen-protection benefit.
3. **Style.** The Spectrum and Oscilloscope are instruments; a living-room screensaver may want something calmer (slow bars, a glow that breathes). **Recommendation:** a calm default, with the instruments as additional choices.
4. **Other apps' sound.** Reacting to Netflix or Spotify needs the screen-capture consent each time. **Recommendation:** only Homeboard's own sound by default, and offer the system source where the widgets already do.
5. **Reduced motion.** Follow Android's animation setting, as the widgets do? **Recommendation: yes.**

## What would settle the unknowns

| Unknown | Settled by |
|---|---|
| The hub works from `ScreensaverActivity` and the dream | The step 1 probe on Cast1, and on the dream through "Use everywhere" |
| FFT and draw cost on Cast1 | The same probe, at 15 and 30 Hz |
| Why system capture hears silence from libvlc, and whether it does on a device with real audio | The probe on a device with speakers (the Pixel, the tablet, or a Chromecast on a TV), plus a control with the framework `MediaPlayer` |
| Whether Android media sessions give now-playing data for other apps without extra access | A short experiment; not checked here |
| Whether a screensaver scene can share the Spectrum widget's drawing code | Reading `ScopeWidgetView` and `ScopeSpectrum` further; they are small (113 and 35 lines), and the widget view could be added to a scene's container as is |

## Evidence

Read for this report, all in `launcher/app/src/main/java/com/gathin/tvhome/`: `ScreensaverScene`, `ScreensaverActivity`, `ScreensaverDream`, `ScreensaverRegistry`, `ScreensaverIdle`, `MainActivity` (`scheduleScreensaver`, `homeBusy`, `onResume`, `onPause`), `AudioSignalHub`, `HomeboardAudio`, `ScopeAudioProcessor`, `ScopeCaptureService`, `ScopeCaptureConsent`, `ScopeWidgetView`, `ScopeSpectrum`, `ClockScene`, and `AndroidManifest.xml` (the dream and podcast services). Plans: the [Video widget](../plans/2026-12-10-video-widget-with-visualizers.md) (spike results), the [Spectrum analyzer](../plans/2026-12-08-spectrum-analyzer.md), the [companion contract](../plans/2026-11-26-screensaver-companion-contract.md) and the [VLC parity extras](../plans/2026-12-11-video-vlc-parity-extras.md).
