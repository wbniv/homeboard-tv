# Audio visualizer: a small light show for the dashboard

8 December 2026 · **Researched design proposal; not implemented.**

Build a native **Audio visualizer** on the oscilloscope's shared audio layer. Start
with six curated scenes and a simple scene gallery; investigate projectM as an
optional MilkDrop engine, rather than recreating its preset language. Sound EQ
and visual scene presets remain independent. This is a companion to the precise
[oscilloscope](2026-12-08-stereo-oscilloscope.md) and
[spectrum/EQ](2026-12-08-spectrum-analyzer.md), with an expressive, ambient purpose.

[Interactive mockups: scenes, every widget size and expanded presentation](2026-12-08-audio-visualizer/index.html).
The preview uses generated input, has no microphone/network/audio source and does
not demonstrate Android GPU performance. These are original design sketches, not
screenshots or reproductions of the historical engines.

## What the history suggests

| Reference | What is established | What to borrow |
|---|---|---|
| Winamp MilkDrop | Ryan Geiss's engine combines audio response, persistent feedback and programmable presets; its authoring guide describes waveforms, shapes and per-frame/per-pixel behavior. | Continuous evolution, smooth scene transitions, favorites and a diverse scene vocabulary. Do not make people write equations to enjoy it. |
| 3DO CD player | The Panasonic manual documents the built-in CD player; historical owners describe its selectable visual modes. Exact appearance varies with the machine/software, so this research does not assign an unverified engine name or author. | The appealing experience of putting on music and letting the whole TV become the display, with a few controller actions. |
| Jeff Minter's Virtual Light Machine | The reconstructed 1995 VLM source identifies the **Atari Jaguar**, not the 3DO. It is a distinct historical reference. | Playful direct manipulation and feedback trails; inspiration without copying console firmware. |
| Atari Video Music | The museum collection identifies Atari's 1976 music-visualization device. Assuming this is the “Atari video processor” Will meant. | One cheap original mirrored-diamond scene only. No emulator or fidelity project. |
| Modern creative tools | TouchDesigner exposes audio spectrum/analysis data to visual networks and documents audio-reactive instanced geometry/particles. | Reusable audio features feeding multiple scene families instead of separate per-player integrations. |

