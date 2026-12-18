# Part 1 report: raw output of probes/watch/report.py

Generated 2026‑12‑18 from `~/tmp/watch-measure/results`: first `probes/watch/part1.sh` over every run then present (smoke runs and the superseded `1-a-unbounded-r2` included), then `probes/watch/report.py ~/tmp/watch-measure/results --runs 3-c-relay-r2` for the repeated relay run. Unedited below this line.

## Part 1 results (/home/will/tmp/watch-measure/results)

### Run `1-a`

Route A, watch-end.mp4 (362.1 MB), host 10 Mbit/s up, friends 10 Mbit/s up, friends pass on: yes, strict home: none, relay: no, cap 1500 s. Exit codes: 0 0 0 0

| Browser | Role | Time to first picture | Stalls (count, total, longest) | Played to | Home sent | Home received | Peers direct / relayed | Outcome |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| b1 | host | 2.1 s | 0, 0.0 s, 0.0 s | the end | 371.3 MB | 372.5 MB | – | finished |
| b2 | friend | 3.3 s | 0, 0.0 s, 0.0 s | the end | 0.4 MB | 364.8 MB | – | finished |
| b3 | friend | 3.1 s | 0, 0.0 s, 0.0 s | the end | 0.3 MB | 364.6 MB | – | finished |
| b4 | friend | 2.9 s | 0, 0.0 s, 0.0 s | the end | 0.3 MB | 364.6 MB | – | finished |
- Host's upload to storage took 305.5 s (9.48 Mbit/s); friends started when it finished.

### Run `1-a-unbounded-r2`

Route A, watch-end.mp4 (362.1 MB), host 10 Mbit/s up, friends 10 Mbit/s up, friends pass on: yes, strict home: none, relay: no, cap 1500 s. Exit codes: 0 0 0 0

| Browser | Role | Time to first picture | Stalls (count, total, longest) | Played to | Home sent | Home received | Peers direct / relayed | Outcome |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| b1 | host | 26.5 s | 0, 0.0 s, 0.0 s | 599 s | 371.4 MB | 372.7 MB | – | finished |
| b2 | friend | 2.1 s | 4, 19.3 s, 9.4 s | the end | 0.5 MB | 365.3 MB | – | finished |
| b3 | friend | 26.4 s | 0, 0.0 s, 0.0 s | the end | 0.4 MB | 365.0 MB | – | finished |
| b4 | friend | 26.4 s | 0, 0.0 s, 0.0 s | the end | 0.4 MB | 364.9 MB | – | finished |
- Host's upload to storage took 304.5 s (9.51 Mbit/s); friends started when it finished.

### Run `1-b`

Route B, watch-end.mp4 (362.1 MB), host 10 Mbit/s up, friends 10 Mbit/s up, friends pass on: yes, strict home: none, relay: no, cap 1200 s. Exit codes: 0 0 0 0

| Browser | Role | Time to first picture | Stalls (count, total, longest) | Played to | Home sent | Home received | Peers direct / relayed | Outcome |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| b1 | host | 0.7 s | 0, 0.0 s, 0.0 s | the end | 371.0 MB | 7.9 MB | – | finished |
| b2 | friend | 1.3 s | 0, 0.0 s, 0.0 s | the end | 0.3 MB | 364.5 MB | – | finished |
| b3 | friend | 1.0 s | 0, 0.0 s, 0.0 s | the end | 0.3 MB | 364.6 MB | – | finished |
| b4 | friend | 1.3 s | 0, 0.0 s, 0.0 s | the end | 0.3 MB | 364.7 MB | – | finished |
- Service memory: at most 65.3 MB (63 pieces of 1 MiB, window 52); received 362.1 MB from the host, sent 1,094.4 MB to viewers, 3 viewer streams ended early.
- Host finished sending after 543.6 s; its two sending lanes together spent 771.2 s held back until the memory window moved on.

### Run `1-c`

Route C, watch-end.mp4 (362.1 MB), host 10 Mbit/s up, friends 10 Mbit/s up, friends pass on: yes, strict home: none, relay: no, cap 1200 s. Exit codes: 0 0 0 0

| Browser | Role | Time to first picture | Stalls (count, total, longest) | Played to | Home sent | Home received | Peers direct / relayed | Outcome |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| b1 | host | 0.3 s | 0, 0.0 s, 0.0 s | the end | 1,139.3 MB | 64.1 MB | 3 / 0 | finished |
| b2 | friend | 7.2 s | 64, 296.8 s, 6.5 s | the end | 50.5 MB | 404.5 MB | 3 / 0 | finished |
| b3 | friend | 6.0 s | 65, 300.8 s, 8.7 s | the end | 33.5 MB | 403.9 MB | 3 / 0 | finished |
| b4 | friend | 7.3 s | 67, 297.2 s, 6.6 s | the end | 53.8 MB | 404.8 MB | 2 / 0 | finished |
- Host hashed the file in 12.0 s before it could share it.
- b1 (host): passed on 1,024.6 MB (2.83 copies); pairs srflx/udp→srflx/udp.
- b2: got 362.1 MB, passed on 25.8 MB, whole file 915.2 s after the host could share; metadata arrived; pairs srflx/udp→srflx/udp.
- b3: got 362.1 MB, passed on 10.0 MB, whole file 915.2 s after the host could share; metadata arrived; pairs srflx/udp→srflx/udp.
- b4: got 362.1 MB, passed on 28.5 MB, whole file 913.2 s after the host could share; metadata arrived; pairs srflx/udp→srflx/udp.

### Run `1s-a`

Route A, watch-start.mp4 (362.1 MB), host 10 Mbit/s up, friends 10 Mbit/s up, friends pass on: yes, strict home: none, relay: no, cap 480 s. Exit codes: 2 2 2 2

| Browser | Role | Time to first picture | Stalls (count, total, longest) | Played to | Home sent | Home received | Peers direct / relayed | Outcome |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| b1 | host | 0.5 s | 0, 0.0 s, 0.0 s | 175 s | 371.3 MB | 165.3 MB | – | cap reached |
| b2 | friend | 0.8 s | 0, 0.0 s, 0.0 s | 175 s | 0.1 MB | 156.6 MB | – | cap reached |
| b3 | friend | 0.8 s | 0, 0.0 s, 0.0 s | 176 s | 0.1 MB | 156.6 MB | – | cap reached |
| b4 | friend | 0.8 s | 0, 0.0 s, 0.0 s | 177 s | 0.1 MB | 158.6 MB | – | cap reached |
- Host's upload to storage took 303.7 s (9.54 Mbit/s); friends started when it finished.

### Run `1s-b`

Route B, watch-start.mp4 (362.1 MB), host 10 Mbit/s up, friends 10 Mbit/s up, friends pass on: yes, strict home: none, relay: no, cap 150 s. Exit codes: 2 2 2 2

| Browser | Role | Time to first picture | Stalls (count, total, longest) | Played to | Home sent | Home received | Peers direct / relayed | Outcome |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| b1 | host | 0.3 s | 0, 0.0 s, 0.0 s | 121 s | 166.5 MB | 3.5 MB | – | cap reached |
| b2 | friend | 0.6 s | 0, 0.0 s, 0.0 s | 118 s | 0.1 MB | 97.9 MB | – | cap reached |
| b3 | friend | 0.5 s | 0, 0.0 s, 0.0 s | 119 s | 0.1 MB | 96.2 MB | – | cap reached |
| b4 | friend | 0.5 s | 0, 0.0 s, 0.0 s | 119 s | 0.1 MB | 96.0 MB | – | cap reached |
- Service memory: at most 64.0 MB (61 pieces of 1 MiB, window 52); received 162.5 MB from the host, sent 328.5 MB to viewers, 3 viewer streams ended early.

### Run `1s-c`

Route C, watch-start.mp4 (362.1 MB), host 10 Mbit/s up, friends 10 Mbit/s up, friends pass on: yes, strict home: none, relay: no, cap 150 s. Exit codes: 2 2 2 2

| Browser | Role | Time to first picture | Stalls (count, total, longest) | Played to | Home sent | Home received | Peers direct / relayed | Outcome |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| b1 | host | 0.6 s | 0, 0.0 s, 0.0 s | 99 s | 164.5 MB | 8.7 MB | 3 / 0 | cap reached |
| b2 | friend | 6.5 s | 7, 19.2 s, 6.4 s | 81 s | 8.2 MB | 59.2 MB | 3 / 0 | cap reached |
| b3 | friend | 8.1 s | 5, 17.3 s, 7.9 s | 84 s | 8.7 MB | 58.5 MB | 3 / 0 | cap reached |
| b4 | friend | 6.8 s | 6, 14.9 s, 5.8 s (one still open at the end) | 86 s | 3.2 MB | 58.5 MB | 2 / 0 | cap reached |
- Host hashed the file in 12.8 s before it could share it.
- b1 (host): passed on 148.2 MB (0.41 copies); pairs srflx/udp→srflx/udp.
- b2: got 53.0 MB, passed on 4.7 MB, whole file not complete after the host could share; metadata arrived; pairs srflx/udp→srflx/udp.
- b3: got 52.7 MB, passed on 5.2 MB, whole file not complete after the host could share; metadata arrived; pairs srflx/udp→srflx/udp.
- b4: got 52.8 MB, passed on 0.1 MB, whole file not complete after the host could share; metadata arrived; pairs srflx/udp→srflx/udp.

### Run `2-c-share0`

Route C, watch-end.mp4 (362.1 MB), host 10 Mbit/s up, friends 1 Mbit/s up, friends pass on: no, strict home: none, relay: no, cap 2400 s. Exit codes: 0 0 0 0

