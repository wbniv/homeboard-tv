# Audio-reactive screensaver

11 December 2026 · Homeboard TV · **plan for review, nothing built** · TODO: "Audio-reactive screensaver" (T4) · follows [Audio and the screensaver](../investigations/2026-12-11-audio-and-the-screensaver.md)

Will, 2026‑12‑11: "tie the audio stream to the screensaver", and later the same day: "i'd like to add an optional callback (or whatever architecture) that passes a 'frame' of audio to the screensaver so that it can be even more reactive". The investigation set the direction and Will answered its questions. This plan turns those answers into a design that can be built in four phases, the first of which is a Cast1 probe with no visible change.

What was read in the code is marked **checked** with a file and line. Numbers that have not been measured are marked **not measured**; guesses are marked **assumption**.

## Short version

- **No new rows in the Screensaver list.** The two built-in screensavers, Clock and Home background, get one new option, **When sound plays: Calm · Spectrum · Oscilloscope · Off**, with Calm the default. When Homeboard plays a podcast, the chosen screensaver gains a sound layer: slow bars and a breathing glow (Calm), the Spectrum analyzer's bars, or the Oscilloscope's traces. When nothing plays, it is exactly today's screensaver.
- **The idle rule does not change.** Home's idle timer already starts the screensaver while a podcast plays (`homeBusy()` never looks at audio, **checked** `MainActivity.java:2717`). The new layer is what makes that sensible.
- **One class talks to the audio hub.** `SceneAudio` wraps any scene that implements a new optional interface, `AudioFrameListener`. It takes the hub's foreground, subscribes, reads a frame on each tick, computes levels (and the spectrum only when asked), and delivers one reused `AudioFrame` to the scene on the main thread. Scenes only draw. Every existing scene is unchanged.
- **The hand-off is made order-proof.** The hub's `foreground` flag becomes a set of holders (Home while resumed, a scene while started), so the screensaver ending can never switch Home's widgets off, whichever of the two callbacks Android runs first.
- **Sound starts and stops with a fade.** The layer fades in over 1.2 s when Homeboard's sound is live and fades out over 0.9 s once it has been gone for 2 s, using the hub's own `Frame.live` and its 500 ms staleness.
- **Preview shows a labelled demo** when nothing is playing, because Preview is where a person decides; Home idle and Show now never fake sound.
- **Homeboard's own sound only.** No system capture, no consent prompt. External screensaver apps cannot share the in-process hub; a possible later contract that would send levels and bands (never PCM) is sketched so nothing here rules it out, and it is not in the build order.

## Decisions

Conventions decided here, so Will is not asked:

| Decision | Because |
|---|---|
| **Decided:** the reactive styles are an option of the built-in entries, not new list rows | Will's D(ii) answer says the idle screensaver "shows the reactive scene" while music plays. A separate row would react only for someone who had picked that row, so the default Clock would never react. See [Where it appears](#where-it-appears-the-screensaver-list-and-options). |
| **Decided:** one shared `soundStyle` setting, shown on both built-ins' Options screens | The existing per-entry values (`clockDimPercent`, `backgroundDimPercent`) are split because they depend on each entry's backdrop. How the screensaver reacts to sound is about the sound, not about either backdrop. |
| **Decided:** values Calm (default), Spectrum, Oscilloscope, Off | Will chose Calm as the default and the two instruments as extras. Off is the conventional way out for anyone who wants today's screensaver exactly, and costs nothing: it is the absence of the layer. |
| **Decided:** reduced motion follows the same rule as the widgets, `layout.reducedMotion || config reduced_motion || !ValueAnimator.areAnimatorsEnabled()` | Will: follow Android's animation setting "as the widgets do". **Checked:** that composite is what `MainActivity.reducedMotion()` gives every Scope widget (`MainActivity.java:1003`, `:1171`). It moves into one static helper both read. |
| **Decided:** presence follows `Frame.live`, not loudness | `live` is the hub's existing definition of "sound is flowing" (PCM written within 500 ms, **checked** `AudioSignalHub.java:82`). A pause, a stop or the end of a queue make it false; a quiet passage does not, and should not blank the layer. |
| **Decided:** draw at 15 Hz, spectrum at most every 150 ms, 2 Hz when quiet or reduced | These are the Scope widget's own rates (**checked** `ScopeWidgetView.java:22` 66 ms tick, `:44` 150 ms spectrum, 500 ms reduced). No new rate is invented. |
| **Decided:** the screensaver reads the hub only while its source is `HOMEBOARD` | Will: Homeboard's own sound only. Holding the hub while the source is `SYSTEM` would keep a running system capture alive past Home's pause (**checked** `ScopeCaptureService.java:22` releases only when there are no viewers or no foreground). |
| **Decided:** Preview plays a labelled demo signal when nothing is live; Home idle and Show now never do | Preview exists to show what a choice looks like. A screensaver that moved with no sound playing would be lying about the room. |
| **Decided:** text is EN and TH; TH drafts need a Thai reader | Project rule: English and Thai resources stay in parity (`task i18n:check`). |

## What the code says today

Read for this plan, all in `launcher/app/src/main/java/com/gathin/tvhome/` unless named:

