# Show Android API information in the existing 4K tester

1 December 2026 · Updated 3 December: API layout/navigation verified at 1080p, tablet and UHD. The newer matrix tester 0.1.201 passes edge-case, variant-parity and failure-recovery checks and Cast1 navigation acceptance. Other fleet installs await connection; Cast2 UHD acceptance also waits for personal use. Will confirmed responding to Lazada on 3 December; its outcome is pending.

## Goal and scope

Will needs additional comparison videos for Lazada, using the purchased TVs and
his LG 55-inch 4K TV. Extend the existing Homeboard 4K Tester to display the
information Android returns alongside its existing stripe patterns. Opening the
tester should show the data immediately, with no setup or typing.

**Show API values only.** No entered TV names, model editor, connection fields,
reference labels, recording IDs or recording workflow. Use the display name and
device information exactly as supplied, including generic names or missing values.
Do not infer a physical TV model from the Android source device.

Baseline: [shared Java activity](../../launcher/tester/shared/com/gathin/tvhome/Native4kViewProbeActivity.java),
[current status](../investigations/2026-11-24-4k-status.md) and
[original tester plan](2026-11-23-native-4k-dashboard.md).
The existing tester already shows UI dimensions, requested and active modes,
surface dimensions, six stripe bands and supported modes.

## Information to display

| Group | API data |
| --- | --- |
| Display | Physical `Display.getName()`, `getDisplayId()`, `getRotation()`, `getState()` and `getFlags()`. |
| Product identity | `getDeviceProductInfo()` on API 31+, including its returned name and complete object string. Preserve `null` when absent. |
| Device | `Build.MANUFACTURER`, `BRAND`, `MODEL`, `DEVICE`, `PRODUCT`, Android release and SDK level. These describe the Android device running the tester. |
| Output | Current `Display.Mode` ID, physical width/height and refresh rate. Keep the existing requested-mode value distinct. |
| Rendering | Surface callback width/height, actual presentation dimensions and Android display metrics including density. |
| Supported modes | Every entry from `getSupportedModes()`, with mode ID, dimensions and refresh rate. Preserve the existing read-only list and Back behavior. |
| Further display details | `Display.toString()` and available HDR capability values on a scrollable read-only details screen. Guard version-dependent APIs; missing values stay unavailable. |

