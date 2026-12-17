# Watch together, step 1: measure before building

## Context

The [watch-together design](../investigations/2026-12-17-watch-together.md) rests on things nobody has measured. This plan measures them with throwaway code, so that we find out cheaply if one of them is wrong.

Will, 2026‑12‑18: "you should totally consider bittorrent magnet links to distribute to/within group". That adds a third way to move the video, and this plan compares all three.

**What each result decides:**

| Question | If yes | If no |
| --- | --- | --- |
| 1. Can Cast1 play and jump in a video that arrives in pieces over the internet? | Continue | Stop. TVs need a different player or a full download, and Cast1 has no room for one |
| 2. Do a TV and two browsers stay within 0.5 s of each other? | Keep the design's correction values | Adjust them once. If they still drift past 1 s, stop |
| 3. Can you hear a 5% speed change? | Use smaller changes, or rare jumps | Keep 5% |
| 4. Can browsers pass pieces to each other fast enough, between real homes? | "Friends pass it on" is the way to host without storage | Passing through the service is the only way without storage |
| 5. Does passing through fit Cloudflare's free plan with four viewers? | $0 a month | $5 a month, or storage required |
| 6. How fast can Will's home upload? | At 7 Mbit/s or more, a 5.2 Mbit/s episode can start at once | Such episodes must be sent early |

## Approach

One small test service, one bare web page and one debug screen in the Homeboard app. All of it is deleted or stays debug-only. Nothing from here goes into the product without being rewritten.

```mermaid
flowchart LR
  F["Test video<br/>10 minutes, about 5 Mbit/s<br/>time on the picture, a beep every second"]
  subgraph W["Test service on Cloudflare"]
    C["Clock and log"]
    R["A: from R2"]
    M["B: passed through memory"]
    I["C: introduces browsers"]
  end
  F --> R
  F --> M
  F -->|"browser to browser"| B1
  R --> B1["Browser 1"]
  R --> T["Cast1"]
  M --> B1
  M --> T
  B1 <-->|"C: pieces"| B2["Browser 2<br/>on another network"]
  I -.- B1
  I -.- B2
  C <--> B1
  C <--> B2
  C <--> T
```

**Files:**

| Where | What |
| --- | --- |
| `probes/watch/service/` | The test service: a Worker and a Durable Object, with no account names or addresses in it |
| `probes/watch/page/` | The bare page: pick a route, join, see the numbers. WebTorrent comes from a pinned version, with public trackers turned off |
| `probes/watch/Dockerfile` | Node, Cloudflare's tool and Chrome, so nothing is installed on the desktop. It gets an entry in the container registry |
| `launcher/app/src/debug/…/WatchProbeActivity.java` | Plays an address through `VideoEngine`, follows the service's clock with `setRate` and `seekTo`, and logs `HB_WATCH_PROBE` lines. It is modelled on `StreamPlaybackProbeActivity` |
| `probes/watch/report.py` | Turns the logs into the tables below |

**The test video** reuses the idea in `dev/stream-fixture.sh`, which arrives on `main` with the streaming rewrite. Two versions: index at the start, and index at the end.

**How "apart" is measured.** Every second, each player logs its position and its estimate of the service's clock. The report compares them. Because a player could report a position it isn't showing, captures of the picture, with the time drawn on it, check the log.

**Order:** cheapest first, and each part can end the work.

```mermaid
flowchart TD
  P1["Part 1: on the desktop<br/>service and browsers, slowed networks"] --> G1{"Do routes A, B and C<br/>work at all?"}
  G1 -->|"a route fails"| D1["Drop that route"]
  D1 --> P2
  G1 -->|"yes"| P2["Part 2: Cloudflare and Cast1"]
  P2 --> G2{"Does Cast1 play, jump<br/>and keep step?"}
  G2 -->|"no"| STOP["Stop, and tell Will"]
  G2 -->|"yes"| P3["Part 3: different networks<br/>and by ear on the tablet"]
  P3 --> R["Results go into the design"]
```