- **Scene contract:** `ScreensaverScene` is `start`, `stop`, `release` (`ScreensaverScene.java:8-12`). `start` and `stop` follow visibility and may repeat.
- **Registry:** two built-ins, Clock (`BACKDROP`, `BACKDROP_DIM`) and Home background (`SHOW_CLOCK`, `DIM`) (`ScreensaverRegistry.java:72-77`). Options are the `Option` enum (`:30`). The first row is the default slot (`:82`). The saved choice defaults to `clock` (`ScreensaverSettings.java:22`).
- **Options screen:** `drawScreensaverOptions` builds look rows from `entry.options`, then Time format and Screen care, then a fixed "Sound: Always off in a screensaver" statement, then Preview (`MainActivity.java:3541-3612`).
- **Hosts:** `ScreensaverActivity` calls `scene.start()` in `onResume` and `scene.stop()` in `onPause`, before `super.onPause()` and `finish()` (`ScreensaverActivity.java:102-117`). Its theme is opaque, `Theme.Black.NoTitleBar.Fullscreen` (`AndroidManifest.xml:271`). `ScreensaverDream` starts the scene in `onDreamingStarted` and stops it in `onDreamingStopped` (`ScreensaverDream.java:47-59`). Both build the scene with `ScreensaverRegistry.entry(entry).scene.create(...)`.
- **Clock scene cost note:** the glow steps 16 times over 8 s because "Animated per frame it redrew the full-screen gradient ~480 times" (`ClockScene.java:27`). The clock moves every 60 s (`:26`) with a 900 ms fade out and a 1200 ms fade in (`:109-111`).
- **Hub gates:** `offer` drops samples unless `foreground`, the offering source is the selected one, there is at least one viewer, and for `HOMEBOARD` a Homeboard player is playing (`AudioSignalHub.java:44`). `read` marks a frame live only when `foreground` and PCM arrived within 500 ms (`:82`). `unsubscribe` clears the ring when the last viewer leaves (`:33`).
- **Who sets `foreground`:** only `MainActivity`, true in `onResume` (`:421`) and false in `onPause`, which also clears the ring and calls `ScopeCaptureService.releaseIfUnused` (`:455`). Readers: the hub, `ScopeWidgetView.update` (`ScopeWidgetView.java:38`) and `releaseIfUnused`.
- **Source selection is global and in memory:** `select(SYSTEM)` happens when a capture starts (`ScopeCaptureService.java:40`); only the Homeboard button in `ScopeExpanded` (`ScopeExpanded.java:32`) selects `HOMEBOARD` again. A capture that stops leaves the source on `SYSTEM` until then. The field is not saved, so a new process starts on `HOMEBOARD`.
- **Producers:** `HomeboardAudio.create` is used by `PodcastService` and `KitchenTimerSound` only. The timer's sound is the ringing alarm, and `KitchenTimerSound` sends `ACTION_END` to end any Homeboard screensaver before it plays (`KitchenTimerSound.java`, the comment above `sendBroadcast`). **So in practice the screensaver reacts to podcasts**; it can never show the timer's sound.
- **Widget reduced motion, corrected:** the investigation said the widget "slows its drawing to 2 Hz". Precisely, its tick slows to 500 ms but it reads no new sound unless the person presses Refresh, which takes one still frame (`ScopeWidgetView.java:36`, `:42`).
- **Cast1 and Homeboard sound:** the NPR probe passed on Cast1 in 0.1.220 through the production player factory and hub ([Stereo oscilloscope plan](2026-12-08-stereo-oscilloscope.md), "Required NPR acceptance"). Cast1 has no speakers, but the Homeboard tap sits before the output, so the hub sees PCM there.

## Where it appears: the Screensaver list and Options

### Entry or option

The registry's comment says a better bundled screensaver later is "one more row placed first", and rows are *what* plays, while `Option` values are *how it looks* (the Options screen calls them look rows). The two candidates:

- **Rejected: three new rows** (Calm sound, Spectrum, Oscilloscope). Simple in the registry, and each row would be a plain scene. But it fails Will's D(ii) answer: a person on the default Clock would never see a reaction. Each row would also need its own answer to "what does it show with no sound", and a row placed first would become the default slot for everyone whose saved app is uninstalled.
- **Chosen: one new `Option.SOUND`** on both built-ins. The person keeps their screensaver; sound adds a layer to it and silence removes it, which is D(iii) by construction. The list stays at two built-ins plus Android's apps.

Android screensaver apps have no Homeboard scene (`scene == null`), so they never react. Their rows are unchanged.

### List

No new rows. The Clock and Home background descriptions gain one sentence, and the right-hand illustration shows faint bars along its foot unless the style is Off, so the list says the screensaver reacts before anyone opens Options.

[![The Screensaver list: the Clock row selected, its description mentions the sound layer, and the illustration shows faint bars](2026-12-11-audio-reactive-screensaver/list.png)](2026-12-11-audio-reactive-screensaver/list.html)

### Options

A new row, **When sound plays**, sits under the look rows of both built-ins and above Time format. Each choice saves at once with Undo, like every other row. The Sound statement is reworded, because "Sound: Always off" beside "When sound plays" reads as a contradiction.

[![Options for Clock and for Home background, each with the new When sound plays row](2026-12-11-audio-reactive-screensaver/options.png)](2026-12-11-audio-reactive-screensaver/options.html)

Settings: `ScreensaverSettings.soundStyle`, one of `calm`, `spectrum`, `scope`, `off`; missing or unknown reads as `calm`; saved in the same JSON as the other screensaver values. No migration code: this is pre-v1, and a missing key already means the default.

## Scene architecture

### From sound to scene

```mermaid
flowchart LR
    P["PodcastService<br/>(ExoPlayer from HomeboardAudio)"] -->|"HOMEBOARD tap<br/>before the output"| H[("AudioSignalHub<br/>ring and gates")]
    A["KitchenTimerSound<br/>(alarm)"] -. "ACTION_END ends the<br/>screensaver first" .-> X["Screensaver ends"]
    V["Video and audio-only files<br/>(libvlc)"] -. "route B<br/>not built" .-> H
    O["Other apps' sound"] -. "SYSTEM capture<br/>not used here" .-> H
    H -->|"read() each tick<br/>tryLock"| S["SceneAudio<br/>holds foreground, subscribes,<br/>levels, bands on request, presence"]
    D["DemoSignal<br/>Preview only"] -.->|"when nothing is live"| S
    S -->|"onAudioFrame(AudioFrame)<br/>main thread, 15 Hz"| R["ReactiveScene<br/>(AudioFrameListener)"]
    R --> L["Calm, Spectrum or<br/>Oscilloscope layer"]
    R --> B["ClockScene or BackgroundScene<br/>unchanged"]
    S -. "SoundSummary only, no PCM<br/>sketch, not built" .-> E["External screensaver apps"]
    classDef ok fill:#dff5e1,stroke:#2e7d32;
    classDef new fill:#e3f0ff,stroke:#1565c0;
    classDef gap fill:#fff3cd,stroke:#b58900;
    class P,H,B ok;
    class S,R,L,D new;
    class V,O,E gap;
```

### Composition

Both hosts call one function instead of the registry factory directly. It builds the entry's scene as today, adds the sound layer when the entry offers it and the style is not Off, and wraps anything that wants audio in `SceneAudio`.

```mermaid
flowchart TD
    A["Host<br/>ScreensaverActivity or ScreensaverDream"] --> B["ScreensaverScenes.create(entry, mode)"]
    B --> C["entry.scene.create()<br/>ClockScene or BackgroundScene, unchanged"]
    C --> D{"entry offers SOUND<br/>and soundStyle is not off?"}
    D -- no --> F{"scene implements<br/>AudioFrameListener?"}
    D -- yes --> E["ReactiveScene(base, layer)<br/>implements AudioFrameListener"]
    E --> F
    F -- no --> H["returned as is<br/>(every scene today)"]
    F -- yes --> I["SceneAudio(scene, hub, ticker, mode)<br/>the only hub client"]
```