| Browser | Role | Time to first picture | Stalls (count, total, longest) | Played to | Home sent | Home received | Peers direct / relayed | Outcome |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| b1 | host | 0.2 s | 0, 0.0 s, 0.0 s | the end | 1,207.3 MB | 67.1 MB | 3 / 0 | finished |
| b2 | friend | 6.1 s | 64, 301.3 s, 7.2 s | the end | 23.0 MB | 403.2 MB | 3 / 0 | finished |
| b3 | friend | 7.3 s | 59, 274.4 s, 7.5 s | the end | 22.8 MB | 402.9 MB | 3 / 0 | finished |
| b4 | friend | 7.2 s | 68, 332.6 s, 8.8 s | the end | 23.1 MB | 403.0 MB | 2 / 0 | finished |
- Host hashed the file in 12.5 s before it could share it.
- b1 (host): passed on 1,087.1 MB (3.00 copies); pairs srflx/udp→srflx/udp.
- b2: got 362.1 MB, passed on 0.4 MB, whole file 955.1 s after the host could share; metadata arrived; pairs srflx/udp→srflx/udp.
- b3: got 362.1 MB, passed on 0.4 MB, whole file 937.2 s after the host could share; metadata arrived; pairs srflx/udp→srflx/udp.
- b4: got 362.1 MB, passed on 0.4 MB, whole file 971.5 s after the host could share; metadata arrived; pairs srflx/udp→srflx/udp.

### Run `2-c-up2`

Route C, watch-end.mp4 (362.1 MB), host 10 Mbit/s up, friends 2 Mbit/s up, friends pass on: yes, strict home: none, relay: no, cap 1800 s. Exit codes: 0 0 0 0

| Browser | Role | Time to first picture | Stalls (count, total, longest) | Played to | Home sent | Home received | Peers direct / relayed | Outcome |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| b1 | host | 0.2 s | 0, 0.0 s, 0.0 s | the end | 1,170.0 MB | 66.6 MB | 3 / 0 | finished |
| b2 | friend | 5.5 s | 70, 335.5 s, 9.0 s | the end | 34.9 MB | 405.0 MB | 1 / 0 | finished |
| b3 | friend | 5.7 s | 70, 335.8 s, 8.6 s | the end | 40.4 MB | 405.5 MB | 3 / 0 | finished |
| b4 | friend | 6.5 s | 68, 331.8 s, 8.5 s | the end | 36.7 MB | 405.1 MB | 0 / 0 | finished |
- Host hashed the file in 5.5 s before it could share it.
- b1 (host): passed on 1,050.5 MB (2.90 copies); pairs srflx/udp→srflx/udp.
- b2: got 362.1 MB, passed on 10.8 MB, whole file 937.8 s after the host could share; metadata arrived; pairs srflx/udp→srflx/udp.
- b3: got 362.1 MB, passed on 15.7 MB, whole file 938.5 s after the host could share; metadata arrived; pairs srflx/udp→srflx/udp.
- b4: got 362.1 MB, passed on 12.5 MB, whole file 936.0 s after the host could share; metadata arrived; pairs none.

### Run `2-c-up5`

Route C, watch-end.mp4 (362.1 MB), host 10 Mbit/s up, friends 5 Mbit/s up, friends pass on: yes, strict home: none, relay: no, cap 1500 s. Exit codes: 0 0 0 0

| Browser | Role | Time to first picture | Stalls (count, total, longest) | Played to | Home sent | Home received | Peers direct / relayed | Outcome |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| b1 | host | 0.2 s | 0, 0.0 s, 0.0 s | the end | 1,156.4 MB | 65.6 MB | 3 / 0 | finished |
| b2 | friend | 5.8 s | 72, 324.2 s, 6.4 s | the end | 33.5 MB | 404.2 MB | 3 / 0 | finished |
| b3 | friend | 5.5 s | 71, 318.8 s, 8.2 s | the end | 43.3 MB | 404.9 MB | 3 / 0 | finished |
| b4 | friend | 6.1 s | 70, 324.7 s, 7.5 s | the end | 46.6 MB | 405.2 MB | 3 / 0 | finished |
- Host hashed the file in 4.9 s before it could share it.
- b1 (host): passed on 1,038.7 MB (2.87 copies); pairs srflx/udp→srflx/udp.
- b2: got 362.1 MB, passed on 9.7 MB, whole file 925.7 s after the host could share; metadata arrived; pairs srflx/udp→srflx/udp.
- b3: got 362.1 MB, passed on 18.6 MB, whole file 924.2 s after the host could share; metadata arrived; pairs srflx/udp→srflx/udp.
- b4: got 362.1 MB, passed on 21.7 MB, whole file 927.4 s after the host could share; metadata arrived; pairs srflx/udp→srflx/udp.

### Run `2p-c-h20-up5`

Route C, watch-end.mp4 (362.1 MB), host 20 Mbit/s up, friends 5 Mbit/s up, friends pass on: yes, strict home: none, relay: no, cap 900 s. Exit codes: 0 0 0 0

| Browser | Role | Time to first picture | Stalls (count, total, longest) | Played to | Home sent | Home received | Peers direct / relayed | Outcome |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| b1 | host | 0.5 s | 0, 0.0 s, 0.0 s | 314 s | 725.0 MB | 35.2 MB | 2 / 0 | finished |
| b2 | friend | – | 0, 0.0 s, 0.0 s | 0 s | 180.6 MB | 404.9 MB | 2 / 0 | finished |
| b3 | friend | – | 0, 0.0 s, 0.0 s | 0 s | 170.0 MB | 404.2 MB | 2 / 0 | finished |
| b4 | friend | – | 0, 0.0 s, 0.0 s | 0 s | 172.8 MB | 404.3 MB | 3 / 0 | finished |
- Host hashed the file in 11.5 s before it could share it.
- b1 (host): passed on 661.4 MB (1.83 copies); pairs srflx/udp→srflx/udp.
- b2: got 362.1 MB, passed on 147.9 MB, whole file 396.5 s after the host could share; metadata arrived; pairs srflx/udp→srflx/udp.
- b3: got 362.1 MB, passed on 138.4 MB, whole file 393.0 s after the host could share; metadata arrived; pairs srflx/udp→srflx/udp.
- b4: got 362.1 MB, passed on 141.0 MB, whole file 374.6 s after the host could share; metadata arrived; pairs srflx/udp→srflx/udp.

### Run `2p-c-h5-up5`

Route C, watch-end.mp4 (362.1 MB), host 5 Mbit/s up, friends 5 Mbit/s up, friends pass on: yes, strict home: none, relay: no, cap 1200 s. Exit codes: 2 2 2 2

| Browser | Role | Time to first picture | Stalls (count, total, longest) | Played to | Home sent | Home received | Peers direct / relayed | Outcome |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| b1 | host | 0.2 s | 0, 0.0 s, 0.0 s | the end | 743.1 MB | 41.4 MB | 3 / 0 | cap reached |
| b2 | friend | – | 0, 0.0 s, 0.0 s | 0 s | 120.3 MB | 356.0 MB | 3 / 0 | cap reached |
| b3 | friend | – | 0, 0.0 s, 0.0 s | 0 s | 110.9 MB | 348.1 MB | 3 / 0 | cap reached |
| b4 | friend | – | 0, 0.0 s, 0.0 s | 0 s | 124.5 MB | 353.3 MB | 2 / 0 | cap reached |
- Host hashed the file in 8.0 s before it could share it.
- b1 (host): passed on 668.7 MB (1.85 copies); pairs srflx/udp→srflx/udp.
- b2: got 315.7 MB, passed on 93.1 MB, whole file not complete after the host could share; metadata arrived; pairs srflx/udp→srflx/udp.
- b3: got 309.9 MB, passed on 85.0 MB, whole file not complete after the host could share; metadata arrived; pairs srflx/udp→srflx/udp.
- b4: got 313.6 MB, passed on 97.3 MB, whole file not complete after the host could share; metadata arrived; pairs srflx/udp→srflx/udp.

### Run `2p-c-share0`

Route C, watch-end.mp4 (362.1 MB), host 10 Mbit/s up, friends 1 Mbit/s up, friends pass on: no, strict home: none, relay: no, cap 1500 s. Exit codes: 0 0 0 0

| Browser | Role | Time to first picture | Stalls (count, total, longest) | Played to | Home sent | Home received | Peers direct / relayed | Outcome |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| b1 | host | 0.2 s | 0, 0.0 s, 0.0 s | the end | 1,210.6 MB | 69.0 MB | 1 / 0 | finished |
| b2 | friend | – | 0, 0.0 s, 0.0 s | 0 s | 23.5 MB | 404.1 MB | 3 / 0 | finished |
| b3 | friend | – | 0, 0.0 s, 0.0 s | 0 s | 23.6 MB | 404.2 MB | 3 / 0 | finished |
| b4 | friend | – | 0, 0.0 s, 0.0 s | 0 s | 23.5 MB | 404.0 MB | 3 / 0 | finished |
- Host hashed the file in 6.1 s before it could share it.
- b1 (host): passed on 1,087.1 MB (3.00 copies); pairs srflx/udp→srflx/udp.
- b2: got 362.1 MB, passed on 0.4 MB, whole file 971.1 s after the host could share; metadata arrived; pairs srflx/udp→srflx/udp.
- b3: got 362.1 MB, passed on 0.4 MB, whole file 970.3 s after the host could share; metadata arrived; pairs srflx/udp→srflx/udp.
- b4: got 362.1 MB, passed on 0.4 MB, whole file 960.0 s after the host could share; metadata arrived; pairs srflx/udp→srflx/udp.

