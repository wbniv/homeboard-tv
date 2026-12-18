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

## Verification

1. Test: an approved TV survives a new `ScreenApprovals` (process restart) as expired, with name and address and no token
   in what is saved.
2. Test: the cap, the oldest replaced, and a changed identity replacing the old entry.
3. Test: `ScreenFinder.merge` names a Cast row after the Homeboard TV at its address, keeps the Cast name in the detail,
   and leaves a lone Cast screen unchanged.
4. `task stream:check` and `task check` pass, English and Thai.
5. The page still fits 384 × 790 dp and 390 × 763 dp with two remembered TVs and two Cast screens.
6. Cast1: the cause is written here with the job IDs that show it; after any fix, an mDNS scan lists Cast1.
7. On the phone: scan Cast1 and Cast2, force-close the app, reopen: both are listed as expired; Cast2's row is named after
   the TV.

### Checklist

- [ ] Tests: steps 1–3 written and passing
- [ ] Baseline failures: `task check` on main before the change, recorded
- [ ] Generated files: mockups in the bundle, `.html` with same-name `.png`
- [ ] Real target: step 7 on the Pixel
- [ ] Evidence: Cast1 job IDs (step 6), test output (steps 1–5)
- [ ] Shared state restored: Cast1 and Cast2 left as found, apart from a deliberate fix
- [ ] Docs: this plan, and the add-a-screen plan's "Which screens can be added"
- [ ] TODO: the "Cast1 and Cast2 missing" item
- [ ] Commits: on main
- [ ] Cleanup: worktrees and branches removed

**Not verified:** (filled in as the work lands)