Use concise API field names and returned values, rather than interpretive labels.
Formatting numbers and grouping related fields is allowed. Do not manufacture
identifiers or substitute an assumed LG/MEIJIASI model. Refresh values when the
physical display changes; read the physical display rather than the tester's
private virtual display for output information. A generic display name remains
generic. [Android documents](https://developer.android.com/reference/android/view/Display#getDeviceProductInfo())
that product information can be missing or describe an intermediate connected device;
display the returned value without inferring identity. No extra permissions or network lookup are needed for this scope.

The [3 December matrix and readable-details plan](2026-12-03-4k-tester-mode-matrix.md)
extends this workflow with fixed comparison axes and labeled details. The gallery
below records the original API-information design.

## High-fidelity mockups and flow

[Open the browser gallery](2026-12-01-4k-tester-video-identification/index.html):
main tester, API details/supported modes, and full UHD surface. Values are
illustrative API examples, not actual device captures. SVG stripe previews may
merge when scaled by a browser and are not calibrated test images.

![Proposed tester showing Android API fields](2026-12-01-4k-tester-video-identification/api-main.svg)

```text
Open existing tester → API information + existing stripe patterns
                         │
                         └→ Display details / supported modes
                                  │
                                  └─ Back → patterns and original focus
Back from main tester → exit
Output changes → refresh API values and existing surface handling
```

Retain the existing 1920 × 1080 content placement within the native surface and
resolution backgrounds. Replace the clock/demo area with useful API data. Keep
black/white vertical and horizontal 1-, 2- and 4-buffer-pixel patterns pixel aligned;
never scale the patterns to accommodate metadata. Overflow API output belongs in
the scrollable details view. Keep the existing short scaling/filtering note;
add no operator-provenance copy or result verdict.

## Alan Cooper design review

Applied the [shared filter](/home/will/docs/howtos/alan-cooper-design-filter.md).
Primary profile: Will filming the TV with the existing remote-operated tester.
Observed goal: show available identifying and display information in the video.
The shortest path is open → film: the system obtains all data, with no form,
saved labels, confirmation or recording administration. Technical API fields are
useful here because the video documents the rendering path. Keep them readable
and group them above the patterns; disclose the verbose dump on a second screen.
Back returns to the same patterns and focus. Missing fields remain visible as
unavailable rather than inviting input. Live output changes refresh the data.

Disposition: accepted for the tested 1080p Cast1, tablet and Cast2 UHD layouts; real camera
readability and unusually long API objects remain to be observed.

## Implementation and acceptance

- [x] Revise the plan and detailed mockups to use API values only.
- [x] Extend the existing shared Java tester activity with read-only API metadata.
- [x] Ensure physical-display queries never accidentally describe the private virtual display.
- [x] Verify details/Back/focus and API layout on Cast1 at 1080p, the tablet and Cast2 at UHD (0.1.190).
- [x] Verify missing/long values, overflowing lists, display callbacks and surface/activity recreation; see the [edge-case record](../testing/2026-12-03-4k-tester-edge-cases.md).
- [x] Verify standalone/debug compiled activity, merged-manifest and native-rendered scenario parity in containers; see the [failure/parity record](../testing/2026-12-03-4k-tester-failure-and-parity.md).
- [ ] Verify stripe geometry and readable metadata at HD and UHD resolutions.
- [x] Run applicable checks and packaging in the documented build container.
- [x] Deploy a working build using the required incremented version, frozen APK,
  fleet installation and coordinator workflow. Check devices and queue first;
  use a 4K-capable source for the specific UHD comparison.
- [x] Finish the current 0.1.199 tablet installation/check after connection recovery.
- [ ] Finish 0.1.201 installs on Cast2/Pixel/tablet after connection recovery and
  Cast2 UHD acceptance after personal use. Cast1 has 0.1.201 verified; Pixel/tablet
  remain on verified 0.1.200 and Cast2 on 0.1.199. See the
  [current deployment record](../testing/2026-12-03-4k-tester-failure-and-parity.md).
- [ ] Film each new TV and the LG with the API screen and stripe close-ups. Preserve
  original camera videos and note actual source/cable/settings differences in the
  evidence record. API output and screenshots alone do not measure panel pixels.
- [x] Respond to Lazada (Will confirmed on 3 December; exact attachments are not recorded).
- [ ] Record Lazada’s decision or follow-up after the response.

Implementation reuses the standalone/debug shared activity. The clock demonstration
is replaced by API text; the original pixel drawing and resolution backgrounds
are retained. Details includes the complete supported-mode objects, HDR values
and `Display.toString()`. Mode changes refresh values and surface recreation
retains the details screen. `task deploy VARIANT=tester` handles the standalone
package with its own catalog identity and the shared version/freeze workflow.

See the [implementation testing record](../testing/2026-12-01-4k-tester-api-information.md).
Submission of the videos remains with Will.


## Layout correction after the tablet capture · 1 December

The 2560 × 1600 tablet capture showed the details view fixed to the upper-left
1920 × 1080 area, leaving unused space below Back. Will requires the information
to fit at 1080p as well. Revise the details view to two columns: build/output/modes/HDR
on the left, raw product information/metrics/display object on the right. Remove
the duplicated summary and extra blank lines. Design and verify at 1920 × 1080;
let the details view fill the actual surface on larger displays. The pattern
screen retains its existing fixed content size and pixel geometry.

Each column may scroll only when the returned data actually exceeds its available
height. Remote Left/Right selects a column, Up/Down scrolls or returns focus to
Back at the boundary; short Back always restores the patterns. Verify the tablet's
full available height and the 1080p Cast1 layout with real screenshots before
acceptance. This applies the shared Cooper filter by eliminating unused space,
repeated information and unnecessary navigation while retaining access to long API
objects. The gallery's details screen is updated before implementation.

Final evidence: both columns fit at 1920 × 1080 on Cast1 and 2560 × 1600 on the tablet,
with neither column scrollable. Screenshots and installation outcomes are in the testing record.