### Run `2p-c-up10`

Route C, watch-end.mp4 (362.1 MB), host 10 Mbit/s up, friends 10 Mbit/s up, friends pass on: yes, strict home: none, relay: no, cap 900 s. Exit codes: 0 0 0 0

| Browser | Role | Time to first picture | Stalls (count, total, longest) | Played to | Home sent | Home received | Peers direct / relayed | Outcome |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| b1 | host | 0.3 s | 0, 0.0 s, 0.0 s | the end | 750.2 MB | 41.6 MB | 0 / 0 | finished |
| b2 | friend | – | 0, 0.0 s, 0.0 s | 0 s | 172.9 MB | 407.7 MB | 3 / 0 | finished |
| b3 | friend | – | 0, 0.0 s, 0.0 s | 0 s | 164.8 MB | 407.0 MB | 3 / 0 | finished |
| b4 | friend | – | 0, 0.0 s, 0.0 s | 0 s | 175.9 MB | 407.7 MB | 3 / 0 | finished |
- Host hashed the file in 4.6 s before it could share it.
- b1 (host): passed on 675.8 MB (1.87 copies); pairs none.
- b2: got 362.1 MB, passed on 139.7 MB, whole file 602.3 s after the host could share; metadata arrived; pairs srflx/udp→srflx/udp.
- b3: got 362.1 MB, passed on 132.3 MB, whole file 604.0 s after the host could share; metadata arrived; pairs srflx/udp→srflx/udp.
- b4: got 362.1 MB, passed on 142.4 MB, whole file 605.1 s after the host could share; metadata arrived; pairs srflx/udp→srflx/udp.

### Run `2p-c-up2`

Route C, watch-end.mp4 (362.1 MB), host 10 Mbit/s up, friends 2 Mbit/s up, friends pass on: yes, strict home: none, relay: no, cap 1200 s. Exit codes: 0 0 0 0

| Browser | Role | Time to first picture | Stalls (count, total, longest) | Played to | Home sent | Home received | Peers direct / relayed | Outcome |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| b1 | host | 0.2 s | 0, 0.0 s, 0.0 s | the end | 824.4 MB | 46.7 MB | 2 / 0 | finished |
| b2 | friend | – | 0, 0.0 s, 0.0 s | 0 s | 148.2 MB | 410.2 MB | 3 / 0 | finished |
| b3 | friend | – | 0, 0.0 s, 0.0 s | 0 s | 154.1 MB | 411.0 MB | 3 / 0 | finished |
| b4 | friend | – | 0, 0.0 s, 0.0 s | 0 s | 151.0 MB | 409.9 MB | 3 / 0 | finished |
- Host hashed the file in 5.3 s before it could share it.
- b1 (host): passed on 736.8 MB (2.03 copies); pairs srflx/udp→srflx/udp.
- b2: got 362.1 MB, passed on 114.6 MB, whole file 786.3 s after the host could share; metadata arrived; pairs srflx/udp→srflx/udp.
- b3: got 362.1 MB, passed on 120.0 MB, whole file 798.9 s after the host could share; metadata arrived; pairs srflx/udp→srflx/udp.
- b4: got 362.1 MB, passed on 117.0 MB, whole file 767.1 s after the host could share; metadata arrived; pairs srflx/udp→srflx/udp.

### Run `2p-c-up5`

Route C, watch-end.mp4 (362.1 MB), host 10 Mbit/s up, friends 5 Mbit/s up, friends pass on: yes, strict home: none, relay: no, cap 900 s. Exit codes: 0 0 0 0

| Browser | Role | Time to first picture | Stalls (count, total, longest) | Played to | Home sent | Home received | Peers direct / relayed | Outcome |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| b1 | host | 0.2 s | 0, 0.0 s, 0.0 s | the end | 750.1 MB | 42.1 MB | 3 / 0 | finished |
| b2 | friend | – | 0, 0.0 s, 0.0 s | 0 s | 179.5 MB | 408.8 MB | 3 / 0 | finished |
| b3 | friend | – | 0, 0.0 s, 0.0 s | 0 s | 170.6 MB | 408.5 MB | 3 / 0 | finished |
| b4 | friend | – | 0, 0.0 s, 0.0 s | 0 s | 167.0 MB | 408.0 MB | 1 / 0 | finished |
- Host hashed the file in 4.7 s before it could share it.
- b1 (host): passed on 674.5 MB (1.86 copies); pairs srflx/udp→srflx/udp.
- b2: got 362.1 MB, passed on 145.0 MB, whole file 610.3 s after the host could share; metadata arrived; pairs srflx/udp→srflx/udp.
- b3: got 362.1 MB, passed on 136.8 MB, whole file 610.3 s after the host could share; metadata arrived; pairs srflx/udp→srflx/udp.
- b4: got 362.1 MB, passed on 133.5 MB, whole file 611.6 s after the host could share; metadata arrived; pairs srflx/udp→srflx/udp.

### Run `3-c-blocked`

Route C, watch-end.mp4 (362.1 MB), host 10 Mbit/s up, friends 10 Mbit/s up, friends pass on: yes, strict home: 4, relay: no, cap 720 s. Exit codes: 2 2 2 2

| Browser | Role | Time to first picture | Stalls (count, total, longest) | Played to | Home sent | Home received | Peers direct / relayed | Outcome |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| b1 | host | 0.2 s | 0, 0.0 s, 0.0 s | the end | 753.8 MB | 41.2 MB | 2 / 0 | cap reached |
| b2 | friend | 4.4 s | 3, 2.6 s, 1.3 s | the end | 52.4 MB | 403.9 MB | 1 / 0 | cap reached |
| b3 | friend | 4.6 s | 3, 2.8 s, 1.9 s | the end | 43.1 MB | 403.6 MB | 0 / 0 | cap reached |
| b4 | friend | – | 0, 0.0 s, 0.0 s | 0 s | 0.1 MB | 0.8 MB | 0 / 0 | cap reached |
- Host hashed the file in 6.0 s before it could share it.
- b1 (host): passed on 678.9 MB (1.88 copies); pairs srflx/udp→srflx/udp.
- b2: got 362.1 MB, passed on 28.1 MB, whole file 605.6 s after the host could share; metadata arrived; pairs srflx/udp→srflx/udp.
- b3: got 362.1 MB, passed on 19.5 MB, whole file 606.0 s after the host could share; metadata arrived; pairs none.
- b4: got 0.0 MB, passed on 0.0 MB, whole file not complete after the host could share; metadata never arrived; pairs none.

### Run `3-c-blocked-shot`

Route C, watch-end.mp4 (362.1 MB), host 10 Mbit/s up, friends 10 Mbit/s up, friends pass on: yes, strict home: 4, relay: no, cap 120 s. Exit codes: 2 2 2 2

| Browser | Role | Time to first picture | Stalls (count, total, longest) | Played to | Home sent | Home received | Peers direct / relayed | Outcome |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| b1 | host | 0.9 s | 0, 0.0 s, 0.0 s | 54 s | 120.4 MB | 6.1 MB | 2 / 0 | cap reached |
| b2 | friend | 8.6 s | 0, 0.0 s, 0.0 s | 51 s | 4.6 MB | 64.6 MB | 2 / 0 | cap reached |
| b3 | friend | 6.8 s | 0, 0.0 s, 0.0 s | 51 s | 8.9 MB | 63.3 MB | 2 / 0 | cap reached |
| b4 | friend | – | 0, 0.0 s, 0.0 s | 0 s | 0.0 MB | 0.2 MB | 0 / 0 | cap reached |
- Host hashed the file in 17.0 s before it could share it.
- b1 (host): passed on 108.8 MB (0.30 copies); pairs srflx/udp→srflx/udp.
- b2: got 58.2 MB, passed on 1.0 MB, whole file not complete after the host could share; metadata arrived; pairs srflx/udp→srflx/udp.
- b3: got 57.1 MB, passed on 5.3 MB, whole file not complete after the host could share; metadata arrived; pairs srflx/udp→srflx/udp.
- b4: got 0.0 MB, passed on 0.0 MB, whole file not complete after the host could share; metadata never arrived; pairs none.

### Run `3-c-relay`

Route C, watch-end.mp4 (362.1 MB), host 10 Mbit/s up, friends 10 Mbit/s up, friends pass on: yes, strict home: 4, relay: yes, cap 1200 s. Exit codes: 0 0 0 0

| Browser | Role | Time to first picture | Stalls (count, total, longest) | Played to | Home sent | Home received | Peers direct / relayed | Outcome |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| b1 | host | 0.3 s | 6, 2.1 s, 0.5 s | the end | 1,138.9 MB | 60.0 MB | 2 / 1 | finished |
| b2 | friend | 5.9 s | 29, 120.7 s, 7.3 s | the end | 32.9 MB | 400.4 MB | 2 / 1 | finished |
| b3 | friend | 6.2 s | 33, 123.6 s, 6.3 s | the end | 43.2 MB | 401.2 MB | 0 / 0 | finished |
| b4 | friend | 5.9 s | 31, 125.9 s, 6.5 s | the end | 49.2 MB | 401.6 MB | 0 / 3 | finished |
- Host hashed the file in 5.1 s before it could share it.
- b1 (host): passed on 1,031.4 MB (2.85 copies); pairs relay/udp→srflx/udp, srflx/udp→srflx/udp.
- b2: got 362.1 MB, passed on 11.0 MB, whole file 993.7 s after the host could share; metadata arrived; pairs srflx/udp→relay/udp, srflx/udp→srflx/udp.
- b3: got 362.1 MB, passed on 20.4 MB, whole file 992.8 s after the host could share; metadata arrived; pairs none.
- b4: got 362.1 MB, passed on 25.7 MB, whole file 994.2 s after the host could share; metadata arrived; pairs relay/udp→srflx/udp, srflx/udp→relay/udp.

