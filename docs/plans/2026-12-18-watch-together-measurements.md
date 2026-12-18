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

Part 1 ran on 2026‑12‑18 on the desktop, with `probes/watch/part1.sh` (each run is `probes/watch/run.sh`; `probes/watch/report.py` builds the tables). The test video is 10 minutes, 362.1 MB, 4.8 Mbit/s H.264 at 640×360. Browser b1 is the host, b2 to b4 are friends, each in its own simulated home with NAT and 10 ms each way. The full report for every run is [part1-report.md](2026-12-18-watch-together-measurements/part1-report.md); the rows below are copied from it unchanged. "Time to first picture" there counts from the moment the video was available to that browser (for route A, after the upload).

**One caveat applies to some runs: the browsers' clocks ran slow.** While playing, a browser's position should advance one second per second. It did in `1-c`, `1s-a`, `2-c-up2`, `2-c-up5` and `2p-c-up10` (0.96 to 1.01), but only 0.86 in `1-b`, 0.81 in `1s-b`, 0.72 in `1s-c`, 0.69 in `1-a` and 0.51 to 0.60 in `3-c-relay`, for all four browsers at once, so the cause is one they share: the desktop. Two pieces of evidence point at other work on it:

- `3-c-relay` slowed from 04:41 UTC, the minute the kernel logged `dockerd` and its own workers blocked on disk writes for 122 to 240 s.
- A second Docker daemon on the desktop, `wf-rootless-docker-trial`, which belongs to other work, started containers throughout (the kernel logs one line per start). It started 135 to 159 in each ten minutes during `1-a`, 39 to 48 during `1-b`, and 6 during `1-c`.

The load was not recorded during the first runs, so this is a correlation, not a proof. From `2p-c-up10` on, it was recorded every 10 s (`~/tmp/watch-measure/host-load.log`): with the desktop's CPU pressure at 5 to 19%, the host's clock ran at 0.98 to 1.01. A slow clock asks for video more slowly, so it can hide stalls but cannot cause them. That leaves the conclusions standing: the stall counts of route C come from runs at 0.96 or better, routes A and B had no stalls, and `3-c-relay`, the worst, was repeated as `3-c-relay-r2` with the load recorded.

