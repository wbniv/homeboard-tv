# Coordinator feature request: useful recordings when scoped app logs are unavailable

**Requested by Homeboard TV · 9 December 2026**

## Problem

On the Lenovo tablet, coordinator-owned interactive recording sessions can
capture useful video, screenshots and touch evidence, then end as failed with
`recording-log-scope-unavailable` because Android refuses app-UID-scoped logs.
The result makes the entire recording appear unsuccessful even when the requested
visual interaction and cleanup completed. It also prevents the operator from
knowing at the start that the requested diagnostics will be unavailable.

Homeboard needs to verify widget sizes, city selection and other touch flows on
this tablet. Recording is valuable even when app logs are unavailable; debugging
a playback failure still requires a separate trustworthy source of error details.

## Requested behavior

1. **Preflight and disclose log capability.** Before an interactive recording
   starts, determine whether the identified Android user and target app UID can
   be scoped and read. Report the specific stage and reason when possible, with
   a clear user-facing explanation and machine-readable evidence. A successful
   start of a log process alone is not proof that the final scope can be read.
2. **Offer an explicit video-only recording mode.** A job may opt out of app log
   collection before submission. It must say “video and touch evidence; app logs
   not collected” throughout the job and in the receipt. Preserve video, frames,
   touch evidence and restoration without attempting or implying log capture.
   Do not silently downgrade a job that requested logs.
3. **Separate outcomes.** Report recording/input, app-log collection and cleanup
   as distinct outcomes. If a requested log scope fails late, preserve all
   independently verified artifacts and record the log failure; do not report
   that the app passed or that logs were checked. Keep the strict existing mode
   available for workflows that require logs. Define the overall status and exit
   code clearly for strict and explicitly video-only jobs.
4. **Support diagnosis without broadening capture.** Where feasible, provide a
   supported app-UID-scoped diagnostic or app-provided structured error channel
   that works on affected Android versions. Describe availability and failure
   reasons. Never substitute device-wide logs, another user's logs, or an
   unverified scope for the app-private contract.
5. **Preserve normal ownership and cleanup.** No change to personal-use admission,
   app foreground guard, artifact access controls, or restoration rules. The
   coordinator remains responsible for stopping recording, releasing touch input,
   restoring settings and reporting the device's actual health.

## Evidence

- Homeboard tablet job `J‑d1c27d6f16ee` ran 0.1.228, produced a temperature-card
  frame, and restored its test settings. It ended `recording-log-scope-unavailable`;
  the receipt says “The device refused app-UID-scoped recording logs.” Its private
  scope record contains the package, Android user and UID and says `started`;
  that is not evidence of a successful final scoped read. Local receipt and scope:
  `/home/will/homeboard-tv/docs/diagnostics/2026-12-09-temperature-tablet-evidence/`.
- Job `J‑ccc6ee4dbccf` again reached Home and the arrangement screen, then ended
  with the same log-scope failure after finish; settings were restored, health
  ready. No size or city settings were changed in that run.
- Earlier job `J‑d22188f0c83c` showed an NPR playback failure but ended with the
  same recording log-scope failure, leaving the cause unestablished. See
  [Homeboard EQ test report](../testing/2026-12-08-shared-audio-eq.md).
- The coordinator's current [CLI guide](../../../chromecast-coordinator/docs/chromecast-cli-guide.md)
  explicitly requires verified app-UID scope for recordings and forbids a
  device-wide fallback. This request preserves that boundary.

## Acceptance

- On the affected tablet, a strict recording either obtains verified scoped logs
  or reports a specific log-scope failure; no unscoped log content is exposed.
- Explicit video-only interactive recording completes with honest receipt fields,
  usable video/screenshots/touch evidence and verified cleanup, with no app logs.
- A late log failure keeps the other evidence and reports its independent status;
  strict callers can still require the whole job to fail.
- Permission denial, wrong user/UID, app restart, missing log reader, empty logs,
  transport interruption, cancellation and cleanup failure each produce distinct,
  truthful results. Verify behavior through CLI/MCP and any GUI that exposes it.
- Demonstrate on the Lenovo tablet as well as automated coverage; report device
  and Android version, app identity, job IDs and restoration evidence.

This is a feature request for the coordinator project; it does not authorize
changing the coordinator or sending an issue/message externally.