### Run `smoke-a`

Route A, watch-end.mp4 (18.1 MB), host 10 Mbit/s up, friends 10 Mbit/s up, friends pass on: yes, strict home: none, relay: no, cap 120 s. Exit codes: 0 0 0 0

| Browser | Role | Time to first picture | Stalls (count, total, longest) | Played to | Home sent | Home received | Peers direct / relayed | Outcome |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| b1 | host | 6.4 s | 0, 0.0 s, 0.0 s | 29 s | 18.6 MB | 18.8 MB | – | finished |
| b2 | friend | 4.7 s | 0, 0.0 s, 0.0 s | the end | 0.1 MB | 18.7 MB | – | finished |
| b3 | friend | 4.7 s | 0, 0.0 s, 0.0 s | the end | 0.1 MB | 18.5 MB | – | finished |
| b4 | friend | 4.1 s | 1, 0.6 s, 0.6 s | the end | 0.1 MB | 18.4 MB | – | finished |
- Host's upload to storage took 15.5 s (9.34 Mbit/s); friends started when it finished.

### Run `smoke-b`

Route B, watch-end.mp4 (18.1 MB), host 10 Mbit/s up, friends 10 Mbit/s up, friends pass on: yes, strict home: none, relay: no, cap 150 s. Exit codes: 0 0 0 0

| Browser | Role | Time to first picture | Stalls (count, total, longest) | Played to | Home sent | Home received | Peers direct / relayed | Outcome |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| b1 | host | – | 0, 0.0 s, 0.0 s | 0 s | 18.5 MB | 0.4 MB | – | finished |
| b2 | friend | 0.9 s | 0, 0.0 s, 0.0 s | the end | 0.0 MB | 18.6 MB | – | finished |
| b3 | friend | 0.9 s | 0, 0.0 s, 0.0 s | the end | 0.0 MB | 18.3 MB | – | finished |
| b4 | friend | 0.8 s | 0, 0.0 s, 0.0 s | the end | 0.0 MB | 18.4 MB | – | finished |
- Service memory: at most 11.8 MB (12 pieces of 1 MiB, window 6); received 18.1 MB from the host, sent 61.8 MB to viewers, 3 viewer streams ended early.
- Host finished sending after 15.3 s; its two sending lanes together spent 0.0 s held back until the memory window moved on.

### Run `smoke-blocked`

Route C, watch-end.mp4 (18.1 MB), host 10 Mbit/s up, friends 10 Mbit/s up, friends pass on: yes, strict home: 4, relay: no, cap 90 s. Exit codes: 2 2 2 2

| Browser | Role | Time to first picture | Stalls (count, total, longest) | Played to | Home sent | Home received | Peers direct / relayed | Outcome |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| b1 | host | 0.6 s | 0, 0.0 s, 0.0 s | the end | 36.3 MB | 1.9 MB | 2 / 0 | cap reached |
| b2 | friend | 3.0 s | 0, 0.0 s, 0.0 s | the end | 4.5 MB | 20.1 MB | 1 / 0 | cap reached |
| b3 | friend | 3.5 s | 0, 0.0 s, 0.0 s | the end | 1.1 MB | 19.9 MB | 0 / 0 | cap reached |
| b4 | friend | – | 0, 0.0 s, 0.0 s | 0 s | 0.0 MB | 0.2 MB | 0 / 0 | cap reached |
- Host hashed the file in 1.3 s before it could share it.
- b1 (host): passed on 33.0 MB (1.83 copies); pairs srflx/udp→srflx/udp.
- b2: got 18.1 MB, passed on 3.1 MB, whole file 33.6 s after the host could share; metadata arrived; pairs srflx/udp→srflx/udp.
- b3: got 18.1 MB, passed on 0.0 MB, whole file 33.9 s after the host could share; metadata arrived; pairs none.
- b4: got 0.0 MB, passed on 0.0 MB, whole file not complete after the host could share; metadata never arrived; pairs none.

### Run `smoke-c`

Route C, watch-end.mp4 (18.1 MB), host 10 Mbit/s up, friends 10 Mbit/s up, friends pass on: yes, strict home: none, relay: no, cap 150 s. Exit codes: 0 0 0 0

| Browser | Role | Time to first picture | Stalls (count, total, longest) | Played to | Home sent | Home received | Peers direct / relayed | Outcome |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| b1 | host | 0.6 s | 0, 0.0 s, 0.0 s | the end | 54.4 MB | 2.9 MB | 3 / 0 | finished |
| b2 | friend | 4.4 s | 0, 0.0 s, 0.0 s | the end | 1.2 MB | 20.0 MB | 3 / 0 | finished |
| b3 | friend | 3.3 s | 0, 0.0 s, 0.0 s | the end | 6.2 MB | 20.2 MB | 3 / 0 | finished |
| b4 | friend | 2.6 s | 0, 0.0 s, 0.0 s | the end | 1.1 MB | 20.0 MB | 3 / 0 | finished |
- Host hashed the file in 2.7 s before it could share it.
- b1 (host): passed on 49.5 MB (2.74 copies); pairs srflx/udp→srflx/udp.
- b2: got 18.1 MB, passed on 0.1 MB, whole file 48.7 s after the host could share; metadata arrived; pairs srflx/udp→srflx/udp.
- b3: got 18.1 MB, passed on 4.7 MB, whole file 47.4 s after the host could share; metadata arrived; pairs srflx/udp→srflx/udp.
- b4: got 18.1 MB, passed on 0.0 MB, whole file 48.0 s after the host could share; metadata arrived; pairs srflx/udp→srflx/udp.

### Run `smoke-relay`

Route C, watch-end.mp4 (18.1 MB), host 10 Mbit/s up, friends 10 Mbit/s up, friends pass on: yes, strict home: 4, relay: yes, cap 150 s. Exit codes: 0 0 0 0

| Browser | Role | Time to first picture | Stalls (count, total, longest) | Played to | Home sent | Home received | Peers direct / relayed | Outcome |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| b1 | host | 0.7 s | 0, 0.0 s, 0.0 s | the end | 53.7 MB | 2.8 MB | 1 / 1 | finished |
| b2 | friend | 3.4 s | 0, 0.0 s, 0.0 s | the end | 6.9 MB | 20.2 MB | 2 / 1 | finished |
| b3 | friend | 4.9 s | 0, 0.0 s, 0.0 s | the end | 1.1 MB | 20.0 MB | 2 / 1 | finished |
| b4 | friend | 4.1 s | 0, 0.0 s, 0.0 s | the end | 1.1 MB | 19.9 MB | 0 / 3 | finished |
- Host hashed the file in 2.1 s before it could share it.
- b1 (host): passed on 49.0 MB (2.71 copies); pairs relay/udp→srflx/udp, srflx/udp→srflx/udp.
- b2: got 18.1 MB, passed on 5.3 MB, whole file 54.0 s after the host could share; metadata arrived; pairs relay/udp→srflx/udp, srflx/udp→srflx/udp.
- b3: got 18.1 MB, passed on 0.0 MB, whole file 54.4 s after the host could share; metadata arrived; pairs relay/udp→srflx/udp, srflx/udp→srflx/udp.
- b4: got 18.1 MB, passed on 0.0 MB, whole file 53.4 s after the host could share; metadata arrived; pairs srflx/udp→relay/udp.

### Run `smoke-share0`

Route C, watch-end.mp4 (18.1 MB), host 10 Mbit/s up, friends 1 Mbit/s up, friends pass on: no, strict home: none, relay: no, cap 150 s. Exit codes: 0 0 0 0

| Browser | Role | Time to first picture | Stalls (count, total, longest) | Played to | Home sent | Home received | Peers direct / relayed | Outcome |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| b1 | host | 0.9 s | 0, 0.0 s, 0.0 s | the end | 59.5 MB | 3.1 MB | 3 / 0 | finished |
| b2 | friend | 4.1 s | 0, 0.0 s, 0.0 s | the end | 1.1 MB | 20.0 MB | 3 / 0 | finished |
| b3 | friend | 4.5 s | 0, 0.0 s, 0.0 s | the end | 1.1 MB | 19.9 MB | 3 / 0 | finished |
| b4 | friend | 6.4 s | 3, 4.8 s, 2.1 s | the end | 1.0 MB | 20.0 MB | 3 / 0 | finished |
- Host hashed the file in 1.9 s before it could share it.
- b1 (host): passed on 54.2 MB (3.00 copies); pairs srflx/udp→srflx/udp.
- b2: got 18.1 MB, passed on 0.0 MB, whole file 43.8 s after the host could share; metadata arrived; pairs srflx/udp→srflx/udp.
- b3: got 18.1 MB, passed on 0.0 MB, whole file 52.4 s after the host could share; metadata arrived; pairs srflx/udp→srflx/udp.
- b4: got 18.1 MB, passed on 0.0 MB, whole file 54.9 s after the host could share; metadata arrived; pairs srflx/udp→srflx/udp.

### Run `smoke-share0-dbg`

Route C, watch-end.mp4 (18.1 MB), host 10 Mbit/s up, friends 10 Mbit/s up, friends pass on: no, strict home: none, relay: no, cap 60 s. Exit codes: 2 2 2 2

