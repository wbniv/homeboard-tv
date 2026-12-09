# Coordinator request: temporary app permission state for owned acceptance

9 December 2026 · Homeboard TV · request, not implemented

Homeboard needs a repeatable device check for location denial: with location
unavailable to Homeboard, a temperature widget must explain the failure and
allow a manually chosen city; after access is restored, requesting the nearest
city must work. The test must leave the user's original permission state intact.

Coordinator/client 0.1.382's reviewed Android workflow schemas do not expose a
temporary location-permission change combined with an interactive owned app
session. The existing app-diagnostics temporary settings and interactive touch
jobs address different parts of the problem; they do not establish a permission
transition. This request does not authorize direct device access or a permanent
permission change.

## Requested behavior

- For an explicitly selected registered package, Android user and allowlisted
  runtime permission group, record the original effective grants and relevant
  denial flags, then apply a requested temporary denied state in a bounded,
  admitted owned session. Report unavailable, restricted, unsupported or
  unobservable states explicitly; distinguish approximate and precise location.
- Support the normal app launch, owned touch/remote input, frame and evidence
  capture while the temporary state is in effect. Make transitions and observed
  effective state visible to the job owner. Do not capture unrelated apps or
  bypass Android's user-facing permission policy.
- On success, failure, cancellation or interrupted connection, restore and
  verify the original permission and denial flags where the platform permits.
  If exact restoration is impossible, refuse before mutation or retain a clear
  recovery obligation. Detect and preserve later user changes instead of
  overwriting them. Maintain normal foreground, personal-use and ownership gates.
- Exercise fresh denial and previously denied states only where they can be
  restored exactly; distinguish an app callback denial from a blocked system
  prompt. Do not claim a test of the system permission prompt from a synthetic
  callback alone.

## Acceptance example

On the Lenovo tablet, record Homeboard's prior coarse and fine permission state.
Temporarily deny location, open a temporary temperature tile, request the nearest
city and verify the failure message. Search and save a manual city, reopen the
tile and verify it persists. Restore the original permission state and verify it
by readback; where initially granted, verify nearest-city recovery as well. Clean
up the temporary tile. Cover already-denied, approximate-only, cancellation,
app departure and interrupted-connection cases without changing unrelated apps.

The separate [accessibility request](2026-12-09-coordinator-accessibility-acceptance-request.md)
covers scoped semantics and interactive screen-reader evidence. Permission
testing does not replace a live assistive-technology interaction.
