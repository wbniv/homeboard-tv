# 4K tester edge-case checks

3 December 2026 · Follow-up to the [matrix acceptance record](2026-12-03-4k-tester-mode-matrix.md).

**Latest follow-up:** [0.1.201 variant parity and failure recovery](2026-12-03-4k-tester-failure-and-parity.md).
The 0.1.200 hardware transition results below remain their dated evidence.

## Scope and evidence levels

These checks exercise the unchanged production tester activity. Synthetic display
responses exist only in the JVM test source set. No operator fields, synthetic
mode controls, test activity or fixture data are added to the installed APK.
The initial device checks used **0.1.199** with SHA-256
`3c20a6f5da49cd45000a90e722fd34dbcfc9e77b75016659a81d9c8ea410ce12`.

The container uses Robolectric 4.16.1, Android API 34 and native graphics to run
real Android view measurement, layout, scrolling and production callbacks.
The [official setup](https://robolectric.org/getting-started/) describes the
resource-enabled unit-test configuration; the version is pinned for this
Java 17 / API 34 build. These are framework simulations, not hardware HDMI-mode
measurements. Physical-device observations are listed separately below.

## Container scenarios

`TesterEdgeCasesTest` checks:

| Scenario | Assertions |
|---|---|
| Same-resolution refresh-rate change | Current marker moves to the correct fractional-rate column; details and exact output update without leaving their page. |
| Rendering surface destroyed and rebuilt | Details and exact pages restore; Back returns through details to the tester and restores the details-button focus. |
| Resolution change from 1080p to UHD | The production display callback releases the old presentation; the subsequent new surface restores the details page with the new dimensions. |
| Overflowing matrix | 36 API modes create 41 resolution rows. The final row is reachable, Down returns focus to the action, and the original 450-buffer-pixel stripe view remains wholly on screen. |
| Long product fields and alternative rates | Approximately 900-character product name/ID and 80 alternative rates remain complete in the structured views and exact output; the bottom of the table and navigation controls remain reachable. |
| Full activity recreation | Android saved instance state preserves both Details and Exact pages across activity destruction/recreation, with working Back navigation. |
| Refresh while scrolled | A display update retains the matrix scroll offset and focus. |
| Empty modes and missing product | No current/listed marks are invented; empty arrays and null product information stay explicit in details/exact output. |
| Many unusual refresh rates | 80 nonpreset rates in one resolution create a tall Other Hz cell; its current value and the last exact mode remain accessible without pushing navigation off screen. |

The tests disable smooth animation when asserting final scroll positions and put
the simulated window in remote/keyboard mode for focus assertions. Display
callbacks and surface callbacks are driven explicitly, matching their ordering;
this does not simulate an HDMI cable hotplug, device reboot or process death.

Generated native-rendered fixtures are under
`launcher/tester/build/reports/tester-edgecases/`. Any committed fixture images
are labeled synthetic; they must not be used as Lazada evidence of a TV's modes.

![Synthetic 41-row matrix scrolled to the final row; original stripes remain visible](2026-12-03-4k-tester-edge-cases/overflow-matrix-bottom.png)

![Synthetic long product name and ID in the production details view; remaining content scrolls](2026-12-03-4k-tester-edge-cases/long-details-top.png)

## Container result

`task check MODULE=tester` passed: seven calendar checks, 71 cleanup checks, six
deployment checks and **18 tester JVM tests** (eight initial edge cases plus ten
existing matrix/mode-choice cases). Android lint passed with zero errors.
Native-rendered long-text/overflow images above were inspected after the run.
The initial eight cases passed without a production change. The subsequent
hardware check found the activity-relaunch bug described below. The fixed source
passes **19 tester JVM tests**, including a ninth edge-case regression for full
activity recreation. Lint reports zero errors and 342 warnings.

## Cast1 background and return

Coordinator job **J‑bccc931f4438** reused the hash-verified 0.1.199 APK. It opened
Display details, captured the page, pressed Home and brought the existing tester
task back with the coordinator's owned `app-launch`. The launch receipt reports
HOT/task-to-front, and the returned details image is byte-identical to the initial
image. The same cycle from Exact API output returned to Exact API output.
The job completed with succeeded/ready and safe cleanup.

This is real-device background/return acceptance. The exported artifacts do not
include an application surface-destruction log, so they do not independently
prove that Android destroyed the surface during those cycles. Explicit surface
loss/rebuild is covered by the container callback scenario above.

Evidence: `artifacts/4k-tester-edgecases/cast1-surface-final` (40 verified
artifacts), including `launch-0004.json`, `launch-0008.json`, input timelines,
captures and the terminal receipt. The earlier running export is retained locally
but superseded by this final export.

![Cast1 details before Home, actual device capture](2026-12-03-4k-tester-edge-cases/cast1-details-before.png)

![Cast1 details after returning to the existing task, actual device capture](2026-12-03-4k-tester-edge-cases/cast1-details-returned.png)

![Cast1 exact output after a second Home/return cycle, actual device capture](2026-12-03-4k-tester-edge-cases/cast1-exact-returned.png)

## Real HDMI settings change and discovered regression

The coordinator confirmed there is no combined `display-mode`/tester recording
workflow. Instead, one owned **Remote** session, J‑d85782c2371f, navigated Google
TV's ordinary settings while the tester task remained in the background.

The original setting was **Automatic**, with 1080p59.94 active. Selecting 720p60
produced a real 1280 × 720 Settings capture. Bringing the tester task forward
reported **RELAUNCH** and returned to its main page instead of the previously
open Details page. This is a real Android activity recreation, beyond the
surface-only callbacks covered by the initial tests. The tester requested its
highest mode again, so its returned surface was 1920 × 1080 at 60 Hz; the 720p
selection does not imply its main content remained at 720p.

The fix saves/restores the current tester page through `onSaveInstanceState` and
`onCreate`. The existing surface-restoration path remains intact. The ninth
regression checks full activity recreation from both Details and Exact output,
then Back to the tester. A new numbered deployment, **0.1.200**, carries this fix;
the repeat hardware case passed, as recorded below.

![Actual 720p60 selection during the test](2026-12-03-4k-tester-edge-cases/cast1-720p-selected.png)

![0.1.199 after Android relaunched it: Details was lost](2026-12-03-4k-tester-edge-cases/cast1-199-page-lost.png)

### Restoration and unintended UI navigation

During restoration, a batched Home/navigation sequence crossed a slow launcher
transition and opened the HBO Max promotion. An installation notification appeared.
The app-info screen identified `com.wbd.stream`, version 22.1.0.82, with zero stored
user data/cache. The unintended app was uninstalled through the same owned Remote
session, and the uninstall toast plus its absence between Finding Your Way and
Homeboard in the installed-app list were captured. No account sign-in was made.
Subsequent navigation observed the screen between transitions.

The original **Automatic** preference was restored and its selected radio button
captured. At that checkpoint Automatic chose 1080p60. The Remote session was
explicitly stopped; its terminal receipt is owner-cancelled with cleanup finished
and no unresolved effects. Evidence:
`artifacts/4k-tester-edgecases/cast1-hdmi-199` (35 verified artifacts).

![Automatic preference restored](2026-12-03-4k-tester-edge-cases/cast1-automatic-restored.png)

![Unintended HBO Max install removed](2026-12-03-4k-tester-edge-cases/cast1-unintended-install-removed.png)

Cast2's old 0.1.199 matrix check J‑29d4ac2257bc was cancelled as superseded, so it
cannot reinstall that version after the new deployment. Current UHD visual
acceptance still waits behind personal use. Will subsequently confirmed responding to Lazada on 3 December; await its
outcome. Exact submitted camera attachments are not recorded; see the
[dispute record](../dispute/README.md).

## Final 0.1.200 result

The frozen APK SHA-256 is
`a86f55f11418f54b61f8dc753af2ded2a0d46266ee688f85fcfc6ba2a5ccc45d`.
The identical APK is installed/hash-verified and launch-verified on Cast1
(J‑d8d271eac3d3), Pixel (J‑867a38e9fc67) and tablet (J‑f80ebff486cc).
Tablet recovery J‑e4d451f5995c completed before its install. Provenance and receipts
are under `artifacts/deployments/0.1.200`; Pixel's final export is in
`phone-pixel-8-pro/final-evidence` because an earlier running export conflicts
with changed terminal artifacts. The deployment observer exited at that export
conflict; the independent final receipts establish the installation results.

Cast2 install J‑e337bfb6f9c3 failed `device-not-found-on-network` before installing.
Its latest verified tester remains 0.1.199. Recovery J‑0b4c45b2cb64 and combined
0.1.200 install/UHD check J‑384838da4435 are queued behind personal use. No hold
was removed. Do not report a completed four-device 0.1.200 rollout.

Cast1 Remote job **J‑c99253ff6bbf** repeated the settings change on 0.1.200:

1. Open Details, leave its task alive, select and confirm 720p60 in native settings.
2. Reopen the existing tester task. The launch receipt reports **RELAUNCH**;
   **Details is restored**, showing the new current/requested 1080p60 mode.
3. Open Exact API output, return to native settings and restore **Automatic**.
4. Reopen the tester task (**HOT**). **Exact API output is restored**; Back twice
   returns to the main matrix and stripe boxes.

The native settings capture verifies 720p60 actually selected; the Automatic
radio is selected again after restoration. This exercises a physical output
change while the app is backgrounded, not continuous filming of a foreground
app during a cable hotplug. The final owned Remote session was explicitly stopped
with cleanup finished and no unresolved effects. Evidence:
`artifacts/4k-tester-edgecases/cast1-hdmi-200` (23 verified artifacts).

![0.1.200 restores Details after the real resolution-triggered relaunch](2026-12-03-4k-tester-edge-cases/cast1-200-details-restored.png)

![0.1.200 retains Exact API output after restoring the output preference](2026-12-03-4k-tester-edge-cases/cast1-200-exact-restored.png)

![Automatic selected again at the end of the repeat test](2026-12-03-4k-tester-edge-cases/cast1-200-automatic-restored.png)

The requested edge-case set now has passing framework checks and the relevant
Cast1 hardware transition/return evidence. Broader hotplug/reboot/process-death
scenarios and proof of physical panel resolution or refresh performance are not
established by these checks.
