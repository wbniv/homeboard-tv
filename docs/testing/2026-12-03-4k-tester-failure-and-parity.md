# 4K tester: variant parity and failure recovery

3 December 2026 · Follow-up to the [edge-case record](2026-12-03-4k-tester-edge-cases.md).

## Method

`task tester:parity-check` runs the same resource-enabled, API-34 native-graphics
view scenarios against the standalone tester and the debug launcher's own shared
activity compilation, merged manifest and resources. The test-only Gradle init
script supplies fixture sources/dependencies for that invocation; it does not
change either APK's runtime configuration or ship a fault switch.

The verifier requires the same passing scenario names in both variants, identical
compiled activity/model/helper classes, and identical native-rendered images for
long structured details, long exact output and an overflowing matrix. It also
checks the exported landscape activity in each merged manifest. Package identities
remain separate. Reports are written to `artifacts/tester-parity/result.json`.

## Rejected or ignored preference

The framework fixture advertises HD and UHD modes, then leaves the real current
mode at HD after the activity requests UHD. Assertions verify that Current and
Surface continue to report HD, while Requested separately reports the API-listed
UHD mode. A subsequent accepted change rebuilds the UHD surface and preserves
the details page. This is a simulated ignored preference, not a claim that a
particular TV firmware has been made to reject a request.

## Allocation and presentation failures

Test-only framework shadows inject each failure into the production activity:

- `createVirtualDisplay()` returning null.
- A runtime allocation refusal (`SecurityException`).
- `OutOfMemoryError` at virtual-display allocation.
- Runtime failure while opening the presentation, after allocation succeeds.
- `OutOfMemoryError` while opening the presentation, after allocation succeeds.

Assertions check explicit failure output, invalidation of the previous virtual
display, no leaked virtual display after failure, and successful recreation with
the original Details page. Separate cases cover Back exiting the failure screen
and repeated surface/activity recreation followed by destruction, returning the
framework to only its physical display.

These are faults at defined API boundaries. They do not exhaust real device
memory or establish recovery from arbitrary process-wide memory exhaustion.

## Regression found

The initial standalone run had 16 scenarios: 14 passed and two failed. Both
post-allocation presentation failures released resources, but recovery lost the
Details page. `createPresentation()` cleared its pending page before `show()`
succeeded. The fix clears it only after successful `show()`, preserving it when
presentation opening fails. The final suite also adds explicit Back/exit coverage.

No screen layout, operator-entered identity, resolution verdict, mode-selection
policy or normal pixel-pattern drawing is changed. Existing mockups/workflow and
the plan's Cooper review remain applicable to this restoration correction.

## Results

`task tester:parity-check` passed. Both variants passed all **17** named UI,
mode, lifecycle and failure scenarios; the standalone module also passed its ten
matrix/mode-choice tests (**27 tester JVM tests** total). The verifier found
**nine identical compiled classes**, **three byte-identical native-rendered
fixtures**, and matching exported/landscape declarations in the two real merged
manifests. [Machine-readable parity result](2026-12-03-4k-tester-failure-and-parity/parity-results.json).

The injected ignored preference, null/runtime/out-of-memory allocation failures,
post-allocation presentation failures, Back/exit and repeated cleanup cases all
passed against each variant. The two initial post-allocation regression failures
now pass with the page-reset ordering fix.

This establishes parity of the compiled shared tester and these view scenarios,
not byte-identical APKs: standalone and debug have different package identities,
and standalone uses R8. The debug tester was not installed for a separate physical
comparison. Real firmware rejection and real device memory exhaustion were not
forced.

The 0.1.201 check stage also passed seven calendar, 71 cleanup and six deployment
checks, all 27 tester JVM tests, and Android lint with zero errors/342 warnings.

A new 0.1.201 standalone deployment carries the one-line recovery fix. The frozen APK SHA-256 is
`a778392193ee4f84e9eef53527ef319f393e29a3142a4d1d3fa7cd8a5a2a5322`.
Cast1 install/hash/launch job J‑3fa6ade47a68 passed. Normal-path check
J‑8a3292e020fe also passed: matrix/stripes, Details, Exact output and return/Back
were captured and inspected. Logs show `matrixOverflow=false` and details
`overflow=false` at 1920 × 1080. The check reused the exact frozen hash.
Evidence: `artifacts/deployments/0.1.201/chromecast-test-01/evidence` and
`artifacts/4k-tester-failures/cast1-201-check` (24 verified artifacts).

![Cast1 0.1.201: main screen restored after details/exact-output navigation](2026-12-03-4k-tester-failure-and-parity/cast1-201-restored-main.png)

### Remaining deployment work, 20:42 Bangkok

**Tablet update, 7 December:** 0.1.201 installed/hash-verified and launch-verified;
the matrix/details/exact-API touch round trip passed. See the
[tablet acceptance record](2026-12-07-tablet.md). The table below records the
original 3 December state.

| Target | Frozen 0.1.201 install | Observed state |
|---|---|---|
| Cast1 | J‑3fa6ade47a68 | Installed/hash-verified and launch-verified; navigation check passed. |
| Cast2 | J‑caab506728b4 | Queued for connection; last verified tester is 0.1.199. Recovery J‑0b4c45b2cb64 and UHD check J‑cb1fc4bb350e remain held for personal use. |
| Pixel | J‑32f321fceb03 | Queued for connection; last verified tester is 0.1.200. Recovery J‑165d23dc752d failed `transport-unavailable`; the coordinator observed an early secure-handshake disconnect and reports possible lost pairing/network routing, not a confirmed cause. |
| Tablet | J‑9a0ed6a5d545 | Queued for connection; last verified tester is 0.1.200. Recovery J‑ef5c1799fc7d failed `device-not-found-on-network`; the enrolled address answers, but wireless debugging is not advertising. |

Terminal mobile recovery evidence is under each device's `recovery-evidence`
directory in `artifacts/deployments/0.1.201`. These are device-access blockers,
not failing tester checks. No personal-use marker or pairing identity was changed.
Cast2's queued 0.1.200 acceptance J‑384838da4435 was cancelled as superseded;
its existing connection-recovery job is retained.
