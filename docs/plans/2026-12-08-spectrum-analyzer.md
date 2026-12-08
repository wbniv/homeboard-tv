# Stereo spectrum analyzer and shared audio processor

8 December 2026 · **Plan only; implementation and hardware acceptance pending.**

A dashboard widget for seeing frequency content, plus an optional real stereo
EQ/filter processor for Homeboard-managed playback. Will explicitly requested
movable controls that change the audio output and endorsed the shared Homeboard
audio ecosystem.
Stereo is the default, carrying forward Will’s explicit preference. It subscribes
to the shared audio layer in the [oscilloscope plan](2026-12-08-stereo-oscilloscope.md),
so podcasts and future audio widgets do not need individual visualization adapters.

[Open the interactive size mockups](2026-12-08-spectrum-analyzer/index.html).
These are generated design examples, with no audio capture or playback.

![Shared signal and analysis pipeline](2026-12-08-spectrum-analyzer/pipeline.svg)

## Experience and scope

Add **Spectrum analyzer** and follow the selected audio source. Show left and
right frequency distributions on the same logarithmic frequency and level axes.
Use stacked lanes by default: mint L and amber R, with persistent text labels.
Compact cards reduce band count rather than merge the channels. A mono source
gets one explicitly labeled lane. Stereo anti-phase signals must not cancel
because analysis is performed separately per channel.

One shared source selection applies to the oscilloscope and analyzer; disclose
that scope before changing it. Prefer verified stereo system playback capture.
Homeboard’s own PCM tap is an explicitly narrower source; output-mix Visualizer
is an optional low-resolution mono source. Reuse the capability, consent and
lifecycle work from the oscilloscope plan. The analyzer must not acquire a second
projection or silently replace an unavailable source with microphone input.

Click/short OK opens a richer full-screen presentation: denser spectrum, labeled
frequency/level axes, peak hold, frequency inspection cursor, source format,
resolution and per-channel selected-band values. **Freeze plot** stops the picture
while playback continues. Back and **Restore dashboard** restore the original
page, widget focus and saved size. A frozen display includes its age; resumed
analysis starts with fresh data. The analyzer observes audio; the separate **Sound controls** view changes it
through the shared processor described below. Neither is an acoustic sound-level meter.

## Shared audio processing: real controls, audible results

[Open the interactive processor mockup](2026-12-08-spectrum-analyzer/processor.html).
The mockup adjusts illustrative EQ settings only; it does not play or process audio.

The intended production path is:

```mermaid
flowchart LR
  P[Homeboard players / decoded stereo PCM] --> I[Input analysis tap]
  I --> H[Headroom trim]
  H --> E[Stereo EQ / filters]
  E --> G[Output trim and linked stereo peak protection]
  G --> O[Output analysis tap]
  O --> A[Android audio sink / device output]
  I --> V[Shared oscilloscope and spectrum views]
  O --> V
  C[Sound controls / presets / bypass] --> E
  C --> H
  C --> G
```

**Scope:** initially all playback through the Homeboard-managed PCM pipeline,
including the native podcast service. Future players use the same processing
contract. Every widget controls one shared processor; adding a second widget
must not apply EQ twice. Source capture and audio processing are separate
capabilities: captured system playback is observable but cannot generally be
rewritten in another app's playback path. Keep Sound controls disabled for that
source with **Processing applies to Homeboard audio**. Never capture/replay the
mix as a workaround, which would duplicate audio and introduce feedback/latency.