| Browser | Role | Time to first picture | Stalls (count, total, longest) | Played to | Home sent | Home received | Peers direct / relayed | Outcome |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| b1 | host | 0.9 s | 0, 0.0 s, 0.0 s | the end | 0.1 MB | 0.1 MB | 3 / 0 | cap reached |
| b2 | friend | – | 0, 0.0 s, 0.0 s | 0 s | 0.1 MB | 0.1 MB | 3 / 0 | cap reached |
| b3 | friend | – | 0, 0.0 s, 0.0 s | 0 s | 0.1 MB | 0.1 MB | 2 / 0 | cap reached |
| b4 | friend | – | 0, 0.0 s, 0.0 s | 0 s | 0.1 MB | 0.1 MB | 1 / 0 | cap reached |
- Host hashed the file in 1.8 s before it could share it.
- b1 (host): passed on 0.0 MB (0.00 copies); pairs srflx/udp→srflx/udp.
- b2: got 0.0 MB, passed on 0.0 MB, whole file not complete after the host could share; metadata arrived; pairs srflx/udp→srflx/udp.
- b3: got 0.0 MB, passed on 0.0 MB, whole file not complete after the host could share; metadata arrived; pairs srflx/udp→srflx/udp.
- b4: got 0.0 MB, passed on 0.0 MB, whole file not complete after the host could share; metadata arrived; pairs srflx/udp→srflx/udp.

### Run `smoke-share0-up10`

Route C, watch-end.mp4 (18.1 MB), host 10 Mbit/s up, friends 10 Mbit/s up, friends pass on: no, strict home: none, relay: no, cap 120 s. Exit codes: 2 2 2 2

| Browser | Role | Time to first picture | Stalls (count, total, longest) | Played to | Home sent | Home received | Peers direct / relayed | Outcome |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| b1 | host | 1.0 s | 0, 0.0 s, 0.0 s | the end | 0.1 MB | 0.1 MB | 3 / 0 | cap reached |
| b2 | friend | – | 0, 0.0 s, 0.0 s | 0 s | 0.1 MB | 0.1 MB | 2 / 0 | cap reached |
| b3 | friend | – | 0, 0.0 s, 0.0 s | 0 s | 0.1 MB | 0.1 MB | 1 / 0 | cap reached |
| b4 | friend | – | 0, 0.0 s, 0.0 s | 0 s | 0.1 MB | 0.1 MB | 0 / 0 | cap reached |
- Host hashed the file in 1.4 s before it could share it.
- b1 (host): passed on 0.0 MB (0.00 copies); pairs srflx/udp→srflx/udp.
- b2: got 0.0 MB, passed on 0.0 MB, whole file not complete after the host could share; metadata arrived; pairs srflx/udp→srflx/udp.
- b3: got 0.0 MB, passed on 0.0 MB, whole file not complete after the host could share; metadata arrived; pairs srflx/udp→srflx/udp.
- b4: got 0.0 MB, passed on 0.0 MB, whole file not complete after the host could share; metadata arrived; pairs none.

### Step 2 against the design's best possible times

Best possible: the host sends at least one copy, and all uploads together send one copy per friend (the design's arithmetic, applied to this file). Measured: from the moment the host could share (hashing done) until the last friend had the whole file. "Watching" friends stream from the start (WebTorrent's sequential order); "download only" friends take the rarest piece first and play nothing, as when the file spreads before the evening.

| Run | Friends | Host up | Friends up | Best possible, this file | Measured, last friend complete | Measured ÷ best | Friends' stalls (count, total) | Same arithmetic for the design's 2.0 GiB |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| `2p-c-h5-up5` | download only | 5 Mbit/s | 5 Mbit/s | 9.7 min | not complete | – | – | 57 min |
| `2p-c-share0` | download only | 10 Mbit/s | 0 Mbit/s | 14.5 min | 16.2 min | 1.12 | – | 86 min |
| `2p-c-up2` | download only | 10 Mbit/s | 2 Mbit/s | 9.1 min | 13.3 min | 1.47 | – | 54 min |
| `2p-c-up5` | download only | 10 Mbit/s | 5 Mbit/s | 5.8 min | 10.2 min | 1.76 | – | 34 min |
| `2p-c-up10` | download only | 10 Mbit/s | 10 Mbit/s | 4.8 min | 10.1 min | 2.09 | – | 29 min |
| `2p-c-h20-up5` | download only | 20 Mbit/s | 5 Mbit/s | 4.1 min | 6.6 min | 1.60 | – | 25 min |
| `2-c-share0` | watching | 10 Mbit/s | 0 Mbit/s | 14.5 min | 16.2 min | 1.12 | 191, 908.4 s | 86 min |
| `2-c-up2` | watching | 10 Mbit/s | 2 Mbit/s | 9.1 min | 15.6 min | 1.73 | 208, 1003.1 s | 54 min |
| `2-c-up5` | watching | 10 Mbit/s | 5 Mbit/s | 5.8 min | 15.5 min | 2.67 | 213, 967.7 s | 34 min |
| `1-c` | watching | 10 Mbit/s | 10 Mbit/s | 4.8 min | 15.3 min | 3.16 | 196, 894.8 s | 29 min |

### Step 4: every address the browser containers contacted

From each browser container's packet capture (all interfaces, so the container's own DNS lookups are included). Known: `198.18.0.10` the test service, `198.18.0.20` the STUN/TURN server, `198.18.0.101`–`104` the four homes' routers (the other browsers' public addresses), `10.201.N.254` the home's own router, `127.0.0.11` Docker's DNS inside the container, `224.0.0.251:5353` multicast DNS, which Chrome uses to announce the hidden `.local` names of its WebRTC host addresses and which never leaves the home network.

