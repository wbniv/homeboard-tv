# Second touch pass: implementation and acceptance

8 December 2026. Implements the [revised touch framework](../plans/2026-12-08-touch-interface-second-pass.md)
after Will rejected the button-led 0.1.211 presentation.

## Implementation

- Home/Apps destination bar or wide-window rail; Settings/Add utilities, page dots
  and bounded swipe paging. Pager interception direction-locks, cancels the native
  child's press, rejects vertical/canceled/multiple-contact gestures and excludes
  marked provider/collection surfaces and standard editable/seek/web controls.
  Assistive scroll actions and named page targets do not require a raw swipe.
- Scrollable, measured native cards with host-owned title and actions; content
  identity/settings and the original TV grid are retained. Touch order/page/size
  uses a separate bounded model, with explicit draft commit, rollback on failed
  writes and Undo. Malformed touch state is preserved and refuses arrangement.
- Dedicated drag handles, accessible before/after moves, size choices/resize
  gesture and page picker; Cancel/Done with dirty-draft Keep editing/Discard.
  Provider minimums gate offered sizes. Draft and picker query survive recreation.
- Searchable Add picker, explicit Add review, existing provider binding/config
  review and cancellation. Generic provider search preserves target indexes.
- Semantic settings categories and flat labeled rows; wide category/detail panes,
  compact contextual Back/Close header, inline reduced-motion switch, explicit
  current palette/opacity and TV grid scale. Existing value/source/wallpaper and
  platform commands retain their single implementation and save/Undo boundaries.
- Podcast library before setup; Add podcast offers Discover/Feed address;
  compact episode rows and overflow actions, queue, persistent transport and
  restored per-card show/scroll. Full-screen Restore stays outside scrolling.
  Paired-browser entry has accessible Discover/Feed tabs and unchanged approved
  session, publisher-preview and explicit subscription boundaries.

## Validation

The final focused 27-case run passed, including actual MainActivity navigation,
Back/Close/read-only and cancellation checks, provider/slider gesture ownership,
child-button cancellation, assistive paging, separate touch/TV layout and Undo.
The first full run passed 818/819; its only failure was the new screenshot fixture
trying to resize an attached Robolectric window. The corrected fixture detaches
and sizes the actual Android surface, verifies dimensions and renders it with
native graphics. It passed separately. These are **Android view fixtures, not
hardware screenshots**:

[Phone portrait](2026-12-08-touch-second-pass/390x844.png) ·
[phone landscape](2026-12-08-touch-second-pass/844x390.png) ·
[wide tablet](2026-12-08-touch-second-pass/1000x800.png) ·
[portrait tablet](2026-12-08-touch-second-pass/700x1000.png).

Production podcast component and the complete paired phone editor pass in both
Chromium and WebKit, including explicit subscription, retained input/error/retry,
device separation, English/Thai, 200% browser sizing and existing layout Apply/Undo.
The component checks use deterministic catalog/feed fixtures, not live audio.

The final numbered **0.1.214** run passed **822 Android tests in 113 suites**, with
zero failures/errors/skips. Android lint passed with **zero errors and 478 warnings**.
The matching release App Bundle passed container packaging (6m 25s), and the
debug APK passed assembly (1m 47s). All 675 frozen build inputs still match the
working source. The identical 0.1.214 APK is submitted to the normal fleet;
installation remains queued, not confirmed.
[Machine-readable results](2026-12-08-touch-second-pass/validation.json).
Final lifecycle review also preserves in-memory touch previews across pause/resume,
with a regression for explicit Cancel afterward; arrangement drafts also survive
recreation. Physical keyboard and TalkBack remain separate acceptance cases. Earlier
compilation found a duplicate local name; corrected before focused success. A
release-packaging run overlapped a resource rename and rejected stale R inputs;
its repeat passed before the final source correction. The matching 0.1.214 bundle
then passed separately; the earlier result is not used as final-artifact evidence.

The stronger wide-settings checks verify the selected section's actual body,
Back and recreation. They caught and corrected an initial implementation that
reopened Dashboard when another sidebar category was selected.

## Hardware boundary

Pixel reconnect J‑ca2cf024f9fb completed after Will reported ready. Tablet reconnect
J‑9774bdbd3644 reached the device but its owned cleanup failed with a blank ADB
error at `plugins/android/operations.py:425:adb`; the coordinator owner is handling
that concrete recovery failure. No raw transport or fence clear was used.
The earlier [hardware review](2026-12-08-touch-review.md) retains its failed job.
No new physical navigation, rotation, TalkBack or live podcast-polish pass is
claimed until the new APK is installed and its actual results reviewed.


The coordinator owner recommends attended physical touch with owned captures
until the injection failure is understood; Pixel impact is unknown. A phone
record submission with `touch_interactive: false` was refused because it selects
TV held-key input; Remote was also refused by the phone capability profile. Both
refusals occurred before job creation. The acceptance recipe now selects the
phone/tablet interactive session (`touch_interactive: true`); only capture and
finish are intended until the supported path is confirmed. No failed touch score
is replayed on another device, and a recipe is not evidence of an executed pass.
The 0.1.212 attempt passed 820 unit cases but lint rejected three API-28 heading
calls against minSdk 26. They now use the existing AndroidX ViewCompat helper;
0.1.213 included this fix and a separate wide-library/episode scrolling regression.
It installed and launch-verified on Pixel (J‑a1604b1f6a2d) before cancellation
arrived; its Cast1/tablet jobs were canceled. The final settings correction consumes
0.1.214. No lint suppression or baseline was added.