Android offers effects attached to audio sessions, but attaching insert effects
to the global output mix is deprecated and does not establish portable control of
all other apps. A future integration with a cooperative external player requires
its own capability checks. [Android AudioEffect](https://developer.android.com/reference/android/media/audiofx/AudioEffect).
For Homeboard, prefer a Java PCM AudioProcessor in the Media3 sink, checked
against pinned Media3 1.4.1. Media3 processing chains operate on PCM, not offload
or passthrough; negotiate a compatible decoded route when processing is enabled,
and display an unavailable state if that route cannot be supplied. Do not silently
claim enabled EQ on a bypassed encoded stream.
[Media3 audio sink builder](https://developer.android.com/reference/androidx/media3/exoplayer/audio/DefaultAudioSink.Builder).

### First processor release

Start with a ten-band graphic EQ: 31, 63, 125, 250, 500 Hz, 1, 2, 4, 8 and 16 kHz,
±12 dB, 0.5 dB steps. These are proposed adjustable filter centers, independent of
the analyzer's adaptive 8–64 display bands. Restrict/disable centers that cannot
be represented below the actual Nyquist frequency; report actual band frequencies.
Use real cascaded peaking/shelf filters with specified, tested bandwidths; moving
an analyzer bar itself does not alter audio. Follow-ons include parametric
frequency/Q controls, high/low-pass filters and compressor settings.

Default **Stereo linked** applies identical coefficients to both channels while
preserving distinct L/R sample streams. Advanced L/R editing can follow after the
linked workflow is accepted. Never collapse stereo to mono. Flat is zero gain;
**Bypass** retains settings and removes processing with a short crossfade.
Bypass, Flat and Freeze plot have distinct meanings. Bypass is an explicit listening
comparison and may change perceived level; do not hide that behind auto loudness.

Provide headroom trim and stereo-linked peak protection, with visible attenuation
and gain-reduction indicators. Compute the combined filter response and choose
conservative automatic headroom; do not assume the largest individual slider
boost bounds the cascade's combined boost. A tested limiter protects digital
output peaks, with documented latency; avoid claiming true-peak protection unless
oversampled inter-sample peaks are actually handled. Keep float processing until
the output conversion and validate clipping behavior at that boundary.

Ramp gain/filter changes or crossfade old/new stable filters to avoid zipper noise
and clicks. Transfer immutable parameter snapshots at audio buffer boundaries;
no UI locks, coefficient allocation or disk writes on the audio thread. Bound
coefficient ranges and check stability at each supported rate. Preserve stream
continuity during updates, seeks, pauses, speed changes and route reconfiguration.
Explicitly define the tap/filter order relative to Media3 speed/pitch processing;
measure it in the pinned implementation rather than assuming current documentation
matches it. A processor fault restores a stable bypass and reports the fault.

### User workflow and persistence

Full-screen **Sound controls** contains labeled draggable gain sliders, numeric
dB values, Flat, Bypass and presets. Touch gets generous sliders, and phone layouts
use vertically stacked horizontal sliders to avoid tiny ten-column controls. TV
Left/Right selects a band, Up/Down adjusts gain, OK selects the focused action;
provide screen-reader range actions and numeric alternatives. Compact dashboard
cards summarize **EQ on / Bypassed**, preset and target; opening the card exposes
the full controls. They do not turn every small spectrum bar into a tiny slider.

Opening the editor creates a draft from the current shared profile. While editing,
changes are audible immediately and show **Live preview · all Homeboard audio**.
**Save** persists one profile change with Undo; **Cancel/Back** ramps back to the
pre-edit settings. Unsaved presets, Flat and Bypass are part of that same draft.
Rotation retains the active draft; closing/revocation of its editing session or
process death restores the saved profile. Only one live preview owner at a time;
a second widget/editor shows the current settings and asks to take over explicitly.
An accepted takeover first resolves the old draft, avoiding competing slider writes.
A paired-phone editor can preview only through an explicitly approved session,
with the same draft ownership, disconnect rollback and Save/Cancel behavior.

The **audio service owns the processor lifetime**, separate from visualization
visibility. Hiding/removing a visualizer suspends analysis and capture demand but
keeps saved EQ processing active while Homeboard playback continues. Every new
Homeboard playback session receives the saved profile; view recreation must not
reset it. Processing stops when the player stops/releases, independently of a
still-visible silent widget. Keep analyzer and scope subscriptions read-only.

Expose **Before EQ / After EQ** for the Homeboard source, default After EQ, with
unambiguous tap labels. Input and output comparisons use corresponding timestamps
and account for processing latency. “After EQ” means the app's processed PCM;
Android/device volume and downstream processing may still affect audible output.
System capture must never receive this label unless the tap provenance supports it.

### Additional acceptance and delivery gates

Add the processor after the acquisition/DSP foundations, before declaring Sound
controls functional. Test actual digital transfer response at each filter center
and between centers, cascade boosts/cuts, Flat/Bypass, L/R isolation, silence, DC,
impulses, maximum input, headroom and limiter gain reduction. Validate sample-rate
and PCM encoding changes, finite/stable output, bounded latency and CPU, repeated
slider motion without audio glitches and no double processing across widgets.
Compare known input and processed output buffers; moving mockup controls is not
proof of signal processing. On tablet speakers/headphones, perform attended audible
A/B checks with reference audio, then confirm the digital output on Cast1's route.

Test Save/Cancel/Undo, presets, edit takeover, phone disconnect, activity/process
recreation and hiding/removing all visualizer cards while playback continues.
Verify that EQ remains effective without a visible widget and that captured
external playback never presents working-looking but ineffective controls.

**Cooper extension:** the goal is to shape what the listener hears, using familiar
bass-to-treble controls and immediate audible feedback. Keep the affected playback
scope visible, avoid per-widget processor setup, preserve listening across view
changes, and provide understandable Bypass/Flat/Cancel recovery. Full-screen
inspection and live sound editing remain visibly distinct tasks.

## Sizes and controls

| Surface | Content |
|---|---|
| TV 1×1 | Two labeled 8-band mini lanes; source/state accessible summary |
| TV 2×1 | Two 16-band lanes, bass-to-treble endpoints and channel labels |
| TV 2×2 | Two 24-band lanes, sparse log ticks and source state |
| TV 3×2, recommended | Two 32-band lanes, readable axes and peak hold |
| TV 4×3 | 64-band context, source/format details and channel summaries |
| Touch Small / Regular / Wide | Corresponding responsive compact/stacked/wide layouts; Arrange size choices |
| Full screen | Detailed spectrum, cursor/readout, peak hold, Freeze, analysis details and Restore |

Counts are initial design targets, reduced when pixel width or large text would
make them illegible. Never imply more independent frequency resolution than the
FFT supplies. Common widget icon/color/opacity settings apply, while trace/text
opacity remains independent. Empty/disabled states fit all sizes.

Touch taps on the card expand it. In full screen, drag a labeled inspection cursor
or use accessible frequency controls. A TV remote focuses **Inspect frequency**;
Left/Right then steps through bands, Back exits inspection before restoring Home.
Keep controls visibly focused and provide a clear Done action for inspection.
No dashboard swipe interception by an otherwise passive chart. Essential controls
remain usable at 200% text; diagnostics scroll below the graph and Restore stays
visible. Screen readers announce source/channel/state and requested cursor values,
not each changing bar. Reduced motion replaces continuous animation with a static
summary and explicit Refresh frame.

## Signal processing contract

Use the shared timestamped stereo PCM frames and an analysis worker outside the
render/audio callback. Proposed default: 2048-point FFT, Hann window, 50% overlap;
allow 4096 points in the detailed view after measuring latency and CPU cost.
At 48 kHz, N=2048 gives approximately 23.44 Hz bin spacing and a 42.67 ms window.
Bin spacing is not the same as the ability to resolve neighboring tones: the
window broadens peaks. Zero padding must not be described as added resolution.

Map frequency bins to logarithmic bands between 20 Hz and min(20 kHz, Nyquist).
Do not place a bin at a fabricated frequency or extend the axis beyond Nyquist.
At low frequencies, merge bands when there are insufficient independent bins;
show the actual frequency range in full screen. Exclude DC from the log chart,
while exposing a DC-offset diagnostic if useful. Preserve signed PCM conversion,
channel ordering and sample-rate changes.

Define the numerical scale before implementation: use per-band RMS power in
**dBFS**, summed in the linear-power domain with documented window-power and
one-sided FFT normalization. Full-scale sine RMS is approximately −3.01 dBFS
under a peak-full-scale reference. Apply a finite display floor, initially −90 dBFS;
silence is shown as silence, never NaN or a fabricated noise floor. A wider band
can contain more power than a narrower band: label the band integration and do
not call this power spectral density. If a future PSD view is added, it must use
its own dBFS/Hz normalization and label.

Smoothing averages linear power before conversion to dB. Use elapsed-time attack
and decay, not frame-count dependent animation. Peak hold is separately labeled,
with a proposed two-second hold and gradual decay; provide Reset peaks. A source,
rate, channel-layout or FFT configuration change clears averaging and peak state.
Fixed vertical scale is default. Optional Auto range displays **Auto range**, so
quiet and loud material are not deceptively presented on the same apparent scale.

The fallback Visualizer FFT uses a packed real/imaginary byte layout with special
DC/Nyquist entries, and sample-rate units are millihertz. Its low-resolution mono
data does not justify calibrated stereo dBFS. Give it a separate **Relative level
· mono fallback** scale and suppress unavailable metrics.
[Android Visualizer API](https://developer.android.com/reference/android/media/audiofx/Visualizer).

Capture-point levels are digital, not dB SPL at the speakers. For system capture,
app capture policies and eligible usage types constrain what is available. A quiet
buffer alone does not identify an excluded player. The scope plan’s Android
permissions and per-device probes remain prerequisites.
[Android playback-capture guide](https://developer.android.com/media/platform/av-capture).

## Architecture and lifecycle

AudioSignalHub owns one selected acquisition source. SpectrumAnalyzer subscribes
to its format/state/generation stream, computes L/R analysis once per settings
profile and publishes immutable bounded snapshots to cards and expanded views.
An oscilloscope and multiple analyzers share acquisition; equivalent analyzers
also share FFT work. Bound distinct analysis profiles to prevent multiplying CPU
cost with every card. Prefer shared default analysis with per-card display choices.

Keep reusable PCM, window and FFT buffers; never block playback, persist raw audio
or write audio from the render path. Initial targets: at most 30 visual frames/s
for the full view, 15 for compact cards, ≤2 MiB additional analysis storage and
no work when no visualizer is visible. Measure on Cast1 before accepting budgets.
Dropping analysis frames is preferable to audio underruns. Offscreen subscribers
release their demand; the last visible visualization releases acquisition under
the shared consent/lifetime contract. Removing an analyzer must not stop playback
or another visible scope. Rotation preserves display settings but no consumed
permission token; clear stale samples on revocation and source change.

Persist source preference globally and view settings per instance. A paired-phone
editor may edit range, style and appearance with Save/Cancel/Undo, but cannot grant
Android capture permission for the TV. Do not silently start capture from preview.

## Workflow and honest states

```mermaid
flowchart TD
  A[Add Spectrum analyzer] --> B{Shared audio enabled?}
  B -- No --> C[Enable action and Android consent]
  C -- Declined --> D[Disabled card / listening unaffected]
  C -- Granted --> E[Receive actual source format]
  B -- Yes --> E
  E --> F{Channels and signal available?}
  F -- Stereo --> G[Separate L and R frequency lanes]
  F -- Mono --> H[One lane / Mono source]
  F -- Quiet or unavailable --> I[No capturable signal / source help]
  G --> J[Click or short OK: richer view]
  H --> J
  J --> K[Inspect / Freeze plot / Reset peaks]
  K --> L[Back or Restore: original Home page and focus]
  E -- Revoked --> M[Clear trace and peaks / Enable again]
```

Retain distinct disabled, awaiting consent, live stereo, live mono, no capturable
signal, frozen, stopped/revoked and backend-error states. No random bars during
silence or failure. The prototype’s generated bars are explicitly design fixtures.
Avoid guessing the active app from foreground focus: global source attribution is
**System playback**, unless actual source metadata supports a narrower label.

## Alan Cooper design review

Apply the [shared design filter](/home/will/docs/howtos/alan-cooper-design-filter.md).
The person wants to glance at bass/mid/treble activity, then inspect details when
curious. Start with useful defaults and a readable stereo display; expose FFT
mechanics only in details. Reuse one source setup rather than per-widget linking.
Freeze plot and Reset peaks describe visible outcomes without changing listening.
Touch and remote use their own direct controls. Permission refusal and unavailable
sources preserve a usable dashboard. Color is supplemented by L/R labels, and
source fidelity stays visible. Success requires meaningful channel/frequency
measurements and clear recovery, not just attractive animation.

## Implementation sequence and acceptance

1. Complete the shared stereo acquisition probes in the oscilloscope plan. Verify
   L-only/R-only playback and actual channel layouts on Cast1, tablet and Pixel.
2. Implement pure DSP with deterministic fixtures: silence, DC, impulses, bin and
   off-bin tones, two tones, white/pink noise, anti-phase stereo and dual mono.
   Verify bin placement, window normalization, integrated energy, band boundaries,
   finite floors, sample-rate changes and stable elapsed-time smoothing/peak decay.
3. Implement native size breakpoints and richer view, shared appearance, accessible
   inspection, Freeze/Resume and origin restoration. Preserve touch arrangement
   and remote resize behavior. Test multiple analyzer/scope instances together.
4. Verify lifecycle and errors: consent cancel/revoke, route/format changes,
   worker allocation failure, stale generation, app background/return, rotation,
   source switching and removal of the final subscriber. Playback must continue.
5. Run container checks/build, then a newly numbered identical fleet deployment.
   Use owned coordinator sessions for hardware acceptance and screenshots. Test
   real stereo tones before podcasts; a mono podcast is not evidence of stereo
   separation. Record CPU/frame timing and audio underruns over sustained use.
6. Check every recommended size plus intermediate spans, EN/TH, 200% text,
   reduced motion, touch/remote/assistive input, and 0/50/100% background opacity.
   Complete Back/Restore and Save/Cancel/Undo on real hardware.

Follow-ons: spectrogram history, optional third-octave display, stereo phase view
and exportable analysis snapshots. Keep v1 focused on a correct stereo spectrum.
No oscilloscope or analyzer implementation is authorized by this planning record
alone; implementation status remains pending.

## Starter presets — sound and picture are separate

Offer these modest **Sound presets** as starting points, not claims of speaker
calibration or objectively correct genre tuning. Flat is the default; presets
preview through the same Save/Cancel/Undo path as manual sliders. Preserve a
named Custom profile when editing. Changing a visual preset never applies EQ.

Proposed linked L/R gains, dB, at 31/63/125/250/500/1k/2k/4k/8k/16k Hz:

| Sound preset | Gain curve | Purpose |
|---|---|---|
| Flat | 0, 0, 0, 0, 0, 0, 0, 0, 0, 0 | Neutral starting point; Bypass remains a distinct control |
| Speech clarity | −3, −2, −1, −1, 0, +1, +2, +1, 0, −1 | Reduce rumble; modest speech presence |
| Warm | 0, +1, +2, +1, 0, 0, −1, −1, −1, −2 | Gentle tonal warmth |
| Gentle bass | +2, +3, +2, +1, 0, 0, 0, 0, 0, 0 | Small low-frequency lift |
| Treble soften | 0, 0, 0, 0, 0, 0, −1, −2, −3, −3 | Reduce bright content |

Automatic headroom must evaluate the resulting filter cascade, including preset
transitions. No preset bypasses protection or raises the device volume. Do not
call simple EQ **Night mode** or loudness normalization: those require separately
designed and tested dynamics. Save/name/delete custom presets; Undo restores both
the prior sound settings and name. Factory entries remain immutable templates.

Separate **Spectrum display presets**:

| Display preset | Proposed settings |
|---|---|
| Clean stereo | Stacked L/R, fixed −90…0 dBFS, moderate smoothing, no peak hold |
| Slow peaks | Same scale; slower release, 2-second peak hold |
| Detail | More bins only where FFT resolution supports them; axes and cursor |
| Low frequencies | Focus 20–500 Hz with explicit FFT-resolution limits |
| Calm | Static snapshot / explicit Refresh, reduced-motion compatible |

The sound-controls mockup now includes factory preset selection. It changes
simulated draft sliders only; it neither plays nor processes audio. The separate
[advanced visualization plan](2026-12-08-audio-visualizer.md) covers immersive scenes.

## Initial implementation — 8 December

Native analyzer cards and richer presentation now reuse the scope lifecycle,
source selection and independent stereo FFT. Initial analysis uses 32 linear
bands, Hann 1024 and a 100 ms input window; axes report the actual Nyquist and
dBFS. This deliberately does not claim logarithmic low-frequency detail.
Freeze and dashboard restoration reuse the existing widget workflow.

Cooper review against the shared filter: the ordinary goal is seeing playing
audio immediately, with no new source consent for Homeboard playback. Source
changes retain their shared-scope disclosure. Conditional delivery: logarithmic
bands, inspection cursor, peak hold, display presets and the separate audible
EQ processor remain pending. No display control claims to alter audio. Existing
mockups describe the target; this implementation is the initial analyzer slice.

Validation: `task check` passed Android unit tests and lint; `task phone:check`
passed the complete browser suite. Deployment 0.1.221 completed through `task deploy` on Cast1, Pixel and tablet;
all three passed installation and launch verification. Frozen APK SHA-256:
`78dfca06dfbd1d24dce8f9867b6cd2bfbda134570fbd179ebd4e76aa1cfccd8c`.
Receipts: `artifacts/deployments/0.1.221/`. Physical analyzer interaction
acceptance remains pending; launch verification is not a waveform assertion.

### Analyzer presentation revision

Apply the shared Cooper filter to the tablet evidence: duplicated headings and
waveform centerlines distract from comparing frequency energy. Use one host
heading on touch cards, independent stacked L/R plots, logarithmic bin boundaries
and level gridlines at 0/−30/−60/−90 dBFS. Hold peak markers for one second, then
decay at 20 dB/s. Freeze holds both traces and markers; source changes clear them.
Use up to 4096 actual samples, reduce FFT size for lower rates, and expose actual
bin resolution in the expanded details. Do not interpolate invented bass detail.

```mermaid
flowchart LR
 A[Shared PCM] --> B[Adaptive Hann FFT]
 B --> C[Disjoint logarithmic bands]
 C --> D[Independent L/R bars and peak hold]
 D --> E[Freeze or richer view]
 E --> F[Restore dashboard and focus]
```

Presentation sketch (each channel):

```text
L                 0 dBFS ──────────────────────────
                −30      ▄ ▄ ─ ▄ ▄
                −60      █ █ ▄ █ █ ▄ ▄
                −90      ──────────────────────────
                          100  1k   10k      Hz
R                 (same scale, independent data)
```

Acceptance: verify tone position and energy, independent/anti-phase stereo,
peak timeout/decay/reset and finite silence, then inspect real tablet playback.

Revision validation: 859 Android tests passed with zero failures/errors; lint and
English/Thai resource checks passed. Version 0.1.222 installed and launch-verified
on Cast1 and Pixel. Tablet installation failed with `install-over-foreground`;
the receipt confirms no change. Coordinator's suggested sleep Task alias is
missing, and its CLI help describes a TV-only sleep workflow. Tablet visual
acceptance remains pending until Homeboard is out of the foreground. Frozen APK:
`artifacts/deployments/0.1.222/homeboard.apk` (retry this exact artifact).

Tablet retry completed: 0.1.222 installed and launch-verified after leaving
Homeboard. The subsequent brief app check captured NPR playback with independent
L/R bars, logarithmic 100/1k/10k ticks, labeled level gridlines and visible peak
markers. Duplicate title and waveform centerlines are gone.
[Tablet screenshot](../testing/2026-12-08-spectrum-analyzer/tablet-222.png).
All three fleet targets now have 0.1.222. Full-screen and broader size acceptance
remain separate; this screenshot validates the current tablet dashboard layout.
Local retry evidence: `artifacts/deployments/0.1.222/tablet-retry/evidence`.
