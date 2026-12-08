# Shared audio EQ — tablet acceptance, 8 December 2026

**Result: partial UI acceptance; audible EQ acceptance blocked.**

Tested installed **0.1.226** on Lenovo tablet
`tablet-lenovo-tab-p11-pro-19a57145`, using the actual Homeboard Podcast and
Spectrum analyzer widgets on its existing dashboard. Frozen APK SHA-256:
`10f7c2ab934d6e2417b369b1fcfa30e4ff038e895b15c941f68c330bbe76c651`.
No debug-only audio player or mockup substituted for the widgets.

## Observed results

| Check | Result |
|---|---|
| Resume existing NPR episode from Home | Failed twice: “Playback failed · press Retry”; position remained about 0:11, duration resolved to 5:10. |
| Open actual Spectrum analyzer | Passed: expanded spectrum and visible Restore dashboard action appeared. |
| Open Sound controls | Passed: global Homeboard scope, stereo-linked label, sliders, Bypass and Save/Cancel visible. |
| Drag 31 Hz band | Passed UI check: 0.0 dB changed to −6.0 dB. |
| Toggle Bypass | Passed UI check: checkbox checked while retaining −6.0 dB. |
| Cancel and reopen to verify rollback | Unverified: coordinator touch helper did not complete the Cancel step; subsequent input was refused while cleanup began. |
| Save/reopen/Undo and dashboard restoration | Unverified in this session. No Save was requested. |
| Audible before/after comparison | Blocked by playback failure; no claim of audible EQ success. |
| Alarm processing, concurrent players and lifecycle | Not exercised on hardware. |

The playback failure preceded EQ adjustment and reproduced in a fresh owned
session. Its cause is **not established**: these observations do not distinguish
network/stream failure from a processing or player regression. Do not infer a
successful audio path from responsive sliders or passing digital DSP tests.

## Evidence

- [NPR playback failure](2026-12-08-shared-audio-eq/tablet-playback-failure.png)
- [Native sound controls](2026-12-08-shared-audio-eq/tablet-controls.png)
- [31 Hz at −6 dB and Bypass checked](2026-12-08-shared-audio-eq/tablet-adjusted-bypass.png)

Coordinator jobs:

- `J‑d22188f0c83c`: first actual-widget attempt. Finished through coordinator;
  final result `recording-log-scope-unavailable`, device health ready. Private app
  logs could not be verified, so no player exception was obtained. Screenshots
  and video were retained; test settings were restored and read back.
- `J‑1788f5c986a0`: retry and native controls. Playback failed again. Slider and
  Bypass steps completed; Cancel returned `Device touch helper did not complete`.
  Final result was `touch-content-changed`, device health ready. Coordinator
  restored and read back the test power/timeout settings. This is a touch-session
  failure, not evidence of an app crash or a successful Cancel rollback.

Full local artifacts are under
`docs/diagnostics/2026-12-08-eq-tablet/`; portable screenshots above are retained
with this report. The first final export is `final-evidence/`; `retry-evidence/`
is an incomplete live export, not a final receipt. The retry final export is
`retry-final/`.

## Follow-up

1. Obtain an authorized, package-scoped player error or useful in-app playback
   diagnosis; do not bypass the coordinator's log-scope verification.
2. Resolve the reproducible playback failure and repeat actual NPR + spectrum
   playback before claiming EQ hardware acceptance.
3. Repeat Save/Cancel/Undo, preset selection, before/after analysis, dashboard
   restoration, alarm lifecycle and concurrent-rate playback on hardware.
4. Verify no preview remains active after cleanup; no persistent sound changes
   were saved during these tests.

The **873 passing container tests** and browser mockup checks remain valid digital
and prototype evidence, not substitutes for these failed/unverified hardware cases.
See the [implementation plan](../plans/2026-12-08-spectrum-analyzer.md) and
[Sound controls guide](../how-to/sound-controls.md).