Pixel reconnect J‑d8d87e012854 later failed `transport-unavailable`. The endpoint
192.168.4.35:42903 was advertised but unverified. At that attempt the laptop's
route was direct over `wlp0s20f3` from 192.168.4.25; NetworkManager listed only
`eero-th` Wi-Fi and no active VPN connection. This does not identify the phone-side
cause. Seven coordinator artifacts were exported under the ignored diagnostics
directory; no new input or physical acceptance resulted.

## Frozen 0.1.214 deployment

APK SHA-256: `d516a4e33c4d658f4bfa19e7e6cc1df51acf9897b23f2a0d8b84307d60a10ac2`.
Release bundle SHA-256: `4a1e610fcfe50829444511b2698a39873a55b30f340ab21b0b2766b2d5e50b9c`.
Build inputs are frozen against base `0ce2baf` plus the explicitly recorded local
changes; the higher version alone is not the source provenance.

| Device | Install job | Observed result |
|---|---|---|
| Cast1 | J‑f9ec5b17a81b | Queued, waiting for connection; replaces five older queued Homeboard installs. |
| Pixel | J‑f70a6dc25dfb | Queued, waiting for connection. |
| Tablet | J‑46ea912e6a90 | Queued behind recovery-required / cleanup-unverified J‑9774bdbd3644. |

Will reported the Pixel unlocked. The subsequent owned reconnect
J‑d99513fdddfe still failed `transport-unavailable`, retaining the advertised but
unverified 192.168.4.35:42903 endpoint. Its seven artifacts were exported. The
current address on the phone's main Wireless debugging screen was requested; no
missing-discovery, pairing-loss, locked-screen or VPN diagnosis is inferred.

Will confirmed the main Wireless debugging address remains 192.168.4.35:42903.
Reconnect J‑7e307a443030 still failed `transport-unavailable`. The preceding
receipt's three connection attempts returned `connection refused` in approximately
0.13 seconds, with a healthy host tool and no device effects. The confirmed address
and receipts were sent to the coordinator owner for device-access/firewall review;
this is not evidence of pairing loss. Installation and touch acceptance remain queued.

The coordinator owner subsequently identified a host-side firewall timing race:
all three Pixel reconnect attempts ran while firewall policy still blocked access.
The fixed borrow delay (12 seconds) can expire before policy refresh runs. This
explains why a correct, advertised address returned connection refused. Coordinator
fix/rollout is in progress; no re-pair is requested. Resume the existing queued
0.1.214 install and physical acceptance after verified access.

Pixel install J‑f70a6dc25dfb subsequently connected and verified the exact 0.1.214
installed hash. Its terminal result is `install-foreground-changed`: installation
is verified, foreground preservation failed, cleanup was safe with no unresolved
effects. Fourteen artifacts were exported; no reinstall is needed.

## Attended 0.1.214 Pixel observation and swipe correction

Owned capture-only interactive record J‑44ec0db61c57 connected, reused the
verified installed APK and reached `interacting`. No injected touch score was
used. The actual display shows touch Home / All Apps navigation and one Home
page with no page dots. Will reports Android edge-Back arrows only and no
middle-screen swipe navigation. He subsequently confirmed the gear opens
Settings. Back/Close and podcast controls are not yet accepted.

Two independent defects were corrected: blank surfaces owning their touch stream
did not apply direction locking in onTouchEvent, and touchPage used TV page
bounds. The 22-case focused TouchNavigationTest run passed after those fixes.
The revised workflow additionally swipes from the final Home page to All Apps
and back from its grid, retaining the saved Home page. Its regression and full
checks run in the new numbered 0.1.215 deployment; no physical fix is claimed yet.
Updated design prototype checks/captures also passed.

Will confirmed Settings opens and its category Back/Close returns to Home on
Pixel 0.1.214. The owned session completed with safe cleanup, stay-awake off and
screen timeout restored/read back to 30 minutes; sixteen artifacts were exported.
Only frame/finish commands were used; physical touches were Will's. The second
frame was captured after returning to a scrolled Home, so its filename containing
`settings` is not proof of the settings screen itself. Swipe remains failed for
0.1.214; the user report is not replaced by the software checks.

The 0.1.215 full container run passed 825 Android tests with zero failures,
errors or skips; lint passed with zero errors and 478 warnings. This includes
blank-surface gestures, touch pages beyond the TV grid and final-Home-to-Apps
return. APK packaging/fleet submission follows; physical swipe acceptance on
the corrected APK remains pending.

0.1.219 touch resize correction passed 843 Android tests and lint, built and froze its APK, and verified matching source inputs. Cast1 J‑96659e107fe3 and tablet J‑711eab404f63 installed successfully; Pixel J‑59235fa474fc failed (see deployment receipt). The touch fix is installed on the tablet; its attended resize retest remains pending. [Machine-readable results](../testing/2026-12-08-touch-second-pass/resize-219.json).
