# Stereo oscilloscope: visualize the playback signal

8 December 2026 · **Implemented in 0.1.220; Cast1 Homeboard audio verified, broader acceptance pending.**
Will requested an oscilloscope widget as a step toward shared audio handling at
system level, and explicitly prefers stereo. The visualizer observes playback;
individual podcast or other widgets do not need their own visualization adapter.

[Open the interactive design review](2026-12-08-stereo-oscilloscope/index.html).
All traces, numbers and source names in the review are **generated examples**.
The page neither plays nor captures audio. Its permission states are simulations.

![All proposed dashboard sizes](2026-12-08-stereo-oscilloscope/sizes.svg)

![Richer stereo view](2026-12-08-stereo-oscilloscope/expanded.svg)

## Intended experience

Add **Oscilloscope**, then see synchronized left and right traces while audio is
playing. It follows the selected shared playback source, regardless of which
widget started playback. Adding or opening the scope never starts, pauses or
changes audio. Prefer **System playback · stereo** when the device can provide it.

On first use, show one **Enable playback visualization** action. Explain the
Android audio/capture permission before handing over to Android's real prompt.
Cancel leaves a useful disabled card and does not repeatedly prompt. Source
configuration is shared by all scope instances; display style, time window and
appearance belong to the individual card. The source editor states that scope.

Click/short OK on any size opens the richer view: larger L/R traces, a common time
axis, source/channel/format details, per-channel peak/RMS when meaningful, a
frequency view and plot Freeze/Resume. **Freeze plot** freezes the display, never
the player. Back and visible **Restore dashboard** return to the original Home
page, widget focus and saved size. A frozen view says **Frozen** and its age;
Resume immediately discards the old trace.

The default is two stacked lanes, not a mono sum and not an automatically moving
camera. Left is mint and labeled **L**; right is amber and labeled **R**. Labels
remain sufficient without color. Identical L/R samples can be real dual-mono;
we must not advertise independent stereo content merely because the container
has two channels. A genuine mono backend gets one lane labeled **Mono source**.

## Source strategy and researched constraints

The product target is shared stereo playback visualization. Do the capability
probe before building a feature around a particular backend.

| Backend | Scope and fidelity | Role |
|---|---|---|
| AudioPlaybackCapture + AudioRecord, stereo PCM | Eligible playback mixed by Android; request two channels and report the actual format | Preferred system-level route, subject to hardware/consent/capture-policy acceptance |
| Shared Homeboard PCM tap | Homeboard-managed decoded audio, with source channel layout retained | Stereo route for our own audio; honest narrower scope when system capture is unavailable |
| Visualizer on output mix, session 0 | Partial, low-quality unsigned 8-bit mono waveform/FFT | Optional explicit mono fallback; does not satisfy stereo acceptance |