| Class | Role | Android |
|---|---|---|
| `ScreensaverScenes` | The one `create` both hosts call | Thin |
| `AudioFrameListener` | Optional interface: `needs()`, `onAudioFrame(frame)`, `onAudioStopped()` | No |
| `AudioFrame`, `SoundSummary` | The reused frame and its PCM-free part | No |
| `SceneAudio` | Hub hand-off, ticks, levels, spectrum, presence, demo, guard | Ticker only |
| `SoundPresence` | The fade state machine | No |
| `ReactiveScene` | Base scene plus one layer; alpha from presence; dim and drift | Views |
| `CalmLayer`, `SpectrumLayer`, `ScopeLayer` | Draw a frame; no hub, no timers | Views |
| `DemoSignal` | Synthesises PCM for Preview | No |
| `ScreensaverMotion.reduced(context, layout)` | The reduced-motion rule, shared with `MainActivity` | Thin |

`ReactiveScene` puts its layer view directly above `R.id.dreamAmbient` when the clock layout is present, so the bars sit over the glow and under the clock text, and on top of the backdrop when Home background runs without the clock. **Checked:** `dream_clock.xml` is a `FrameLayout` with `dreamAmbient` then `dreamContent`; `HomeBackdrop` adds itself at index 0 (`HomeBackdrop.java:21`).

### The audio frame callback

Will's addition. It is the seam every reactive scene uses, and it stays optional: a scene that does not implement it is never touched by the audio code.

```java
/** Optional: a ScreensaverScene that also wants Homeboard's sound. Called on the main thread only. */
interface AudioFrameListener {
    /** Read once, at start. */
    AudioNeeds needs();
    /** One frame per tick while sound matters. The frame is reused: copy what you keep, never retain it. */
    void onAudioFrame(AudioFrame frame);
    /** No more frames until the next start: stopped, or this listener failed. Hide anything sound-driven. */
    default void onAudioStopped() { }
}

final class AudioNeeds {        // what SceneAudio computes; everything else is skipped
    final boolean spectrum;     // ScopeSpectrum bands, logarithmic
    final boolean peaks;        // SpectrumPeaks hold and decay; implies spectrum
    final int windowMs;         // PCM window to read: 20 to 100, as AudioSignalHub.read clamps it
}
```

**What a frame contains.** `AudioFrame` is one object per `SceneAudio`, allocated at construction and refilled each tick.

| Field | Content | Cost |
|---|---|---|
| `summary.at` | `System.nanoTime()` of the read | Free |
| `summary.live`, `summary.demo` | The hub's `live`; true when Preview's demo filled the frame | Free |
| `summary.presence` | 0 to 1, from `SoundPresence` (the fade) | Free |
| `summary.channels`, `summary.rate` | From the hub frame | Free |
| `summary.peak[2]`, `summary.rms[2]` | Per channel, the hub's own `peak` and `rms` | One pass over the window |
| `summary.bands[2][32]`, `summary.bandsAt` | dBFS per band, and when they were computed; `null` unless `needs().spectrum` | One FFT per channel, at most every 150 ms |
| `summary.peakHold[2][32]` | From `SpectrumPeaks`; `null` unless `needs().peaks` | Small |
| `pcm` | The `AudioSignalHub.Frame` that `read` filled (`samples`, `count`, `sequence`) | Already paid by the read |

Decided: a reused snapshot, not a copy per tick, because a copy is 2 × 16,384 floats (128 KB) and at 15 Hz that is about 2 MB a second of garbage on Cast1. The cost is a rule: the frame is valid only during `onAudioFrame`. Scenes keep their own small arrays (smoothed bar heights), which they need anyway.

Decided: levels always, spectrum only on request, because levels are one pass over at most 4,800 frames while the FFT is the expensive step (`ScopeSpectrum` runs a double-precision transform of up to 4,096 points per channel, `ScopeSpectrum.java:11-33`). A scene that only breathes with the level never pays for an FFT.

**Cadence.** Decided: a fixed rate on vsync, from `Choreographer` frame callbacks, delivering on the first frame after each 66 ms (15 Hz); 500 ms when quiet or reduced. Delivery runs in the animation phase, so the scene's `invalidate()` draws in the same vsync. Compared:

| Cadence | Verdict |
|---|---|
| Every display frame (60 Hz) | Rejected: four times the read, levels and draw on Cast1 for no visible gain on slow bars |
| The scene's own timer, scene calls in | Rejected: that is the pull design below |
| `Handler.postDelayed`, as the widget does | Close second. Simpler, but lands anywhere between vsyncs, so a 66 ms tick waits up to a frame before it is drawn and the motion judders |
| **Choreographer at 15 Hz** | **Chosen:** vsync-aligned, the widget's rate, one callback to cancel on stop |

The cadence is independent of the decoder's buffer size: the hub's ring absorbs whatever buffers `offer` gets, and each tick reads the newest window. When the hub's `sequence` has not moved since the last tick, `SceneAudio` skips the levels and the FFT and redelivers the previous values, so the scene can keep interpolating.

