# Oscilloscope implementation and Cast1 acceptance

8 December 2026 · Homeboard 0.1.220 debug APK.

The native Podcast player drives the actual Oscilloscope widget through the shared
PCM tap. This is verified on Cast1. Optional system playback capture is implemented
but remains unverified on hardware.

## Build and deployment

- Container `task check` and deployment checks: 857 Android tests passed, lint
  passed, 1,078 English/Thai resources matched. Calendar (7), cleanup (71) and
  deployment (6) supporting checks passed.
- `task phone:check` passed the Chromium/WebKit browser suites.
- Frozen APK SHA-256:
  `eaba67acc7197eadc3ffe1c5252996e247127ac771b6bc22f2101ba4a714b98d`.
- Cast1 and tablet installed and passed launch verification. Pixel installation
  was verified against the APK hash; its subsequent launch check was blocked by
  `device-locked`. Do not interpret the deployment script's overall failure as an
  uninstalled Pixel APK.
- Local deployment record: `artifacts/deployments/0.1.220/deployment.json`.

## Actual widgets

The normal Homeboard UI was used to add Oscilloscope, open Podcasts, and play the
existing NPR News Now subscription's “7am ET, December 08” episode. Live L/R traces
appeared on Home. Short OK opened the richer scope: 44,100 Hz, two-channel PCM16,
50 ms window, per-channel levels and frequency view. Freeze was exercised; Back
returned to the originating dashboard. Resize and cross-dashboard move put both
real widgets on one page for the screenshot below.

![Actual Podcast and Oscilloscope widgets](2026-12-08-oscilloscope/actual-widgets.png)

[Podcast playback](2026-12-08-oscilloscope/actual-podcast.png) ·
[Richer scope](2026-12-08-oscilloscope/actual-expanded.png) ·
[Coordinator receipt](2026-12-08-oscilloscope/actual-widgets-receipt.json).

The session ended on its 120-second idle timeout; coordinator cleanup restored
the original foreground and reported ready with no surviving processes. The
separate actual-widget pause/resume check was not completed. No audible-output
claim is made: Cast1 has no speakers in this setup.

The new scope remains resized to 2×2 and moved beside Podcasts. The move caused
existing cards to reflow onto a fourth page. Restore these two test-only layout
edits through Undo on the next session; no existing cards were deleted.

## Supplementary live NPR probe

The debug-only probe is a small test Activity using the production player factory,
hub and scope views. It does not exercise subscription/library navigation. It
streams actual NPR audio, rather than generating a test waveform.

All seven stages passed on Cast1: changing nonzero stereo samples rendered;
pause cleared the trace; resume restored it; expanded rendering received PCM;
Freeze held the view while playback advanced; Restore released the extra viewer;
and stopping audio cleared the trace. This stream negotiated 32,000 Hz stereo.

![Probe PASS ledger](2026-12-08-oscilloscope/probe-results.png)

[Coordinator receipt](2026-12-08-oscilloscope/probe-receipt.json).
Full videos and logs remain in the ignored local diagnostics directories
`docs/diagnostics/oscilloscope220-npr-probe` and
`docs/diagnostics/oscilloscope220-actual-widgets`.

## Remaining acceptance and polish

- Complete pause/resume through the actual Podcast controls while observing the
  real scope card, then restore test-only layout edits.
- Test system-capture consent, denial, revocation, stereo separation, routing and
  foreground/background transitions on physical devices.
- Complete tablet/phone, rotation, accessibility and mixed-input scope checks.
- Correct the add-widget fallback toast, which currently says “Added calendar
  widget” when adding a scope. Review expanded initial focus: focusing Freeze
  scrolls the top of the graph out of view, while Restore remains visible.
- NPR's two channels do not prove independent stereo separation. Deterministic
  tests cover left/right, anti-phase, PCM formats, stale/epoch handling and FFT
  normalization; physical channel separation remains a separate test.

See the [implementation plan](../plans/2026-12-08-stereo-oscilloscope.md).