| Run | Browser | Address:port (protocol, packets) | DNS names asked | Anything else? |
| --- | --- | --- | --- | --- |
| `1-c` | b1 | 198.18.0.10:8787 (tcp, 3050), 198.18.0.102:* (udp, 619722), 198.18.0.103:* (udp, 629010), 198.18.0.104:* (udp, 654710), 198.18.0.20:3478 (udp, 479), 224.0.0.251:5353 (mDNS, 9) | none | no |
| `1-c` | b2 | 198.18.0.10:8787 (tcp, 3036), 198.18.0.101:* (udp, 618618), 198.18.0.103:* (udp, 41879), 198.18.0.104:* (udp, 46579), 198.18.0.20:3478 (udp, 458), 224.0.0.251:5353 (mDNS, 9) | none | no |
| `1-c` | b3 | 198.18.0.10:8787 (tcp, 3012), 198.18.0.101:* (udp, 627773), 198.18.0.102:* (udp, 41863), 198.18.0.104:* (udp, 19222), 198.18.0.20:3478 (udp, 448), 224.0.0.251:5353 (mDNS, 9) | none | no |
| `1-c` | b4 | 198.18.0.10:8787 (tcp, 3019), 198.18.0.101:* (udp, 653533), 198.18.0.102:* (udp, 46550), 198.18.0.103:* (udp, 19256), 198.18.0.20:3478 (udp, 468), 224.0.0.251:5353 (mDNS, 9) | none | no |
| `1s-c` | b1 | 198.18.0.10:8787 (tcp, 618), 198.18.0.102:* (udp, 85183), 198.18.0.103:* (udp, 81390), 198.18.0.104:* (udp, 86347), 198.18.0.20:3478 (udp, 160), 224.0.0.251:5353 (mDNS, 9) | none | no |
| `1s-c` | b2 | 198.18.0.10:8787 (tcp, 615), 198.18.0.101:* (udp, 85238), 198.18.0.103:* (udp, 12071), 198.18.0.104:* (udp, 722), 198.18.0.20:3478 (udp, 128), 224.0.0.251:5353 (mDNS, 10) | none | no |
| `1s-c` | b3 | 198.18.0.10:8787 (tcp, 617), 198.18.0.101:* (udp, 81393), 198.18.0.102:* (udp, 12100), 198.18.0.104:* (udp, 4013), 198.18.0.20:3478 (udp, 138), 224.0.0.251:5353 (mDNS, 9) | none | no |
| `1s-c` | b4 | 198.18.0.10:8787 (tcp, 612), 198.18.0.101:* (udp, 86473), 198.18.0.102:* (udp, 737), 198.18.0.103:* (udp, 4013), 198.18.0.20:3478 (udp, 128), 224.0.0.251:5353 (mDNS, 9) | none | no |
| `2-c-share0` | b1 | 198.18.0.10:8787 (tcp, 3274), 198.18.0.102:* (udp, 666094), 198.18.0.103:* (udp, 661255), 198.18.0.104:* (udp, 665436), 198.18.0.20:3478 (udp, 518), 224.0.0.251:5353 (mDNS, 9) | none | no |
| `2-c-share0` | b2 | 198.18.0.10:8787 (tcp, 3263), 198.18.0.101:* (udp, 665023), 198.18.0.103:* (udp, 4152), 198.18.0.104:* (udp, 4171), 198.18.0.20:3478 (udp, 468), 224.0.0.251:5353 (mDNS, 9) | none | no |
| `2-c-share0` | b3 | 198.18.0.10:8787 (tcp, 3246), 198.18.0.101:* (udp, 660068), 198.18.0.102:* (udp, 4146), 198.18.0.104:* (udp, 4162), 198.18.0.20:3478 (udp, 448), 224.0.0.251:5353 (mDNS, 9) | none | no |
| `2-c-share0` | b4 | 198.18.0.10:8787 (tcp, 3241), 198.18.0.101:* (udp, 664311), 198.18.0.102:* (udp, 4173), 198.18.0.103:* (udp, 4168), 198.18.0.20:3478 (udp, 488), 224.0.0.251:5353 (mDNS, 9) | none | no |
| `2-c-up2` | b1 | 198.18.0.10:8787 (tcp, 3108), 198.18.0.102:* (udp, 663249), 198.18.0.103:* (udp, 661660), 198.18.0.104:* (udp, 654248), 198.18.0.20:3478 (udp, 478), 224.0.0.251:5353 (mDNS, 10) | none | no |
| `2-c-up2` | b2 | 198.18.0.10:8787 (tcp, 3172), 198.18.0.101:* (udp, 662207), 198.18.0.103:* (udp, 23776), 198.18.0.104:* (udp, 20707), 198.18.0.20:3478 (udp, 478), 224.0.0.251:5353 (mDNS, 10) | none | no |
| `2-c-up2` | b3 | 198.18.0.10:8787 (tcp, 3150), 198.18.0.101:* (udp, 660471), 198.18.0.102:* (udp, 23774), 198.18.0.104:* (udp, 30996), 198.18.0.20:3478 (udp, 448), 224.0.0.251:5353 (mDNS, 9) | none | no |
| `2-c-up2` | b4 | 198.18.0.10:8787 (tcp, 3160), 198.18.0.101:* (udp, 652951), 198.18.0.102:* (udp, 20694), 198.18.0.103:* (udp, 30990), 198.18.0.20:3478 (udp, 478), 224.0.0.251:5353 (mDNS, 10) | none | no |
| `2-c-up5` | b1 | 198.18.0.10:8787 (tcp, 3053), 198.18.0.102:* (udp, 631516), 198.18.0.103:* (udp, 660291), 198.18.0.104:* (udp, 659320), 198.18.0.20:3478 (udp, 482), 224.0.0.251:5353 (mDNS, 9) | none | no |
| `2-c-up5` | b2 | 198.18.0.10:8787 (tcp, 3065), 198.18.0.101:* (udp, 630377), 198.18.0.103:* (udp, 29385), 198.18.0.104:* (udp, 35179), 198.18.0.20:3478 (udp, 458), 224.0.0.251:5353 (mDNS, 9) | none | no |
| `2-c-up5` | b3 | 198.18.0.10:8787 (tcp, 3066), 198.18.0.101:* (udp, 659081), 198.18.0.102:* (udp, 29453), 198.18.0.104:* (udp, 24915), 198.18.0.20:3478 (udp, 468), 224.0.0.251:5353 (mDNS, 9) | none | no |
| `2-c-up5` | b4 | 198.18.0.10:8787 (tcp, 3064), 198.18.0.101:* (udp, 658095), 198.18.0.102:* (udp, 35207), 198.18.0.103:* (udp, 24937), 198.18.0.20:3478 (udp, 448), 224.0.0.251:5353 (mDNS, 10) | none | no |
| `2p-c-h20-up5` | b1 | 198.18.0.10:8787 (tcp, 1446), 198.18.0.102:* (udp, 355078), 198.18.0.103:* (udp, 342710), 198.18.0.104:* (udp, 348301), 198.18.0.20:3478 (udp, 278), 224.0.0.251:5353 (mDNS, 9) | none | no |
| `2p-c-h20-up5` | b2 | 198.18.0.10:8787 (tcp, 1398), 198.18.0.101:* (udp, 354673), 198.18.0.103:* (udp, 222416), 198.18.0.104:* (udp, 218714), 198.18.0.20:3478 (udp, 258), 224.0.0.251:5353 (mDNS, 10) | none | no |
| `2p-c-h20-up5` | b3 | 198.18.0.10:8787 (tcp, 1352), 198.18.0.101:* (udp, 342275), 198.18.0.102:* (udp, 222475), 198.18.0.104:* (udp, 213952), 198.18.0.20:3478 (udp, 248), 224.0.0.251:5353 (mDNS, 10) | none | no |
| `2p-c-h20-up5` | b4 | 198.18.0.10:8787 (tcp, 1393), 198.18.0.101:* (udp, 348081), 198.18.0.102:* (udp, 218650), 198.18.0.103:* (udp, 213871), 198.18.0.20:3478 (udp, 238), 224.0.0.251:5353 (mDNS, 9) | none | no |
| `2p-c-h5-up5` | b1 | 198.18.0.10:8787 (tcp, 3905), 198.18.0.102:* (udp, 416875), 198.18.0.103:* (udp, 393510), 198.18.0.104:* (udp, 410858), 198.18.0.20:3478 (udp, 807), 224.0.0.251:5353 (mDNS, 10) | none | no |
| `2p-c-h5-up5` | b2 | 198.18.0.10:8787 (tcp, 3863), 198.18.0.101:* (udp, 416315), 198.18.0.103:* (udp, 131696), 198.18.0.104:* (udp, 141350), 198.18.0.20:3478 (udp, 578), 224.0.0.251:5353 (mDNS, 9) | none | no |
| `2p-c-h5-up5` | b3 | 198.18.0.10:8787 (tcp, 3875), 198.18.0.101:* (udp, 392819), 198.18.0.102:* (udp, 131673), 198.18.0.104:* (udp, 140882), 198.18.0.20:3478 (udp, 568), 224.0.0.251:5353 (mDNS, 10) | none | no |
| `2p-c-h5-up5` | b4 | 198.18.0.10:8787 (tcp, 3864), 198.18.0.101:* (udp, 410289), 198.18.0.102:* (udp, 141438), 198.18.0.103:* (udp, 140933), 198.18.0.20:3478 (udp, 566), 224.0.0.251:5353 (mDNS, 9) | none | no |
| `2p-c-share0` | b1 | 198.18.0.10:8787 (tcp, 3196), 198.18.0.102:* (udp, 682527), 198.18.0.103:* (udp, 685139), 198.18.0.104:* (udp, 681539), 198.18.0.20:3478 (udp, 503), 224.0.0.251:5353 (mDNS, 9) | none | no |
| `2p-c-share0` | b2 | 198.18.0.10:8787 (tcp, 3194), 198.18.0.101:* (udp, 681098), 198.18.0.103:* (udp, 3934), 198.18.0.104:* (udp, 3952), 198.18.0.20:3478 (udp, 478), 224.0.0.251:5353 (mDNS, 9) | none | no |
| `2p-c-share0` | b3 | 198.18.0.10:8787 (tcp, 3181), 198.18.0.101:* (udp, 683848), 198.18.0.102:* (udp, 3931), 198.18.0.104:* (udp, 3944), 198.18.0.20:3478 (udp, 468), 224.0.0.251:5353 (mDNS, 9) | none | no |
| `2p-c-share0` | b4 | 198.18.0.10:8787 (tcp, 3183), 198.18.0.101:* (udp, 680380), 198.18.0.102:* (udp, 3957), 198.18.0.103:* (udp, 3952), 198.18.0.20:3478 (udp, 468), 224.0.0.251:5353 (mDNS, 9) | none | no |
| `2p-c-up10` | b1 | 198.18.0.10:8787 (tcp, 2078), 198.18.0.102:* (udp, 410146), 198.18.0.103:* (udp, 402251), 198.18.0.104:* (udp, 422025), 198.18.0.20:3478 (udp, 338), 224.0.0.251:5353 (mDNS, 9) | none | no |
| `2p-c-up10` | b2 | 198.18.0.10:8787 (tcp, 2062), 198.18.0.101:* (udp, 409466), 198.18.0.103:* (udp, 208683), 198.18.0.104:* (udp, 207057), 198.18.0.20:3478 (udp, 338), 224.0.0.251:5353 (mDNS, 10) | none | no |
| `2p-c-up10` | b3 | 198.18.0.10:8787 (tcp, 2047), 198.18.0.101:* (udp, 401607), 198.18.0.102:* (udp, 208621), 198.18.0.104:* (udp, 204193), 198.18.0.20:3478 (udp, 318), 224.0.0.251:5353 (mDNS, 10) | none | no |
| `2p-c-up10` | b4 | 198.18.0.10:8787 (tcp, 2022), 198.18.0.101:* (udp, 421414), 198.18.0.102:* (udp, 207111), 198.18.0.103:* (udp, 204181), 198.18.0.20:3478 (udp, 308), 224.0.0.251:5353 (mDNS, 9) | none | no |
| `2p-c-up2` | b1 | 198.18.0.10:8787 (tcp, 2650), 198.18.0.102:* (udp, 458999), 198.18.0.103:* (udp, 461902), 198.18.0.104:* (udp, 468054), 198.18.0.20:3478 (udp, 428), 224.0.0.251:5353 (mDNS, 9) | none | no |
| `2p-c-up2` | b2 | 198.18.0.10:8787 (tcp, 2695), 198.18.0.101:* (udp, 458218), 198.18.0.103:* (udp, 195343), 198.18.0.104:* (udp, 184989), 198.18.0.20:3478 (udp, 478), 224.0.0.251:5353 (mDNS, 9) | none | no |
| `2p-c-up2` | b3 | 198.18.0.10:8787 (tcp, 2679), 198.18.0.101:* (udp, 461205), 198.18.0.102:* (udp, 195336), 198.18.0.104:* (udp, 188830), 198.18.0.20:3478 (udp, 518), 224.0.0.251:5353 (mDNS, 9) | none | no |
| `2p-c-up2` | b4 | 198.18.0.10:8787 (tcp, 2654), 198.18.0.101:* (udp, 467312), 198.18.0.102:* (udp, 184777), 198.18.0.103:* (udp, 188750), 198.18.0.20:3478 (udp, 477), 224.0.0.251:5353 (mDNS, 9) | none | no |
| `2p-c-up5` | b1 | 198.18.0.10:8787 (tcp, 2087), 198.18.0.102:* (udp, 409916), 198.18.0.103:* (udp, 425441), 198.18.0.104:* (udp, 416942), 198.18.0.20:3478 (udp, 348), 224.0.0.251:5353 (mDNS, 10) | none | no |
| `2p-c-up5` | b2 | 198.18.0.10:8787 (tcp, 2078), 198.18.0.101:* (udp, 409236), 198.18.0.103:* (udp, 220257), 198.18.0.104:* (udp, 223850), 198.18.0.20:3478 (udp, 318), 224.0.0.251:5353 (mDNS, 9) | none | no |
| `2p-c-up5` | b3 | 198.18.0.10:8787 (tcp, 2073), 198.18.0.101:* (udp, 424694), 198.18.0.102:* (udp, 220288), 198.18.0.104:* (udp, 198131), 198.18.0.20:3478 (udp, 338), 224.0.0.251:5353 (mDNS, 10) | none | no |
| `2p-c-up5` | b4 | 198.18.0.10:8787 (tcp, 2057), 198.18.0.101:* (udp, 416154), 198.18.0.102:* (udp, 223867), 198.18.0.103:* (udp, 198126), 198.18.0.20:3478 (udp, 328), 224.0.0.251:5353 (mDNS, 10) | none | no |
| `3-c-blocked` | b1 | 198.18.0.10:8787 (tcp, 2390), 198.18.0.102:* (udp, 623204), 198.18.0.103:* (udp, 609639), 198.18.0.104:* (udp, 1440), 198.18.0.20:3478 (udp, 326), 224.0.0.251:5353 (mDNS, 14) | none | no |
| `3-c-blocked` | b2 | 198.18.0.10:8787 (tcp, 2408), 198.18.0.101:* (udp, 622653), 198.18.0.103:* (udp, 73197), 198.18.0.104:* (udp, 1448), 198.18.0.20:3478 (udp, 334), 224.0.0.251:5353 (mDNS, 14) | none | no |
| `3-c-blocked` | b3 | 198.18.0.10:8787 (tcp, 2389), 198.18.0.101:* (udp, 609057), 198.18.0.102:* (udp, 73192), 198.18.0.104:* (udp, 1445), 198.18.0.20:3478 (udp, 338), 224.0.0.251:5353 (mDNS, 14) | none | no |
| `3-c-blocked` | b4 | 198.18.0.10:8787 (tcp, 2411), 198.18.0.101:* (udp, 1446), 198.18.0.102:* (udp, 1450), 198.18.0.103:* (udp, 1447), 198.18.0.20:3478 (udp, 262), 224.0.0.251:5353 (mDNS, 24) | none | no |
| `3-c-blocked-shot` | b1 | 198.18.0.10:8787 (tcp, 534), 198.18.0.102:* (udp, 86100), 198.18.0.103:* (udp, 89711), 198.18.0.104:* (udp, 239), 198.18.0.20:3478 (udp, 98), 224.0.0.251:5353 (mDNS, 10) | none | no |
| `3-c-blocked-shot` | b2 | 198.18.0.10:8787 (tcp, 535), 198.18.0.101:* (udp, 86063), 198.18.0.103:* (udp, 10062), 198.18.0.104:* (udp, 239), 198.18.0.20:3478 (udp, 88), 224.0.0.251:5353 (mDNS, 10) | none | no |
| `3-c-blocked-shot` | b3 | 198.18.0.10:8787 (tcp, 523), 198.18.0.101:* (udp, 89624), 198.18.0.102:* (udp, 10085), 198.18.0.104:* (udp, 239), 198.18.0.20:3478 (udp, 68), 224.0.0.251:5353 (mDNS, 10) | none | no |
| `3-c-blocked-shot` | b4 | 198.18.0.10:8787 (tcp, 523), 198.18.0.101:* (udp, 240), 198.18.0.102:* (udp, 241), 198.18.0.103:* (udp, 240), 198.18.0.20:3478 (udp, 42), 224.0.0.251:5353 (mDNS, 10) | none | no |
| `3-c-relay` | b1 | 198.18.0.10:8787 (tcp, 3689), 198.18.0.102:* (udp, 577901), 198.18.0.103:* (udp, 582744), 198.18.0.104:* (udp, 22), 198.18.0.20:3478 (tcp, 1158), 198.18.0.20:3478 (udp, 592338), 198.18.0.20:49196 (udp, 1), 198.18.0.20:49212 (udp, 2), 198.18.0.20:49227 (udp, 3), 198.18.0.20:49231 (udp, 1), 224.0.0.251:5353 (mDNS, 10) | none | no |
| `3-c-relay` | b2 | 198.18.0.10:8787 (tcp, 3687), 198.18.0.101:* (udp, 576870), 198.18.0.103:* (udp, 29114), 198.18.0.104:* (udp, 24), 198.18.0.20:3478 (tcp, 1081), 198.18.0.20:3478 (udp, 946), 198.18.0.20:49183 (udp, 1), 198.18.0.20:49244 (udp, 28393), 224.0.0.251:5353 (mDNS, 9) | none | no |
| `3-c-relay` | b3 | 198.18.0.10:8787 (tcp, 3672), 198.18.0.101:* (udp, 581711), 198.18.0.102:* (udp, 29135), 198.18.0.104:* (udp, 24), 198.18.0.20:3478 (tcp, 1074), 198.18.0.20:3478 (udp, 980), 198.18.0.20:49165 (udp, 39410), 224.0.0.251:5353 (mDNS, 10) | none | no |
| `3-c-relay` | b4 | 198.18.0.10:8787 (tcp, 3670), 198.18.0.101:* (udp, 24), 198.18.0.102:* (udp, 22), 198.18.0.103:* (udp, 12), 198.18.0.20:3478 (tcp, 1100), 198.18.0.20:3478 (udp, 68953), 198.18.0.20:49195 (udp, 590235), 198.18.0.20:49223 (udp, 2), 198.18.0.20:49246 (udp, 3), 198.18.0.20:49256 (udp, 15), 224.0.0.251:5353 (mDNS, 10) | none | no |
| `smoke-blocked` | b1 | 198.18.0.10:8787 (tcp, 426), 198.18.0.102:* (udp, 29057), 198.18.0.103:* (udp, 24246), 198.18.0.104:* (udp, 226), 198.18.0.20:3478 (udp, 90), 224.0.0.251:5353 (mDNS, 10) | none | no |
| `smoke-blocked` | b2 | 198.18.0.10:8787 (tcp, 448), 198.18.0.101:* (udp, 28951), 198.18.0.103:* (udp, 5079), 198.18.0.104:* (udp, 232), 198.18.0.20:3478 (udp, 80), 224.0.0.251:5353 (mDNS, 10) | none | no |
| `smoke-blocked` | b3 | 198.18.0.10:8787 (tcp, 434), 198.18.0.101:* (udp, 24201), 198.18.0.102:* (udp, 5076), 198.18.0.104:* (udp, 234), 198.18.0.20:3478 (udp, 70), 224.0.0.251:5353 (mDNS, 9) | none | no |
| `smoke-blocked` | b4 | 198.18.0.10:8787 (tcp, 428), 198.18.0.101:* (udp, 240), 198.18.0.102:* (udp, 240), 198.18.0.103:* (udp, 240), 198.18.0.20:3478 (udp, 32), 224.0.0.251:5353 (mDNS, 9) | none | no |
| `smoke-c` | b1 | 198.18.0.10:8787 (tcp, 348), 198.18.0.102:* (udp, 29150), 198.18.0.103:* (udp, 29012), 198.18.0.104:* (udp, 22097), 198.18.0.20:3478 (udp, 86), 224.0.0.251:5353 (mDNS, 9) | none | no |
| `smoke-c` | b2 | 198.18.0.10:8787 (tcp, 360), 198.18.0.101:* (udp, 29088), 198.18.0.103:* (udp, 378), 198.18.0.104:* (udp, 444), 198.18.0.20:3478 (udp, 76), 224.0.0.251:5353 (mDNS, 10) | none | no |
| `smoke-c` | b3 | 198.18.0.10:8787 (tcp, 353), 198.18.0.101:* (udp, 28911), 198.18.0.102:* (udp, 375), 198.18.0.104:* (udp, 7170), 198.18.0.20:3478 (udp, 66), 224.0.0.251:5353 (mDNS, 10) | none | no |
| `smoke-c` | b4 | 198.18.0.10:8787 (tcp, 316), 198.18.0.101:* (udp, 22054), 198.18.0.102:* (udp, 437), 198.18.0.103:* (udp, 7164), 198.18.0.20:3478 (udp, 56), 224.0.0.251:5353 (mDNS, 9) | none | no |
| `smoke-relay` | b1 | 198.18.0.10:8787 (tcp, 414), 198.18.0.102:* (udp, 28481), 198.18.0.103:* (udp, 24193), 198.18.0.104:* (udp, 22), 198.18.0.20:3478 (tcp, 163), 198.18.0.20:3478 (udp, 24832), 198.18.0.20:49165 (udp, 1), 198.18.0.20:49171 (udp, 1), 198.18.0.20:49174 (udp, 5), 198.18.0.20:49177 (udp, 1), 198.18.0.20:49217 (udp, 1), 198.18.0.20:49248 (udp, 1), 224.0.0.251:5353 (mDNS, 10) | none | no |
| `smoke-relay` | b2 | 198.18.0.10:8787 (tcp, 402), 198.18.0.101:* (udp, 28401), 198.18.0.103:* (udp, 4573), 198.18.0.104:* (udp, 22), 198.18.0.20:3478 (tcp, 156), 198.18.0.20:3478 (udp, 4180), 198.18.0.20:49167 (udp, 5), 198.18.0.20:49180 (udp, 1), 198.18.0.20:49232 (udp, 3), 224.0.0.251:5353 (mDNS, 9) | none | no |
| `smoke-relay` | b3 | 198.18.0.10:8787 (tcp, 393), 198.18.0.101:* (udp, 24122), 198.18.0.102:* (udp, 4572), 198.18.0.104:* (udp, 22), 198.18.0.20:3478 (tcp, 128), 198.18.0.20:3478 (udp, 468), 198.18.0.20:49195 (udp, 12), 198.18.0.20:49200 (udp, 4), 198.18.0.20:49215 (udp, 3), 224.0.0.251:5353 (mDNS, 10) | none | no |
| `smoke-relay` | b4 | 198.18.0.10:8787 (tcp, 378), 198.18.0.101:* (udp, 23), 198.18.0.102:* (udp, 23), 198.18.0.103:* (udp, 23), 198.18.0.20:3478 (tcp, 148), 198.18.0.20:3478 (udp, 126), 198.18.0.20:49166 (udp, 4012), 198.18.0.20:49182 (udp, 2), 198.18.0.20:49187 (udp, 336), 198.18.0.20:49207 (udp, 2), 198.18.0.20:49259 (udp, 24601), 224.0.0.251:5353 (mDNS, 10) | none | no |
| `smoke-share0` | b1 | 198.18.0.10:8787 (tcp, 385), 198.18.0.102:* (udp, 29118), 198.18.0.103:* (udp, 28752), 198.18.0.104:* (udp, 29354), 198.18.0.20:3478 (udp, 94), 224.0.0.251:5353 (mDNS, 9) | none | no |
| `smoke-share0` | b2 | 198.18.0.10:8787 (tcp, 402), 198.18.0.101:* (udp, 29026), 198.18.0.103:* (udp, 297), 198.18.0.104:* (udp, 280), 198.18.0.20:3478 (udp, 84), 224.0.0.251:5353 (mDNS, 10) | none | no |
| `smoke-share0` | b3 | 198.18.0.10:8787 (tcp, 380), 198.18.0.101:* (udp, 28682), 198.18.0.102:* (udp, 293), 198.18.0.104:* (udp, 285), 198.18.0.20:3478 (udp, 72), 224.0.0.251:5353 (mDNS, 10) | none | no |
| `smoke-share0` | b4 | 198.18.0.10:8787 (tcp, 367), 198.18.0.101:* (udp, 29267), 198.18.0.102:* (udp, 277), 198.18.0.103:* (udp, 281), 198.18.0.20:3478 (udp, 62), 224.0.0.251:5353 (mDNS, 9) | none | no |
| `smoke-share0-dbg` | b1 | 198.18.0.10:8787 (tcp, 327), 198.18.0.102:* (udp, 146), 198.18.0.103:* (udp, 137), 198.18.0.104:* (udp, 140), 198.18.0.20:3478 (udp, 86), 224.0.0.251:5353 (mDNS, 9) | none | no |
| `smoke-share0-dbg` | b2 | 198.18.0.10:8787 (tcp, 348), 198.18.0.101:* (udp, 145), 198.18.0.103:* (udp, 147), 198.18.0.104:* (udp, 147), 198.18.0.20:3478 (udp, 76), 224.0.0.251:5353 (mDNS, 10) | none | no |
| `smoke-share0-dbg` | b3 | 198.18.0.10:8787 (tcp, 331), 198.18.0.101:* (udp, 145), 198.18.0.102:* (udp, 144), 198.18.0.104:* (udp, 147), 198.18.0.20:3478 (udp, 66), 224.0.0.251:5353 (mDNS, 9) | none | no |
| `smoke-share0-dbg` | b4 | 198.18.0.10:8787 (tcp, 333), 198.18.0.101:* (udp, 173), 198.18.0.102:* (udp, 144), 198.18.0.103:* (udp, 149), 198.18.0.20:3478 (udp, 56), 224.0.0.251:5353 (mDNS, 10) | none | no |
| `smoke-share0-up10` | b1 | 198.18.0.10:8787 (tcp, 526), 198.18.0.102:* (udp, 250), 198.18.0.103:* (udp, 249), 198.18.0.104:* (udp, 243), 198.18.0.20:3478 (udp, 122), 224.0.0.251:5353 (mDNS, 10) | none | no |
| `smoke-share0-up10` | b2 | 198.18.0.10:8787 (tcp, 522), 198.18.0.101:* (udp, 246), 198.18.0.103:* (udp, 240), 198.18.0.104:* (udp, 242), 198.18.0.20:3478 (udp, 112), 224.0.0.251:5353 (mDNS, 10) | none | no |
| `smoke-share0-up10` | b3 | 198.18.0.10:8787 (tcp, 527), 198.18.0.101:* (udp, 246), 198.18.0.102:* (udp, 237), 198.18.0.104:* (udp, 245), 198.18.0.20:3478 (udp, 102), 224.0.0.251:5353 (mDNS, 10) | none | no |
| `smoke-share0-up10` | b4 | 198.18.0.10:8787 (tcp, 504), 198.18.0.101:* (udp, 240), 198.18.0.102:* (udp, 238), 198.18.0.103:* (udp, 242), 198.18.0.20:3478 (udp, 92), 224.0.0.251:5353 (mDNS, 9) | none | no |


