# Stream page: remembered TVs, one name per screen, and Cast1's missing Cast

**Status: approved by Will, 2026‑12‑18 ("yes, build both fixes and check cast1"); being built.**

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

## Verification

1. Test: an approved TV survives a new `ScreenApprovals` (process restart) as expired, with name and address and no token
   in what is saved.
2. Test: the cap, the oldest replaced, and a changed identity replacing the old entry.
3. Test: `ScreenFinder.merge` names a Cast row after the Homeboard TV at its address, keeps the Cast name in the detail,
   and leaves a lone Cast screen unchanged.
4. `task stream:check` and `task check` pass, English and Thai.
5. The page still fits 384 × 790 dp and 390 × 763 dp with two remembered TVs and two Cast screens.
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
7. On the phone: scan Cast1 and Cast2, force-close the app, reopen: both are listed as expired; Cast2's row is named after
   the TV.

### Checklist

- [ ] Tests: steps 1–3 written and passing
- [ ] Baseline failures: `task check` on main before the change, recorded
- [ ] Generated files: mockups in the bundle, `.html` with same-name `.png`
- [ ] Real target: step 7 on the Pixel
- [ ] Evidence: Cast1 job IDs (step 6), test output (steps 1–5)
- [ ] Shared state restored: Cast1 and Cast2 left as found, apart from a deliberate fix. Cast2: yes, inspects only. Cast1: **no**. Its receiver was force-stopped on purpose and has not restarted, so it waits for the restart in part 3
- [ ] Docs: this plan, and the add-a-screen plan's "Which screens can be added"
- [ ] TODO: the "Cast1 and Cast2 missing" item
- [ ] Commits: on main
- [ ] Cleanup: worktrees and branches removed

**Not verified:** (filled in as the work lands)
