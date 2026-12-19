# Stream page: remembered TVs, one name per screen, and Cast1's missing Cast

**Status: approved by Will, 2026‑12‑18 ("yes, build both fixes and check cast1"). Parts 1 and 2 built and on main
2026‑12‑18; step 7 needs the phone; part 3 (Cast1) is with another agent.**

## Context

Will, 2026‑12‑18, on the stream page: "why aren't cast1 and cast2 in the list of other screens?" The list has two sources
([`ScreenFinder`](../../launcher/app/src/main/java/com/gathin/tvhome/ScreenFinder.java)):

1. **Homeboard TVs** this phone approved by scanning the code on the TV's top row. The approvals live only in memory
   ([`ScreenApprovals`](../../launcher/app/src/main/java/com/gathin/tvhome/ScreenApprovals.java)), so when Android ends the
   app (the Pixel was at 11 % battery), every scanned TV vanishes from the list without a word.
2. **Cast screens** found on the network with the Default Media Receiver selector. An mDNS scan of `_googlecast._tcp` from
   the host on 2026‑12‑18 got two answers: `192.168.4.27` "Project Room" (Cast2, `chromecast-test-02`) and `192.168.4.39`
   "kitchen" (the Nest). **Cast1** (`chromecast-test-01`, `192.168.4.61`) did not answer, so it cannot appear as a Cast
   screen at all. Cast2 appears, but only as "Project Room", with nothing tying it to the TV Will knows.

## Approach

```mermaid
flowchart TD
    A[Stream page opens] --> B[ScreenApprovals loads remembered TVs<br/>id, name, address; no token]
    B --> C[Each listed as expired]
    A --> D[MediaRouter finds Cast screens]
    C --> M{Same address?}
    D --> M
    M -- "TV ready" --> H[Homeboard row, playable]
    M -- "TV expired, Cast there" --> K[Cast row, playable,<br/>named after the TV]
    M -- "TV expired, no Cast" --> E[Expired row:<br/>scan the code again]
    M -- "Cast only" --> L[Cast row, Cast name]
    E -- "scan" --> H
```

### Mockups

The first step of the build draws them, in [the bundle](2026-12-18-stream-screens-remembered/), from the add-a-screen
mockups: the list after a restart (two remembered TVs, one with Cast at its address), a TV rescanned, and a lone Cast
screen, in English and Thai, at 384 × 790 dp. Nothing in the code changes before they exist.

[![After a restart Cast1 and Cast2 are listed as expired and Cast2 plays through Cast under its own name; Cast2 scanned again; a lone Cast screen](2026-12-18-stream-screens-remembered/screens-remembered.png)](2026-12-18-stream-screens-remembered/screens-remembered.html)
[![The same three states in Thai](2026-12-18-stream-screens-remembered/screens-remembered-th.png)](2026-12-18-stream-screens-remembered/screens-remembered-th.html)

### 1. Remember approved TVs, never their keys

- Save, for each TV the phone has approved: its TV id, name and network address, and when it was last approved. Never
  the token; the class comment "never put tokens in saved UI state" stays true.
- On start, every remembered TV is listed as **expired** (the token is gone), with the existing words "Approval expired.
  Scan the QR code on its top row again." Scanning it again makes it ready, as today.
- Keep at most `StreamScreens.MAX_SCREENS` remembered TVs; a new approval replaces the one used longest ago. A TV whose
  scan reports a different identity replaces the old entry for that address.
