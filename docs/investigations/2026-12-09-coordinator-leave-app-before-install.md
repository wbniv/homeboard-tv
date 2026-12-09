# Coordinator request: leave a foreground app before installing on a tablet or phone

9 December 2026 · Homeboard TV · request, not implemented

A background install appropriately refuses to replace the app currently in the
foreground. For an authorized test session, provide a coordinator-owned way to
move a phone or tablet away from a specified app and leave the resulting screen
in place long enough for the subsequent install, without changing the default
launcher or bypassing personal-use and ownership rules. It could be an explicit
foreground handoff, or a reviewed install workflow with an opt-in handoff and
clear before/after evidence. Preserve cancellation and cleanup semantics and
report failure if Home resolves back to the target app. Don't auto-disrupt a
person's active use.

## Evidence

On the Lenovo tablet, install J‑30cad3030658 refused `install-over-foreground`.
An admitted `phone-input ACTION=home` job J‑9892c46bc66c sent `KEYCODE_HOME`,
but its cleanup relaunched `net.biohack.homeboard.debug` as the previous
foreground. Retrying the frozen APK in J‑0fda6bbc016f again refused
`install-over-foreground`. Its coordinator receipt and cleanup commands are in
`docs/diagnostics/temp-home-retry/` in the Homeboard workspace. The action
itself worked; restoration defeated the intended handoff. A previous Home job
appeared to work because its original foreground was already Android Home.
The TV Remote Home/Close flow exists, but `remote-start` is unsupported for this
tablet profile.

Acceptance: start with target app foreground on an awake, unlocked tablet;
perform the explicitly authorized handoff; verify the target is no longer
foreground after cleanup; install one exact frozen APK without resetting data;
verify cleanup, provenance and ownership. Also test default Home resolving to
the target, an unavailable Home destination, personal-use gating, cancellation,
recovery, and preserving any intervening user action. Do not claim a successful
handoff from the keyevent alone.
