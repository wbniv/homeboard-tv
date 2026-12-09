# Coordinator request: accessibility inspection during an owned app session

9 December 2026 · Homeboard TV · request, not implemented

Provide a reviewed, package-scoped way to inspect accessibility semantics and
exercise an app while temporary accessibility settings are active in the same
owned device session. Homeboard needs to verify that a temperature widget
announces its location, current readings and trend context, and that the
full-screen view and Restore action remain discoverable and operable at larger
text sizes and with a screen reader.

Existing capabilities already cover part of this: app-diagnostics can temporarily
set font scale, launch an app, capture a screenshot, and restore the original
setting. On the Lenovo tablet J‑de914f3f98cb did so successfully at 2.0. Existing
interactive touch and frame capture also work in separate owned jobs. Do not
replace or duplicate those capabilities. The reviewed `record` schema has no
settings field; the app-diagnostics settings/capture job does not expose an
interactive touch session or an app-scoped semantic tree. Thus a single static
screenshot cannot establish focus order, accessible names, or Restore operation
at the selected scale. This is an inspected workflow gap, not a claim that every
accessibility test requires coordinator automation.

## Requested outcome

- In an admitted, bounded session, optionally apply reviewed settings such as
  font scale, verify the applied value, launch the registered app, and provide
  existing frame and touch/remote actions while the setting remains active.
- Provide an explicitly requested, package-scoped semantic snapshot or equivalent
  evidence of focusable nodes, roles, names, bounds and current accessibility
  focus; distinguish unavailable or partial data. Avoid collecting content from
  other apps or password fields, and retain evidence privately. If screen-reader
  announcements cannot safely be observed, say so instead of inferring speech
  from a node label.
- Restore the exact prior setting and foreground on completion, failure or
  cancellation, without overriding a later user change. Keep ownership, personal
  use, user/profile and interrupted-contact protections intact.
- Expose the same contract through the normal coordinator interfaces, report
  capability/refusal explicitly, and document what is and isn't evidence of a
  real assistive-technology interaction.

Acceptance: on an awake, unlocked tablet, start the target app at 200% text;
inspect the widget's accessible node, open it, inspect and activate Restore,
and verify the original page and exact prior font setting. Exercise unavailable
accessibility root, user intervention, cancellation, app departure and recovery.
A live screen-reader test remains necessary for spoken output and gestures.