1. Part 1: run the three routes with four browsers, each limited to 10 Mbit/s up. Record the time to first picture, stalls, and bytes each browser sent and received.

    ```
    ### Run `1-a`   Route A, watch-end.mp4 (362.1 MB), host 10 Mbit/s up, friends 10 Mbit/s up. Exit codes: 0 0 0 0
    | b1 | host | 2.1 s | 0, 0.0 s, 0.0 s | the end | 371.3 MB | 372.5 MB | – | finished |
    | b2 | friend | 3.3 s | 0, 0.0 s, 0.0 s | the end | 0.4 MB | 364.8 MB | – | finished |
    | b3 | friend | 3.1 s | 0, 0.0 s, 0.0 s | the end | 0.3 MB | 364.6 MB | – | finished |
    | b4 | friend | 2.9 s | 0, 0.0 s, 0.0 s | the end | 0.3 MB | 364.6 MB | – | finished |
    - Host's upload to storage took 305.5 s (9.48 Mbit/s); friends started when it finished.

    ### Run `1-b`   Route B, watch-end.mp4 (362.1 MB), host 10 Mbit/s up, friends 10 Mbit/s up. Exit codes: 0 0 0 0
    | b1 | host | 0.7 s | 0, 0.0 s, 0.0 s | the end | 371.0 MB | 7.9 MB | – | finished |
    | b2 | friend | 1.3 s | 0, 0.0 s, 0.0 s | the end | 0.3 MB | 364.5 MB | – | finished |
    | b3 | friend | 1.0 s | 0, 0.0 s, 0.0 s | the end | 0.3 MB | 364.6 MB | – | finished |
    | b4 | friend | 1.3 s | 0, 0.0 s, 0.0 s | the end | 0.3 MB | 364.7 MB | – | finished |
    - Service memory: at most 65.3 MB (63 pieces of 1 MiB, window 52); received 362.1 MB from the host, sent 1,094.4 MB to viewers, 3 viewer streams ended early.
    - Host finished sending after 543.6 s; its two sending lanes together spent 771.2 s held back until the memory window moved on.

    ### Run `1-c`   Route C, watch-end.mp4 (362.1 MB), host 10 Mbit/s up, friends 10 Mbit/s up. Exit codes: 0 0 0 0
    | b1 | host | 0.3 s | 0, 0.0 s, 0.0 s | the end | 1,139.3 MB | 64.1 MB | 3 / 0 | finished |
    | b2 | friend | 7.2 s | 64, 296.8 s, 6.5 s | the end | 50.5 MB | 404.5 MB | 3 / 0 | finished |
    | b3 | friend | 6.0 s | 65, 300.8 s, 8.7 s | the end | 33.5 MB | 403.9 MB | 3 / 0 | finished |
    | b4 | friend | 7.3 s | 67, 297.2 s, 6.6 s | the end | 53.8 MB | 404.8 MB | 2 / 0 | finished |
    - Host hashed the file in 12.0 s before it could share it.
    - b1 (host): passed on 1,024.6 MB (2.83 copies); pairs srflx/udp→srflx/udp.
    - b2: got 362.1 MB, passed on 25.8 MB, whole file 915.2 s after the host could share
    - b3: got 362.1 MB, passed on 10.0 MB, whole file 915.2 s after the host could share
    - b4: got 362.1 MB, passed on 28.5 MB, whole file 913.2 s after the host could share

    ### Runs `1s-a`, `1s-b`, `1s-c`: the index-at-start video, first 150 s only (route A: 480 s, to cover the upload)
    1s-a | b1 | host | 0.5 s | ...   | b2 | friend | 0.8 s | 0 stalls | b3 0.8 s | b4 0.8 s; upload to storage 303.7 s (9.54 Mbit/s)
    1s-b | b1 | host | 0.3 s | ...   | b2 | friend | 0.6 s | 0 stalls | b3 0.5 s | b4 0.5 s; service memory at most 64.0 MB
    1s-c | b1 | host | 0.6 s | ...   | b2 | friend | 6.5 s | 7, 19.2 s, 6.4 s | b3 8.1 s, 5 stalls 17.3 s | b4 6.8 s, 6 stalls 14.9 s
    ```

    **PASS: all three routes work, and they differ sharply.**

    | | A: storage | B: passed through | C: friends pass it on, while watching |
    | --- | --- | --- | --- |
    | Friends' time to first picture | 2.9 to 3.3 s after the upload, which took 305 s | 1.0 to 1.3 s | 6.0 to 7.3 s, after 12 s of hashing by the host |
    | Friends' stalls in 10 minutes | none | none | 64 to 67 each, 297 to 301 s in all |
    | The host's home sent | 371 MB, one copy, before anyone watched | 371 MB, one copy, while watching | 1,139 MB, 3.1 copies |
    | Each friend's home sent | 0.3 to 0.4 MB | 0.3 MB | 34 to 54 MB, under a sixth of a copy |
    | The service held | the file | at most 65 MB in memory | nothing |

    Route C fails as a way to watch together at once. Friends watching the same minute all want the same piece at the same moment, so none has anything the others lack: the host passed on 2.83 copies and each friend 0.03 to 0.08. Three friends need 3 × 4.8 = 14.5 Mbit/s from a 10 Mbit/s host, so every friend spent half the evening waiting, and the last had the whole file after 15.3 minutes for a 10‑minute video. The 3 viewer streams that route B ended early are one per viewer: with the index at the end, each browser drops its first request and asks for the end of the file (9 requests in the service log for 3 viewers in the first second).

