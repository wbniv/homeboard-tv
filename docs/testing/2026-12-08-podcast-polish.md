# Podcast polish checks

8 December 2026. Implements the four requested follow-ups to 0.1.208:
measured richer cards, per-card remembered show selection, paired-phone feed
entry and name/topic discovery. [Design review, mockups and boundaries](../plans/2026-12-08-native-podcast-polish.md).

## Software checks

`task check` passed for **0.1.209**: **797 Android tests**, no failures or
errors, and debug lint with no errors. Calendar, cleanup and deployment-driver
checks also passed. [Machine-readable results](2026-12-08-podcast-polish/validation.json).

- Focused native podcast suite passed before final integration: RSS/Atom,
  Media3 progress/restoration and five new polish cases. The new cases exercise
  per-card selection across store reopening and unsubscribe fallback, directory
  filtering/deduplication/result bounds/cache/rate limits/error retry, expiring
  session-bound phone previews and idempotent commits, and all 576 measured card
  spans at normal and 1.6× font scale with long Thai/English titles.
- `dev/podcast-phone-check.cjs` passed in container Chromium and WebKit:
  failed search retains query; explicit Search and Preview do not subscribe;
  safe text rendering; Subscribe with a lost reply retries the same preview;
  cancel, known-feed entry, retained draft, device separation, English/Thai and
  narrow-screen overflow checks. Fixtures supply feeds/catalog, not live audio.
- `task phone:check` passed, including the new podcast route inside the actual
  complete phone editor in Chromium and WebKit; existing layout Update/Undo,
  draft/recovery, shortcuts and world-clock checks remain passing.
- [Mockup capture/check](../plans/2026-12-08-native-podcast-polish/check.cjs)
  passed at 1440, 768 and 390px. These are proposed design screenshots.
- Live catalog research probe returned HTTP 200 for NPR in the TH catalog and
  confirmed HTTPS publisher-feed fields. No Apple artwork or preview audio is
  used. Deterministic checks do not rely on catalog availability.

A browser run caught an untranslated Cancel key; corrected before the successful
runs. Existing generic fixture HTTP servers were extended to serve the new script.
Phone subscription endpoints are included in the existing exact-origin/approved
credential/revoked-session server checks. Network fetches run on HTTP workers;
actual subscription commitment rechecks authorization on the UI thread.

![Production phone component with fixture API, empty search and retained known feed](2026-12-08-podcast-polish/phone-empty-en.png)

![Thai production phone component with fixture API](2026-12-08-podcast-polish/phone-entry-th.png)

## Deployment and physical acceptance

The numbered `task deploy` built and froze **0.1.209** after full checks.
APK SHA-256: `6895b13d6fecb7bfc6ab153c800498b76b9eb7b03fff2db06e6a6d0c44b2c844`.
All launcher source hashes match the frozen manifest. All three installs were submitted independently. Tablet installation and launcher
verification subsequently completed with health ready and clean restoration;
[receipt](2026-12-08-podcast-polish/tablet-install209.json). Cast1 and Pixel remain
queued waiting for their control connection. This confirms tablet deployment,
not physical acceptance of each new feature.

| Device | Install job | Last checked state |
|---|---|---|
| Cast1 | J‑5891ef067385 | Queued, not-ready |
| Pixel | J‑7d97199e47f3 | Queued, not-ready |
| Tablet | J‑e75e85709115 | Completed install/launch, cleanup complete, ready |

The deployment watcher remains attached to the Cast1 job; no job was resubmitted
or ownership/personal-use policy changed. All targets reference identical frozen
APK bytes.

Existing attended tablet NPR listening/Home controls remain historical 0.1.204
results, and tablet 0.1.208 installation is separately verified in the
[original implementation record](2026-12-07-native-podcasts.md). They do not prove
this build's new layouts, search, phone entry or memory on hardware.

Broader remaining acceptance: final cold-seek/refresh fixes on hardware, audio
focus/interruptions, offline recovery, rotation, portrait geometry, system media
controls and multiple cards. No retired podcast provider app is reinstalled.


## December 8 touch review

The newer 0.1.211 installed and launch-verified on Pixel and tablet. The requested
live polish checks were paused when Will rejected the surrounding touch UI and
requested a comprehensive [second design pass](../plans/2026-12-08-touch-interface-second-pass.md).
No live discovery, paired-browser feed subscription or browsing-memory pass is
inferred. Those hardware checks remain required after the touch revision.