Sources: [Geiss on MilkDrop](https://www.geisswerks.com/about_milkdrop.html),
[MilkDrop preset authoring](https://www.geisswerks.com/milkdrop/milkdrop_preset_authoring.html),
[Panasonic FZ-1 operating manual](https://3dodev.com/_media/documentation/manuals/panasonic_fz-1_-_operating_manual_eu.pdf),
[3DO owner report of CD visual modes](https://www.reddit.com/r/3DO/comments/feoicd/),
[VLM reconstructed source and provenance](https://github.com/mwenge/vlm),
[Atari Video Music museum entry](https://www.digitalgamemuseum.org/collection/items/show/1838),
[TouchDesigner spectrum reference](https://derivative.ca/UserGuide/Audio_Spectrum_CHOP),
[audio-reactive geometry workshop](https://derivative.ca/workshop/create-music-visuals-touchdesigner-going-further-%E2%80%93-live-session/64792).
Historical descriptions guide the design; they do not establish permission to
redistribute historical code, ROMs, textures or presets.

## Technique survey and selection

These are design choices, not promises that every technique ships in v1.

| Technique | Audio features → picture | Role / cost |
|---|---|---|
| Stereo vectorscope / Lissajous | L and R samples → XY trajectory | **Stereo orbit**, low cost; genuine mono stays labeled mono, no fabricated width |
| Oscilloscope ribbons | Time-domain samples and envelope → flowing ribbons | **Ribbon trails**, low/medium; preserves channel identity when appropriate |
| Spectrogram / waterfall | Short-time FFT magnitude history → time/frequency/color map | Useful inspection alternative; axes and actual resolution required |
| Radial spectrum | Log-band power → radial bars or concentric contours | **Kaleidoscope**, medium; an expressive mapping, not a calibrated frequency chart |
| Feedback warp | Previous texture → transformed/deformed next frame, plus current audio shapes | MilkDrop-like evolution; **Feedback bloom**; bounded texture memory and decay |
| Particles / flow fields | Bass envelope, onset strength, centroid → emission, speed, color | **Constellation**, medium; clamp particle count, no per-frame allocations |
| Spectral terrain / wave field | Recent FFT rows → displaced mesh or stacked contours | **Frequency landscape**, medium; low mesh density on Cast1 |
| Chroma / pitch-class color | Energy grouped across octaves → pitch-class palette | Later exploration; speech/noise must not receive a confident musical-key claim |
| Beat/onset pulses | Spectral change/envelope → localized pulses | Supporting feature, not a separate giant flash; uncertain tempo does not invent BPM |
| Reaction–diffusion / fluid-like shaders | Features modulate a bounded simulation | Later GPU experiment; visual appeal versus thermal/memory cost must be measured |
| Fractals / ray-marched volumes | Features affect a constrained camera or geometry | Later full-screen high-quality tier only; costly on a Chromecast HD |
| Retro geometric analyzer | L/R envelopes → mirrored diamonds and restrained color | Optional **Retro diamonds**, trivial-only cap below |

The feature analysis should distinguish onset strength from a trustworthy tempo.
Spectral flux is useful for attacks; chroma summarizes pitch classes across
octaves. Neither means every spoken podcast has a musical beat or key.
[librosa onset-strength definition](https://librosa.org/doc/latest/generated/librosa.onset.onset_strength.html),
[chroma features](https://librosa.org/doc/latest/generated/librosa.feature.chroma_stft.html).
These are algorithm references, not a proposal to embed Python/librosa on Android.

**Initial six scenes:** Stereo orbit, Ribbon trails, Kaleidoscope, Constellation,
Frequency landscape and Feedback bloom. Each needs a distinct mapping and visual
character, not the same bars in six colors. Start with Orbit/Ribbons/Constellation
to validate the shared renderer, then add feedback/terrain/kaleidoscope.

**Atari cap:** at most one original geometry/shader scene, one short implementation
spike, no extra library and no special audio integration. Reuse the scene palette,
stereo envelopes and controls. If it needs an emulator, archival assets or a
compatibility layer, omit it. This option cannot delay the six-scene release.

## Engine decision

| Route | Fit | Decision gate |
|---|---|---|
| Native Java host + small OpenGL ES scene renderer | Keeps the launcher and shared PCM model; curated code and predictable assets | **Preferred baseline.** Capability probe; Canvas/static fallback for unsupported scenes |
| projectM via a small JNI wrapper | Reusable cross-platform MilkDrop-compatible library; much broader preset variety | Optional feasibility spike: pinned release, GLES compatibility, both arm64 and armeabi-v7a, context loss, package size, licensing and representative presets |
| Butterchurn | MilkDrop implementation for WebGL; MIT-licensed engine code | Good browser comparison/prototype; not the default Android WebView audio architecture |
| Reimplement MilkDrop preset language ourselves | Very large scope with shader/equation compatibility obligations | Reject for initial delivery |

[projectM source and license](https://github.com/projectM-visualizer/projectm),
[Butterchurn source and license](https://github.com/jberg/butterchurn).
Engine licensing and each preset/texture's redistribution permission are separate
checks. A downloadable “thousands of presets” collection is not a reviewed
dependency. Keep imports disabled initially; no network preset marketplace,
untrusted executable shaders or external installs are needed to use the widget.
An optional library must be container-built and pinned, with its actual notices
and obligations reviewed before inclusion. No license assumptions from a screenshot.

## Everyday behavior and sizes

Add **Audio visualizer** → begin in **Ribbon trails · Calm** using the current
shared audio source. A silent source shows a quiet, decaying scene and its status;
no source shows a still composition with **Play Homeboard audio** or the relevant
capture recovery action. Do not silently start NPR or select a different source.

Tap/short OK opens the richer presentation. A compact card has no tiny sliders
or scene-navigation arrows. The expanded view adds the scene gallery, favorites,
palette, intensity, source/channel details and clear visual-pause state. Remote
focus is explicit; touch uses a swipeable gallery with selectable thumbnails.
Swipes inside the gallery stay there; dashboard swipes retain page navigation.
Back and a visible **Restore dashboard** retain page, widget focus and saved size.

| Size | Content |
|---|---|
| TV 1×1 / Touch Small | Scene and accessible source/state; short title when it fits |
| TV 2×1 | Wide scene crop; scene name and source |
| TV 2×2 / Touch Regular | Scene plus title, state and stereo/mono identification |
| TV 3×2 | Larger composition; restrained scene/source footer |
| TV 4×3 / Touch Wide | More composition/detail; never add miniature expert controls |
| Full screen | Immersive scene, temporarily visible control shelf, gallery and readable audio-feature/source detail |

Full screen is richer than a zoomed bitmap: additional scene variation controls,
source/format detail, feature meters and favorite management. A user can hide the
shelf explicitly; any remote OK/touch brings it back. Back always restores the
dashboard, even when controls are hidden. No screensaver takeover or auto-expansion.
Common widget icon/color/opacity applies to the chrome; scene opacity is explicit
and readable independently. Avoid multiplying alpha twice.

## Presets and controls

Visual presets are saved bundles of **scene + palette + intensity + motion + trail
length**. Starter moods: **Calm**, **Flow**, **Pulse**, **Immersive**, and the optional
**Retro**. “Immersive” does not remove motion/flash safeguards or change volume.
Allow favorite/save-as/rename/delete custom looks; factory entries are templates.
Default to a single chosen scene. Optional favorites-only shuffle has a visible
interval and a **Keep this scene** lock; transitions crossfade over several seconds.
Do not rotate abruptly every time a speaker pauses.

Scene browsing previews locally. **Use this look** commits that widget's choice;
Cancel restores its prior look, with normal Undo after commit. Source selection is
shared and disclosed separately. Sound presets remain in **Sound controls**;
choosing Calm never applies an EQ curve. **Pause visuals** does not pause audio.

Reduced motion uses a static composition and **Refresh frame**; no hidden camera
movement, flashes or breathing animation. Clamp sudden luminance changes and
avoid full-screen beat flashes. Test representative scenes rather than claiming
blanket photosensitivity safety. Respect focus contrast, 200% text, screen-reader
summaries and non-color distinctions. Describe scene, source and state; do not
announce every FFT frame or particle.

## Shared architecture

```mermaid
flowchart LR
  P[Native audio players] --> DSP[Shared Homeboard audio path]
  DSP --> O[Android output]
  DSP --> H[AudioSignalHub: bounded PCM]
  C[Consented system playback: observe only] --> H
  H --> F[Shared feature frames: waveform, bands, envelopes, onsets]
  F --> S[Oscilloscope and spectrum]
  F --> R[Visualizer scene renderer]
  V[Per-widget scene and appearance] --> R
  R --> D[Dashboard cards]
  R --> E[Richer full-screen view]
  Q[Quality budget and lifecycle] --> R
```

One acquisition path and feature worker serve all visual consumers. No scene
opens its own recorder, microphone or player. Reuse source generations and
timestamps; flush history/feedback on source change, consent revocation or
format change. Separate L/R power analysis avoids anti-phase cancellation.
Document each scene's mono behavior. Aesthetic stereo spreading is not source
channel data and must never appear in diagnostic meters.

The current oscilloscope exposes decoded Homeboard PCM and an optional system
capture path. Before/After EQ taps depend on the separately planned processor;
do not label current data “After EQ” before it exists. Keep analysis generation
and render clocks independent of service-owned playback. Drop old visual frames
under load; never block the audio callback or write PCM to disk.

Use a shared render scheduler, not an independent permanent thread/context per
widget. Start budgets as hypotheses: 15 fps small cards, 30 fps active large/full
screen; internal 720p for Cast1 full screen, capped at surface size; at most two
live cards, remaining visible cards update at low rate. Hidden/offscreen cards
stop. Bound texture count, particle count and FFT history; release surfaces and
recreate GL resources after context loss. Measure PSS, frame pacing and audio
underruns with two cards plus podcasts before raising any default.

On shader/context failure, keep the source and playback untouched. Show a static
scene with **This look is unavailable** and an available simple look. Do not
silently claim the failed look is rendering. Keep renderer errors out of the
player service and avoid retry loops. System capture consent is session-bound;
backgrounding may require explicit Enable again on return.

## Workflow and Cooper review

```mermaid
flowchart TD
  A[Add visualizer] --> B{Shared source has signal?}
  B -->|Yes| C[Chosen scene reacts to real audio]
  B -->|No| D[Quiet state and source action]
  C --> E[Tap or short OK: richer view]
  E --> G[Preview scene or mood]
  G -->|Use this look| H[Save for this widget; Undo available]
  G -->|Cancel| E
  H --> E
  E --> F[Pause visuals; audio continues]
  F -->|Resume| E
  E -->|Back or Restore| C
  D -->|Enable chosen source| B
```

Applied the [shared Alan Cooper filter](/home/will/docs/howtos/alan-cooper-design-filter.md).
Primary profile: someone listening while the TV is an ambient household dashboard;
Will's Winamp/3DO references and stereo preference are evidence, scene preferences
remain hypotheses. The goal is an enjoyable response to existing audio, with an
occasional full-screen light show. Remove per-player configuration and unnecessary
setup; preserve playback and dashboard position through every visual action.

Blockers addressed in this framework: unclear audio source → named shared source;
fake motion on silence → honest still/decay state; visual sliders changing sound →
separate Sound controls; endless technical settings → scene-first gallery with
advanced detail on demand; costly effects harming audio → independent budgets.
Review disposition: **conditional** on native performance, source/lifecycle and
motion/accessibility acceptance; attractive browser mockups are not that evidence.

## Delivery and acceptance

1. Keep the oscilloscope/NPR production-path baseline green. Extend shared analysis
   with reusable feature frames, exact units and deterministic fixtures.
2. Implement three distinct simple scenes and a native widget/gallery across every
   size. Validate TV remote, touch swipe ownership, Back/Restore, Save/Cancel/Undo
   and reduced motion before adding more scene families.
3. Add bounded feedback, kaleidoscope and terrain. Test scene transitions, silence,
   mono, independent stereo and anti-phase, source changes and projection revocation.
4. Independently spike projectM and the trivial-only retro scene. Report packaging,
   license and performance evidence. A failed optional spike does not hold v1.
5. Container tests/build; numbered deployment to the fleet; coordinator-owned
   acceptance on Cast1 and tablet, followed by phone layout/access checks.

Required hardware evidence: actual NPR and a stereo test track; pause/resume;
visual pause while audio position advances; two instances; expanded restore;
screen off/return; rotation/context loss; shader failure; long scene names; large
text; 30-minute Cast1 thermal/frame-pacing/underrun run. Record measured metrics
and exact scenes/quality settings. Test NPR as speech, not evidence of music beat
tracking. No automatic download, protected-content bypass or microphone fallback.

Pending: all native advanced-scene implementation and hardware acceptance.
The interactive preview is a design artifact only.

## Mockup verification — 8 December 2026

PASS in containerized Chromium and WebKit at desktop, tablet and phone sizes:
seven scene choices, eight widget sizes, no page overflow or JavaScript errors,
and restored focus after the expanded preview.
[Machine-readable results](2026-12-08-audio-visualizer/preview-verification.json).
These are design-preview checks, not Android performance or audio acceptance.