2. Part 1: repeat route C with friends limited to 0, 2 and 5 Mbit/s up, and compare with the design's best possible times.

    ```
    ### Step 2 against the design's best possible times
    | Run | Friends | Host up | Friends up | Best possible, this file | Measured, last friend complete | Measured ÷ best | Friends' stalls (count, total) | Same arithmetic for the design's 2.0 GiB |
    | `2-c-share0` | watching | 10 Mbit/s | 0 Mbit/s | 14.5 min | 16.2 min | 1.12 | 191, 908.4 s | 86 min |
    | `2-c-up2` | watching | 10 Mbit/s | 2 Mbit/s | 9.1 min | 15.6 min | 1.73 | 208, 1003.1 s | 54 min |
    | `2-c-up5` | watching | 10 Mbit/s | 5 Mbit/s | 5.8 min | 15.5 min | 2.67 | 213, 967.7 s | 34 min |
    | `1-c` | watching | 10 Mbit/s | 10 Mbit/s | 4.8 min | 15.3 min | 3.16 | 196, 894.8 s | 29 min |
    | `2p-c-h5-up5` | download only | 5 Mbit/s | 5 Mbit/s | 9.7 min | not complete | – | – | 57 min |
    | `2p-c-share0` | download only | 10 Mbit/s | 0 Mbit/s | 14.5 min | 16.2 min | 1.12 | – | 86 min |
    | `2p-c-up2` | download only | 10 Mbit/s | 2 Mbit/s | 9.1 min | 13.3 min | 1.47 | – | 54 min |
    | `2p-c-up5` | download only | 10 Mbit/s | 5 Mbit/s | 5.8 min | 10.2 min | 1.76 | – | 34 min |
    | `2p-c-up10` | download only | 10 Mbit/s | 10 Mbit/s | 4.8 min | 10.1 min | 2.09 | – | 29 min |
    | `2p-c-h20-up5` | download only | 20 Mbit/s | 5 Mbit/s | 4.1 min | 6.6 min | 1.60 | – | 25 min |

    How much each home passed on (WebTorrent's own count), from the same report:
    2-c-share0    b1 (host): passed on 1,087.1 MB (3.00 copies)   friends 0.4 MB each
    2-c-up2       b1 (host): passed on 1,050.5 MB (2.90 copies)   friends 10.8 / 15.7 / 12.5 MB
    2-c-up5       b1 (host): passed on 1,038.7 MB (2.87 copies)   friends 9.7 / 18.6 / 21.7 MB
    1-c           b1 (host): passed on 1,024.6 MB (2.83 copies)   friends 25.8 / 10.0 / 28.5 MB
    2p-c-h5-up5   b1 (host): passed on 668.7 MB (1.85 copies)     friends 93.1 / 85.0 / 97.3 MB; got 315.7 / 309.9 / 313.6 MB of 362.1 at the 1,200 s cap
    2p-c-share0   b1 (host): passed on 1,087.1 MB (3.00 copies)   friends 0.4 MB each
    2p-c-up2      b1 (host): passed on 736.8 MB (2.03 copies)     friends 114.6 / 120.0 / 117.0 MB
    2p-c-up5      b1 (host): passed on 674.5 MB (1.86 copies)     friends 145.0 / 136.8 / 133.5 MB
    2p-c-up10     b1 (host): passed on 675.8 MB (1.87 copies)     friends 139.7 / 132.3 / 142.4 MB
    2p-c-h20-up5  b1 (host): passed on 661.4 MB (1.83 copies)     friends 147.9 / 138.4 / 141.0 MB
    ```

    **PASS, and the design's best possible times are not reached.**

    - **Watching at once, friends' upload makes no difference.** The last friend had the file after 15.3 to 16.2 minutes whether friends could send 0, 2, 5 or 10 Mbit/s, because the host sent 2.83 to 3.00 copies in every run. Every friend stalled for about half of the 10 minutes. The design's table does not apply to watching at once.
    - **Downloading only, as before a regular night, friends do pass pieces on:** about a third of a copy each, and the time fell from 16.2 to 10.1 minutes. It still took 1.47 to 2.09 times the limit, because the host sent 1.83 to 2.03 copies where the arithmetic needs one: friends often asked it for the same pieces. Friends' upload above 2 Mbit/s hardly helped (10.2 minutes at 5 Mbit/s, 10.1 at 10): the host's second copy is the limit.
    - **With the host at 5 Mbit/s,** the friends had 86 to 87% of the file when the run stopped at 20 minutes, about twice the 9.7‑minute limit, so it is more than twice.
    - Applied to the design's 2.0 GiB episode: 60 minutes from a 10 Mbit/s host with friends at 5 Mbit/s (limit 34), 40 from 20 Mbit/s (limit 25), and over 2 hours from 5 Mbit/s (limit 57). The design now carries these figures.