### Run `3-c-relay-r2`

Route C, watch-end.mp4 (362.1 MB), host 10 Mbit/s up, friends 10 Mbit/s up, friends pass on: yes, strict home: 4, relay: yes, cap 1200 s. Exit codes: 0 0 0 0

| Browser | Role | Time to first picture | Stalls (count, total, longest) | Played to | Home sent | Home received | Peers direct / relayed | Outcome |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| b1 | host | 0.2 s | 0, 0.0 s, 0.0 s | the end | 1,119.0 MB | 64.0 MB | 2 / 1 | finished |
| b2 | friend | 7.6 s | 63, 287.2 s, 8.5 s | the end | 41.1 MB | 404.0 MB | 2 / 1 | finished |
| b3 | friend | 7.4 s | 63, 284.1 s, 7.2 s | the end | 50.8 MB | 404.5 MB | 2 / 1 | finished |
| b4 | friend | 4.5 s | 65, 289.4 s, 6.6 s | the end | 67.9 MB | 405.5 MB | 0 / 1 | finished |
- Host hashed the file in 5.5 s before it could share it.
- b1 (host): passed on 1,004.5 MB (2.77 copies); pairs relay/udp→srflx/udp, srflx/udp→srflx/udp.
- b2: got 362.1 MB, passed on 17.0 MB, whole file 897.7 s after the host could share; metadata arrived; pairs srflx/udp→relay/udp, srflx/udp→srflx/udp.
- b3: got 362.1 MB, passed on 25.8 MB, whole file 897.2 s after the host could share; metadata arrived; pairs srflx/udp→relay/udp, srflx/udp→srflx/udp.
- b4: got 362.1 MB, passed on 41.2 MB, whole file 896.4 s after the host could share; metadata arrived; pairs srflx/udp→relay/udp.

