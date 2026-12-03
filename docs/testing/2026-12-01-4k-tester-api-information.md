# 4K tester API information · 1 December 2026

Status updated 3 December: this record preserves the original API-information acceptance, including 0.1.190 1080p/tablet/UHD navigation. The [current failure/parity record](2026-12-03-4k-tester-failure-and-parity.md) tracks 0.1.201: Cast1 installed/launch/navigation verified; other fleet installs await connection, with Cast2 UHD acceptance also held for personal use. Will confirmed responding to Lazada on 3 December; its outcome is pending. Exact submitted attachments are not recorded.

Implements the [API-only information plan](../plans/2026-12-01-4k-tester-video-identification.md)
in the existing shared Java activity. No manual identification or recording fields.
The main screen shows physical display name, Android build fields, requested and
active output, surface/presentation sizes and physical-display metrics. The
scrollable details view includes modes, display ID/state/flags/rotation, HDR
capabilities and the display's complete API string.

The existing pixel drawing and resolution background code are unchanged.
Back restores the patterns with focus on the details button. Output changes
refresh the API text and retain the details view when recreating the surface.

## Build environment

The local build image was absent. The first rebuild and an escalated retry
stalled on connections to the default Ubuntu package servers. Android SDK
downloads and the Ubuntu HTTPS mirror at `mirrors.edge.kernel.org` were reachable.
Added an optional `UBUNTU_MIRROR` build argument and forwarded `task build-image`
arguments; the default Ubuntu sources remain unchanged without the argument.
All compilation, tests, lint and APK packaging remain inside the build container.

## Checks and device acceptance

- `task check MODULE=tester`, run by `task deploy VARIANT=tester`: **PASS**.
  Seven calendar tests, 71 cleanup/fake-device tests, six deployment tests and
  four tester mode/orientation tests passed. Android lint: zero errors,
  339 warnings in the final run. Compilation includes the shared activity and its guarded
  API 31 display-product query.
- Deployment regression coverage adds a standalone tester case: correct module,
  catalog entry and launch activity, frozen APK reused across all targets.
- [Coordinator recipe](../../dev/device/4k-tester-api-check.json) captures the main
  screen, opens details, scrolls, uses Back and reopens details.
- Initial coordinator inventory: Cast1, Pixel and tablet ready. Cast2 reported
  transport unavailable; UHD acceptance needs a reachable 4K-capable source.

Initial deployment **0.1.188** installed the frozen hash
`200a493bfa8c28874e7af2100c2e7a9ef10bc07fbfdcf092a6e01f7ba9c014ec`
on Cast1, the Pixel and tablet. Pixel/tablet jobs succeeded. Cast1's install was
verified but its follow-up tile check failed `launcher-artwork-unsupported` because
the existing tester icon/banner were vector-only. Its separate API/navigation check
`J‑40fc339736ca` completed, with evidence in
`artifacts/4k-tester-api/cast1-188-check`.

Cast2's install `J‑2aab8010ba4b` waited for an unavailable connection, then was
cancelled as superseded by the corrected build. Its passive recovery attempt
`J‑94b956612707` failed `transport-unavailable`; evidence is retained.

Will requested a tablet screenshot and identified wasted space below Back.
Capture `J‑194b566b1e26` at
`artifacts/4k-tester-api/tablet-current/screenshot.png` shows a 2560 × 1600 surface
with the old details panel confined to 1920 × 1080. The revised details page uses
two columns, removes duplicated information/blank lines and fills the available
surface, while retaining the 1080p baseline. Pattern drawing remains unchanged.
PNG equivalents of the existing tester artwork were generated in the build
container using `dev/GenerateTesterArtwork.java` for the coordinator's tile check.

Version **0.1.189** was consumed by the interrupted deployment before the layout
revision; it is not reused. Corrected build **0.1.190** passed checks and packaging.
Its frozen APK hash is
`32bc751313b9bf5e7a7e814d1195f2d2c26dfbdae622e9881ee8e048cb8ee5d0`.

| Device | Install job | Result |
| --- | --- | --- |
| Cast1 | J‑56d8cd153376 | APK installed and its hash verified; automatic Google TV tile verification failed `launcher-unverified`. Separate direct app/navigation acceptance passed. |
| Cast2 | J‑518aa427f5ff | Completed on 2 December, including launcher verification; installed hash matches the frozen APK. Supersedes recovery-stopped J‑1f37803ca734. |
| Tablet | J‑f4dbf9d7c175 | Completed; installed hash matches the frozen APK. |
| Pixel | J‑bb6ed3e6df9d | Completed; installed hash matches the frozen APK. |

**1080p acceptance: PASS.** Cast1 check J‑531216493a2d opened the details,
selected both columns, exercised navigation, restored the patterns with Back and
reopened details. Both openings logged
`details size=1920x1080 leftOverflow=false rightOverflow=false`.
The complete API output is visible without scrolling. Evidence:
`artifacts/4k-tester-api/cast1-190-check`.

![Cast1 API details: all text fits at 1920 × 1080](2026-12-01-4k-tester-api-information/cast1-details.png)

**Tablet acceptance: PASS.** Touch check J‑179d33f321ca opened the details and
captured the full 2560 × 1600 surface. It logged
`details size=2560x1600 leftOverflow=false rightOverflow=false`.
Both columns fit and Back is at the bottom of the actual screen. Evidence:
`artifacts/4k-tester-api/tablet-190-check`.