**Part 1 needs nobody.** Four browsers run in containers, each with its own simulated home router and speed. One run blocks direct connections, to see what a home that can't connect experiences.

**Part 2 needs one thing from Will:** a Cloudflare key made only for this project, allowed to manage Workers, R2 and the relay. It is kept outside the repository. Cast1 is used through the coordinator as usual.

**Part 3 needs a second network.** The Pixel on mobile data is the first one, when it is reachable. A friend opening the page at home is better evidence, and is Will's choice.

There are no mockups, because only testers see the page and the debug screen. They show numbers and a video.

## Cost

| Item | Expected |
| --- | --- |
| Workers and Durable Objects, free plan | $0. Over the daily limit it stops instead of billing, and that is one of the answers |
| R2, under 1 GB for a few days | $0 if the account's 10 GB free part has room, otherwise about $0.02 |
| Relay, under 20 GB | $0, within the free 1,000 GB a month |
| Mobile data on the Pixel | Up to 400 MB a run |

## Out of scope

Nothing new is deferred here. Groups, invitations, schedules and show tracking are later steps of the [design's build order](../investigations/2026-12-17-watch-together.md#build-order), and so is a TV that passes pieces on.

## Verification

1. Part 1: run the three routes with four browsers, each limited to 10 Mbit/s up. Record the time to first picture, stalls, and bytes each browser sent and received.
2. Part 1: repeat route C with friends limited to 0, 2 and 5 Mbit/s up, and compare with the design's best possible times.
3. Part 1: repeat route C with direct connections blocked, first without the relay and then with it. Record what the viewer sees.
4. Part 1: confirm that route C contacts only the test service and the other browsers, by listing every address the containers contacted.
5. Part 2: on Cast1, play each version of the video through routes A and B. Jump to 2:00, 8:00 and back to 0:30. Record the time to picture after each jump. Pass: every jump shows a picture within 5 s.
6. Part 2: play 10 minutes on Cast1 and two browsers with four pauses. Pass: 95% of the samples are within 0.5 s, and every pause lands within 1 s.
7. Part 2: four viewers on route B for 10 minutes. Record processor time, memory, errors and requests from Cloudflare's own figures.
8. Part 2: send 200 MB from Will's home three times at different hours. Record the upload speed.
9. Part 3: route C between Will's home and a second network. Record whether they connected directly, the speed, and the relay's share.
10. Part 3: on the tablet, play speech and music at 95%, 100% and 105%. Record the sound and compare pitch, then ask Will to listen once.
11. Write the results into the design, and change its recommendation wherever they disagree with it.

### Checklist

- [ ] **Steps recorded.** Every numbered step above has its raw output and a PASS/FAIL.
- [ ] **Tests.** Added or updated, then run where the project runs them (its container, its CI). Record the command and the counts.
- [ ] **Regression guard.** A fixed bug gets a test that fails before the fix and passes after.
- [ ] **Baseline failures.** Name any failure that already existed before the change, so nobody takes it for a new one.
- [ ] **Generated files fresh.** Run the generator's `--check` or rebuild from a clean tree. Any drift is recorded and its cause is either explained or filed.
- [ ] **Real target.** The change ran where it ships (device, browser, deployed host), not only in a simulation. Record the job or run IDs.
- [ ] **Before and after evidence.** Anything visible has saved captures from both sides, with their paths.
- [ ] **Shared state restored.** Anything changed for the test (settings, selections, a device's mode, test data) is put back and confirmed by reading it back. Here that includes deleting the test service, its bucket and the relay key.
- [ ] **Docs.** Every document that describes the changed behaviour is updated in the same change: HOWTO, README, CLAUDE.md, script headers.
- [ ] **TODO.** The item is moved to Done, or marked `[verify T<n>]`, and links this plan. Related items it settles are updated.
- [ ] **Commits.** Only your own files are staged (`git diff --cached` checked). List the commits and push.
- [ ] **Cleanup.** Worktrees, branches, scratch files and test builds are removed, or kept with a reason.

**Not verified:** everything. This is a plan, and nothing in it has been built or run.
