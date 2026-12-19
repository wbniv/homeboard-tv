# Nest MKV conversion: fixtures, MkvPreparation and desktop playback

2026‑12‑18 · branch `mkv-nest-test` · TODO: **Nest playback: representative MKV conversion test** ·
plans: [MKV conversion](../plans/2026-12-14-mkv-conversion.md),
[Nest phone-stream test](../plans/2026-12-14-nest-hub-max-phone-stream-test.md),
[FFmpegKit investigation](../investigations/2026-12-13-ffmpegkit-retirement-and-successors.md)

This record covers the part that needs no phone or Cast screen. The Pixel and Nest steps are held until the
streaming rewrite (`stream-one-system`, `stream-add-screen`) is on `main`; on 2026‑12‑18 it was not
(`git log main` ended at `8873f76`). Those steps are written out, ready to run, in
[Held: Pixel and Nest playback](#held-pixel-and-nest-playback).

## Results

| # | Check | Where it ran | Result |
|---|---|---|---|
| 1 | Fixtures with the track layouts real MKVs carry | host ffmpeg 8.0.1 | PASS: 9 layouts, 1 s committed copies, 30 s and 22‑minute copies generated |
| 2a | `MatroskaTracks` on every real fixture's bytes | JVM (Robolectric), container | PASS: 8/8 tiny fixtures and the 22‑minute one |
| 2b | `MkvPreparation.eligible` and `remux` accept and refuse as expected | JVM, fake extractor | PASS: 2 accepted, 6 refused, no partial output left |
| 2c | Unreadable or partly downloaded MKV gives the localized failure | JVM | FAIL before the fix (`but was:<null>`), PASS after: [bug fixed](#bug-fixed-raw-parser-messages-reached-the-user) |
| 2d | Validity, moov position and A/V sync of **MediaMuxer's** MP4 | Pixel, pending | NOT RUN: the file cannot be pulled through the coordinator; 0.1.345 logs its box order and per-track timestamps instead ([device run](#device-run-18-december)), and the Pixel was unreachable |
| 2e | The same, for an ffmpeg stand-in of each conversion | host | see [the host table](#3-host-stand-in-conversions-and-desktop-chrome) |
| 3 | Desktop Chrome playback over HTTP ranges, moov at start and at end | host, headless Chrome | see [the host table](#3-host-stand-in-conversions-and-desktop-chrome) |
| 4 | Engines for what MkvPreparation refuses | sources | [comparison](#4-engines-for-the-refused-cases) |
| 5 | Pixel preparation, Nest playback and seeking | Pixel + Nest via the coordinator | PARTLY: the 30 s clip was prepared on the Pixel and played to its end on the Nest (19:06, Will's taps inside group `G‑a2295638c149`); seeking, the long clip, refusals of the fixtures and cancel are not run ([evening](#evening-1900-onward)) |

## What real MKV files contain

No real file was inspected: the brief rules out searching Will's files, and the plan's step "inspect Will's
actual MKV with an approved file access method" is still open. The fixtures model the layouts that MKV
releases commonly use, each as a separate file so each refusal has one cause:

| Fixture | Declared tracks | Android's Matroska extractor exposes | MkvPreparation |
|---|---|---|---|
| `h264_aac.mkv` | H.264 High (B‑frames) + AAC mono | `video/avc`, `audio/mp4a-latm` | accepts |
| `h264_ac3.mkv` | H.264 + AC‑3 5.1 | `video/avc` only: the AC‑3 track is dropped | refuses |
| `h264_eac3.mkv` | H.264 + E‑AC‑3 5.1 | `video/avc` only | refuses |
| `hevc_aac.mkv` | HEVC Main + AAC | `video/hevc`, `audio/mp4a-latm` | refuses |
| `h264_aac_2audio.mkv` | H.264 + AAC (eng, default) + AAC (jpn) | three tracks | refuses |
| `h264_aac_srt.mkv` | H.264 + AAC + SRT | two tracks: subtitles are never exposed | refuses |
| `h264_aac_ass_font.mkv` | H.264 + AAC + ASS + font attachment | two tracks | refuses |
| `h264_aac_live.mkv` | H.264 + AAC written to a pipe: unknown-size Segment and Clusters, no Cues | two tracks | accepts |
| `long_h264_aac.mkv` | H.264 + AAC, 22 minutes, 320×180 | two tracks | accepts |

The extractor column comes from AOSP
[MatroskaExtractor.cpp](https://android.googlesource.com/platform/frameworks/av/+/refs/heads/main/media/module/extractors/mkv/MatroskaExtractor.cpp):
it has no branch for `A_AC3`, `A_EAC3` or `A_DTS` (it logs "is not supported" and skips the track) and it
skips every track type other than video and audio. Two consequences:

- **The independent Matroska track check is load-bearing.** For the subtitle fixtures Android reports a
  normal two-track H.264 + AAC file. Without `MatroskaTracks`, MkvPreparation would remux it and silently
  drop the subtitles. For AC‑3 and E‑AC‑3 it is the track count (1, not 2) that refuses; without that check
  the output would be silent video. `subtitlesAreRefusedEvenThoughAndroidReportsTwoUsableTracks` pins this.
- **AC‑3 and E‑AC‑3 cannot be reached through the platform at all.** Converting them needs a demuxer other
  than `MediaExtractor` (Media3, libvlc or FFmpeg), not just an encoder.

### Fixture script

`dev/mkv-fixtures.sh` (`-h` for usage) writes three sets, all synthetic (ffmpeg lavfi), each with a white
frame and a 100 ms 1 kHz beep together every 5 s for sync checks:

- `--tiny`: 1 s, 96×54, committed under `launcher/app/src/test/resources/mkv-fixtures/` (8 files, 132 KB in
  all, with `manifest.tsv`).
- `--samples`: 30 s, 640×360, 25 fps, under `artifacts/mkv-fixtures/` (not committed, 1.9 to 4.1 MB each).
- `--long`: 22 minutes, 320×180, 22.5 MB, under `artifacts/mkv-fixtures/` (not committed).

```text
$ dev/mkv-fixtures.sh --tiny --samples --long
artifacts/mkv-fixtures (ffprobe: name, bytes, streams, duration in seconds)
h264_aac_2audio.mkv        2666480  h264|High|video|640|360 aac|LC|audio|1|eng aac|LC|audio|1|jpn 30.021000
h264_aac_ass_font.mkv      2641707  h264|High|video|640|360 aac|LC|audio|1 ass|unknown|subtitle|N/A|N/A|eng unknown|unknown|attachment 30.021000
h264_aac_live.mkv          2641881  h264|High|video|640|360 aac|LC|audio|1 30.000000
h264_aac.mkv               2640884  h264|High|video|640|360 aac|LC|audio|1 30.021000
h264_aac_srt.mkv           2641081  h264|High|video|640|360 aac|LC|audio|1 subrip|unknown|subtitle|N/A|N/A|eng 30.021000
h264_ac3.mkv               4062629  h264|High|video|640|360 ac3|unknown|audio|6 30.000000
h264_eac3.mkv              3582361  h264|High|video|640|360 eac3|unknown|audio|6 30.000000
hevc_aac.mkv               1915061  hevc|Main|video|640|360 aac|LC|audio|1 30.021000
long_h264_aac.mkv         22548540  h264|High|video|320|180 aac|LC|audio|1 1320.021000
launcher/app/src/test/resources/mkv-fixtures: 133000 bytes in all
```

## 2. MkvPreparation in JVM tests

Robolectric has no media framework, so the test replaces `MediaExtractor` with a fake that reports the
tracks in the manifest's `android` column and interleaves one second of samples by timestamp. Everything
else is the real code: `MatroskaTracks` reads the real file through the real `ContentResolver` and
`ParcelFileDescriptor` path, and `remux` runs its loop, space checks, cancellation and cleanup. Robolectric's
`MediaMuxer` shadow writes raw samples, so the output is checked for having every sample of both tracks, not
for being an MP4.

```text
$ dev/container.sh run ./gradlew --no-daemon -q :app:testDebugUnitTest \
    --tests com.gathin.tvhome.MkvPreparationFixturesTest --tests com.gathin.tvhome.MatroskaTracksTest
BUILD SUCCESSFUL
com.gathin.tvhome.MatroskaTracksTest tests 3 failures 0 errors 0 skipped 0
com.gathin.tvhome.MkvPreparationFixturesTest tests 8 failures 0 errors 0 skipped 0

$ task check
BUILD SUCCESSFUL in 10m 14s   (1,223 JVM tests: 0 failures, 0 errors, 1 skipped;
                               Python: 7 + 71 + 8 tests OK; lintDebug passed)
```

| Test | What it shows |
|---|---|
| `matroskaTrackCheckReadsEveryRealFixture` | The parser handles ffmpeg's real layout (SeekHead, Void, CRC‑32, Tags, Attachments, unknown-size Segment): exactly the 1‑video + 1‑audio files pass, AC‑3 and HEVC included, because codecs are the extractor's job. |
| `eligibleMatchesTheManifestForEveryFixture` | `eligible` accepts `h264_aac` and `h264_aac_live`, refuses the other six. |
| `subtitlesAreRefusedEvenThoughAndroidReportsTwoUsableTracks` | See above. |
| `remuxRefusesIneligibleFixturesAndLeavesNoOutput` | Refusals give `hb_stream_prepare_tracks` and leave nothing in `cache/cast-preparation`. |
| `remuxWritesEverySampleOfBothTracksForEligibleFixtures` | Every sample of both tracks reaches the muxer; output is a private `video-*.mp4`. |
| `cancellationPartWayThroughDeletesTheOutput` | Cancelling after 20 samples throws `CancellationException` and deletes the partial file. |
| `unreadableFilesFailWithTheLocalizedMessage` | The regression test for the bug below. |
| `longFixtureWhenGenerated` | The 22‑minute file passes; it skips (does not fail) when `--long` was not run. |

### Bug fixed: raw parser messages reached the user

`StreamService` shows a failed start's `getMessage()` to the user. `MkvPreparation.eligible` let
`MatroskaTracks`'s `IOException`s through unchanged, so an MKV that is only partly downloaded, as an
unfinished torrent download is, showed **"Invalid element size"**, and one cut inside its header showed
**"null"** (an `EOFException` has no message). An extractor or muxer `IOException` leaked its framework
text the same way. They now become `hb_stream_prepare_failed`, the existing localized "The video could not be
prepared. Choose another video or try again."

Before the fix (`f1b93a3^` plus the new test):

```text
8 tests, failures 1
unreadableFilesFailWithTheLocalizedMessage java.lang.AssertionError: cut at 3 bytes expected:<The video could not be prepared. Choose another video or try again.> but was:<null>
```

After: 8 of 8 pass (above). `File.createTempFile` failing in `remux` still throws a raw message; it sits
before the method's `try` and is left alone to keep the change small.

### What the JVM cannot show

MediaMuxer is native. From AOSP
[MPEG4Writer.cpp](https://android.googlesource.com/platform/frameworks/av/+/refs/heads/main/media/libstagefright/MPEG4Writer.cpp),
as MediaMuxer uses it: the writer reserves a small `free` box after `ftyp` (`estimateMoovBoxSize()` with no
duration or size hint, so about 3 KiB) and moves the moov to the **end** when it does not fit, logging "The
mp4 file will not be streamable". Any real film's moov (24 KB for the 30 s sample, 1 MB or so for the
22‑minute one) does not fit, so **expect MkvPreparation's output to have its moov at the end**. The writer
emits `ctts` and an edit list, and
[MediaMuxer](https://developer.android.com/reference/android/media/MediaMuxer) supports B‑frames in MP4 from
API 25; the Pixel is far past that, but the output's sync with B‑frames is unmeasured until a device run
pulls the prepared file back.

## 3. Host stand-in conversions and desktop Chrome

`dev/mkv-host-check.py` (`-h`) makes, with ffmpeg, the MP4 each fixture needs, then checks it: `ffprobe`, a
full decode, the top-level box order, sync from the flashes and beeps, and headless Google Chrome playing it
from a local HTTP server that honours byte ranges, logs every request and is rate-limited to 4 MB/s (about
32 Mbit/s, a modest phone Wi‑Fi rate). The page starts playback, waits for 1 s of progress, seeks to 70 %
and waits for 1 s of progress after the seek. "remux" copies both streams as MkvPreparation does, with the
moov at the end as MediaMuxer leaves it; "remux_faststart" is the same with the moov moved to the front.

```text
$ dev/mkv-host-check.py            # then --only long_h264_aac.mkv; --summarize prints this table
```

ffmpeg: ffmpeg version 8.0.1-3ubuntu2 Copyright (c) 2000-2025 the FFmpeg developers  
chrome: Google Chrome 158.0.8127.88  
server rate limit: 4.0 MB/s

| Fixture | Output | Streams | moov | Decode errors | A/V gap at end | Sync, worst | Chrome | Start → playing | Seek → resumed | Requests before playing | Range pattern |
|---|---|---|---|---|---|---|---|---|---|---|---|
| h264_aac.mkv | original MKV | h264 + aac 1ch | — | — | — | 19 ms (6/6) | PASS | 2120 ms | 2237 ms | 1, 2.64 MB | `0+2640884 [loadedmetadata] [playing] [playing] [seek] [seeked] [playing] [resumed]` |
| h264_aac.mkv | remux | h264 + aac 1ch | end | 0 | 37 ms | 19 ms (6/6) | PASS | 487 ms | 2259 ms | 3, 2.81 MB | `0+196608 2621440+28864 65536+2584768 [loadedmetadata] [playing] [seek] [seeked] [playing] ` |
| h264_aac.mkv | remux_faststart | h264 + aac 1ch | start | 0 | 37 ms | 19 ms (6/6) | PASS | 885 ms | 1750 ms | 1, 2.65 MB | `0+2650304 [loadedmetadata] [playing] [seek] [seeked] [playing] [resumed]` |
| h264_aac_live.mkv | original MKV | h264 + aac 1ch | — | — | — | 19 ms (6/6) | PASS | 392 ms | 1500 ms | 1, 2.64 MB | `0+2641881 [loadedmetadata] [playing] [seek] [seeked] [playing] [resumed]` |
| h264_aac_live.mkv | remux | h264 + aac 1ch | end | 0 | 37 ms | 19 ms (6/6) | PASS | 622 ms | 1595 ms | 2, 0.29 MB | `0+262144 2621440+28864 [loadedmetadata] [playing] 196608+2453696 [seek] [seeked] [playing]` |
| h264_ac3.mkv | original MKV | h264 + ac3 6ch | — | — | — | 25 ms (6/6) | FAIL (no sound) | 393 ms | 3014 ms | 1, 4.06 MB | `0+4062629 [loadedmetadata] [playing] [seek] 4030464+32165 [seeked] [playing] [playing] [re` |
| h264_ac3.mkv | remux | h264 + ac3 6ch | end | 0 | 16 ms | 25 ms (6/6) | FAIL (no sound) | 352 ms | 1511 ms | 3, 4.18 MB | `0+131072 4030464+39962 [loadedmetadata] 65536+4004890 [playing] [seek] [seeked] [playing] ` |
| h264_ac3.mkv | audio_to_aac | h264 + aac 2ch | end | 0 | 16 ms | 15 ms (6/6) | PASS | 560 ms | 1425 ms | 3, 3.18 MB | `0+131072 3047424+31079 65536+3012967 [loadedmetadata] [playing] [seek] [playing] [seeked] ` |
| h264_eac3.mkv | original MKV | h264 + eac3 6ch | — | — | — | 25 ms (6/6) | FAIL (no sound) | 201 ms | 1187 ms | 1, 3.58 MB | `0+3582361 [loadedmetadata] [playing] [seek] [seeked] [playing] [resumed]` |
| h264_eac3.mkv | remux | h264 + eac3 6ch | end | 0 | 16 ms | 25 ms (6/6) | FAIL (no sound) | 95 ms | 1220 ms | 3, 3.77 MB | `0+196608 3538944+51228 65536+3524636 [loadedmetadata] [playing] [seek] [seeked] [playing] ` |
| h264_eac3.mkv | audio_to_aac | h264 + aac 2ch | end | 0 | 16 ms | 15 ms (6/6) | PASS | 259 ms | 1399 ms | 3, 3.09 MB | `0+131072 2916352+53084 65536+2903900 [loadedmetadata] [playing] [seek] [seeked] [playing] ` |
| hevc_aac.mkv | original MKV | hevc + aac 1ch | — | — | — | 19 ms (6/6) | FAIL (no picture) | 274 ms | 1375 ms | 1, 1.92 MB | `0+1915061 [loadedmetadata] [playing] [seek] [seeked] [playing] [resumed]` |
| hevc_aac.mkv | remux | hevc + aac 1ch | end | 0 | 37 ms | 19 ms (6/6) | FAIL (no picture) | 305 ms | 1360 ms | 3, 2.11 MB | `0+196608 1867776+55776 65536+1858016 [loadedmetadata] [playing] [seek] [seeked] [playing] ` |
| hevc_aac.mkv | video_to_h264 | h264 + aac 1ch | end | 0 | 37 ms | 20 ms (6/6) | PASS | 477 ms | 1672 ms | 3, 3.17 MB | `0+131072 3047424+28534 65536+3010422 [loadedmetadata] [playing] [seek] [seeked] [playing] ` |
| h264_aac_2audio.mkv | original MKV | h264 + aac 1ch + aac 1ch | — | — | — | 19 ms (6/6) | PASS | 547 ms | 1325 ms | 1, 2.67 MB | `0+2666480 [loadedmetadata] [playing] [seek] [seeked] [playing] [resumed]` |
| h264_aac_2audio.mkv | remux_all_audio | h264 + aac 1ch + aac 1ch | end | 0 | 37 ms | 19 ms (6/6) | PASS | 335 ms | 1500 ms | 3, 2.80 MB | `0+131072 2621440+58044 [loadedmetadata] 65536+2613948 [playing] [seek] [seeked] [playing] ` |
| h264_aac_2audio.mkv | remux_first_audio | h264 + aac 1ch | end | 0 | 37 ms | 19 ms (6/6) | PASS | 522 ms | 1485 ms | 3, 2.74 MB | `0+131072 2621440+28864 65536+2584768 [loadedmetadata] [playing] [seek] [seeked] [playing] ` |
| h264_aac_srt.mkv | original MKV | h264 + aac 1ch + subrip | — | — | — | 19 ms (6/6) | PASS | 657 ms | 1481 ms | 1, 2.64 MB | `0+2641081 [loadedmetadata] [playing] [seek] [seeked] [playing] [resumed] [playing]` |
| h264_aac_srt.mkv | remux_av_vtt | h264 + aac 1ch | end | 0 | 37 ms | 19 ms (6/6) | PASS, 1 cue(s) | 514 ms | 1563 ms | 2, 0.49 MB | `0+458752 2621440+28864 [loadedmetadata] [playing] 327680+2322624 [seek] [seeked] [playing]` |
| h264_aac_ass_font.mkv | original MKV | h264 + aac 1ch + ass + None | — | — | — | 19 ms (6/6) | PASS | 878 ms | 1437 ms | 1, 2.64 MB | `0+2641707 [loadedmetadata] [playing] [seek] [seeked] [playing] [resumed]` |
| h264_aac_ass_font.mkv | remux_av_vtt | h264 + aac 1ch | end | 0 | 37 ms | 19 ms (6/6) | PASS, 1 cue(s) | 957 ms | 1531 ms | 2, 0.62 MB | `0+589824 2621440+28864 [loadedmetadata] [playing] [playing] [seek] 1736704+913600 [seeked]` |
| long_h264_aac.mkv | original MKV | h264 + aac 1ch | — | — | — | 19 ms (24/24) | PASS | 214 ms | 1406 ms | 1, 6.55 MB | `0+6553600 [loadedmetadata] [playing] [seek] 22511616+36924 15695872+5701632 [seeked] [play` |
| long_h264_aac.mkv | remux | h264 + aac 1ch | end | 0 | 21 ms | 19 ms (24/24) | PASS | 520 ms | 1547 ms | 2, 1.27 MB | `0+262144 21921792+1009761 [loadedmetadata] [playing] [seek] 15269888+6553600 [seeked] [pla` |
| long_h264_aac.mkv | remux_faststart | h264 + aac 1ch | start | 0 | 21 ms | 19 ms (24/24) | PASS | 500 ms | 1501 ms | 1, 6.49 MB | `0+6488064 [loadedmetadata] [playing] [seek] 16285696+6160384 [seeked] [playing] [resumed]` |

The 22‑minute file again with the server limited to 1 MB/s (8 Mbit/s), `--rate 1 --out artifacts/mkv-host-check-1MBps`:

| Fixture | Output | Streams | moov | Decode errors | A/V gap at end | Sync, worst | Chrome | Start → playing | Seek → resumed | Requests before playing | Range pattern |
|---|---|---|---|---|---|---|---|---|---|---|---|
| long_h264_aac.mkv | original MKV | h264 + aac 1ch | — | — | — | 19 ms (24/24) | PASS | 448 ms | 1500 ms | 1, 1.77 MB | `0+1769472 [loadedmetadata] [playing] [seek] 22511616+36924 15695872+1572864 [seeked] [play` |
| long_h264_aac.mkv | remux | h264 + aac 1ch | end | 0 | 21 ms | 19 ms (24/24) | PASS | 1715 ms | 1578 ms | 2, 1.21 MB | `0+196608 21921792+1009761 [loadedmetadata] [playing] [seek] 15269888+1703936 [seeked] [pla` |
| long_h264_aac.mkv | remux_faststart | h264 + aac 1ch | start | 0 | 21 ms | 19 ms (24/24) | PASS | 1512 ms | 1721 ms | 1, 2.95 MB | `0+2949120 [loadedmetadata] [playing] [seek] 16285696+1835008 [seeked] [playing] [resumed]` |

Columns: *Sync, worst* is the largest flash-to-beep offset over the paired markers (the 22‑minute file is
checked in its first and last minute); a 25 fps frame is 40 ms and the audio analysis resolves 10 ms.
*Start → playing* and *Seek → resumed* are measured in the page from script start and from the seek command
to 1 s of progress past the target. *Requests before playing* counts the requests that started before the
`playing` event and all the bytes they carried. The *Range pattern* lists each request as `offset+bytes`.

What it shows:

- **Remuxing keeps sync.** Every stand-in output's worst offset equals its source's (19 ms; 25 ms for the
  AC‑3 and E‑AC‑3 sources, 15 ms after AAC conversion), including the B‑frame H.264 and the piped file. This
  is ffmpeg's muxer; MediaMuxer's is the device check above.
- **The moov at the end costs one extra range request, not a download.** Chrome reads the first 128 to
  256 KB, jumps to the moov at the end, then reads from the start of `mdat`. For the 22‑minute file at 4 MB/s
  that is 395 ms to `loadedmetadata` against 338 ms with the moov at the front, and both reached `playing`
  at about 0.5 s; at 1 MB/s, 1,715 ms against 1,512 ms. The 1 MB moov has to be fetched either way, so the
  layout costs one request and the 128 to 256 KB read before it, about 0.2 s on a slow link. For the 30 s clips the difference is inside run-to-run noise (487 ms with the moov at the end, 885 ms at the front). Seeking to 70 % was one range request in both
  layouts. The phone's server must answer a range that starts near the end, which `StreamFileServer` already
  does for seeking. Moving the moov to the front would mean rewriting the whole prepared file on the phone
  (ffmpeg took 5.1 s against 1.5 s on this host for 22 minutes); the evidence does not justify that cost
  for Chrome. The Nest's own receiver is the check that settles it.
- **Chrome on desktop plays H.264 + AAC MKV directly**, including the piped one, but Cast's media list does
  not include Matroska, so this does not mean the receiver will.
- **AC‑3 and E‑AC‑3 play silently**, in MKV and in MP4: picture, no sound, no error event. A remux that kept
  them would look like success on a screen without those decoders. Converting the audio to AAC fixed it.
- **HEVC plays sound with no picture** in this Linux Chrome (no HEVC decoder); converting to H.264 fixed it.
  The Hub does not list HEVC either.
- **Two audio tracks play** (the first, default one); Chrome exposes no audio-track switching here.
- **Subtitles as a WebVTT side file load** (1 cue each, from SRT and from ASS, the ASS styling dropped).

## 4. Engines for the refused cases

| Need | Media3 Transformer | libvlc (already shipped) | FFmpegKit-style fork |
|---|---|---|---|
| Read MKV with AC‑3/E‑AC‑3 | Demuxes (Media3's own Matroska extractor) but decodes only with the phone's MediaCodec decoders; Transformer does not use ExoPlayer's software decoder modules. Pixel 8 Pro AC‑3/E‑AC‑3 decoders: **yes**, Dolby's `c2.dolby.eac3.decoder.ac3` and `.eac3`; no DTS decoder (`platform-facts`, 2026‑12‑19, in the [Dolby audio plan](../plans/2026-12-19-mkv-dolby-audio.md), finding 1). Chosen for AC‑3/E‑AC‑3 → AAC on 2026‑12‑19. | Yes: VLC's own demuxer and FFmpeg decoders (E‑AC‑3 strings present in `libvlc.so`). | Yes. |
| AC‑3/E‑AC‑3 → AAC, video copied | Only if the device decodes AC‑3; then transmux video and encode AAC. | `#transcode{acodec=mp4a}:std{mux=mp4}` appears possible: transcode, MP4 muxer and file output are in the shipped `libvlc.so`. Untested. | Yes (`-c:v copy -c:a aac`). |
| HEVC → H.264 | Hardware decode and encode on the phone (MediaCodec): practical speed. | x264 software encode is in the binary; on a phone CPU it is slow for 1080p. | Software (x264, GPL build) unless built with MediaCodec. |
| Two audio tracks | One audio track per output item (single audio renderer). | Can keep or select; untested. | Yes. |
| Subtitles → WebVTT side file | No (Transformer drops text). | Not as WebVTT output; untested. | Yes (`-c:s webvtt`), ASS styling lost. |
| Size added to the APK | Transformer + effect + muxer modules; no native code. Not measured. | Nothing: already 91 MB AAR across four ABIs. | `ffmpeg-kit-min` 8.1.9 AAR 17.1 MB; `full-gpl` 37.1 MB. |
| License | Apache‑2.0 | POM says LGPL‑2.1, but the binary contains x264 and states "GNU General Public License, version 2 or later" (see escalation) | min: LGPL‑3.0; full‑gpl: GPL‑3.0 |
| Maintenance | Google; 1.12.0 on 2026‑12‑09; Homeboard pins 1.4.1 | VideoLAN; libvlc-all 3.7.8 on 2026‑11‑23; Homeboard pins 3.7.2 | `arthenica/ffmpeg-kit-next` 9.0.2 (2026‑10‑24), source only; `ffmpegkit-maintained` 8.1.9 on Maven Central (2026‑09‑26), provenance unassessed |
| Matches Cast output (H.264 + AAC MP4) | Yes, through `InAppMp4Muxer` (AAC, E‑AC‑3, no AC‑3) or `FrameworkMuxer` (AAC only). | Yes. | Yes. |

Sources: [Media3 Transformer formats](https://developer.android.com/media/media3/transformer/supported-formats),
[transformations](https://developer.android.com/media/media3/transformer/transformations),
[Media3 release notes](https://github.com/androidx/media/blob/main/RELEASENOTES.md),
[libvlcjni build script](https://code.videolan.org/videolan/libvlcjni/-/blob/libvlcjni-3.x/buildsystem/compile-libvlc.sh),
[VLC Chromecast output](https://code.videolan.org/videolan/vlc/-/blob/3.0.x/modules/stream_out/chromecast/cast.cpp),
[libvlc-all on Maven Central](https://repo1.maven.org/maven2/org/videolan/android/libvlc-all/),
[FFmpegKitNext](https://github.com/arthenica/ffmpeg-kit-next),
[ffmpegkit-maintained](https://github.com/ffmpegkit-maintained/ffmpeg), and the
[FFmpegKit investigation](../investigations/2026-12-13-ffmpegkit-retirement-and-successors.md). The libvlc
rows rest on `strings` of the shipped arm64 `libvlc.so` from the 3.7.2 AAR in the build container's Gradle
cache: it contains "H.264/MPEG-4 Part 10/AVC encoder (x264)", "x264 - core %d … H.264/MPEG-4 AVC codec",
"FFmpeg audio/video encoder", "Transcode stream output", "MP4/MOV muxer", "Chromecast stream output",
`sout-mp4-faststart`, "VLC media player 3.0.24-beta1", `Lavc62.28.100` and "Licensed under the terms of the
GNU General Public License, version 2 or later." None of the three engines was added to the app.

**What the Cast receiver accepts** narrows the target. Google's
[supported media](https://developers.google.com/cast/docs/media) page lists MP4, WebM, MPEG‑2 TS and others,
not Matroska; for the Nest Hub Max it lists H.264 High up to level 4.1 at 720p30 and VP9, and no HEVC; AC‑3
and E‑AC‑3 appear only as HDMI passthrough, which the Hub has no use for; subtitles are side-loaded WebVTT or
TTML text tracks. So one output profile serves every Homeboard Cast screen: **H.264 (≤ level 4.1, ≤ 720p for
the Hub) + AAC stereo in MP4, subtitles as a WebVTT side file**. A 1080p H.264 source remuxed losslessly
exceeds the Hub's listed 720p30; whether the Hub still plays it is a device question.

**Where this points (not a decision):** MkvPreparation already covers H.264 + AAC. The commonest refusal,
H.264 + AC‑3/E‑AC‑3, needs only the audio converted, and libvlc, already shipped, appears able to do that
with no new dependency; Media3 needs a device AC‑3 decoder the Pixel may lack. HEVC needs a hardware
transcode, where Media3 is the practical choice. Subtitles and extra audio tracks need a policy before any
engine.

## Escalations

- **ESCALATE: libvlc's license.** Homeboard's documents treat libvlc as LGPL‑2.1 (the
  [video player plan](../plans/2026-12-10-video-player.md)), but the shipped `libvlc-all` 3.7.2 binary
  includes x264 and declares itself GPL‑2.0‑or‑later. If that holds, every distributed APK is effectively
  GPL‑2.0+, whatever converter is chosen. This needs Will's call (accept and say so, or build libvlc without
  GPL contribs); it is outside this task.
- **ESCALATE: a converter dependency.** Adding Media3 Transformer or an FFmpeg build to the shipping app, or
  using libvlc for conversion, is a cost, license and maintenance decision for Will. This record supplies the
  evidence; it does not choose.

## Device run, 18 December

Main at `9b653b8` (the rewrite `b72942a` and the add-a-screen merge `bb6dd13`), branch `mkv-nest-device`.
Coordinator and client 0.1.413 (`d5fbe39f`).

| Step | Result | Evidence |
|---|---|---|
| 1. Preflight | PASS | Nest ready, unowned, `cast-status`, `cast-media` and `cast-app` ready. Pixel: all phone workflows ready, Cast workflows unsupported as expected, upload cap 64 MiB with `LARGE_APK`. Nest before anything played (`J‑cc603e150398` and earlier reads): **76 %, not muted**, Backdrop; the device list's cached "35 % · Muted" was 5,055 minutes old. The policy matrix has no rows for `phone-cast-start`, `cast-session` or `cast-control`; only `cast-status` is listed (Conditional, passive reads). |
| 2. Forwarding | PASS | Commit `34a5df0`: `cast:receiver-status`, `cast:session`, `cast:control`, and `VALUE`, `JSON`, `URL`, `CONTENT_TYPE` |
| 3. Fixtures on the Pixel | PASS | 0.1.347 (APK SHA‑256 `e9d9d6e2…4b5c`, 76,004,975 bytes, sent with `LARGE_APK`), install `J‑063718456845` verified. Seeding `J‑3a201495ef4e` at 19:02: `HB_FIXTURES: installed: added 0, already there 6, failed 0 of 6; library now holds 6 videos` (so the 18:01 seeding had copied all six before Home was pressed). |
| 4. Labels | PARTLY | Per file only: `h264_aac.mkv` showed "Appears suitable for preparation · playback unverified". Will's own MKVs (x264 video with Dolby Digital Plus 5.1 audio, going by their names) each showed "Cannot prepare: unsupported tracks" in the folder list. The six fixtures' folder labels were not read. |
| 5. Prepare and play, 30 s | PASS, person-driven | Group `G‑a2295638c149` (phone `J‑30b4ab3a1bd2`, Nest `J‑98e8acc9e428`). Will chose the kitchen and pressed Stream at about 19:06:23.7 (phone recording, 1‑s frames); "Preparing video" at 19:06:24; Nest `PLAYING` at 19:06:29 at 1.36 s, 27.31 s at 19:06:55 (26 s apart, so advancing in real time); media gone at 19:07:00, the clip's end. Stream to first frame about 4–5 s. Picture and sound unverified. The `HB_MKV prepared` line was not collected ([why](#evening-1900-onward)). |
| 6.–9. Seek, long clip, refusals, cancel | NOT RUN | the Pixel left the coordinator again after the group ([evening](#evening-1900-onward)) |
| 10. Restore | PASS after a readd; repeat after 6–9 | Morning: in owned session `J‑367b961939e2` (a silent black clip served from the host): `volume 0.35` and `mute true` confirmed, read back as level 0.35, muted, `PLAYING`. After `finish`, the coordinator's cleanup restored the session's starting volume, as its receipt says (`restored: 1`): the Nest reads **76 %, not muted** again. Target changed 2026‑12‑18 to "as found". Evening: group `G‑337ac20e24b0` cleanup verified (after the automatic readd `J‑663202c54194`), Nest 76 %, not muted (`J‑39cb15c941a7`), matching the 17:58 baseline `J‑254d6908d673`. Nothing played in that group, so the check repeats after steps 5–9. After Will's 19:06 stream the Nest kept the Default Media Receiver (`CC1AD845`) loaded with no media from 19:07:00 to at least 19:09:46, so the group ended `external-session-ownership-unknown`; after readd `J‑243a8f687942` it read Backdrop, 76 %, not muted (`J‑ac6fddde426e`). |

**Step 10 cannot end at 35 % and muted through the coordinator.** `cast-control` volume and mute are
temporary by design: the Cast runner records the volume at session start and puts it back during cleanup.
The phone-cast group's Nest member only observes. Homeboard does not leave a Nest muted either: when the
device volume is muted, `CastScreen.finish()` turns the sound back on ("a Nest is never left silent"). So the
Nest ends as it was found. Ending at 35 % and muted needs one of three things: Will sets it on the Nest,
the coordinator gains a persistent volume command, or the target becomes "as found". **Decided 2026‑12‑18:
the target is "as found"** (step 10 below now says so).

### Resumed, 17:54 onward

Times are local (+07:00).

| Time | Job | What happened |
|---|---|---|
| 12:20 | `J‑00049b1ddd50` install 0.1.345 | Installed and verified (`installed_sha256` `318247cf…`), then failed `install-foreground-changed`: Grab was in front and moved from its receipt screen to its transport screen during the install (`background-install.json`). Will was using his phone; the bytes stayed installed, as 0.1.347's install later read them as the previous version. |
| 12:21 | `J‑1ff64e708801` seeding | Completed: `HB_FIXTURES: installed: added 5 … of 5`. **Five, not six:** the APK's `assets/manifest.tsv` was packed at 12:00 without the `long_h264_aac.mkv` row, which was appended at 12:23. The file itself was in the APK; the installer copies only manifest rows. |
| 12:23 | `J‑7b794fde42cb` Nest observer | Ended `recovery-required` at 12:41: "Broker restarted during active work". The Nest stayed fenced until a readd. |
| 12:41 | `J‑20cd8b9e2fb9` Nest readd | Failed `transport-unavailable`. |
| 17:54 | `J‑c67848703008` Nest readd | Completed, health ready; cleaned up the observer's pending effects. |
| 17:55 | `J‑8cb184efd276` Pixel readd | Completed, health ready. The phone's debugging port had moved (`36131` → `43075`, found by mDNS), which is why the 12:46 attempts failed `device-not-found-on-network`. |
| 17:58 | `J‑254d6908d673` Nest status | **Baseline for step 10: 76 %, not muted**, Backdrop, no media. |
| 18:00 | `J‑063718456845` install 0.1.347 | Installed and verified `e9d9d6e2…`, then failed `device-locked` at the launch check. |
| 18:01 | `J‑6b3ba78640c5` seeding | Failed `target-left-foreground` 5 s after `am start -W` returned. Before the job Google Translate was in front; at failure the Pixel launcher was, with Homeboard's task alive behind it. A crash would have returned to Translate, not Home, so a person pressed Home. |
| 18:02 | `G‑337ac20e24b0` group (`J‑6285e350d1c4` phone, `J‑330c3a77b793` Nest) | 30 s clip, `StreamFixture_H264Aac`. The phone member reported "phone-pixel-8-pro is locked; unlock it to start" from 18:03 and was cancelled at 18:33 (`group-member-unavailable`): recording not started, app logs not attempted, cleanup verified-restored. Nothing was sent to the Nest; its observer's 353 samples all read `no-active-application`. |
| 18:33 | `J‑330c3a77b793` Nest observer | Ended `recovery-required`, `cleanup-unverified`. Cause, from its receipt: the observer's 1,800 s ran out at 18:32:36, and its cleanup then waits for the group's senders to stop (`diagnostics.cast-cleanup.stage: wait-for-group-senders`). The phone member was still queued for the lock until its own 18:32:41 deadline and was cancelled only at about 18:33, so the 30 s cleanup budget ran out first (`cleanup_consumed` 30.15, `DeadlineExpired` at `plugin_core/authority.py:125`). The coordinator's automatic readd `J‑663202c54194` then verified cleanup. A coordinator interleaving, not a Homeboard fault: a group whose phone never starts holds the Nest for the full duration and ends this way. |
| 18:34 | `J‑39cb15c941a7` Nest status | **76 %, not muted**, Backdrop, no media: as found at 17:58. Both devices idle and ready, nothing of this run queued. |

The 0.1.346 bump (`5891e0b`) had no deployment: its deploy stopped before submitting. 0.1.347 replaces it.

### Evening, 19:00 onward

| Time | Job | What happened |
|---|---|---|
| 19:00 | `J‑a6014b866163` Pixel readd | Failed `device-not-found-on-network`: no Wireless debugging advertisement, though the phone answered at its address. Last battery 11 % at 18:38. |
| 19:02 | `J‑df4f8599a145` connection probe | Advertised again, health ready. |
| 19:02 | `J‑3a201495ef4e` seeding | Completed: all six fixtures already there (step 3). |
| 19:04–19:09 | `G‑a2295638c149` group | The alias opened the stream page with `h264_aac.mkv`. From then on **Will drove the phone himself**: he chose the kitchen, streamed the 30 s clip (step 5 above), added a screen, opened the Files folder picker, then chose two of his own MKVs (both "Cannot prepare") with the kitchen and the Project Room selected. Seen in the coordinator's screen recording (`capture-001.mp4`, `capture-002.mp4`), not by coordinator taps. |
| 19:07:31 | frame `input-frame-001.png` | My first frame came after Will's changes and showed his own video. An alias relaunch (`input:launch`, sequence 2) was "delivered to currently running top-most instance" and did not re-choose the fixture. **Bug fixed** (debug only): `StreamFixtureActivity` now applies the alias's fixture in `onNewIntent` and over saved state. `StreamFixtureActivityTest`: before the fix 1 of 3 passed (relaunch and restored state: `expected …/media/42 but was …/media/7`); after it 3 of 3. |
| 19:09 | app logs | 18 lines collected, all from 19:08:44 on, though collection asked for everything since 19:04:47. The Pixel's log buffer had already dropped the earlier lines, including the `HB_MKV prepared` line and the 19:05 window creation for the first launch. Row 2d still has no device numbers. |
| 19:07–19:09 | `J‑98e8acc9e428` Nest observer | The Default Media Receiver stayed loaded and idle after the clip ended. `CastScreen.ended()` calls `finish()`, which disconnects but does not stop the receiver app, so the Nest stays on the receiver's idle screen instead of returning to Backdrop. The coordinator cannot attribute that session and fences the Nest. Open: [TODO](../../TODO.md). Fixed in `1b09824` (2026‑12‑19): an ended video closes the receiver; device check with the next deploy. |
| 19:20 | `J‑243a8f687942` Nest readd, `J‑ac6fddde426e` status | Readd completed; Nest Backdrop, 76 %, not muted. Whether the readd or the receiver's own idle timeout closed the receiver app is not recorded. |
| 19:20 | `task chromecast:devices` | Pixel disconnected again, last battery 11 %. Stopped here, as instructed, rather than retrying. |

### Receiver close check, 2026‑12‑19 (0.1.351)

The [TODO](../../TODO.md) `[verify]` steps for `1b09824` (an ended or stopped video closes the receiver app), on 0.1.351
(`J‑ece965c33947`, bytes verified; the job reads `install-foreground-changed` because the phone was in use). Group
`G‑7a894de9e698`: Pixel recording on `StreamFixture_H264Aac` (`h264_aac.mkv`, 29 s), the kitchen Nest observing every
5.1 s. Times are UTC.

1. `task chromecast:cast:receiver-status DEVICE=nest-14cbd06f-a0d2-a5e5-b826-0acf6c04a1e4` reads Backdrop.

    ```
    ▱ nest-14cbd06f-a0d2-a5e5-b826-0acf6c04a1e4: receiver observation (J-0db7df5fed55)
      Applications: Backdrop
      Volume: 76%
      Media: none
    ```

    PASS (02:55:29Z).

2. Stream a short clip from the Pixel to the kitchen Nest and let it end. The page remembered Bedroom TV, and the first
   play (02:57) went there alone; the kitchen was then added, so plays 1 and 2 ran on the kitchen and Bedroom TV
   together. A tap of mine meant for the screen dialog landed on the kitchen's volume slider after the dialog had
   closed (frames lag about 20 s) and set that video's volume to 7 %; the Nest's own volume stayed 76 % (step 5).
   PASS.

3. Within 10 s of the end, the receiver is gone. Nest observer `J‑6a1f7658d5af`, changes only:

    ```
    02:56:09 (None, 'no-active-application', (), 'observed')
    03:00:16 ('CC1AD845', 'observed', (('PLAYING', None),), 'observed')
    03:00:47 (None, 'no-active-application', (), 'observed')
    03:02:34 ('CC1AD845', 'observed', (('PLAYING', None),), 'observed')
    03:03:06 (None, 'no-active-application', (), 'observed')
    03:05:04 ('CC1AD845', 'observed', (('PLAYING', None),), 'observed')
    03:05:24 (None, 'no-active-application', (), 'observed')
    last app sample 03:00:41.98 PLAYING 26.6 -> first no-app 03:00:47.16
    last app sample 03:03:00.95 PLAYING 26.5 -> first no-app 03:03:06.12
    last app sample 03:05:19.69 PLAYING 16.4 -> first no-app 03:05:24.90
    sample interval min/median/max 5.1 5.1 5.2
    ```

    PASS: plays 1 and 2 ended naturally at about 29 s and the receiver app was gone by the next sample, at most 5.2 s
    after 26.5 s, so within about 3 s of the end. On 2026‑12‑18 it stayed loaded for over 2 minutes.

4. Cleanup completed, no `external-session-ownership-unknown` fence, no readd needed. `correlation.json`:
   `"cleanup_complete": true`; group status `Cleanup: verified`; `task chromecast:status` straight after: Nest
   `ready`, `unowned`. PASS, with one harness note: the Nest member ended `recovery-required` /
   `cleanup-unverified` (`DeadlineExpired`, stage `wait-for-group-senders`). Its 600 s window (`duration: 600` in my
   recipe) ended at about 03:06:09, before the phone member finished at 03:06:57 after my late `phone-cast:finish`,
   so its 30 s wait for the group's senders ran out. That is test timing, not the receiver: the next read below was
   Backdrop with no readd. Next time finish the group well inside its duration.

5. Stream again, press Stop on the phone mid‑video. Play 3 started 03:05:04; Stop at position 16.4 s (of 29 s); the
   receiver app was gone at the next sample, 03:05:24.90. Afterwards:

    ```
    ▱ nest-14cbd06f-a0d2-a5e5-b826-0acf6c04a1e4: receiver observation (J-392141b578d5)
      Applications: Backdrop
      Volume: 76%
      Media: none
    ```

    PASS. A first Stop attempt (03:03:27) landed after play 2 had already ended, so it counts as a second natural end.

**Not checked:** Bedroom TV (Cast1) also played all three, but its enrolment refuses `cast-receiver-status`
(`Workflow is unsupported by selected enrollment`), so only the phone's "The stream ended" was seen for it.
**Found:** an alias relaunch (`input:launch` `StreamFixture_LongH264Aac`, outcome `delivered-to-top`) on a page whose
stream had ended kept `h264_aac.mkv`, although the 18 December `onNewIntent` fix is in 0.1.351; [TODO](../../TODO.md).
Evidence: `~/tmp/nest-close-evidence/G-7a894de9e698` (private, not committed).

**Made for the Pixel steps.** The 15 December runs failed when the system picker took the foreground
(`target-process-unverified`) and when a tap changed activity (`target-process-changed`). The debug build
now has one activity alias per fixture (`StreamFixture_H264Aac`, `_H264AacLive`, `_LongH264Aac`,
`_H264Ac3`, `_HevcAac`, `_H264AacSrt`). Each opens the real stream page with that file from
`Movies/Homeboard-fixtures/` already chosen as a `content://` URI, so a group can start on that activity.
A debug build also logs one `HB_MKV prepared` line per remux. The line gives preparation time, input and
output size, free space before and after, the output's top-level box order with offsets (the moov
position), and each track's sample count and first and last timestamps. Collected as app logs, that line
substitutes for row 2d. `boxesListsTopLevelBoxesInFileOrder` covers the box list.

**Folder labels (step 4)** need Android's folder picker, which displaces Homeboard as on 15 December. The
aliases show the same eligibility label for each chosen file, but not the folder list itself.

**To resume** steps 6–9 and 2d (the fixtures are seeded; the Pixel must be connected and unlocked, and either
Will leaves it alone or he drives the steps himself while the group records, as at 19:06):
1. Build and deploy a debug APK with the `StreamFixtureActivity` fix
   (`HB_FIXTURES=1 HB_ABIS=arm64-v8a task deploy DEVICE=phone-pixel-8-pro`). Without it an alias relaunch inside a
   running group keeps whatever video is chosen.
2. `python3 dev/mkv-phone-cast-recipe.py <new sha256>.apk StreamFixture_H264Aac 900 > <private dir>/recipe.json`,
   then `task chromecast:phone-cast:start RECIPE=…`. One group per clip keeps each group short, so its app logs
   are collected before the phone's log buffer drops the `HB_MKV prepared` line.
3. Once the phone member is recording: `input-frame` for a screenshot, `input:tap` on the screen chooser and on
   Stream. `input:launch` opens the other aliases in the same session (steps 7–9).
4. Read `PLAYING` and the position from the Nest observer's `cast-observation-*.json`, sampled every 5 s.
5. Pause and seek with Homeboard's own controls. `cast-control` acts only on a coordinator-owned session,
   not on Homeboard's.
6. After each group, expect the Nest to need a readd while Homeboard leaves the receiver app loaded
   ([evening](#evening-1900-onward)).

## Held: Pixel and Nest playback

Run these once `git log main` shows the `stream-one-system` and `stream-add-screen` merges. They use the
coordinator only (`task chromecast:*`, [how-to](../how-to/chromecast.md)); never raw ADB or a Gradle install.
Each step names its pass evidence. The rewrite may rename activities or recipes; where it does, use its names
and keep the evidence the same.

1. **Preflight.** `task chromecast:version`, `task chromecast:devices`,
   `task chromecast:support DEVICE=phone-pixel-8-pro`,
   `task chromecast:support DEVICE=nest-14cbd06f-a0d2-a5e5-b826-0acf6c04a1e4`, `task chromecast:queue`. Read
   the [command policy matrix](../../../chromecast-coordinator/docs/plans/2026-11-16-nondisruptive-work-during-personal-use-command-matrix.md)
   for `phone-cast-start`, `cast-session` and `cast-control`. Record the Nest's volume and mute from
   `cast-receiver-status` before anything plays.
2. **Coordinator forwarding.** On 2026‑12‑18 `Taskfile.chromecast.yml` forwards `phone-cast:*` but not the
   client's `cast-session`, `cast-control` or `cast-receiver-status`, and it has no `WF_CC_VALUE`. If the
   rewrite has not added them, add three forwarding tasks and `WF_CC_VALUE` in a reviewed commit first; the
   installed client already accepts `cast-control` `ACTION=seek|volume|mute` with `VALUE`.
3. **Put the fixtures on the Pixel.** `dev/mkv-fixtures.sh --samples --long`, then copy `h264_aac.mkv`,
   `h264_aac_live.mkv`, `h264_ac3.mkv`, `hevc_aac.mkv`, `h264_aac_srt.mkv` and `long_h264_aac.mkv` into
   `artifacts/video-fixtures/assets/` and append their rows to its `manifest.tsv`
   (`name container video audio subtitles expect`). Build with `HB_FIXTURES=1 HB_ABIS=arm64-v8a` so the APK
   stays under the coordinator's 64 MiB cap (the six files are 36 MB; use `LARGE_APK` if it is not), deploy
   with `task deploy DEVICE=phone-pixel-8-pro` (a new version code), then launch `FixtureInstallActivity`
   through a coordinator job: it copies them into `Movies/Homeboard-fixtures/` through MediaStore.
   Pass: its `HB_FIXTURES` log line lists the six files.
4. **Folder labels.** In a coordinator-owned Pixel session open the phone streamer, choose
   `Movies/Homeboard-fixtures` and read the labels. Pass: `h264_aac`, `h264_aac_live` and `long_h264_aac` say
   they can be prepared; `h264_ac3`, `hevc_aac` and `h264_aac_srt` say unsupported.
5. **Prepare and play, 30 s clip.** `task chromecast:phone-cast:start RECIPE=<reviewed recipe>` for the Pixel
   with the Nest, select `h264_aac.mkv`, Stream to the Nest. Record the time from Stream to "preparing" and
   from "preparing" to the receiver's first `PLAYING` (`cast-receiver-status`, two reads seconds apart with an
   advancing position). If a person is present: the white flash and the beep every 5 s should coincide.
   Pass: `PLAYING` with advancing position; picture and sound confirmed or recorded as unverified.
6. **Seek and pause.** After 10 s of established playback: `cast-control ACTION=pause`, read twice (stable),
   `ACTION=play`, then `ACTION=seek VALUE=21` and read until `PLAYING` past 22 s. Record the delay.
7. **The 22‑minute clip.** Repeat 5 and 6 with `long_h264_aac.mkv` and a seek to 924 s (70 %). Record
   preparation time (seconds per minute of video), whether startup waited for the moov at the end of the file,
   and the free space before and during preparation. Pass: playback starts and the seek resumes.
8. **Refusals.** Select `h264_ac3.mkv`, `hevc_aac.mkv` and `h264_aac_srt.mkv` in turn. Pass: each shows
   "This video has tracks that cannot yet be prepared for this screen" and nothing is sent to the Nest.
9. **Cancel.** Start `long_h264_aac.mkv`, press Cancel during "preparing". Pass: the notification goes, the
   Nest is untouched, and a later `FixtureInstallActivity` run with `remove=true` plus a fresh stream show no
   leftover (the service's `clearAbandoned` also runs at start).
10. **Restore and finish.** `task chromecast:phone-cast:finish`, `phone-cast:watch` to a terminal state and
    `phone-cast:evidence OUT=<absolute private directory>`, then `cast-receiver-status`. Pass: receipts verify
    cleanup and **the Nest ends as it was found**: the same volume and mute as the step 1 read, before anything
    played. Keep URLs, tokens and QR captures private. *Target changed 2026‑12‑18:* the original target, "the Nest
    reads 35 % and muted", cannot be reached, because the coordinator puts the starting volume back at cleanup
    and Homeboard never leaves a Nest muted ([device run](#device-run-18-december)).

## Not run, and why

- **Pixel and Nest playback, seeking, preparation time, battery, heat and storage on the phone**: held
  until the streaming rewrite is on `main` (brief); steps above.
- **MediaMuxer's own output** (MP4 validity, moov position, B‑frame sync): needs the device; the host used an
  ffmpeg stand-in, and the AOSP source predicts the moov at the end.
- **A real MKV from Will's library**: not searched for, by instruction. Representative layouts only; DTS,
  TrueHD, PGS image subtitles, HDR10 and 10‑bit HEVC are not among the fixtures.
- **libvlc and Media3 conversions**: compared from sources and the shipped binary, not run; running either
  needs the app or a device. FFmpegKit relies on the existing investigation and its sources, per the brief.
- **Chrome on Android and the Cast receiver itself**: desktop Chrome is a proxy for the receiver's HTML5
  player, not the receiver; HEVC and AC‑3 results in particular depend on the Linux build's decoders.

## Verification checklist

- [x] Tests: `MkvPreparationFixturesTest` 8/8 and `MatroskaTracksTest` 3/3; `task check` passed (1,223 JVM
  tests, 0 failures, 1 skipped as before; Python suites OK; lint).
- [x] Baseline failures: none; the one skip is `StreamBroadcastVideoHarnessTest`, unchanged.
- [x] Generated files: tiny fixtures committed (132 KB); samples, the 22‑minute clip and host outputs stay in
  `artifacts/` (ignored).
- [ ] Real target: steps 1, 2, 3 and 5 pass (5 person-driven), 4 partly, 10 passes after a readd; 6–9 not run ([evening](#evening-1900-onward)).
  coordinator queue for the phone to reconnect ([device run](#device-run-18-december)).
- [x] Evidence: raw outputs in this record; `artifacts/mkv-host-check/results.json` locally.
- n/a Shared state restored: no device was touched.
- [x] Docs: this record; the [MKV conversion plan](../plans/2026-12-14-mkv-conversion.md) links it.
- n/a TODO: the brief keeps `TODO.md` with the orchestrator.
- [x] Commits on `mkv-nest-test`, pushed.
- [ ] Cleanup: worktree stays until the branch is integrated.