3. Part 1: repeat route C with direct connections blocked, first without the relay and then with it. Record what the viewer sees.

    ```
    ### Run `3-c-blocked`   Route C, host 10 Mbit/s up, friends 10 Mbit/s up, strict home: 4, relay: no, cap 720 s. Exit codes: 2 2 2 2
    | b1 | host | 0.2 s | 0, 0.0 s, 0.0 s | the end | 753.8 MB | 41.2 MB | 2 / 0 | cap reached |
    | b2 | friend | 4.4 s | 3, 2.6 s, 1.3 s | the end | 52.4 MB | 403.9 MB | 1 / 0 | cap reached |
    | b3 | friend | 4.6 s | 3, 2.8 s, 1.9 s | the end | 43.1 MB | 403.6 MB | 0 / 0 | cap reached |
    | b4 | friend | – | 0, 0.0 s, 0.0 s | 0 s | 0.1 MB | 0.8 MB | 0 / 0 | cap reached |
    - b1 (host): passed on 678.9 MB (1.88 copies)
    - b4: got 0.0 MB, passed on 0.0 MB, whole file not complete after the host could share; metadata never arrived; pairs none.

    ### Run `3-c-relay-r2`   Route C, host 10 Mbit/s up, friends 10 Mbit/s up, strict home: 4, relay: yes, cap 1200 s. Exit codes: 0 0 0 0
    | b1 | host | 0.2 s | 0, 0.0 s, 0.0 s | the end | 1,119.0 MB | 64.0 MB | 2 / 1 | finished |
    | b2 | friend | 7.6 s | 63, 287.2 s, 8.5 s | the end | 41.1 MB | 404.0 MB | 2 / 1 | finished |
    | b3 | friend | 7.4 s | 63, 284.1 s, 7.2 s | the end | 50.8 MB | 404.5 MB | 2 / 1 | finished |
    | b4 | friend | 4.5 s | 65, 289.4 s, 6.6 s | the end | 67.9 MB | 405.5 MB | 0 / 1 | finished |
    - b1 (host): passed on 1,004.5 MB (2.77 copies); pairs relay/udp→srflx/udp, srflx/udp→srflx/udp.
    - b4: got 362.1 MB, passed on 41.2 MB, whole file 896.4 s after the host could share; metadata arrived; pairs srflx/udp→relay/udp.
    Clocks while playing: b1 0.99, b2 0.99, b3 0.99, b4 0.98. Desktop CPU pressure (host-load.log): 16% on average, 37% at most.
    ```

    **PASS.** Without the relay, the blocked viewer sees an empty black player for the whole 12 minutes, with no message: it receives the magnet link, but never connects to anyone, so not even the file's description arrives ([screenshot at 120 s](2026-12-18-watch-together-measurements/part1-blocked-viewer.png), from `3-c-blocked-shot`). The page has to notice this itself and switch to passing through. With the relay, the blocked viewer reached all three others through it, saw a picture 4.5 s after the video was available, and fared exactly like the friends who connected directly: 63 to 65 stalls each, the limit found in step 1. The first relay run, `3-c-relay`, also finished, but its clocks ran at half speed during the disk stall described above, so its stall counts (29 to 33) are not comparable; `3-c-relay-r2` replaces it.

    The blocked run also shows the limit from step 1 from the other side: with only two friends connected, the host carried 1.88 copies, 9.1 Mbit/s of its 10, and the two friends stalled 3 times for under 3 s each.

4. Part 1: confirm that route C contacts only the test service and the other browsers, by listing every address the containers contacted.

    ```
    $ probes/watch/report.py ~/tmp/watch-measure/results      (census section; every route C run, 80 rows in all)
    | `2p-c-up10` | b1 | 198.18.0.10:8787 (tcp, 2078), 198.18.0.102:* (udp, 410146), 198.18.0.103:* (udp, 402251), 198.18.0.104:* (udp, 422025), 198.18.0.20:3478 (udp, 338), 224.0.0.251:5353 (mDNS, 9) | none | no |
    | `2p-c-up10` | b2 | 198.18.0.10:8787 (tcp, 2062), 198.18.0.101:* (udp, 409466), 198.18.0.103:* (udp, 208683), 198.18.0.104:* (udp, 207057), 198.18.0.20:3478 (udp, 338), 224.0.0.251:5353 (mDNS, 10) | none | no |
    | `3-c-relay` | b4 | 198.18.0.10:8787 (tcp, 3670), 198.18.0.101:* (udp, 24), 198.18.0.102:* (udp, 22), 198.18.0.103:* (udp, 12), 198.18.0.20:3478 (tcp, 1100), 198.18.0.20:3478 (udp, 68953), 198.18.0.20:49195 (udp, 590235), 198.18.0.20:49223 (udp, 2), 198.18.0.20:49246 (udp, 3), 198.18.0.20:49256 (udp, 15), 224.0.0.251:5353 (mDNS, 10) | none | no |

    Over all 80 rows (20 route C runs, smoke runs included, 4 browsers each):
    rows with an address outside the service, the relay, the four homes and multicast DNS: 0
    rows with any DNS name asked: 0
    ```

    **PASS.** Route C reached only the test service (`198.18.0.10`), the STUN and TURN server (`198.18.0.20`), and the other homes' public addresses (`198.18.0.101` to `104`), plus Chrome's multicast DNS inside the home. It asked for no name at all, so no public tracker or DHT was contacted. In the relay runs, the blocked home's traffic went to the relay's ports only: 590,235 packets through `198.18.0.20:49195`, and 12 to 24 to the other homes, which were its failed direct attempts.