![Tablet API details using the full surface](2026-12-01-4k-tester-api-information/tablet-details.png)

The TV key-script recipe was correctly refused for the tablet (`Owned timed input
requires a TV profile with held-key support`); its touch-script check above uses
the supported tablet input workflow instead. No direct-device fallback was used.

**UHD API/layout acceptance: PASS · 2 December.** Cast2 returned online without a new pairing
session. Install J‑518aa427f5ff completed; check J‑c6774b769760 exercised details,
column navigation, Back and reopening on the LG. Android reported LG TV SSCR2,
active mode 3840 × 2160 at 60 Hz, and surface/presentation 3840 × 2160.
Both openings logged `details size=3840x2160 leftOverflow=false rightOverflow=false`;
all 19 supported modes fit. Coordinator captures are 1920 × 1080, so surface size
is established by the API/log evidence rather than capture dimensions.
Evidence: `artifacts/4k-tester-api/cast2-190-check` and
`artifacts/deployments/0.1.190/chromecast-test-02/evidence`.

![Cast2 API details on the LG at UHD output](2026-12-01-4k-tester-api-information/cast2-details.png)

Remaining: live output-change/recreation acceptance, unusually long API values,
and mode arrays large enough to overflow a column.

Physical TV/camera comparison is performed by Will; API values
do not establish physical pixel resolution.

At the initial implementation checkpoint, unrelated Trello/timepiece working-tree edits were preserved.

## Fleet redeployment · 3 December

Will requested deployment to all devices again. `task deploy VARIANT=tester`
with all four explicit targets bumped to **0.1.191**, passed container checks
and packaging, and froze SHA-256
`735175fc58cd07d1a4d3e0664e04468d77288320859a6d4e549562292c127b88`.
No tester source changes were required.

- Cast1 J‑3435b6d08620: completed, installed hash verified.
- Pixel J‑0fc1fcd29f99: completed, installed hash verified.
- Cast2 J‑58871804fb26: background install hash verified; its separate
  launch-verification continuation was held for personal use, then cancelled as
  superseded by 0.1.192.
- Tablet J‑0df043a198f8: completed after the interactive session ended; installed
  hash verified. Its installation is no longer pending.

Evidence and current per-device status are under `artifacts/deployments/0.1.191`.
At 12:13 Bangkok all four 0.1.191 installations were verified; only Cast2’s launch
continuation was held. It was later cancelled for the 0.1.192 redeployment below.
These installation results do not complete the TV investigation.

## Second fleet redeployment · 3 December

Will requested commit, push and deployment everywhere. Source and documentation
were already clean/pushed at `4e71225`. `task deploy VARIANT=tester` incremented
the version to **0.1.192**, passed container checks and packaging, and froze hash
`47f5168c7d961aed1ab94e3565a315e88bf032765032222e43e4a7847320b500`.
No tester source changes were required. Calendar (7), cleanup (71), deployment
(6) and tester checks/lint passed. All four install jobs were submitted before
waiting on any device.

| Device | Job | Status at 14:11 Bangkok |
| --- | --- | --- |
| Cast1 | J‑de5a3fe50d09 | Install queued behind measurement J‑748b78d273b4, estimated release 14:28. |
| Cast2 | J‑3eff53b9536c | Installed hash verified; launch continuation held for personal use. |
| Tablet | J‑b67c54fe0ffc | Completed, installed hash verified. |
| Pixel | J‑f0890b6e1c17 | Completed, installed hash verified. |

Evidence and deployment provenance: `artifacts/deployments/0.1.192`.
Cast2’s older 0.1.191 launch continuation J‑58871804fb26 was cancelled as superseded.
Pending jobs remain with the coordinator; no other owner’s job or personal-use
marker was changed. Camera comparison, other acceptance and Lazada work below
remain open.

## Remaining investigation and evidence work

- **Edge cases completed:** display callbacks, surface/activity recreation, missing/long
  values and overflowing mode/rate lists now have passing framework checks and
  Cast1 mode-change/relaunch evidence in the [0.1.200 record](2026-12-03-4k-tester-edge-cases.md).
- **Broader checks completed in containers:** standalone/debug module parity, an
  ignored UHD preference, allocation/presentation failures, recreation recovery
  and cleanup now pass; see the [failure/parity record](2026-12-03-4k-tester-failure-and-parity.md).
  Separate physical debug-APK comparison and forced firmware/memory failures
  were not performed. Physical Pixel orientation acceptance remains in the
  [4K status record](../investigations/2026-11-24-4k-status.md).
- **Physical comparison, Will:** film each purchased TV and the LG reference with
  readable API data and close-ups of horizontal/vertical 1-, 2- and 4-pixel stripes.
  Preserve original camera videos and record actual source, cable and TV processing
  settings. Assess stripe geometry/detail and keep inconclusive results explicit.
- **Lazada:** Will confirmed responding on 3 December. Await the outcome; exact
  attachment contents and the submission receipt are not recorded. See the
  [dispute response and ongoing tester use](../dispute/README.md).

API reports, native surfaces and coordinator screenshots establish software-path
observations; they do not establish the purchased TVs’ physical panel resolution.
The known LG is the comparison reference. Deployment completion and investigation
completion are separate acceptance milestones.
