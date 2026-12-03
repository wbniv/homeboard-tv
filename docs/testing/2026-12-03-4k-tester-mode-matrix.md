# 4K tester: mode matrix and readable details

3 December 2026 · 0.1.199 installed/hash-verified on all four devices; tablet acceptance passed (17:40 Bangkok). Cast2 foreground checks remain held for personal use.

**Latest:** [0.1.201 failure recovery and variant parity](2026-12-03-4k-tester-failure-and-parity.md)
is verified, with Cast1 install/navigation acceptance passed. Other fleet installs
await connection; Cast2 UHD acceptance also waits for personal use. The 0.1.199 record below is historical.

Implements the [mode-matrix plan](../plans/2026-12-03-4k-tester-mode-matrix.md)
in the existing shared Java tester. The main 1920 × 1080 content area combines
fixed resolution/rate axes with the original six stripe boxes. Resolution badges
and exact dimensions occupy separate, aligned slots on one line. The unchanged
225 dp stripe view still draws vertical/horizontal 1-, 2- and 4-buffer-pixel bands.

The details button opens labeled device, display, product, rendering and HDR
sections plus an exact-value mode table. Exact API output preserves the original
mode/product/metrics/display object strings. Back restores the invoking screen
and control. No operator-entered identities or saved TV profiles were added.

Preset rate coverage and the contextual Chromecast styling are documented in the
[primary-source research](../investigations/2026-12-03-tv-refresh-rates.md).
Google's published 60 fps video specification is contextual information, not a
TV-panel or complete HDMI-mode verdict. Only unreported columns above that
specification are dimmed for the two known Google Chromecast models; any reported
higher-rate mode overrides the styling. Unknown devices receive no profile.

## Container validation

`task deploy VARIANT=tester` runs the standard bump/check/build/freeze/coordinator
workflow, with all four devices explicitly selected. On the final source:

- Seven calendar, 71 cleanup and six deployment checks passed.
- Ten tester JVM tests passed: rate separation, fixed axes, duplicate/odd modes,
  conventional high-rate columns, precise source identification and API override,
  plus the four existing mode-selection/orientation cases.
- Android lint passed with zero errors and 341 warnings. APK packaging passed;
  the frozen artifact and installed hashes are recorded below.

## First device round: 0.1.196

The first combined-screen deployment froze SHA-256
`0f1009cba3155d3362d2b04ae16b849c556714ec764ec04b9318aa1a43a2f02c`.
Cast1 check J‑cb9fec809768 and tablet check J‑506ee50da255 completed. Captures
show the stripe boxes, labeled details, exact output and Back restoration working.
Cast1's details page fits at 1920 × 1080; tablet details fills 2560 × 1600.
Evidence: `artifacts/4k-tester-matrix/cast1-196-check` and
`artifacts/4k-tester-matrix/tablet-196-check`.

The initial main matrix needed correction: its viewport exposed six preset rows,
but Cast1's additional 720 × 480 row and the tablet's 1600 × 2560 row were below
the fold. Thus the tablet's reported 60 Hz mode was not visible initially. Both
logged `matrixOverflow=true`. Badge widths also shifted the start of dimensions.
The correction reserves a fixed badge slot and uses a 30-buffer-pixel minimum row height. Both observed seven-row cases now fit
without moving or shrinking the stripe boxes; actual font metrics determine row height.
Data remains present if a longer list requires scrolling.

0.1.193–0.1.195 were consumed during interrupted pre-deployment UI iterations;
0.1.197 was stopped before deployment to include requested Chromecast ghosting.
Their numbers are not reused. Cast2's superseded 0.1.196 foreground continuations
J‑60786d9aa0cd and J‑43191241fd31 were cancelled; its background installation was
verified before cancellation. Other devices' installs completed.

## Final deployment and observed acceptance

The final **0.1.199** frozen tester APK has SHA-256
`3c20a6f5da49cd45000a90e722fd34dbcfc9e77b75016659a81d9c8ea410ce12`.
Provenance and exported receipts live under `artifacts/deployments/0.1.199`.
Every target receives this same signed APK, preserving app data and settings.