5. Part 2: on Cast1, play each version of the video through routes A and B. Jump to 2:00, 8:00 and back to 0:30. Record the time to picture after each jump. Pass: every jump shows a picture within 5 s.
6. Part 2: play 10 minutes on Cast1 and two browsers with four pauses. Pass: 95% of the samples are within 0.5 s, and every pause lands within 1 s.
7. Part 2: four viewers on route B for 10 minutes. Record processor time, memory, errors and requests from Cloudflare's own figures.
8. Part 2: send 200 MB from Will's home three times at different hours. Record the upload speed.
9. Part 3: route C between Will's home and a second network. Record whether they connected directly, the speed, and the relay's share.
10. Part 3: on the tablet, play speech and music at 95%, 100% and 105%. Record the sound and compare pitch, then ask Will to listen once.

    Steps 5 to 10 have not run. Part 2 needs a Cloudflare key for this project from Will (steps 5 to 8), and Part 3 a second network (steps 9 and 10).

11. Write the results into the design, and change its recommendation wherever they disagree with it.

    **Done for Part 1, 2026‑12‑18.** The design has a new section, [What step 1 measured](../investigations/2026-12-17-watch-together.md#what-step-1-measured), and its recommendation changed: without storage, the video is now passed through the service, for Watch now, TVs and devices that can't connect, and friends passing it on is kept only for spreading a file before a regular night when the host's upload is slower than the video. Changed with it: the short answer, the added-by-Will note, the first open question, the table of ways to send the video and its "Use it" row, the best-possible table (now with measured times), build steps 2 and 7 (a TV passing pieces on is dropped), two risks, the setup flowchart, and the no-storage screen of the [watch service mockup](../investigations/2026-12-17-watch-together/watch-service.png). Parts 2 and 3 will need this step again.

### Checklist

- [ ] **Steps recorded.** Part 1: steps 1 to 4 and 11 have their output and a PASS. Steps 5 to 10 are Parts 2 and 3, not run.
- [ ] **Tests.** n/a for Part 1: the probe is throwaway code with no product change. Its check is the runs themselves; every run directory was checked for a summary with an outcome from each browser.
- [ ] **Regression guard.** n/a: no bug fixed. The previous batch stopped because the laptop's lid was closed at 05:30 UTC and it suspended (logind: "Lid closed", then "The system will suspend now!"), not because of the probe.
- [x] **Baseline failures.** Two, both outside the measurement: the first batch's `part1.sh` died with "unexpected EOF" because the script was edited while bash was still reading it, and the browsers' clocks ran slow while the desktop was busy (the caveat above).
- [x] **Generated files fresh.** [part1-report.md](2026-12-18-watch-together-measurements/part1-report.md) is the output of `probes/watch/report.py` over the results as they are now.
- [ ] **Real target.** Not yet: Part 1 is a simulation on the desktop by design. Part 2 runs on Cloudflare and Cast1.
- [x] **Before and after evidence.** Screenshots of the blocked viewer and of a route B frame at 240 s are in this plan's folder; every run keeps its own in `~/tmp/watch-measure/results/<run>/shots/`.
- [x] **Shared state restored.** Every probe container and network was removed after each run, and the interrupted run's leftovers (ten containers, five networks) at the start; `docker ps -a` and `docker network ls` show none. Nothing was created on Cloudflare yet.
- [x] **Docs.** The design and its watch service mockup are updated; `probes/watch/` scripts carry their own headers.
- [x] **TODO.** The item stays `[wip T4]` with Part 1's findings and Part 2 as next.
- [x] **Commits.** Only the plan, its report and the design were staged, with `git diff --cached` checked before each commit; the branch is merged into `main`.
- [ ] **Cleanup.** The worktree and branch are removed after the merge. The raw results (4.3 GB, with packet captures) stay in `~/tmp/watch-measure/` for Part 2's comparison; `disk-hygiene.sh` ages them after 14 days.

**Not verified:** Parts 2 and 3 (Cloudflare's free plan, Cast1, Will's upload speed, a real second network, the sound of speed changes). How long the file takes to spread from a 5 Mbit/s host: the run stopped at 86 to 87%. Whether real homes connect directly as often as these simulated ones, which all did, apart from the one blocked on purpose.