- Where an expired TV and a Cast screen share an address, the Cast row stays playable (today's merge rule), and takes the
  TV's name (part 2).

### 2. One name per screen

- When a Cast screen has the same address as a known Homeboard TV, its row uses the Homeboard TV's name. If the Cast name
  differs, it follows in the row's detail line: "Cast · Available · Project Room". A Cast screen with no Homeboard TV
  keeps its Cast name.
- The row states already drawn in [the add-a-screen mockups](2026-12-17-add-screen-while-streaming/screen-states.png) are
  reused; no new row layout.

### 3. Why Cast1 does not announce Cast

Find the concrete cause through the coordinator: whether the Cast receiver (`com.google.android.apps.mediashell`) is
installed, enabled and running on Cast1, compared with Cast2; Cast1's Chromecast built-in setting; whether a coordinator
tester mode or Homeboard turned it off. Fix it where the cause is in Homeboard; where it is a device setting or in the
coordinator, record the cause and the single step needed.

**Found, 2026‑12‑18 (evidence in Verification step 6).** The cause is in Google's Cast receiver on Cast1, not in
Homeboard, a setting or the coordinator:

- The receiver is installed, enabled and was running (`cast_core` pid 23056), the same version as on Cast2
  (508210640); only `com.google.android.tvrecommendations` is disabled, on both TVs. Cast settings are the default
  ("While casting"), and Google TV has no discovery switch. HDMI and CEC read the same as on 2026‑12‑11, when discovery
  worked.
- What was off was the receiver's **discovery**, not the receiver. Cast2 logs `SSDP packets sent for 30 seconds` every
  30 s and answers mDNS for `_googlecast` and `_googlezone`. Cast1 logged no SSDP line, and its 5‑minute metrics showed
  Cast V2 traffic on port 8009 and no `Cast.Discovery.Mdns.*` counters at all. The last time Cast1 logged mDNS traffic
  was 2026‑12‑11 18:40 (receiver pid 14057). By 2026‑12‑16 09:40 (pid 4325) it had stopped. Cast1 has not rebooted
  since 2026‑12‑08, but its receiver restarted at least four times in that time (pids 14057, 18209, 18946, 4325, 23056),
  and at least one restart came back without discovery. What made the restarted receiver skip discovery is **not
  known**. Two things would show it: the receiver's start-up log (an inspect keeps only the last 1,000 log lines) and
  `dumpsys activity services com.google.android.apps.mediashell`. The coordinator reads neither.
- Homeboard is not involved. It never touches the receiver, settings that Cast uses, or other apps' processes. Cast1's
  Home button opens Google TV, not Homeboard, which was last opened 18 hours before the check. The coordinator writes no
  setting that Cast uses either.
- **Experiment, and Cast1's state now.** At 12:23:43 UTC the receiver was force-stopped from Settings → Apps → Google
  Cast, to see whether a fresh start brings discovery back. It did not come back at all: the inspect that followed has
  no `cast_core` or `mediashell` line. Pressing Home and opening Settings → System → Cast, the Google Home panel and the
  Audio output panel did not start it either. A force-stopped app gets no broadcasts until something starts it
  explicitly. Before the experiment, Cast1 had a running receiver that did not announce. After it, Cast1 has no running
  receiver.
- **The one step needed:** restart Cast1 (`task chromecast:readd DEVICE=chromecast-test-01 REBOOT=true`, or Settings →
  System → Restart), then run the mDNS scan. The reboot may turn off Wireless debugging, and turning it back on needs
  Will at the TV, so this waits for his go-ahead. If Cast1 announces after a fresh boot, the fault is the receiver's own
  restart path. A later fix for that could live in Homeboard: binding `CastReceiverService`, as
  [cleanyourtv's notes](../../vendor/cleanyourtv-cleanup/docs/TROUBLESHOOTING.md) describe. That is a separate decision.
- **The restart has not happened yet (found 2026‑12‑18T23:31Z).** Job J‑6572b8c89c9a, which was meant to restart Cast1,
  was an ordinary readd: its events show no `rebooting-device` or `awaiting-device-boot` phase, its `commands.json` is
  empty and its receipt has no reboot record. The inspect after it (J‑52964963c0f9) reads an uptime of 963,539 s,
  so Cast1 last booted at about 2026‑12‑07T19:51Z. Cast1 connects over TLS Wireless debugging, and the coordinator
  refuses `REBOOT=true` on a TLS device unless `ACK_WIRELESS_DEBUG_LOSS=true` comes with it
  (`scripts/wf_device/service.py` in the coordinator, the `readd` admission check), so an accepted job without that
  flag cannot have carried a reboot. The two scans after it therefore show the receiver still stopped by the
  12:23:43 force stop, not a fresh boot without discovery; that inspect has no `cast_core`, `mediashell`, mDNS or SSDP
  line in its 1,172 log lines. The step is unchanged: `task chromecast:readd DEVICE=chromecast-test-01 REBOOT=true
  ACK_WIRELESS_DEBUG_LOSS=true` (Will has approved a restart), an inspect within a few minutes of `ready` for the
  receiver's start-up log, then the mDNS scan.

### As built (parts 1 and 2, 2026‑12‑18)

- The remembered list is a JSON array in the app's `screen_approvals` preferences: `id`, `name`, `address`, `port` and
  `approved` (wall-clock milliseconds). `StreamActivity.onCreate` hands the store to `ScreenApprovals.remember`, which
  lists each entry as expired; a record that does not parse or is not on the local network is skipped.
- Room is made when a new TV is scanned and the list is full, not when its approval comes back: the TV approved longest ago
  that is not ready now is dropped. The in-memory list already had this cap, and a scan that then fails still costs the
  oldest entry. When every listed TV is ready, the scan is refused as before.
- A different TV answering at a remembered TV's address replaces it once its own approval comes back.
- One name per screen reaches past the list: a Cast screen added under the Homeboard TV's name plays under that name in
  the Screens card too (`ScreenFinder.target`).
- **Superseded 2026‑12‑19 by [the pairing plan](2026-12-19-prefer-homeboard-pairing.md), part 5.** A TV scanned from the
  app is now paired and renewed with no scan, so it is listed as checking, then ready, not expired. The merge rule follows
  that plan's table: a paired TV being checked is a Homeboard row with its Cast screen behind it; not open, removed, never
  paired and a different TV leave the Cast row, which says why ("Cast · Scan its code to use Homeboard" replaces
  "Cast · Available · Project Room" for a TV never paired).

## Verification

1. Test: an approved TV survives a new `ScreenApprovals` (process restart) as expired, with name and address and no token
   in what is saved.

    ```
    $ task stream:check   # on the branch merged with main, 2026‑12‑18, JUnit XML for ScreenApprovalsTest
    ScreenApprovalsTest: tests=10 failures=0 errors=0
       ok   anApprovedTvOutlivesTheProcessAsExpiredWithoutItsToken
       ok   unreadableRecordsAreSkippedAndTheRestRestored
       ok   forgettingATvForgetsItAfterARestart
    ```

    **PASS.** The saved JSON is checked to hold id, name, address and approval time and neither the token nor a `token` key.

2. Test: the cap, the oldest replaced, and a changed identity replacing the old entry.

    ```
       ok   atMostEightAreRememberedAndANewApprovalReplacesTheOldest
       ok   aDifferentTvAtAnOldAddressReplacesIt
    ```

    **PASS.**

3. Test: `ScreenFinder.merge` names a Cast row after the Homeboard TV at its address, keeps the Cast name in the detail,
   and leaves a lone Cast screen unchanged.

    ```
    ScreenFinderTest: tests=5 failures=0 errors=0
       ok   aCastRowIsNamedAfterTheHomeboardTvAtItsAddress
       ok   aCastNameLikeTheTvsIsNotRepeated
       ok   anApprovedHomeboardTvHidesItsOwnCastScreen
       ok   withoutApprovalTheCastScreenStands
       ok   twoDifferentTvsBothStay
    ```

    **PASS.**

4. `task stream:check` and `task check` pass, English and Thai.

    ```
    $ task stream:check
    BUILD SUCCESSFUL in 2m 40s
    exit 0
    stream:check suites 33 tests 291 failed 0
    $ task check
    Ran 7 tests in 0.100s / OK          (calendar:check)
    Ran 7 tests in 0.183s / OK          (cleanup:check)
    Ran 71 tests in 76.567s / OK        (test_deploy.py)
    > Task :app:lintDebug
    BUILD SUCCESSFUL in 5m 13s
    exit 0
    task check: suites 175 tests 1328 failed 0
    ```

    **PASS.** Thai is covered by the page tests in step 5 and the new string in `values-th`.

5. The page still fits 384 × 790 dp and 390 × 763 dp with two remembered TVs and two Cast screens.

    ```
    StreamPageLooksTest: tests=5 failures=0 errors=0
       ok   rememberedTvsAndCastScreensFitThePhone
       ok   rememberedTvsAndCastScreensFitAnIPhone12
       ok   oneOrTwoScreensFitThePhoneWithoutScrolling
       ok   oneOrTwoScreensFitAScreenTheSizeOfAnIPhone12
       screen list, iphone12, en, 2 remembered TVs and 2 Cast screens: needs 374 dp of 763
       screen list, iphone12, th, 2 remembered TVs and 2 Cast screens: needs 382 dp of 763
       screen list, phone, en, 2 remembered TVs and 2 Cast screens: needs 373 dp of 790
       screen list, phone, th, 2 remembered TVs and 2 Cast screens: needs 382 dp of 790
    ```

    **PASS.** The list after a restart (Cast1 expired, Cast2 through Cast as "Cast · Available · Project Room", kitchen)
    fits both sizes in both languages; the test also checks each row's words. The stream page itself is unchanged and its
    existing fit tests still pass. Drawings: `launcher/app/build/reports/stream-page/*-remembered.png`.

6. Cast1: the cause is written here with the job IDs that show it; after any fix, an mDNS scan lists Cast1.

    Coordinator jobs, all read-only inspects except the two Remote sessions:

    | Job | Device | What it shows |
    | --- | --- | --- |
    | J‑4aeabaa2db15 | Cast1 | receiver installed for users 0 and 10; `cast_core` pid 23056 running; no SSDP or mDNS lines |
    | J‑161781f6472b | Cast1 | disabled packages: only `tvrecommendations`; still no SSDP or mDNS lines |
    | J‑22ca125ea0d2 | Cast2 | the same disabled list; `SSDP packets sent`, `MdnsAppFilter: Done announcing.` (it failed only on `foreground-changed-during-observation`, Will's personal use) |
    | J‑89257fe71b69 (saved in `docs/diagnostics/`) | Cast1, 2026‑12‑11 | pid 14057: `Cast.Discovery.Mdns.Request.In=21`, `Response.Out=21`, SSDP every 30 s |
    | J‑2944268c932a (saved in the coordinator's `docs/diagnostics/`) | Cast1, 2026‑12‑16 | pid 4325: a 300 s summary with `CastV2.Transport.Accept=15` and no `Cast.Discovery` line |
    | J‑2f35b0461cf9, J‑2a7b3738f613 | Cast1 | Remote: Cast settings at their defaults; force stop of Google Cast at 12:23:43 UTC; Home, Cast settings, Google Home and Audio output did not restart it; both sessions ended with no unresolved effects |
    | J‑e952fd373b4d | Cast1 | after the force stop: no `cast_core` or `mediashell` line in the log |
    | J‑6572b8c89c9a | Cast1, 2026‑12‑19 | restart approved by Will (`readd REBOOT=true`, 06:2x +07:00); came back `ready` with Wireless debugging still on, **but did not reboot**: no reboot phase, no commands, no reboot record (it was submitted without `ACK_WIRELESS_DEBUG_LOSS=true`, which a TLS device needs for `REBOOT=true` to be accepted) |
    | J‑52964963c0f9 | Cast1, 2026‑12‑18T23:29Z | uptime 963,539 s, last boot about 2026‑12‑07T19:51Z; no `cast_core`, `mediashell`, mDNS or SSDP line in 1,172 log lines; `mediashell` 508210640 still installed |

    **Correction, 2026‑12‑18T23:31Z: there was no restart** (J‑6572b8c89c9a and J‑52964963c0f9 above; Cast1's uptime is 11 days). The paragraph below was written believing there had been one. Cast1 still has the receiver that was force-stopped at 12:23:43, so these scans say nothing about a fresh boot; the start-up log cannot be read because no start-up happened. A third scan at 2026‑12‑18T23:33:38Z matched them:

    ```text
    2026-12-18T23:33:38Z mDNS responders for _googlecast._tcp.local, _googlezone._tcp.local, _services._dns-sd._udp.local over 8 s
    192.168.4.27   multicast and unicast PTR _googlecast._tcp.local  Chromecast-5e305387266b84a6639e50805d1f…
    192.168.4.39   multicast and unicast PTR _googlecast._tcp.local  Google-Nest-Hub-Max-14cbd06fa0d2a5e5b82…
    192.168.4.61
      multicast PTR  _services._dns-sd._udp.local   _androidtvremote2._tcp.local
      unicast   PTR  _services._dns-sd._udp.local   _adb-tls-connect._tcp.local
    ```

    (The 192.168.4.27 and .39 lines are abridged from their full PTR, SRV and TXT records; .61 is complete.)

    After what was taken for a restart, two mDNS scans from the host (`mdns2.py`, 8 s each, 2026‑12‑18T23:24:45Z and about 23:27Z, 2 and 4 minutes after `ready`) saw 192.168.4.61 answer only `_androidtvremote2._tcp` and `_adb-tls-connect._tcp`, with **no `_googlecast`**; Project Room (192.168.4.27) and kitchen (192.168.4.39) announced as before. `cast-receiver-status` is not supported for Cast1's enrollment. ~~**Still FAIL after a fresh boot**, so the cause is not only the receiver's restart path: either the receiver does not start at boot on Cast1, or it starts without discovery.~~ (Withdrawn: there was no boot, see the correction above.) The receiver's start-up log is inside the last 1,000 lines only shortly after a boot; reading it is the next step after a real restart. **Still FAIL**, and still waiting on the restart.

    mDNS scan before the experiment (`~/tmp/cast1-cast/mdns2.py`, which queries both unicast and multicast and keeps
    every record):

    ```text
    2026-12-18T12:04:44Z mDNS responders for _googlecast._tcp.local, _googlezone._tcp.local, _services._dns-sd._udp.local over 8 s
    192.168.4.27
      multicast PTR  _googlecast._tcp.local    Chromecast-5e305387266b84a6639e50805d1f06c2._googlecast._tcp.local
      multicast TXT  Chromecast-5e305387…      id=5e305387266b84a6639e50805d1f06c2 md=Chromecast fn=Project Room st=1
    192.168.4.39
      multicast PTR  _googlecast._tcp.local    Google-Nest-Hub-Max-14cbd06fa0d2a5e5b8260acf6c04a1e4._googlecast._tcp.
    192.168.4.61
      multicast PTR  _services._dns-sd._udp.local   _adb-tls-connect._tcp.local
      multicast SRV  adb-2628105GN0GT7C-wwfiSB._adb-tls-connect._tcp.local   46401 Android-2.local
      unicast   PTR  _services._dns-sd._udp.local   _adb-tls-connect._tcp.local
    ```

    Cast1 answers mDNS for ADB only and lists no `_googlecast` or `_googlezone` service. Scans every 5 s from 12:23:55
    to 12:34:48 UTC, after the force stop: `.61 not announcing` every time.

    **FAIL:** the cause is found, but there is no fix. Cast1 does not announce Cast, and its receiver is now stopped
    until the restart above.

    **Real restart, 2026‑12‑19 (PASS).** The two earlier "restarts" never rebooted Cast1: `Taskfile.chromecast.yml` did not pass `REBOOT` or `ACK_WIRELESS_DEBUG_LOSS` through to the coordinator client (it reads `WF_CC_REBOOT` and `WF_CC_ACK_WIRELESS_DEBUG_LOSS`), so both jobs ran as plain readds. With the two lines added, `task chromecast:readd DEVICE=chromecast-test-01 REBOOT=true ACK_WIRELESS_DEBUG_LOSS=true` rebooted it (the coordinator then reported "reboot requested; boot unverified", with Wireless debugging off as expected). The mDNS scan at 2026‑12‑19T01:19:58Z:

    ```
    192.168.4.61
      multicast PTR  _googlecast._tcp.local   Chromecast-HD-fb08c33bdc627f9a28b1ad13857b2ae8._googlecast._tcp.local
      multicast TXT  Chromecast-HD-fb08c33b…  id=fb08c33bdc627f9a28b1ad13857b2ae8 md=Chromecast HD fn=Bedroom TV
      unicast   SRV  fb08c33b-…._googlezone._tcp.local  10001
    ```

    Cast1 announces `_googlecast` and `_googlezone` again, as "Bedroom TV". **PASS.** A fresh boot brings discovery back, so the fault was the receiver's own restart path (pids 14057 → 4325 lost discovery without a reboot), not a setting. Whether it comes back on its own after a later receiver restart is not known; the next occurrence needs the receiver's start-up log.
7. On the phone: scan Cast1 and Cast2, force-close the app, reopen: both are listed as expired; Cast2's row is named after
   the TV.

### Checklist

- [x] Tests: steps 1–3 written and passing (`ScreenApprovalsTest`, `ScreenFinderTest`), and step 5 (`StreamPageLooksTest`)
- [x] Baseline failures: `task check` on main before the change, recorded: none; `BUILD SUCCESSFUL in 11m 23s`, exit 0 (2026‑12‑18, at `08eefdb`)
- [x] Generated files: mockups in the bundle, `.html` with same-name `.png` (`dev/plan-mockup-check.cjs`: PASS, 214 979 bytes)
- [ ] Real target: step 7 on the Pixel
- [ ] Evidence: Cast1 job IDs (step 6), test output (steps 1–5): steps 1–5 recorded; step 6 recorded, FAIL until Cast1 is restarted
- [ ] Shared state restored: Cast1 and Cast2 left as found, apart from a deliberate fix. Cast2: yes, inspects only. Cast1: **no**. Its receiver was force-stopped on purpose and has not restarted, so it waits for the restart in part 3. Parts 1–2 touched no device
- [x] Docs: this plan, the add-a-screen plan's "Which screens can be added", and [the how-to](../how-to/stream-from-phone.md)
- [x] TODO: the "Cast1 and Cast2 missing" item
- [x] Commits: on main (parts 1–2)
- [x] Cleanup: worktrees and branches removed (parts 1–2)

**Not verified:** step 7 on the Pixel (scan Cast1 and Cast2, force-close, reopen); step 6 after Cast1's restart (part 3). No phone build carries parts 1–2 yet: no version bump or deploy was made.