**Playback capture:** Android 10 introduced this API. It requires RECORD_AUDIO,
MediaProjection approval and the same user profile. Capturable usages are MEDIA,
GAME and UNKNOWN; the playing app's capture policy can exclude its audio.
Consequently “system playback” means the capturable mix, not guaranteed access to
every app or protected source. [Android playback-capture guide](https://developer.android.com/media/platform/av-capture)
and [capture configuration](https://developer.android.com/reference/android/media/AudioPlaybackCaptureConfiguration).
A zero buffer cannot identify which app opted out. Say **No capturable signal**
with help, not **This app blocked capture**, unless there is direct evidence.

The capture builder supports matching/excluding UIDs, but the first release does
not need an app picker or per-widget filters. Begin with the eligible system mix.
[Builder API](https://developer.android.com/reference/android/media/AudioPlaybackCaptureConfiguration.Builder).
Request stereo and verify initialization, negotiated layout and L-only/R-only
signals; requesting a channel mask is not proof of useful stereo capture.
[Audio formats](https://developer.android.com/reference/android/media/AudioFormat).

**Consent/lifetime:** model MediaProjection as an explicitly enabled capture
session, not a permanent stored grant. Target-34 foreground-service declarations,
ordering and token lifetime must follow Android's projection requirements. Handle
revocation immediately; rotation must not replay a consumed permission result.
Use an audio-only reader; do not create a video recorder or capture display frames
merely to draw a waveform. The exact audio-only lifecycle and TV consent UI are
probe gates, not assumptions copied from screen-recording examples.
[MediaProjectionManager](https://developer.android.com/reference/android/media/projection/MediaProjectionManager),
[projection guidance](https://developer.android.com/media/grow/media-projection),
[foreground-service requirements](https://developer.android.com/about/versions/14/changes/fgs-types-required).

**Mono fallback:** Android documents output-mix session 0 and requires
MODIFY_AUDIO_SETTINGS as well as the Visualizer's RECORD_AUDIO permission.
Its waveform is mono, and capture sizes/rates are device constrained. Convert its
millihertz rate units correctly. Native allocation and device failures must yield
an unavailable state and release resources. This backend must never produce fake
L/R traces or masquerade as full PCM.
[Visualizer API](https://developer.android.com/reference/android/media/audiofx/Visualizer).

**Our existing player:** [PodcastService](../../launcher/app/src/main/java/com/gathin/tvhome/PodcastService.java)
already owns one Media3 ExoPlayer/session, independently of views. Investigate a
bounded read-only AudioProcessor/TeeAudioProcessor sink in that shared audio
layer. TeeAudioProcessor can pass input through while supplying a sink; verify
integration against the project's pinned Media3 **1.4.1**, including its actual
class/package and unstable API, rather than upgrading from a current-doc example.
Do not use its WAV-writing sink. [TeeAudioProcessor API](https://developer.android.com/reference/androidx/media3/exoplayer/audio/TeeAudioProcessor).
This tap observes decoded frames before later device processing; it does not
prove what the listener hears after speaker volume, HDMI, Bluetooth or mute.

No backend may silently switch to the physical microphone. A scope is not a
sound-level meter: digital dBFS, when valid, is not acoustic dB SPL. System output
mix availability on Cast1, capture exclusion, offload/passthrough, volume behavior,
HDMI routing and Bluetooth remain empirical gates. Cast1 has no speakers, which
does not itself rule out internal playback capture.

## Dashboard size and input contract

The sheet covers each recommended TV size; arbitrary legal grid spans must adapt
between these breakpoints. Touch uses its existing Small/Regular/Wide cards,
not directional TV resizing. Shared widget icon/color/opacity overrides apply,
including full-screen presentation; traces and labels stay fully opaque.

| Presentation | Retained information |
|---|---|
| TV 1×1 / compact glance | Two tiny labeled L/R traces, or one explicitly mono trace; source/state accessible label; no tiny controls |
| TV 2×1 / wide strip | Synchronized L/R, source name, stereo/mono status; common time window |
| TV 2×2 / square | Stacked lanes, zero lines, source and per-channel level bars |
| TV 3×2 / recommended | More time-axis detail, source, state, format and level summaries |
| TV 4×3 / large | Larger traces plus per-channel frequency context and readable diagnostics |
| Touch Small | Compact L/R plot and source/state; tap title to expand |
| Touch Regular | Stacked lanes and level summary; primary details below the trace |
| Touch Wide / tablet landscape | Extra width for common axis and adjacent source/level detail |
| Full screen | Complete source state, channel fidelity, waveform/spectrum, timing/gain/Freeze and Restore |

Control policy: a remote navigates labeled controls in full screen; D-pad changes
the focused time/gain choice, short OK activates, Back restores. On touch, use
native selectors/buttons and optional horizontal time-window adjustment; provider
or page-swiping gestures must not steal an active control. No replacement
Previous/Next page buttons. A waveform tap on the dashboard expands; it does not
stop playback or unexpectedly freeze. Large text moves the diagnostics below
the plot and scrolls that body while Restore stays visible. Do not make graph
pixels individually accessible: expose a concise source/state/channel summary
and readable level values with throttled announcements.

## States and interruption workflow

![Enable, live, freeze and recovery](2026-12-08-stereo-oscilloscope/workflow.svg)

| State | Card and next action |
|---|---|
| Not enabled | Still grid, “Enable playback visualization”; no fabricated moving trace |
| Awaiting Android approval | One owned request; cancellation preserves the dashboard |
| Receiving stereo | L/R on the same timestamp/window; identify selected source |
| Receiving mono | One lane and “Mono source”; offer an available stereo source explicitly |
| No capturable signal | Honest quiet state; no inference of pause, blocked app or muted speakers |
| Frozen plot | Captured trace, clear frozen age and Resume plot; audio keeps playing |
| Capture stopped/revoked | Clear stale samples immediately; “Enable again” when appropriate |
| Unavailable/failed | Explain source failure and offer another supported source; bounded Retry |

Do not automatically replace System playback with Homeboard audio after a failure:
that changes what the picture means. Offer that choice by name. A title/episode
may be shown only when known for that source; global-mix attribution is otherwise
**System playback**, not a guessed foreground app or whichever widget is selected.

## Shared audio architecture

![One acquisition layer, multiple visualizations](2026-12-08-stereo-oscilloscope/architecture.svg)

Proposed Java components: AudioSignalSource implementations, one AudioSignalHub,
immutable SignalFormat/SignalFrame snapshots, WaveformReducer and ScopeWidgetView /
ScopeExpanded. Keep acquisition apart from drawing and apart from player lifetime.
All scope instances and rich views subscribe to the same selected source and
capability/state stream. Future spectrum/VU widgets reuse this infrastructure.
Native players register with the audio layer, not a widget-specific integration.
There is one selected backend at a time: do not mix its tap with a capture of the
same audio and double-count it.

Capture into a bounded reusable stereo ring, with explicit sample rate, encoding,
channel map, monotonic presentation time, source identity and generation. Preserve
L/R separately, including anti-phase signals. Drop old visualization frames under
load; never block the audio callback, disk-write samples, or allocate per sample.
A sample generation changes on source/format/route changes so stale frames cannot
reappear after resubscription. Clear buffers on stop, revocation and source change.

Render a min/max envelope per pixel for longer windows, and correctly spaced
samples for short ones; a simple every-Nth-sample picker can miss transients.
Use a shared time anchor for both channels. Offer 20/50/100 ms windows in the rich
view, constrained by backend capacity; display the actual available duration.
An optional positive-crossing trigger locks both lanes using one anchor. Trigger
failure uses honest free-run rather than a manufactured periodic trace.

PCM peak and RMS are per-channel over the stated window. Handle zero as silence,
not NaN; label dBFS and preserve headroom. Fixed gain is the default; an optional
Auto scale visibly says **Auto scale** because it can make quiet content look loud.
Do not infer physical clipping or route loudness from pre-output samples. Use
reported source quality to disable unsupported metrics. FFT is a secondary view,
with a documented window, size and frequency axis, not decorative random bars.

Initial budgets to validate: 30 plot frames/s on TV, 15 on compact cards, bounded
ring ≤1 second and analysis copies ≤2 MiB combined, one acquisition worker and no
busy-loop on silence. Reduced motion uses a static level summary / explicit
Refresh frame, with no animated persistence. Suspend acquisition when no scope
surface is visible; release a projection rather than silently retain a background
capture grant. Returning may require Enable again. A frozen card need not retain
capture; a still-live subscriber may retain the same shared source. Playback
continues independently throughout. Resume during reduced motion does not animate.

Persist display preferences and source preference, not samples, capture tokens,
Android consent results or a transient frozen frame across process death. The
paired-phone editor can change view/appearance preferences, but cannot grant
capture on behalf of the TV. Source changes are global and reviewed explicitly;
local display changes retain normal Save/Cancel/Undo.

## Alan Cooper design filter

Applied the [shared filter](/home/will/docs/howtos/alan-cooper-design-filter.md).

- **Person/context:** someone enjoying a dashboard wants to see the audio signal;
  the occasional detailed inspection happens in the richer view. Stereo preference
  is explicit user evidence. Device capture fidelity is unverified.
- **Goal and flow:** follow the shared playback signal without configuring each
  widget. Enable once for the active capture session, then glance; permission
  refusals never prevent listening or dashboard navigation.
- **Mental model:** L/R, System playback, Homeboard audio and Freeze plot have
  visible meanings. Hide session IDs, UIDs and raw buffer settings from normal UI.
- **Control and recovery:** Freeze is distinct from playback; switching source is
  explicit; Back/Restore retains location. Cancellation does not alter the player.
- **Hierarchy/access:** waveform first, useful source state second, detailed
  diagnostics in full screen. Labels accompany color, and all essential actions
  work with touch, remote and assistive input.
- **Acceptance:** exercise real stereo separation and denied/stopped capture, not
  merely a pretty moving curve. The preview clearly labels generated data.

## Delivery sequence

1. **Probe before commitment.** Container-built native probe on Cast1, tablet and
   Pixel using the coordinator. Record stereo AudioRecord initialization, consent
   UI, L-only/R-only/anti-phase results, actual format, capture-policy silence,
   revocation and cleanup. Probe output-mix mono and our own PCM path separately.
   Do not advertise System stereo on a device until verified. If TV consent is
   unsupported, keep that limitation visible and the own-audio source available.
2. **Shared engine and deterministic analysis.** Implement hub/source contracts,
   bounded stereo buffers, min/max reduction, trigger/levels, state generations
   and release behavior. Inspect Media3 1.4.1 before choosing its integration seam.
3. **Native widget and richer presentation.** Implement all size breakpoints,
   common appearance, touch arrangement, TV navigation, honest idle/failure states,
   channel-fidelity labels and Back/Restore origin. Add frequency context after
   waveform correctness; stereo phase/X-Y is a possible follow-on, not a v1 gate.
4. **Setup and lifecycle.** Source editor, real permission UI, clear scope of global
   changes, stop/revoke/rotation handling, reduced motion, phone display settings,
   Undo and persistence without grants/samples. No source starts from a preview.
5. **Build and acceptance.** Use container checks/build and newly numbered identical
   fleet deployment. Owned coordinator sessions preserve existing settings; no
   raw ADB, hidden privilege/root dependency or per-provider podcast workaround.

## Acceptance gates

- Deterministic L-only, R-only, independent stereo, dual-mono and anti-phase data:
  both channels remain correct; no averaging-to-silence. Check impulse/transient,
  DC, silence, clipping, PCM16/float format conversion, rates, route/format changes,
  time-axis math, reducer extrema, bounded allocation and stalled-reader recovery.
- Real stereo test file first; NPR may legitimately be mono and is not a stereo
  separation test. Then verify NPR and another capturable player follow the same
  source without widget adapters. A disallow-capture source gets an honest state;
  waveform availability and actual audible output are assessed separately.
- All illustrated sizes plus intermediate spans, touch portrait/landscape, 200%
  text, English/Thai labels, focus, assistive summaries and reduced motion. Common
  appearance at 0/50/100% must preserve trace/label opacity and contrast.
- Full-screen details contain more data, and Back/Restore retains page/focus/size;
  Freeze never pauses audio. Two scope cards share one acquisition session;
  removing one leaves the other working; removing the last releases resources.
- Permission cancel/deny/revoke, process/service death, rotation, screen-off,
  app background/return and unsupported devices release cleanly. Speaker/headphone,
  Bluetooth, HDMI and offload cases record actual signal availability and format.
- Capture denied or analysis failure never stops podcast playback. No microphone,
  saved audio, uploads, remembered projection token or simulated production trace.

## Design preview verification

The generated prototype passed Chromium and WebKit checks at 1440×1000,
390×844 and 1000×800: no horizontal overflow, five TV size examples, a silent R
lane for L-only input, a stable frozen trace, frequency context, Restore returning
focus, a single mono lane and revoked capture hiding stale plots. A WebKit phone
selector overflow was corrected before the final pass.

[Check record](2026-12-08-stereo-oscilloscope/preview-verification.json) ·
[Desktop](2026-12-08-stereo-oscilloscope/desktop.png) ·
[Phone](2026-12-08-stereo-oscilloscope/phone.png) ·
[Tablet](2026-12-08-stereo-oscilloscope/tablet.png) ·
[Expanded preview](2026-12-08-stereo-oscilloscope/expanded-preview.png).

These are browser design fixtures, not an Android implementation or audio capture
acceptance. Implementation is described below; system capture feasibility remains a hardware acceptance gate.

## Shared processor follow-up

Will subsequently requested real EQ/filter controls in the
[spectrum analyzer and processor plan](2026-12-08-spectrum-analyzer.md).
Homeboard-owned stereo playback gains a shared processing stage with Before EQ
and After EQ analysis taps. This oscilloscope observes the chosen tap and labels
it; it does not own the filters. Visualizer visibility governs analysis demand,
while the audio service keeps saved processing active throughout playback.
System playback capture remains observational, with no implied ability to change
other apps’ audio.

## Implementation update — 8 December

The native widget, shared bounded PCM hub and Media3 audio tap are implemented.
The existing design review remains the visual target. Initial delivery uses
**Homeboard audio** by default: no permission or setup is needed to visualize NPR
from the native player. **Audio source → System playback** explicitly requests
Android audio/projection consent; it is an optional, unverified device capability
until physical capture acceptance passes. There is no microphone or fake stereo
fallback. Source selection is session-scoped; process restart returns to Homeboard.

All dashboard sizes adapt the same native trace; mono has one lane. The richer
view adds per-channel peak/RMS in dBFS, negotiated format, actual window duration,
a 1024-point Hann frequency view (linear bins, not fictitious bass resolution),
20/50/100 ms and ×1/×2/×4 **display** gain, Freeze/Resume and Restore dashboard.
Display choices save per widget with normal layout Undo; phone changes use its
existing reviewed draft. These controls do not alter audio. Reduced motion offers
an explicit still-frame refresh. Channel labels do not claim independent content.

Cooper review: remove capture setup from the common NPR scenario; clearly name
the narrower source. Keep waveform first, source choice secondary and playback
independent. Existing mockups/flow remain applicable with this explicit initial
source choice. System capture is never selected automatically after failure.

The shared factory forces decoded PCM through the observation tap rather than
allowing encoded passthrough to bypass it. Audio bytes remain unchanged; the tap
is before device output and speed processing. No sample storage or uploads.
Optional trigger locking, automatic scale, mono Visualizer fallback and full
stereo system-capture qualification remain follow-ups, not delivered claims.

### Required NPR acceptance (Will)

[Coordinator recipe](../../dev/device/oscilloscope-npr.json) launches a debug-only
NPR stream probe using the **same production player factory, hub, card and expanded
view**. It does not subscribe, alter the library or change the dashboard layout.
It streams `https://npr-ice.streamguys1.com/live.mp3`, verifies at least eight
nonzero changing PCM snapshots in the rendered card, pauses and checks stale
trace removal, resumes, expands, freezes while playback position advances,
restores the live card and checks that its extra subscriber is released. It then
stops the stream. The video and visible per-stage PASS/FAIL ledger are required
hardware evidence; successful installation alone is insufficient.

This test proves the shared production rendering/audio path; it is not an
end-to-end subscription/library test, a stereo-separation test or a measurement
of audible speaker output. Network/codec failure is recorded as failure, never
replaced with synthesized motion. Deterministic L/R/anti-phase/PCM/FFT tests cover
channel correctness independently of whatever NPR currently broadcasts.

### Verification — 8 December 2026

**PASS:** container checks (857 Android tests, lint, resource parity and supporting
tests), phone browser checks, and the seven-stage NPR probe on Cast1. The actual
Podcasts and Oscilloscope dashboard widgets were also exercised together: NPR
episode playback produced live L/R traces, the richer view showed 44.1 kHz stereo
PCM and levels/FFT, and Back restored the dashboard. This actual-widget session
did not finish its separate pause/resume check before its idle timeout.

[Testing record and screenshots](../testing/2026-12-08-oscilloscope.md) distinguish
the probe from normal widget use and list remaining acceptance. Version 0.1.220
was installed on Cast1, tablet and Pixel; Pixel launch verification was blocked
by its lock screen. Optional system capture remains unverified on hardware.