### Step 4: every address the browser containers contacted

From each browser container's packet capture (all interfaces, so the container's own DNS lookups are included). Known: `198.18.0.10` the test service, `198.18.0.20` the STUN/TURN server, `198.18.0.101`–`104` the four homes' routers (the other browsers' public addresses), `10.201.N.254` the home's own router, `127.0.0.11` Docker's DNS inside the container, `224.0.0.251:5353` multicast DNS, which Chrome uses to announce the hidden `.local` names of its WebRTC host addresses and which never leaves the home network.

| Run | Browser | Address:port (protocol, packets) | DNS names asked | Anything else? |
| --- | --- | --- | --- | --- |
| `3-c-relay-r2` | b1 | 198.18.0.10:8787 (tcp, 2982), 198.18.0.102:* (udp, 606440), 198.18.0.103:* (udp, 626928), 198.18.0.104:* (udp, 22), 198.18.0.20:3478 (tcp, 946), 198.18.0.20:3478 (udp, 638520), 198.18.0.20:49188 (udp, 1), 198.18.0.20:49229 (udp, 1), 198.18.0.20:49252 (udp, 3), 198.18.0.20:49258 (udp, 2), 224.0.0.251:5353 (mDNS, 9) | none | no |
| `3-c-relay-r2` | b2 | 198.18.0.10:8787 (tcp, 2963), 198.18.0.101:* (udp, 605299), 198.18.0.103:* (udp, 37620), 198.18.0.104:* (udp, 24), 198.18.0.20:3478 (tcp, 864), 198.18.0.20:3478 (udp, 871), 198.18.0.20:49166 (udp, 52886), 198.18.0.20:49191 (udp, 1), 224.0.0.251:5353 (mDNS, 9) | none | no |
| `3-c-relay-r2` | b3 | 198.18.0.10:8787 (tcp, 2954), 198.18.0.101:* (udp, 625795), 198.18.0.102:* (udp, 37631), 198.18.0.104:* (udp, 24), 198.18.0.20:3478 (tcp, 861), 198.18.0.20:3478 (udp, 849), 198.18.0.20:49181 (udp, 48400), 224.0.0.251:5353 (mDNS, 9) | none | no |
| `3-c-relay-r2` | b4 | 198.18.0.10:8787 (tcp, 2975), 198.18.0.101:* (udp, 24), 198.18.0.102:* (udp, 12), 198.18.0.103:* (udp, 12), 198.18.0.20:3478 (tcp, 906), 198.18.0.20:3478 (udp, 102247), 198.18.0.20:49183 (udp, 636516), 198.18.0.20:49205 (udp, 15), 198.18.0.20:49219 (udp, 15), 198.18.0.20:49233 (udp, 2), 198.18.0.20:49247 (udp, 2), 224.0.0.251:5353 (mDNS, 10) | none | no |
