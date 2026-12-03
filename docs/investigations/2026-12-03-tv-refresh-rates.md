# TV refresh rates: evidence for the tester matrix

3 December 2026 · Primary-source research for the [mode-matrix plan](../plans/2026-12-03-4k-tester-mode-matrix.md).

The first proposed axes were a design selection, not researched coverage. This
record supplies the missing basis. A supported input timing, panel refresh rate,
content frame rate, VRR range and motion-processing score are different claims.
A matrix populated from Android modes describes the current source/display path.

## Documented families

| Rates | What the evidence establishes | Source |
| --- | --- | --- |
| 23.976, 24, 25, 29.97, 30, 50, 59.94, 60, 100, 119.88, 120 | UHDTV signal frame-frequency families, with fractional values expressed as 24/1.001, 30/1.001, 60/1.001 and 120/1.001. These are signal-format values, not a promise that every TV accepts every combination. | [ITU-R BT.2020-2, Table 2](https://www.itu.int/dms_pubrec/itu-r/rec/bt/R-REC-BT.2020-2-201510-I!!PDF-E.pdf), corroborated in [ITU-R BT.2246-9, Table 10](https://www.itu.int/dms_pub/itu-r/opb/rep/R-REP-BT.2246-9-2025-PDF-E.pdf). |
| 100, 120 | Actual HDMI input modes in Sony's BRAVIA documentation, conditional on model/format. Sony also documents exact fractional HDMI rates including 119.88 in its receiver's supported-format table; a receiver example is not itself a TV acceptance test. | [BRAVIA HDMI input specifications](https://pro-bravia.sony.net/samples-and-documentation/hdmi-inputs-spec-bz40j-bz35j-bz40h/), [Sony STR-AZ1000ES format table](https://helpguide.sony.net/ha/straz10/v1/en/contents/TP1000759530.html). |
| 144, 165 | Available high-refresh gaming-TV modes/features, rather than monitor-only assumptions. LG's comparison distinguishes its 120 Hz refresh-rate row from model-dependent VRR limits up to 144/165 Hz. | [LG gaming-TV comparison](https://www.lg.com/sg/tvs-soundbars/tv-buying-guide/gaming-tv/), [Samsung refresh-rate guide](https://www.samsung.com/ca/tvs/tv-buying-guide/what-is-refresh-rate-on-a-tv/). |
| 240 | Available on selected gaming TVs with conditions. TCL explicitly says Game Accelerator can trade resolution for higher refresh; its C7K sheet qualifies 240 Hz as up to 2K for gaming. Do not label 240 Hz as universally native 4K. | [TCL gaming explanation](https://us.tcl.com/pages/tvs-for-gaming), [TCL 55C7K specification](https://static-obg.tcl.com/content/dam/brandsite/region/australia/products/tv/c-series/c7k/downloads/55C7K_Specs.pdf). |
| 90 | Included because Will reports that the purchased TV advertises 90 Hz. This research did not find primary TV documentation establishing 90 Hz as a typical native-panel tier. That is an unresolved claim, not evidence that 90 Hz is impossible or that this TV cannot accept it. | User's report in this project; verify against Android-returned modes and suitable source/panel evidence. |

The 23.976/29.97/59.94/119.88 headings are decimal comparison labels; retain the
exact float returned by Android in details. The current LG/Cast2 evidence already
contains fractional modes, independent of this general research.

## What the test can establish

Google specifies Chromecast with Google TV (4K) at up to 4K HDR / 60 fps and the
HD model at up to 1080p HDR / 60 fps. That is the vendor's published video
capability, not an inventory of every possible Android mode. Consequently, a
missing 90/120 Hz mode while using a Chromecast does not independently establish
the physical TV's maximum refresh rate. [Google model comparison](https://support.google.com/chromecast/answer/12578818?hl=en).

Samsung distinguishes motion-rate terminology from refresh rate; TCL describes
resolution tradeoffs in its accelerated modes. Preserve those distinctions when
reviewing an advertised number. Neither the product's advertised 90 Hz nor an
Android mode alone measures physical refresh performance. [Samsung explanation](https://www.samsung.com/us/tvs/gaming-tvs/), [TCL explanation](https://us.tcl.com/pages/tvs-for-gaming).

VRR is not a list of fixed modes. It must not be expanded into invented matrix
checkmarks for every frequency in a range. HDMI's original 2.1 announcement
separately describes fixed formats such as 4K120/8K60 and variable refresh.
[HDMI Forum announcement](https://www.hdmi.org/download/pressfileid/59).

## Design decision

Use stable columns **23.976, 24, 25, 29.97, 30, 50, 59.94, 60, 90, 100,
119.88, 120, 144, 165 and 240 Hz**, plus **Other Hz** with exact values.
This is a compact comparison set grounded in the sources above plus the specific
90 Hz claim. It is not an exhaustive registry or a universal TV capability list.
Other rates and fractional variants remain visible, and all modes, IDs, alternative
rates and original strings remain accessible. Populate cells only from reported
mode records; do not infer support from these references, resolution tags, an
advertisement or a VRR range. A dash means **not reported**, not **unsupported**.

## Requested source-context styling

For exact Android Build manufacturer/model matches to Google Chromecast or
Chromecast HD, the matrix may dim an unreported column above the published
60 fps video specification. Label this as contextual video-spec information;
it is not a definitive HDMI-mode or TV-panel exclusion. API-reported higher-rate
modes override dimming. Unknown devices remain unclassified. Keep the columns
in place so comparing TV recordings does not require matching shifted axes.
