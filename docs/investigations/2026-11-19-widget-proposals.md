# Seven widget implementation proposals

[Open the visual review index](2026-11-19-widget-proposals/index.html).

Reviewed 8 December 2026 against the native widget picker and implementation plans.
These are exploration candidates, not a newly approved implementation order.

| Future widget | Intended use | Dependency / scope |
|---|---|---|
| [Tasks and chores](2026-11-19-tasks-and-chores-widget.md) | Assignments, recurrence and completion history | Share editing infrastructure with notes, with separate records. |
| [Personal agenda](2026-11-19-personal-agenda-widget.md) | Personal appointments alongside holidays | Extend the Calendar repository; validate a personal-event source. |
| [Temperature & humidity](2026-11-19-temperature-and-comfort-widget.md) | Heat, humidity and feels-like conditions | Reuse Rain location and request caching; validate source coverage. |
| [Commute and transit](2026-11-19-commute-and-transit-widget.md) | When to leave and useful departures | A usable local data source must be established first. |
| [Energy and solar](2026-11-19-energy-and-solar-widget.md) | Household consumption and generation | Optional integration requiring real household measurements. |

## Work that has moved beyond the original ideas

- **Household noticeboard is implemented**, with physical acceptance pending. One local list is the starting point; icons belong to widgets. See the [guide](../how-to/noticeboard.md) and [implementation plan](../plans/2026-12-08-noticeboard-and-widget-appearance.md).

- **Timers and one-off alarms are implemented.** Use the [current guide](../how-to/timers-and-alarms.md) and [implementation plan](../plans/2026-11-19-cooking-timers.md). The [original countdown proposal](2026-11-19-countdowns-and-timers-widget.md) retains stopwatch and occasion-countdown ideas as follow-ons; it is not the current alarm contract.
- **Trello has an implementation**, with live integration acceptance still open. See its [plan](../plans/2026-11-23-trello-board-widget.md).
- **Native podcasts are implemented**, with attended tablet playback evidence and broader acceptance pending. See the [guide](../how-to/podcasts.md) and [plan](../plans/2026-12-07-native-podcast-widget.md).
- **Groceries are implemented**; purchase check-off and away-from-home sync remain future work. See the [guide](../how-to/groceries.md).
- **External podcast controllers are retired.** Their apps and Homeboard configuration were cleaned up; coordinator staged-APK GC remains separate. Keep the [adoption lessons](2026-12-07-android-widget-adoption-lessons.md) and [retirement evidence](../testing/2026-12-07-retire-podcast-apps.md), rather than reopening provider-specific adaptation.

Each proposal includes an embedded size/full-screen/phone mockup and workflow
diagram, browser previews, domain-specific data rules, implementation stages and
container/browser/physical screenshot acceptance. All values are illustrative.
The proposals do not change the current default dashboard.

[Preview verification](2026-11-19-widget-proposals/preview-verification.json):
all seven desktop/phone mockups and rendered proposals were checked in the browser
container. These are design previews, not implemented-widget/device evidence. Their recommended TV grid sizes also predate the separate touch layout; consult the [current touch design](../plans/2026-12-08-touch-interface-second-pass.md) before implementing them.
