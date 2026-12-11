# The eleven channel videos: host profile and device runs (2026‑12‑11)

TODO entry: "[T2] Video: run all eleven WorldFoundryGDK channel videos through the matrix" (TODO.md). Parent record:
[docs/testing/2026-12-10-video-player.md](2026-12-10-video-player.md), section "Full matrix through the real player on Cast1".

The eleven videos are the owner's own public channel (WorldFoundryGDK), downloaded with `dev/video-real-fixtures.sh` into
`artifacts/video-fixtures/serve/real_<id>.mp4` (320×240, 30 fps, H.264 Main, HE-AAC stereo 44.1 kHz; bundled in the debug APK with `HB_FIXTURES=1`
and served over HTTP from the host's Range server, [port 8099](http://192.168.4.25:8099/)). The first matrix (build 0.1.252) asked only "is a picture drawn". This record asks, per video:
does it play **to the end**, with the **right picture**, **in sync**, with **audio**. Phase 1 (this section) is host-only: what a correct
playback should look and sound like, so that a black start or a silent stretch is expected rather than a failure.

## Host profile

Produced by `python3 -I dev/video-real-profile.py` (ffprobe, ffmpeg `signalstats`, `silencedetect`, `ebur128`); the raw per-second luma timelines
and per-frame data are written to `artifacts/video-fixtures/profile/real_<id>.json` (git-ignored). Definitions:

- **Luma** is the per-second mean of Y over the frame (0 to 255), shown as min to max of those per-second means.
- **Black** is a stretch of 3 s or more in which the 90th-percentile luma is 24 or less: black or near-black, so a dark scene is listed too. Seconds.
- **Silent** is a stretch of 2 s or more below −50 dB. Seconds.
- **Loudness** is the integrated loudness (EBU R128). All eleven are between −21 and −31 LUFS, so none is inaudibly quiet.
- **Capture candidates** are the instants (seconds of media time) the device captures should show: for each of 20, 40, 60 and 80 % of the
  duration, the calmest second within ±10 % of it whose contrast (90th minus 10th percentile luma) is at least 30 in every frame of a ±1 s window.
  None lies in a black stretch. A dark video has fewer (`oXRVlcC93JI` has two).

| File | Duration | fps | Video | Audio | Luma (per-second mean, min–max) | Black (s) | Silent (s) | Loudness | Capture candidates (s) |
|---|---|---|---|---|---|---|---|---|---|
| `real_52PXkCp3oKU.mp4` | 52.2 s | 30 | h264 Main 320x240 | aac HE-AAC 44100 Hz stereo | 26.5–131.6 (mean 55.5) | none | 0.0–2.7 | -25.4 LUFS | 15.5, 16.5, 36.5, 39.5 |
| `real_5OHWsrw2A5Q.mp4` | 68.5 s | 30 | h264 Main 320x240 | aac HE-AAC 44100 Hz stereo | 14.4–58.7 (mean 31.3) | none | none | -25.4 LUFS | 18.5, 25.5, 38.5, 49.5 |
| `real_A57lCTdXqMY.mp4` | 62.7 s | 30 | h264 Main 320x240 | aac HE-AAC 44100 Hz stereo | 12.3–39.9 (mean 35.1) | none | none | -29.7 LUFS | 13.5, 28.5, 42.5, 46.5 |
| `real_MACy4MwqeKY.mp4` | 68.9 s | 30 | h264 Main 320x240 | aac HE-AAC 44100 Hz stereo | 24.4–64.7 (mean 33.6) | none | none | -21.9 LUFS | 9.5, 30.5, 35.5, 51.5 |
| `real_MFUa0ZCAS50.mp4` | 65.1 s | 30 | h264 Main 320x240 | aac HE-AAC 44100 Hz stereo | 1–252.4 (mean 66.2) | 0.0–4.9 | none | -21.0 LUFS | 8.5, 20.5, 45.5, 46.5 |
| `real_SqUm7VD4wMY.mp4` | 46.3 s | 30 | h264 Main 320x240 | aac HE-AAC 44100 Hz stereo | 35.4–251.4 (mean 64.4) | none | none | -25.6 LUFS | 10.5, 21.5, 31.5, 33.5 |
| `real_TIk49kxEN4I.mp4` | 192.1 s | 30 | h264 Main 320x240 | aac HE-AAC 44100 Hz stereo | 3.6–150.1 (mean 46.5) | none | none | -22.7 LUFS | 28.5, 75.5, 131.5, 156.5 |
| `real_aXNZIq05c_s.mp4` | 61.2 s | 30 | h264 Main 320x240 | aac HE-AAC 44100 Hz stereo | 7.8–33.7 (mean 17.5) | none | none | -28.7 LUFS | 6.5, 19.5, 38.5, 50.5 |
| `real_oXRVlcC93JI.mp4` | 46.1 s | 30 | h264 Main 320x240 | aac HE-AAC 44100 Hz stereo | 5.6–38.1 (mean 16.9) | 0.0–8.7, 9.6–13.0 | none | -28.7 LUFS | 20.5, 38.5 |
| `real_qAHeZh2yPck.mp4` | 72.5 s | 30 | h264 Main 320x240 | aac HE-AAC 44100 Hz stereo | 3.3–188.8 (mean 28.4) | 67.6–70.9 | 0.0–3.3 | -27.0 LUFS | 7.5, 34.5, 44.5, 55.5 |
| `real_yrW6g6VryjQ.mp4` | 48.4 s | 30 | h264 Main 320x240 | aac HE-AAC 44100 Hz stereo | 11.6–92.2 (mean 21.2) | none | none | -31.2 LUFS | 8.5, 20.5, 32.5, 39.5 |

Every video has one video and one audio stream, a constant 30 fps and a stream start of 0. The video track is 0.11 to 0.14 s shorter than the container
duration (the audio runs on a little), so "played to the end" is judged against the duration column with a tolerance of a second or two.

## Per-video notes

- **`real_52PXkCp3oKU`** (52.2 s). A bright first second (mean luma 131.6, then 65 and below); **silent for the first 2.7 s**. Otherwise steady, no black.
- **`real_5OHWsrw2A5Q`** (68.5 s). Moderate picture (14 to 59), audio throughout. Nothing unusual.
- **`real_A57lCTdXqMY`** (62.7 s). Dim but steady (12 to 40), audio throughout. Nothing unusual.
- **`real_MACy4MwqeKY`** (68.9 s). First second bright (64.7), then 24 to 33; audio throughout.
- **`real_MFUa0ZCAS50`** (65.1 s). **Black for its first 4.9 s** (luma 1.0 in seconds 0 to 3, 5.7 in second 4) while the audio plays; the picture starts at 5 s. It ends on a white end card from 61 s (luma 178 to 252). A capture before 6 s is expected to be black (compare verdict PASS‑FLAT at best). This is the clip whose "player closes at 25 s" turned out to be a resumed place, see [the plan](../plans/2026-12-11-player-closes-early.md).
- **`real_SqUm7VD4wMY`** (46.3 s). Bright picture (35 to 83), ending on a white frame in its last second (251). Audio throughout.
- **`real_TIk49kxEN4I`** (192.1 s, the longest: 3 min 12 s). Varied (4 to 150), bright passages at 5 to 8 s, 48 s, 134 to 136 s and 150 to 152 s; ends dark (luma 3.6 in its last second, under the 3 s black threshold). Audio throughout.
- **`real_aXNZIq05c_s`** (61.2 s). Dark but not black (8 to 34), audio throughout. Compare checks here are usually WEAK or PASS depending on the instant; use the candidates.
- **`real_oXRVlcC93JI`** (46.1 s). **A dark demo video**: per-second mean luma 5.6 to 38. The black detector lists 0 to 8.7 s and 9.6 to 13.0 s because the picture there is dark with little bright content (mean luma 5.6 to 8, against 1.0 in the truly black start of `real_MFUa0ZCAS50`); it is a picture, not black. The first 30 s are the darkest (5.6 to 15). Only two high-contrast capture instants exist (20.5 and 38.5 s), and a comparison here is never better than WEAK when the contrast is low.
- **`real_qAHeZh2yPck`** (72.5 s). **Silent for the first 3.3 s**, with a bright first second (113.7). **Near-black from 67.6 to 70.9 s** (luma 3 to 7), then a bright final second (188.8). The black stretch is a fade, so a capture after 67 s is not informative.
- **`real_yrW6g6VryjQ`** (48.4 s). Bright first second (92.2), then 11 to 23; audio throughout. The one that needed the current yt-dlp to download.

## Comparing a device frame with the source (`dev/video-real-compare.py`)

`dev/video-real-compare.py DEVICE.png SOURCE.mp4 SECONDS` crops the 1920×1080 screenshot to the video rectangle (the source's aspect fitted and centred:
a 4:3 video is 1440×1080 at x = 240; `--rect` overrides), reduces it and the source frame to 64×48 grayscale by the same box filter, and scores
the pair: **mad** (mean absolute difference, 0 to 255) and **corr** (Pearson correlation, −1 to 1; undefined when a picture is flat, standard deviation under 2).
The source is searched over SECONDS ± 3 s frame by frame, because the screenshot time and the media position differ by the start-up latency; the best
match is judged and its **offset** reported. A steady offset is start latency; an offset that changes along one video is the picture drifting against the clock.

| Verdict | Rule (on the best match) | Meaning |
|---|---|---|
| PASS | corr ≥ 0.90 and mad ≤ 12 | the same picture |
| WEAK | corr ≥ 0.75 and mad ≤ 25, or both pictures low-contrast (std < 8) with corr ≥ 0.5 and mad ≤ 8 | similar; look at it (heavy compression, a dark scene, a transition) |
| FAIL | anything else | a different picture, a black or blank screen against a real one |
| PASS‑FLAT | both pictures flat (std < 2) and mad ≤ 6 | black against black: matches, but carries no information |

Exit status 0 for PASS and PASS‑FLAT, 10 WEAK, 11 FAIL, 2 error. It also warns when more than 2 % of the bright pixels lie outside the expected rectangle
(a stretched or mis-sized picture).

Host-only calibration (synthetic 1920×1080 screenshots made with ffmpeg: letterboxed frame, optional noise; `real_TIk49kxEN4I` at 75 s unless noted):

| Case | corr | mad | Offset | Verdict |
|---|---|---|---|---|
| clean frame against itself | 1.000 | 0.5 | +0.00 s | PASS |
| with noise (σ 3) | 1.000 | 0.3 | +0.00 s | PASS |
| with noise, brightness +0.04 and contrast 0.92 | 0.993 | 11.8 | +0.00 s | PASS (close to the mad limit; a level error of this size is the largest the rule tolerates) |
| screenshot of 75 s, expected 77 s | 1.000 | 0.3 | −2.00 s | PASS, offset found; at exactly 77 s it would be corr 0.44, mad 19 |
| screenshot of 75 s, expected 90 s (outside ± 3 s) | 0.39 | 26.1 | +2.37 s | FAIL |
| a different video (`real_5OHWsrw2A5Q` at 40 s) | 0.35 | 26.3 | +1.23 s | FAIL |
| black screen against a picture | n/a | | | FAIL |
| black screen against the black first 5 s of `real_MFUa0ZCAS50` | n/a | 3 | +0.00 s | PASS‑FLAT |
| dark video (`real_oXRVlcC93JI`) against itself with noise | 0.6 to 0.97 | 1 to 7 | | PASS or WEAK |
| dark video against another dark video | 0.30 | 9.8 | | FAIL |

`python3 -I -m unittest discover -s dev -p 'test_video_real_compare.py' -v` runs 14 tests of this (the video-backed ones skip when the files are absent).
A caveat on dark videos: with so little signal a match is never better than WEAK; choose capture instants from the candidates column above, where the
contrast is high, so most checks can reach PASS.

## Device runs

Phase 2 (Cast1, real player, full length) is pending: Cast1 is in use by another session. The plan is in the commit message and the report that
accompanies this file; results will be appended here.