| Device | Job | Observed result, 17:40 Bangkok |
|---|---|---|
| Cast1 | J‑71f739e3fd30 | Installation/hash and launch verified. Live screenshot from J‑c17ba55b3f07 confirms right-aligned pills, aligned dimensions, seven visible rows, dimmed unreported high-rate columns and all six stripe boxes at 1080p. |
| Cast2 | J‑d0708e51c053 (install); J‑29d4ac2257bc (acceptance) | Background installation/hash verified. Duplicate launch-only continuation cancelled during housekeeping; the matrix/UHD check includes launch and remains queued behind personal use. |
| Pixel | J‑c5d702659e8d | Installation/hash and launch verified; safe foreground restoration recorded. |
| Tablet | J‑af03b93f8582 | Installed/hash-verified 0.1.199; matrix/details/exact-output/return touch check passed, with all seven rows and stripe boxes visible. The earlier install job J‑65f704b690d9 failed before installation. |

After Will enabled tablet wireless debugging, recovery J‑f6d198b19606 completed
and the existing check J‑af03b93f8582 automatically installed the frozen 0.1.199
APK. The receipt is succeeded/ready and `apk-installations.json` confirms the
same hash as the other targets. Evidence:
`artifacts/4k-tester-matrix/tablet-199-recovery` and
`artifacts/4k-tester-matrix/tablet-199-check` (31 verified artifacts).
The initial recovery J‑2659a89ee424 failed before this correction; no pairing,
raw transport fallback or data reset was needed.

The coordinator's earlier desktop lending gate was removed by its separate
0.1.317 rollout; Pixel's existing job automatically completed without resubmission.
Tablet connection recovery is now complete.

### Observed navigation and the tablet Hz correction

On **0.1.198**, Cast1 check J‑f36ba4570dce and tablet check J‑71b0fa9420f4
completed, with installed hash
`54a34f586159b5a27f60bc8321860a3fb59a1c89694b7f8fc17984ed8be31e1c`.
Both main layouts log `matrixOverflow=false`: Cast1's additional 720 × 480 row
and the tablet's 1600 × 2560 row are visible. The tablet's current marker is
visible at **60 Hz**. The tablet receives no Chromecast dimming. Remote/touch
checks cover details, exact output, Back and restored main screen. Details fill
1920 × 1080 on Cast1 and 2560 × 1600 on the tablet, with no observed overflow.
Evidence: `artifacts/4k-tester-matrix/cast1-198-check` and
`artifacts/4k-tester-matrix/tablet-198-check`.

The tablet's earlier 0.1.198 background install J‑7fd4114e9077 failed because the
tester was foreground; its subsequent successful foreground check installed and
hash-verified that APK. These outcomes are separate.
0.1.199 changes only badge alignment to the right edge of the fixed slot.
The final 0.1.199 tablet capture confirms that alignment. Main-screen logs report
`matrixOverflow=false`; details logs report `overflow=false` at 2560 × 1600.
Main and restored-main capture hashes match, as do details and restored-details.
Superseded Cast2 0.1.198 continuation/check J‑92aff3b0879d and J‑d0d3fc9d049a
were cancelled after its background install had been verified.

![Cast1 main screen, 0.1.199: right-aligned pills and all stripe boxes](2026-12-03-4k-tester-mode-matrix/cast1-main.png)

![Cast1 readable details, 0.1.198](2026-12-03-4k-tester-mode-matrix/cast1-details.png)

![Tablet main screen, 0.1.199: aligned pills and native resolution at 60 Hz](2026-12-03-4k-tester-mode-matrix/tablet-main.png)

These are coordinator-captured display buffers, not physical-panel camera evidence.

## Housekeeping

The standalone Cast2 launch continuation J‑d0708e51c053 was cancelled after
installation/hash verification to avoid duplicating the queued matrix check
J‑29d4ac2257bc. Cancellation does not undo its successful installation. That check was later cancelled for the 0.1.200 edge-case fix; its replacement is
recorded in the follow-up. No personal-use
marker was changed. Main has no remaining side branches or worktrees.

## Remaining investigation

The [edge-case follow-up](2026-12-03-4k-tester-edge-cases.md) covers long values,
overflow, display callbacks, surface loss and full activity recreation. A real
HDMI settings change found page loss on activity relaunch in 0.1.199; the fix and
0.1.200 deployment are tracked there. Missing product information
is observed on Cast1 (null) and the API-30 tablet (unavailable before API 31).
The software observations do not establish physical panel resolution or refresh
performance. Will's purchased-TV/LG camera comparison and additional Lazada video
submission remain open; see the [investigation follow-up](2026-12-01-4k-tester-api-information.md#remaining-investigation-and-evidence-work).