**Thread.** Decided: the main thread, because the scene's views live there and the widget already does its FFT there. `AudioSignalHub.read` uses `tryLock`; when the audio thread holds the lock, the tick keeps its last frame. The audio thread's `offer` also uses `tryLock`, so a read in progress costs that buffer's visualisation and never the audio: the hub's rule is kept. If the Cast1 probe finds the per-tick work too slow (budget under [Performance](#performance-on-cast1)), the read and FFT move to one `HandlerThread` with two frames swapped under a short lock, and delivery stays on the main thread. That is a contained change inside `SceneAudio`.

**Push or pull.** Pull means each scene calls `hub.read` from its own draw loop. It is the smallest code for one scene, and it repeats the hand-off (holder, viewer, source check) in every scene, which is exactly the trap the investigation found; it computes the FFT once per scene; and it has no single place to guard a failing scene or to test timing. Decided: push from `SceneAudio`, because the hand-off, the cadence and the guard each live in one tested place. Delivering from the audio thread inside `offer` was also considered and rejected: it would put scene code on the audio path.

**Silence and staleness.** While presence is above 0, frames keep coming at 15 Hz with `live` false, so the layer can fall to rest and fade out. Once presence reaches 0, `SceneAudio` stops calling the scene and only polls the hub at 2 Hz. Nothing is drawn while quiet, so the screen is exactly the base scene.

**Lifecycle.**

- `start()`: start the base scene; if `hub.source()` is `HOMEBOARD`, `hub.hold(this)` and `hub.subscribe()`; start the ticker. With `SYSTEM` selected it takes nothing and stays quiet (Preview shows the demo).
- `stop()`: cancel the ticker, `unsubscribe()` and `release(this)` if held, call `onAudioStopped()`, then stop the base scene. Repeats are harmless, as the contract allows.
- `release()`: `stop()` if started, then release the base scene. Nothing is retained.

**Failure.** `onAudioFrame` runs inside a `try`. On the first `RuntimeException`, `SceneAudio` logs once under `HomeboardScreensaver`, calls `onAudioStopped()` (guarded too), lets go of the hub and delivers nothing more until the next start. The base scene keeps running, so the clock stays. A slow listener, over 33 ms for three ticks in a row (half the 66 ms tick, three to ignore one garbage-collection pause; **new numbers, chosen for those reasons**), halves the cadence, down to 2 Hz, and logs it once. Nothing a scene does can block audio, because scenes never touch the hub.

```mermaid
sequenceDiagram
    participant Ch as Choreographer (main thread)
    participant SA as SceneAudio
    participant Hub as AudioSignalHub
    participant Sp as ScopeSpectrum
    participant Sc as Scene (AudioFrameListener)
    Ch->>SA: doFrame(vsync)
    alt tick not due
        SA->>Ch: postFrameCallback again
    else 66 ms passed, or 500 ms when quiet
        SA->>Hub: read(pcm, needs.windowMs) with tryLock
        Hub-->>SA: false when busy, so the last frame is kept
        SA->>SA: peak and RMS when sequence moved
        opt needs spectrum, 150 ms passed, new PCM
            SA->>Sp: compute(pcm, logarithmic)
            SA->>SA: SpectrumPeaks.update when peaks are wanted
        end
        SA->>SA: presence from SoundPresence
        SA->>Sc: onAudioFrame(frame) inside try
        Sc->>Sc: copy what it keeps, invalidate its layer
        opt the scene throws
            SA->>Sc: onAudioStopped()
            SA->>Hub: unsubscribe() and release(SA)
        end
        SA->>Ch: postFrameCallback
    end
```

**What this allows (illustration, not committed).** Because a scene gets bands every 150 ms with a timestamp, it can detect onsets: spectral flux (the sum of positive band increases between two FFTs) against a running median, and on an onset give the breathing glow a short swell. Kept under two swells a second it stays far inside the three-flashes-a-second limit. It needs no change to `SceneAudio`; it is a scene-side idea for once Calm has been seen on Cast1.

### Reuse

- `ScopeSpectrum` and `SpectrumPeaks` are used as they are: logarithmic bands as the analyzer widget computes them, 1 s hold and 20 dB per second decay.
- `AudioSignalHub.envelope`, `peak` and `rms` give the Oscilloscope's min and max per column and the levels.
- **`ScopeWidgetView` is not added to the scene as is.** **Checked:** it brings widget chrome (a rounded surface background, the title, the dBFS grid, a status line, `ScopeWidgetView.java:25`, `:71`, `:85`, `:110`); in reduced motion it waits for a Refresh that a screensaver cannot receive (`:36`); it subscribes on its own, which would make a second hub client; and it draws one line per pixel column (`:99-103`), about 1,900 lines per channel per frame on a 1080p screen. The layers reuse its maths, not its view.

## The hand-off with MainActivity

The investigation found the trap: Home's `onPause` switches the hub off, so a scene that does not switch it back on sees silence. This section states the order Android runs things in, what each order does to the hub, and the change that makes order irrelevant.

What was checked: `MainActivity.onResume` and `onPause` (`MainActivity.java:420-455`); `ScreensaverActivity.onResume` and `onPause` (`ScreensaverActivity.java:102-117`); `ScreensaverDream.onDreamingStarted` and `onDreamingStopped` (`ScreensaverDream.java:47-59`); every reader and writer of `foreground` (a repository grep: the hub, `ScopeWidgetView.java:38`, `ScopeCaptureService.java:22`, and the two `MainActivity` writes); every way the activity starts (idle, Show now from the top row and from `ACTION_PLAY_SCREENSAVER`, Preview, all from `MainActivity`, `:2731`, `:577`, `:1351`, `:2960`, `:3732`). The order of activity callbacks is Android's documented one, not something this repository can show; the phase 0 probe logs it.

| Moment | Order | A plain boolean, as the investigation sketched | Holders |
|---|---|---|---|
| Idle, Show now or Preview starts | Home `onPause`, then screensaver `onCreate`, `onStart`, `onResume`, then Home `onStop` | Home sets false, scene sets true: works | Home releases, scene holds: works |
| A key ends the activity | Screensaver `onPause` (scene stops here), then Home `onRestart`, `onStart`, `onResume`, then screensaver `onStop`, `onDestroy` | Scene sets false, Home sets true: works, **but only because** `scene.stop()` is in `onPause` | Works in any order |
| The dream ends over Home | `onDreamingStopped` and Home's `onResume`: **order not documented** | If the scene's false lands after Home's true, Home's Scope widgets stay blank until Home next resumes | Works in any order |
| The dream runs over another app | Home is already paused, nothing else holds | Scene sets true and must restore false after | Scene holds and releases |

Decided: replace the writable `volatile boolean foreground` with holders.

```java
void hold(Object owner);      // Home while resumed, a scene while started
void release(Object owner);
boolean foreground();         // true while anyone holds; a volatile cache keeps offer() lock-free
```

`MainActivity.onResume` calls `hold(this)` where it now sets `true`; `onPause` calls `release(this)` where it now sets `false`, and keeps its `clear()` and `releaseIfUnused`. `ScopeWidgetView` and `ScopeCaptureService` read `foreground()`. Rejected: "remember the old value and put it back on stop", because in the dream row above the restore of `false` can land after Home's `true`.

Two details that follow, both from the code:

- Home's `clear()` on pause can land just after the scene's first read (dream case). That empties the ring once; the next offer refills it within one buffer, and the 2 s hold below keeps the layer from blinking.
- When Home's widgets had selected the system source in this process, the scene takes nothing and stays quiet, and the capture is released 1.5 s after Home's pause as it is today. Fixing the source's stickiness (it stays `SYSTEM` after a capture stops) belongs to the widgets, not to this plan; it is listed under [Risks](#risks).

```mermaid
sequenceDiagram
    participant Pod as PodcastService (ExoPlayer)
    participant Hub as AudioSignalHub
    participant Main as MainActivity
    participant SS as ScreensaverActivity
    participant SA as SceneAudio
    Pod->>Hub: offer() PCM, accepted while held, viewed, HOMEBOARD, playing
    Main->>Main: idle timer fires, homeBusy() ignores audio
    Main->>SS: startActivity(MODE_IDLE)
    Main->>Hub: onPause: release(Main), clear()
    Note over Hub: no holder, so offers are dropped
    SS->>SA: onResume: scene.start()
    SA->>Hub: source() is HOMEBOARD, so hold(SA) and subscribe()
    Pod->>Hub: offer() accepted again
    loop every tick
        SA->>Hub: read(frame)
        SA->>SA: levels, bands when asked, presence
    end
    Note over SS: any key
    SS->>SA: onPause: scene.stop()
    SA->>Hub: unsubscribe() and release(SA)
    Main->>Hub: onResume: hold(Main)
    Note over Hub,Main: with holders the last two may come in either order
```

## Sound and silence: the fade

D(iii): one scene that fades between normal and reactive as sound starts and stops.

```mermaid
stateDiagram-v2
    [*] --> Quiet: start
    Quiet --> Rising: live
    Rising --> Playing: fade in done (1.2 s)
    Rising --> Holding: live goes false
    Playing --> Holding: live goes false
    Holding --> Playing: live again
    Holding --> Falling: 2 s without live
    Falling --> Rising: live
    Falling --> Quiet: fade out done (0.9 s)
    Quiet --> [*]: stop
```

Any state goes to stopped on `stop()`; the diagram shows one exit to keep it readable.

| What | Value | Where it comes from |
|---|---|---|
| Sound counts as live | PCM within the last 500 ms | The hub's staleness, `AudioSignalHub.java:82` |
| Notice that sound started | Next 2 Hz poll, so at most 500 ms | The widget's reduced tick |
| Fade in | 1200 ms | `ClockScene`'s fade in |
| Hold before fading out | 2 s after `live` goes false, so 2.5 s after the last PCM | **New, and why:** a podcast's track change clears the ring (`PodcastService.java:19`) and a short rebuffer stops PCM, and neither should blink the screen. **Not measured**: the probe logs the gaps on Cast1 and this is tuned from them |
| Fade out | 900 ms | `ClockScene`'s fade out |
| Bars falling to rest | 20 dB per second | `SpectrumPeaks`' decay |

What the screen shows in each state:

- **Quiet:** the base scene alone, exactly today's Clock or Home background. No layer view is drawn and `SceneAudio` only polls.
- **Rising and Falling:** the layer's alpha follows presence; bars keep moving.
- **Playing:** the layer at full strength (or dimmed, below).
- **Holding:** the layer stays; bars fall at 20 dB per second towards rest.

[![Five frames of the fade, from quiet through rising, playing, holding and falling, with presence and live drawn on a time line](2026-12-11-audio-reactive-screensaver/fade.png)](2026-12-11-audio-reactive-screensaver/fade.html)

## The three styles

Every style draws only inside a band across the lower part of the screen (about the bottom quarter), never re-renders the full-screen glow, and draws no fixed reference lines, so nothing stays on the same pixels.

**Calm (default).** Sixteen soft bars from the 32 logarithmic bands, pairs and channels merged by their louder value, with a 50 ms window (a 2,048-point FFT at 48 kHz). Each new spectrum is reached by linear interpolation over its 150 ms interval, so bars glide rather than jump, and they fall at 20 dB per second. Behind them a low radial glow breathes with the overall level, between `ClockScene`'s own outer and inner glow alphas (`0x14` and `0x40`), in 16 steps like the clock's glow, changing only when the step changes. Bars take the glow's current palette colour, so they shift colour with it every minute. With the Black backdrop there is no glow, only the bars: the person chose plain black.

[![Calm, a podcast playing: the drifting clock above sixteen soft bars and a low glow](2026-12-11-audio-reactive-screensaver/calm-playing.png)](2026-12-11-audio-reactive-screensaver/calm-playing.html) [![Calm, nothing playing: the clock alone on its glow, exactly today's Clock](2026-12-11-audio-reactive-screensaver/calm-quiet.png)](2026-12-11-audio-reactive-screensaver/calm-quiet.html)

**Spectrum.** The analyzer widget's 32 logarithmic bands from a 100 ms window (4,096 points), left and right as interleaved half-width bars in the widget's colours (`0xff70edcc` left, `0xffffca76` right) at 70% alpha, with `SpectrumPeaks` ticks. The widget's −90 to 0 dBFS mapping. No grid, labels or axis.

**Oscilloscope.** A 50 ms window (the widget's default, `ScopeSettings.java:7`) at gain ×1, 256 columns of min and max from `AudioSignalHub.envelope`, left and right overlaid in the same colours at 70% alpha, one teal trace for mono. Drawn with one `drawLines` call per channel from a preallocated array: Android's renderer turns lines into simple geometry, while a new `Path` each frame is rasterised on the CPU and uploaded (**assumption** from how the renderer is documented to work; the bench measures both).

[![Spectrum style: thirty-two interleaved left and right bars with peak ticks under the clock](2026-12-11-audio-reactive-screensaver/spectrum.png)](2026-12-11-audio-reactive-screensaver/spectrum.html) [![Oscilloscope style: left and right traces overlaid under the clock](2026-12-11-audio-reactive-screensaver/scope.png)](2026-12-11-audio-reactive-screensaver/scope.html)

| Style | Shapes per draw | Spectrum |
|---|---|---|
| Calm | 16 rounded rectangles, plus one glow view whose alpha changes | 2 × 2,048 points, every 150 ms |
| Spectrum | 64 rectangles, 64 short lines | 2 × 4,096 points, every 150 ms |
| Oscilloscope | 2 × 255 line segments | None |

## Preview and the demo signal

Preview (from the list or Options) and Show now open `ScreensaverActivity`. With a podcast playing, Preview shows the real sound. With nothing playing, a Preview of a style with nothing to react to would show only the clock, and the person could not tell what they are choosing.

Decided: in `MODE_PREVIEW` only, when the hub has had nothing live for 500 ms after start, `SceneAudio` fills its frames from `DemoSignal` and sets `summary.demo`. `ReactiveScene` then shows a chip, **Demo sound · nothing is playing in Homeboard**, at the top right for as long as the demo runs. Real sound arriving replaces the demo through the normal fade, and the chip goes. Home idle and Show now never use the demo.

`DemoSignal` writes 48 kHz stereo PCM into its own `AudioSignalHub.Frame`: three partials with a slow swell and a slight left and right difference, from oscillator recurrences rather than a `sin` per sample, seeded so tests and screenshots repeat. Because it is PCM, the Oscilloscope has a waveform and the FFT path is exercised exactly as with real sound.

Preview's existing hint, "OK uses this screensaver · Back cancels", sits at the bottom centre and fades out after 5 s (`ScreensaverActivity.java:89-96`), so for its first 5 s it lies over the band. It is added after the scene, so it stays above the layer, and it keeps its shadow; nothing moves.

[![Preview with no sound: the Calm style moving with a demo signal, labelled Demo sound, with the Preview hint at the bottom](2026-12-11-audio-reactive-screensaver/preview-demo.png)](2026-12-11-audio-reactive-screensaver/preview-demo.html)

## Screen care: dim and drift

The [VLC parity extras plan](2026-12-11-video-vlc-parity-extras.md) gives the audio-only player screen "drifts a few pixels every minute and dims after 2 minutes without a key". The screensaver does the same for the only thing in it that is lit and moving:

- **Drift:** on each minute, with the clock's move, the layer's band shifts to a new offset of up to 8 dp in each direction. That moves bar edges and peak lines off their pixels, and is small enough not to be noticed.
- **Dim:** 2 minutes after the screensaver starts the layer's full strength drops to 50%, over the 1200 ms fade. Any key ends the screensaver, so there is no "restore". The parity plan names no level; 50% is **decided and tunable** after the Cast1 look. The two constants live in one place so the audio-only screen uses the same ones when it is built.
- The dream host already asks Android for a dim screen (`setScreenBright(false)`, `ScreensaverDream.java:34`); that is unchanged.

## Reduced motion

With reduced motion (the composite rule in [Decisions](#decisions)):

- The layer shows a **still snapshot** of the current sound, taken when it appears and replaced once a minute with the clock's move. That is the widget's "still frame" behaviour without a Refresh key, which a screensaver cannot have.
- No interpolation, no breathing: the glow sits at a fixed level.
- Rising and Falling are cuts. `Motion.REDUCED_MS` (90 ms) is the longest reduced animation in the app (`Motion.java:10`); a cut is inside it.
- `SceneAudio` polls at 2 Hz throughout and calls the scene only when presence changes or the minute comes.
- The clock's own minute move is unchanged. Android's animator setting already shortens its fades when animations are off, because `ViewPropertyAnimator` follows it.

[![Reduced motion: the Calm bars as a still snapshot with no glow, refreshed once a minute](2026-12-11-audio-reactive-screensaver/reduced-motion.png)](2026-12-11-audio-reactive-screensaver/reduced-motion.html)

## Ending, alarms and both hosts

- **Any key ends it, unchanged.** `ScreensaverActivity` consumes every key and ends on the first key-up; the dream is non-interactive. The layer takes no input.
- **Alarms end it, unchanged.** `KitchenTimerSound` sends `ACTION_END`; both hosts finish. `stop()` and `release()` then let go of the hub as above.
- **Activity host:** idle, Show now and Preview. Preview is the only mode with the demo.
- **Dream host:** `ScreensaverDream` gets the same `ScreensaverScenes.create`, so the same layer and the same `SceneAudio`. The dream shares the app process (no `android:process` on the service), so it shares the hub. Holders make its end safe whatever Home does at the same moment.

## Performance on Cast1

Cast1 is the weakest device in the fleet. The design keeps the expensive work rare and the drawing small, and phase 0 measures before anything visible is built.

**Budget.** Per tick on the main thread, read, levels, spectrum (when due) and `onAudioFrame` together: **95th percentile at most 8 ms** at 15 Hz, half of a 60 Hz frame. Rendered frames: no more than 1 in 100 over 33 ms while the layer animates. Both are targets, **not measured**.

**What keeps it small.**

- 15 Hz, not 60; 2 Hz and no drawing while quiet.
- The FFT at most every 150 ms, only for styles that ask, and skipped when no new PCM arrived.
- Only the layer view is invalidated. The full-screen glow is never recoloured per frame, which is the cost `ClockScene` already learned (`ClockScene.java:27`). Each frame still composites the whole window; while the layer is up, the ambient view goes onto a hardware layer, so that composite reuses a texture instead of re-evaluating the gradient. Whether this helps on Cast1 is **not measured**; the bench compares both.
- No allocation per tick: one `AudioFrame`, one hub frame, `ScopeSpectrum`'s own buffers, preallocated line arrays.

**How it is measured (phase 0).**

1. In the production hosts, a debug flag adds an invisible listener that asks for the spectrum, so the real callback path runs. `SceneAudio` times the read, levels, FFT and delivery with `System.nanoTime()`, and every 10 s logs one line with the 50th and 95th percentile and the maximum of each, plus process CPU from `Process.getElapsedCpuTime()`.
2. A debug-only bench activity draws Clock alone, then each style at 15 Hz for 30 s, with the glow on and off a hardware layer, and Oscilloscope with `drawLines` and with `Path`, recording `FrameMetrics` (total, draw, sync and swap durations; GPU duration only where the API level has it; Cast1's API level is not checked here).
3. FFT sizes 2,048 and 4,096 are timed separately.

If the budget fails, in this order: move the read and FFT to a worker thread (above), drop to 10 Hz, use 1,024 points for Calm, drop the glow's breathing.

## External screensaver apps

Can the callback reach another app's screensaver? **No, not as it is.** `AudioFrameListener` is an in-process Java interface; another app's Dream runs in its own process, started by Android, and cannot see `AudioSignalHub` (the investigation's option F; the [companion contract](2026-11-26-screensaver-companion-contract.md) already notes Android gives apps no way to start another app's screensaver).

If it were ever wanted, the ways to carry sound across processes:

| Route | Fit | Cost | Privacy |
|---|---|---|---|
| **Bound service, one-way AIDL callback** | Push at up to 15 Hz; Homeboard sees who is bound and sends nothing when no one is | One small binder call per frame, about 300 bytes | Guarded by a permission; Homeboard can refuse or drop a client |
| ContentProvider | Pull: a query per frame, or change notifications that Android coalesces | Heavy per call; poor for a stream | Fine for one yes or no ("is sound playing"), poor for levels |
| Shared memory (`SharedMemory` over a binder) | Lowest latency ring | Needs a binder anyway, plus a sequence lock; the most code | Hard to take back: the client keeps its mapping |
| Broadcast | A system broadcast 15 times a second | Every send goes through the system server | Any receiver of the action unless guarded; rejected |

Recommendation: **leave it out of the build order and design nothing more now.** No external app has asked for it, and it opens a data path out of Homeboard. Spectral bands at 15 Hz may be enough to identify a song (**assumption**), so if it is ever built, it should be off by default, permission-guarded, and carry only levels and bands. Raw PCM never leaves the app.

What this plan does now so that door stays open: `SoundSummary` holds only primitives and fixed-size arrays (a version, flags, time, presence, channels, two peaks, two RMS values, 64 bands) and nothing from Homeboard's classes, so it could be written to a `Parcel` as it is. PCM stays in `AudioFrame.pcm`, outside the summary. A later contract would name a service action in the companion contract's namespace (for example `org.worldfoundry.screensaver.SOUND_LEVELS`), send `SoundSummary` through a one-way callback, and say who may bind. That is a sketch, not a commitment.

## Strings

New and changed, in `values/homeboard_screensaver.xml` and `values-th/homeboard_screensaver.xml`. **Every Thai line is a draft and needs a Thai reader before release.**

| Key | English | Thai (draft, needs a Thai reader) |
|---|---|---|
| `hb_ss_sound_style` | When sound plays | เมื่อมีเสียงเล่น |
| `hb_ss_sound_calm` | Calm | นุ่มนวล |
| `hb_ss_sound_spectrum` | Spectrum | สเปกตรัม |
| `hb_ss_sound_scope` | Oscilloscope | ออสซิลโลสโคป |
| (Off) | reuses `hb_off` | reuses `hb_off` |
| `hb_ss_sound_note` | Moves with podcasts playing in Homeboard; other apps' sound is not used. Dims after 2 min; a still picture with Reduced motion. | เคลื่อนไหวตามพอดแคสต์ที่เล่นใน Homeboard ไม่ใช้เสียงจากแอปอื่น หรี่ลงหลัง 2 นาที และเป็นภาพนิ่งเมื่อลดการเคลื่อนไหว |
| `hb_ss_sound_value` (changed) | Never plays sound of its own | ไม่เล่นเสียงของตัวเอง |
| `hb_ss_undo_sound` | Screensaver when sound plays: %1$s | โปรแกรมรักษาหน้าจอเมื่อมีเสียงเล่น: %1$s |
| `hb_ss_demo` | Demo sound · nothing is playing in Homeboard | เสียงสาธิต · ไม่มีเสียงเล่นใน Homeboard |
| `hb_ss_clock_detail` (adds a sentence) | … While a podcast plays in Homeboard, soft bars move with it. | … ขณะเล่นพอดแคสต์ใน Homeboard จะมีแท่งนุ่มๆ เคลื่อนไหวตามเสียง |
| `hb_ss_background_detail` (adds the same sentence) | … While a podcast plays in Homeboard, soft bars move with it. | … ขณะเล่นพอดแคสต์ใน Homeboard จะมีแท่งนุ่มๆ เคลื่อนไหวตามเสียง |

"Soft bars" describes Calm; when another style is chosen the description stays general enough, and the Options row shows the exact choice.

## Tests

**On the host** (JVM unit tests, Robolectric where views are involved; a fresh `AudioSignalHub` is already constructed in `AudioSignalTest`, so the "fake hub" is a real hub fed with `offer`):

1. **Holders, the regression for the trap:** Home holds, scene holds, Home's `onResume` runs before the scene releases; the hub stays foreground; after both release it is not; `offer` and `read` follow.
2. **Hand-off:** `SceneAudio.start` with `HOMEBOARD` holds and subscribes; with `SYSTEM` takes neither; `stop` gives both back; `start`, `stop`, `start`, `stop` and `release` twice leave holders and viewers at zero.
3. **Opt-in:** `ScreensaverScenes.create` returns the base scene untouched for Off, for an entry without `SOUND`, and for a scene that does not implement the listener.
4. **Cadence** with a fake ticker and clock: 15 Hz while presence is above 0; 2 Hz polls and no deliveries while quiet; reduced motion delivers only on presence changes and the minute.
5. **Spectrum only when asked:** `bands` is null without `needs().spectrum`; with it, at most one FFT per 150 ms, and none when `sequence` did not move (a run counter in `SceneAudio`).
6. **Guard:** a listener that throws gets `onAudioStopped` once and no more frames; the hub is released; the base scene still gets `stop` and `release`. A listener that takes over 33 ms three times in a row halves the cadence.
7. **Fade:** `SoundPresence` transitions and timings from the table, including Holding back to Playing, Falling back to Rising, and cuts under reduced motion; the 2‑minute dim.
8. **Demo:** Preview with nothing live for 500 ms gives `demo` frames; live sound replaces them; idle and Show now never give one; `DemoSignal` output is identical for the same seed.
9. **Settings and registry:** `soundStyle` defaults to `calm`, unknown reads as `calm`, round trip; both built-ins carry `Option.SOUND`; Android apps never do.
10. **Layers:** the pure geometry (band rectangles from dB, the 8 dp drift bounds, shape counts per style).
11. **Reduced-motion rule:** one helper, same result as `MainActivity` for each input.
12. **Strings:** `task i18n:check` passes with the new keys in both languages.

**On Cast1** (through the coordinator, never directly):

- **Hand-off probe (phase 0):** a podcast plays, the screensaver starts through Home, the invisible listener logs frames delivered and the first live frame's delay; after a key, Home's hub holder is back and the screensaver's is gone. Log lines, in order, are the evidence.
- **Dream host:** the same listener under `ScreensaverDream`, started by Android's own timer with Homeboard's screensaver in use everywhere (there is no "start now" component on this TV, [Stage 0 Q3](../testing/2026-11-20-screensavers-stage0.md)).
- **Cost bench:** the measurements above.
- **The look:** each style, quiet and playing, the fade, Preview's demo, reduced motion; captures compared with the mockups.

## Build order

Sizes are estimates in lines including tests.

| Phase | What | Visible | Size |
|---|---|---|---|
| **0. Probe** | Hub holders and their tests; `AudioFrameListener`, `AudioFrame`, `SoundSummary`; `SceneAudio` with ticker, levels, spectrum on request and the guard; `ScreensaverScenes.create` in both hosts; a `SceneAudioProbe.enabled` flag in the main source set, inert unless a debug activity sets it (the `SpikeProbe` precedent, `SpikeProbe.java`), that adds an invisible listener; a debug probe activity that plays NPR through `PodcastService.createAudioPlayer` (as `ScopeNprProbeActivity` does) and asks Home to play the screensaver with `ACTION_PLAY_SCREENSAVER`; a debug bench activity; a coordinator recipe; a testing record with the numbers | No | S to M, about 450 |
| **1. Calm** | `Option.SOUND`, `soundStyle`, the Options row, strings, the list sentence and illustration; `ReactiveScene` and `CalmLayer`; Preview's demo and chip; dim and drift; reduced motion. Presence switches with cuts and the hold; fades come in phase 3 | Yes | M, about 550 |
| **2. Spectrum and Oscilloscope** | `SpectrumLayer`, `ScopeLayer`, the two segments | Yes | S to M, about 250 |
| **3. The fade** | `SoundPresence` fades replace the cuts; the hold time tuned from phase 0's gap log | Yes | S, about 150 |

The probe needs Home's saved screensaver to be a built-in on Cast1. If it is an app, the probe reports "skipped: Home's choice is an app" rather than changing Will's settings.

## Not in this plan

- **System capture** (other apps' sound): Will, answer 4.
- **External screensaver apps:** sketched above, not built.
- **Video and audio-only sound:** libvlc's audio does not reach the hub until the Video widget's native audio binding, route B, lands: TODO "Video widget with Spectrum analyzer and Oscilloscope (and library seeding)" and its [plan](2026-12-10-video-widget-with-visualizers.md). When it does, the layer reacts to it with no screensaver change.
- **Now-playing information** (the investigation's option C), and a scene hosted inside the audio-only player screen (option E).
- The onset-driven glow above: an illustration, not committed.

## Risks

| Risk | What would show it | Response |
|---|---|---|
| FFT and draw cost on Cast1 over budget | Phase 0's cost log and bench | The fallback order under [Performance](#performance-on-cast1) |
| Garbage collection from a stray allocation per tick | The bench's frame metrics show periodic long frames | Allocation tests on `SceneAudio`'s tick path; fix at the source |
| The dream's callback order breaks Home's widgets | Already designed out by holders; the dream probe checks Home's holder after a dream | None needed if the probe passes |
| The source stays `SYSTEM` after a widget's capture stopped, so the screensaver stays quiet with a podcast playing | A podcast plays after a capture session and the screensaver shows only the clock | Out of this plan: the same staleness affects Home's widgets. A one-line widget fix (select `HOMEBOARD` when a capture stops) is worth its own TODO item |
| A 2 s hold blinks on Cast1's podcast track changes, or lingers too long after a pause | Phase 0's gap log | Tune the one constant |
| 50% dim too dark or too bright on a real TV | The Cast1 look | Tune the one constant |
| Thai drafts read badly | A Thai reader | Revise before release |
| A demo mistaken for real sound | Review of the Preview capture | The chip stays for the whole demo |

## Open questions for Will

1. **When Home's chosen screensaver is another app (for example WF Clocks) and a podcast plays, should Homeboard's reactive screensaver replace it?** Recommendation: **no**, keep the app you chose; reaction comes with Homeboard's own Clock and Home background. Replacing your choice whenever sound plays would be a surprise, and the app cannot react itself. If you say yes, the change is small: Home plays Clock with its layer instead of the app while sound is live.

## Cooper design review

Applied the [shared Alan Cooper design filter](/home/will/docs/howtos/alan-cooper-design-filter.md).

**Scope and baseline.** The Screensaver list and Options screen, the screensaver itself on Home idle, Show now, Preview and Android's dream; source at `070eb11`; Cast1 first.

**Primary profile and goal.** Observed: Will listens to podcasts through Homeboard on the TV and lets the screensaver start; he wants the screensaver to belong to the sound, calmly. Assumption: others in the household never open Options. The goal is a screensaver that looks right with and without sound, with no setup.

**Scenarios.**

- *Ordinary:* a podcast plays, Home idles, the Clock starts and soft bars rise under it within a second; the episode ends, the bars settle and fade, the Clock remains.
- *Variation:* Will wants the analyzer; Options, When sound plays, Spectrum, Preview (real sound if playing, otherwise the labelled demo), OK.
- *Interruption:* a timer rings; the screensaver ends and the timer screen opens, as today.
- *Failure:* the style fails to draw; the clock stays, the layer disappears, a log line names it.

**Findings.**

- A separate "Music" screensaver would make people choose before they see anything → the reaction is an option of the screensaver they already have, on by default.
- "Sound: Always off" beside "When sound plays" reads as a contradiction → reworded to "Never plays sound of its own".
- Preview with nothing playing would look identical for every style → a labelled demo.
- A lit, moving band all night → dims after 2 minutes and drifts each minute.

**Disposition.** Resolved in this design; the open question above is a real product choice. Acceptance below.

## Acceptance checks

1. Host tests 1 to 12 under [Tests](#tests) pass in the build container (`task check`).
2. On Cast1, phase 0: with NPR playing, the screensaver started through Home logs its first live frame within 1 s and frames at 15 Hz; after a key, the log shows the scene's release and Home's hold; Home's Scope widget shows sound again.
3. On Cast1, the dream: the same, under `ScreensaverDream`.
4. On Cast1, the bench: the per-tick 95th percentile and the long-frame rate are recorded for each style; each is inside the budget, or the fallback taken is recorded.
5. With no sound, Home idle shows today's Clock with no layer drawn (no frames from the layer view in the bench's metrics).
6. Preview with nothing playing shows the demo chip for the whole demo; with a podcast playing, no chip.
7. Reduced motion (Android's animator scale off): the layer is a still picture that changes once a minute; presence changes are cuts.
8. A ringing timer ends the screensaver in each style, as today.

## Evidence

Read for this plan, in `launcher/app/src/main/java/com/gathin/tvhome/`: `ScreensaverScene`, `ScreensaverRegistry`, `ScreensaverActivity`, `ScreensaverDream`, `ScreensaverSettings`, `ScreensaverValues`, `ScreensaverPicker`, `ClockScene`, `BackgroundScene`, `HomeBackdrop` (constructor), `AudioSignalHub`, `ScopeWidgetView`, `ScopeSpectrum`, `SpectrumPeaks`, `ScopeSettings`, `ScopeCaptureService`, `ScopeExpanded`, `HomeboardAudio`, `KitchenTimerSound`, `PodcastService` (listener), `Motion`, `SpikeProbe`, `MainActivity` (`onResume`, `onPause`, `reducedMotion`, `homeBusy`, `scheduleScreensaver`, `playScreensaver`, `handleIntent`, `previewScreensaver`, `drawScreensaverOptions`, the list's detail pane); `res/layout/dream_clock.xml`; `res/values/homeboard_screensaver.xml` and its Thai twin; `AndroidManifest.xml` (the activity theme and the dream service); `launcher/app/src/debug/.../ScopeNprProbeActivity.java`. Plans: [screensavers](2026-11-20-screensavers.md), [screensaver browsing](2026-11-26-screensaver-browsing.md), [companion contract](2026-11-26-screensaver-companion-contract.md), [spectrum analyzer](2026-12-08-spectrum-analyzer.md), [stereo oscilloscope](2026-12-08-stereo-oscilloscope.md), [VLC parity extras](2026-12-11-video-vlc-parity-extras.md). Mockups render with host Chrome: `CHROME=/usr/bin/google-chrome node docs/plans/2026-12-11-audio-reactive-screensaver/check.cjs`.
