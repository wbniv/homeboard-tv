# Video player: verification record

10 December 2026 · [plan](../plans/2026-12-10-video-player.md) · Cast1 (`chromecast-test-01`, Chromecast HD,
Android 14, armeabi-v7a) · libvlc 3.7.2 · build 0.1.242 (`dev/video-fixtures.sh` fixtures, coverage runner
`VideoCoverageActivity`). Only steps 1 to 3 have run. Everything else in the plan is not built yet.

## 1. Generate the coverage fixtures

`bash dev/video-fixtures.sh` produced 52 files (18 mangled, 3 of them meant to be refused). `ffprobe` output:

```text
3gp_mpeg4_aac.3gp	mpeg4,video,320,180 aac,audio 
audio_only_flac.flac	flac,audio 
audio_only_mp3.mp3	mp3,audio 
audio_only_opus.ogg	opus,audio 
avi_mpeg4_mp3.avi	mpeg4,video,320,180 mp3,audio 
avi_msmpeg4v3_mp3.avi	msmpeg4v3,video,320,180 mp3,audio 
broken_empty.mp4	[mov,mp4,m4a,3gp,3g2,mj2 @ 0x6294dba74280] moov atom not found /home/will/homeboard-tv/artifacts/video-fixtures/assets/broken_empty.mp4: Invalid data found when processing input 
broken_no_index.mp4	[mov,mp4,m4a,3gp,3g2,mj2 @ 0x5bb76c3f7280] moov atom not found /home/will/homeboard-tv/artifacts/video-fixtures/assets/broken_no_index.mp4: Invalid data found when processing input 
broken_not_media.mp4	[mov,mp4,m4a,3gp,3g2,mj2 @ 0x589dd0db5280] moov atom not found /home/will/homeboard-tv/artifacts/video-fixtures/assets/broken_not_media.mp4: Invalid data found when processing input 
flv_h264_aac.flv	h264,video,320,180 aac,audio 
ladder_h264_1080p60.mp4	h264,video,1920,1080 aac,audio 
ladder_h264_1080p.mp4	h264,video,1920,1080 aac,audio 
ladder_h264_2160p.mp4	h264,video,3840,2160 aac,audio 
ladder_h264_720p.mp4	h264,video,1280,720 aac,audio 
ladder_hevc10_2160p.mp4	hevc,video,3840,2160 aac,audio 
ladder_hevc_1080p.mkv	hevc,video,1920,1080 aac,audio 
ladder_hevc_2160p.mkv	hevc,video,3840,2160 aac,audio 
ladder_hevc_720p.mkv	hevc,video,1280,720 aac,audio 
ladder_vp9_1080p.webm	vp9,video,1920,1080 opus,audio 
ladder_vp9_2160p.webm	vp9,video,3840,2160 opus,audio 
ladder_vp9_720p.webm	vp9,video,1280,720 opus,audio 
mangled_avi_missing_index.avi	mpeg4,video,320,180 mp3,audio 
mangled_mkv_corrupt_middle.mkv	h264,video,320,180 flac,audio 
mangled_mkv_named_mp4.mp4	h264,video,320,180 flac,audio 
mangled_mkv_truncated.mkv	h264,video,320,180 flac,audio 
mangled_mp3_junk_prefix.mp3	mp3,audio 
mangled_mp4_faststart_truncated.mp4	h264,video,320,180 aac,audio 
mangled_mp4_fragmented_truncated.mp4	[mov,mp4,m4a,3gp,3g2,mj2 @ 0x58cba4eb9240] stream 1, offset 0x157f3: partial file h264,video,320,180 aac,audio 
mangled_mp4_named_avi.avi	h264,video,320,180 aac,audio 
mangled_ts_junk_prefix.ts	h264,video,320,180 aac,audio  h264,video,320,180 aac,audio 
mangled_ts_timestamp_jump.ts	h264,video,320,180 aac,audio  h264,video,320,180 aac,audio 
mangled_ts_truncated_mid_packet.ts	h264,video,320,180 aac,audio  h264,video,320,180 aac,audio 
mangled_ts_zeroed_gap.ts	h264,video,320,180 aac,audio  h264,video,320,180 aac,audio 
mkv_av1_opus.mkv	av1,video,320,180 opus,audio 
mkv_h264_ac3.mkv	h264,video,320,180 ac3,audio 
mkv_h264_dts.mkv	h264,video,320,180 dts,audio 
mkv_h264_eac3.mkv	h264,video,320,180 eac3,audio 
mkv_h264_flac.mkv	h264,video,320,180 flac,audio 
mkv_hevc_aac_2audio_srt_ass.mkv	hevc,video,320,180 aac,audio aac,audio subrip,subtitle,N/A,N/A ass,subtitle,N/A,N/A 
mov_prores_pcm.mov	prores,video,320,180 pcm_s16le,audio 
mp4_h264_aac.mp4	h264,video,320,180 aac,audio 
mp4_h264_interlaced.mp4	h264,video,320,180 aac,audio 
mpg_mpeg2_ac3.mpg	mpeg2video,video,320,180, ac3,audio 
ogv_theora_vorbis.ogv	theora,video,320,180 vorbis,audio 
raw_aac.aac	aac,audio 
raw_ac3.ac3	ac3,audio 
raw_h264.h264	h264,video,320,180 
ts_h264_aac.ts	h264,video,320,180 aac,audio  h264,video,320,180 aac,audio 
ts_mpeg2_mp2.ts	mpeg2video,video,320,180, mp2,audio  mpeg2video,video,320,180, mp2,audio 
webm_vp8_vorbis.webm	vp8,video,320,180 vorbis,audio 
webm_vp9_opus.webm	vp9,video,320,180 opus,audio 
wmv_wmv2_wma.wmv	wmv2,video,320,180 wmav2,audio
```

**PASS**: every clip has the codecs it claims. Not generated: PGS and VobSub subtitle clips (ffmpeg cannot make
bitmap subtitles from text), so those two formats are untested.

## 2. Coverage and limits on Cast1

Owned `check` job J‑eeac2456eb57, recipe `dev/device/video-coverage.json`, activity `VideoCoverageActivity`.
`disp` is pictures displayed, `lost` pictures dropped, `aud` audio buffers played, `dmg` the damaged flag.
Raw table from the app log (descriptions cut at 175 characters):

```text
PASS           play    mp4_h264_aac.mp4                         ended    t=2903/3000 disp=67 dec=151 lost=0 aud=141 dmg=true video:H264 - MPEG-4 AVC (part 10) 320x180 audio:MP
PASS           play    mkv_hevc_aac_2audio_srt_ass.mkv          ended    t=2147/2517 disp=47 dec=123 lost=3 aud=118 dmg=false video:MPEG-H Part2/HEVC (H.265) 320x180 audio:MPE
PASS           play    webm_vp9_opus.webm                       ended    t=2769/3008 disp=62 dec=151 lost=0 aud=151 dmg=false video:Google/On2's VP9 Video 320x180 audio:Opus A
PASS           play    webm_vp8_vorbis.webm                     ended    t=2766/3003 disp=59 dec=151 lost=0 aud=142 dmg=false video:Google/On2's VP8 Video 320x180 audio:Vorbis
PASS           play    mkv_av1_opus.mkv                         ended    t=2769/3008 disp=62 dec=151 lost=0 aud=151 dmg=false video:AOMedia's AV1 Video 320x180 audio:Opus Audi
PASS           play    avi_mpeg4_mp3.avi                        ended    t=2952/3000 disp=63 dec=151 lost=0 aud=126 dmg=false video:MPEG-4 Video 320x180 audio:MPEG Audio layer
PASS           play    avi_msmpeg4v3_mp3.avi                    ended    t=2753/3000 disp=59 dec=151 lost=0 aud=126 dmg=false video:MS MPEG-4 Video v3 320x180 audio:MPEG Audio
PASS           play    wmv_wmv2_wma.wmv                         ended    t=2903/3043 disp=58 dec=149 lost=0 aud=69 dmg=false video:Windows Media Video 8 320x180 audio:Windows 
PASS           play    mpg_mpeg2_ac3.mpg                        ended    t=2960/2960 disp=62 dec=152 lost=0 aud=0 dmg=false video:MPEG-1/2 Video 320x180 audio:DTS Audio 0ch te
PASS           play    ts_h264_aac.ts                           ended    t=2960/2960 disp=64 dec=150 lost=0 aud=142 dmg=false video:H264 - MPEG-4 AVC (part 10) 320x180 audio:M
PASS           play    ts_mpeg2_mp2.ts                          ended    t=2960/2960 disp=61 dec=150 lost=0 aud=125 dmg=false video:MPEG-1/2 Video 320x180 audio:MPEG Audio lay
PASS           play    flv_h264_aac.flv                         ended    t=2709/3080 disp=52 dec=151 lost=14 aud=142 dmg=false video:H264 - MPEG-4 AVC (part 10) 320x180 audio:
PASS           play    ogv_theora_vorbis.ogv                    ended    t=361/3000 disp=59 dec=151 lost=0 aud=140 dmg=false video:Xiph.org's Theora Video 320x180 audio:Vorbis
PASS           play    3gp_mpeg4_aac.3gp                        ended    t=2702/3000 disp=62 dec=151 lost=0 aud=141 dmg=true video:MPEG-4 Video 320x180 audio:MPEG AAC Audio 1c
FAIL (ended, played 2705 ms) play    mov_prores_pcm.mov                       ended    t=2705/3000 disp=0 dec=76 lost=0 aud=141 dmg=true video:Apple ProRes 320x180 audio:PCM S
PASS           play    mkv_h264_ac3.mkv                         ended    t=2688/3000 disp=65 dec=151 lost=0 aud=94 dmg=false video:H264 - MPEG-4 AVC (part 10) 320x180 audio:A5
PASS           play    mkv_h264_eac3.mkv                        ended    t=2688/3000 disp=65 dec=151 lost=0 aud=94 dmg=false video:H264 - MPEG-4 AVC (part 10) 320x180 audio:A/
PASS           play    mkv_h264_dts.mkv                         ended    t=2684/3000 disp=65 dec=151 lost=0 aud=282 dmg=false video:H264 - MPEG-4 AVC (part 10) 320x180 audio:D
PASS           play    mkv_h264_flac.mkv                        ended    t=2784/3000 disp=65 dec=151 lost=0 aud=32 dmg=false video:H264 - MPEG-4 AVC (part 10) 320x180 audio:FL
PASS           play    mp4_h264_interlaced.mp4                  ended    t=2902/3000 disp=119 dec=226 lost=18 aud=141 dmg=true video:H264 - MPEG-4 AVC (part 10) 320x180 audio:
PASS           play    audio_only_flac.flac                     ended    t=2591/3000 disp=0 dec=0 lost=0 aud=30 dmg=false audio:FLAC (Free Lossless Audio Codec) 1ch
PASS           play    audio_only_mp3.mp3                       ended    t=2729/3048 disp=0 dec=0 lost=0 aud=126 dmg=false audio:MPEG Audio layer 1/2 1ch
PASS           play    audio_only_opus.ogg                      ended    t=0/2927 disp=0 dec=0 lost=0 aud=147 dmg=false audio:Opus Audio 1ch
PASS           play    ladder_h264_720p.mp4                     ended    t=1393/1500 disp=27 dec=75 lost=0 aud=71 dmg=true video:H264 - MPEG-4 AVC (part 10) 1280x720 audio:MPE
PASS           play    ladder_hevc_720p.mkv                     ended    t=1381/1521 disp=26 dec=75 lost=0 aud=72 dmg=false video:MPEG-H Part2/HEVC (H.265) 1280x720 audio:MPEG
PASS           play    ladder_vp9_720p.webm                     ended    t=1395/1508 disp=24 dec=75 lost=0 aud=76 dmg=false video:Google/On2's VP9 Video 1280x720 audio:Opus Au
PASS           play    ladder_h264_1080p.mp4                    ended    t=1392/1500 disp=27 dec=75 lost=0 aud=71 dmg=true video:H264 - MPEG-4 AVC (part 10) 1920x1080 audio:MP
PASS           play    ladder_hevc_1080p.mkv                    ended    t=1381/1521 disp=26 dec=75 lost=0 aud=72 dmg=false video:MPEG-H Part2/HEVC (H.265) 1920x1080 audio:MPE
PASS           play    ladder_vp9_1080p.webm                    ended    t=1392/1508 disp=24 dec=75 lost=0 aud=76 dmg=false video:Google/On2's VP9 Video 1920x1080 audio:Opus A
INFO ended 26% lost heavy   ladder_h264_2160p.mp4                    ended    t=1193/1500 disp=16 dec=46 lost=12 aud=71 dmg=true video:H264 - MPEG-4 AVC (part 10) 3840x2160 au
INFO ended 14% lost heavy   ladder_hevc_2160p.mkv                    ended    t=1381/1521 disp=22 dec=42 lost=6 aud=72 dmg=false video:MPEG-H Part2/HEVC (H.265) 3840x2160 audi
INFO ended 34% lost heavy   ladder_vp9_2160p.webm                    ended    t=1194/1508 disp=16 dec=58 lost=20 aud=76 dmg=false video:Google/On2's VP9 Video 3840x2160 audio:
PASS           play    ladder_h264_1080p60.mp4                  ended    t=1293/1500 disp=42 dec=175 lost=34 aud=71 dmg=true video:H264 - MPEG-4 AVC (part 10) 1920x1080 audio:
INFO ended 0% lost heavy   ladder_hevc10_2160p.mp4                  ended    t=1193/1500 disp=0 dec=4 lost=0 aud=71 dmg=true video:MPEG-H Part2/HEVC (H.265) 3840x2160 audio:MP
PASS damaged   partial mangled_mp4_faststart_truncated.mp4      ended    t=0/3000 disp=1 dec=13 lost=0 aud=1 dmg=true video:H264 - MPEG-4 AVC (part 10) 320x180 audio:MPEG AAC 
PASS           partial mangled_mp4_fragmented_truncated.mp4     ended    t=161/3080 disp=1 dec=15 lost=0 aud=0 dmg=false video:H264 - MPEG-4 AVC (part 10) 320x180 audio:MPEG A
PASS           partial mangled_mkv_truncated.mkv                ended    t=1632/3000 disp=36 dec=93 lost=0 aud=18 dmg=false video:H264 - MPEG-4 AVC (part 10) 320x180 audio:FLA
PASS           partial mangled_ts_truncated_mid_packet.ts       ended    t=1840/1840 disp=36 dec=94 lost=0 aud=73 dmg=false video:H264 - MPEG-4 AVC (part 10) 320x180 audio:MPE
PASS           partial mangled_avi_missing_index.avi            ended    t=2452/2000 disp=51 dec=130 lost=0 aud=108 dmg=false video:MPEG-4 Video 320x180 audio:MPEG Audio layer
PASS           partial mangled_mkv_corrupt_middle.mkv           ended    t=1344/3000 disp=29 dec=78 lost=0 aud=15 dmg=false video:H264 - MPEG-4 AVC (part 10) 320x180 audio:FLA
PASS damaged   partial mangled_ts_zeroed_gap.ts                 ended    t=2960/2960 disp=28 dec=78 lost=0 aud=112 dmg=true video:H264 - MPEG-4 AVC (part 10) 320x180 audio:MPE
PASS           partial mangled_mp3_junk_prefix.mp3              ended    t=2730/3048 disp=0 dec=0 lost=0 aud=126 dmg=false audio:MPEG Audio layer 1/2 1ch
FAIL (ended, played 0 ms) partial mangled_ts_junk_prefix.ts                ended    t=0/0 disp=0 dec=0 lost=0 aud=0 dmg=false
PASS damaged   partial mangled_mp4_named_avi.avi                ended    t=2902/3000 disp=65 dec=151 lost=0 aud=141 dmg=true video:H264 - MPEG-4 AVC (part 10) 320x180 audio:MP
PASS           partial mangled_mkv_named_mp4.mp4                ended    t=2783/3000 disp=65 dec=151 lost=0 aud=32 dmg=false video:H264 - MPEG-4 AVC (part 10) 320x180 audio:FL
PASS           play    raw_h264.h264                            ended    t=0/0 disp=101 dec=151 lost=15 aud=0 dmg=false video:H264 - MPEG-4 AVC (part 10) 320x180
PASS           play    raw_aac.aac                              ended    t=2612/3142 disp=0 dec=0 lost=0 aud=142 dmg=false audio:MPEG AAC Audio 1ch
PASS           play    raw_ac3.ac3                              ended    t=2781/3008 disp=0 dec=0 lost=0 aud=94 dmg=false audio:A52 Audio (aka AC3) 1ch
PASS damaged   partial mangled_ts_timestamp_jump.ts             ended    t=2960/2960 disp=81 dec=208 lost=0 aud=251 dmg=true video:H264 - MPEG-4 AVC (part 10) 320x180 audio:MP
PASS refused   broken  broken_no_index.mp4                      ended    t=0/0 disp=0 dec=0 lost=0 aud=0 dmg=false
PASS refused   broken  broken_not_media.mp4                     ended    t=0/0 disp=0 dec=0 lost=0 aud=0 dmg=false
PASS refused   broken  broken_empty.mp4                         error    t=0/0 disp=0 dec=0 lost=0 aud=0 dmg=false
SUMMARY pass=46 fail=2 info=4 of 52 nativeHeapMb=9
```

**Result: not yet a PASS.** 46 pass, 2 fail, 4 information. What the numbers show:

- **Plays:** every container and codec in the matrix except those below: MP4, MKV, AVI, TS, MPEG‑PS, FLV, WMV,
  OGV, WebM, 3GP, MOV; H.264, HEVC, VP8, VP9, AV1, MPEG‑2, MPEG‑4, MS‑MPEG4v3, WMV2, Theora; AAC, MP3, MP2,
  AC‑3, E‑AC‑3, DTS, FLAC, Opus, Vorbis, WMA, PCM; raw H.264, AAC and AC‑3 with no container; a Matroska
  file named `.mp4` and an MP4 named `.avi`. 1080p H.264, HEVC and VP9 at 30 fps play with no drops.
- **Fail: `mov_prores_pcm.mov`** plays its sound (141 buffers) and displays no picture (0 pictures). ProRes video
  is not decoded in this libvlc build or on this device.
- **Fail: `mangled_ts_junk_prefix.ts`** (4,000 bytes of junk before a TS) is not recovered: it ends at once with
  nothing played. A retry that forces the transport-stream demuxer is the likely fix.
- **Silent: `mpg_mpeg2_ac3.mpg`** shows its picture and plays no audio (0 buffers), so AC‑3 inside MPEG‑PS is
  not heard; the verdict passes it because it only checks the picture for video files.
- **Heavy, as expected:** the four 2160p clips drop frames or show almost none (HEVC Main 10 displays 0); 1080p60
  drops 34 of 76 pictures and the interlaced 50 fps clip 18 of 137. These need the plan's "may stutter" notice.
- **Refused correctly:** the three files with nothing playable end at 0 ms with no picture or sound; libvlc raises
  an error only for the empty file.
- **Weak recovery:** the cut‑off faststart MP4 shows one picture and the cut‑off fragmented MP4 about 0.16 s, so
  those two "partial" passes are generous.
- **The damaged flag is not reliable yet:** clean MP4, 3GP and ladder files report `dmg=Y`, so the
  `demuxCorrupted`/`demuxDiscontinuity` test would show a false "Damaged file" chip. The next run logs the counts
  so a threshold can be chosen from data.
- **Start-up drops:** a 320×180 FLV reports 14 of 66 pictures lost, so the "heavy" rule (more than a tenth lost)
  needs a longer clip or a warm-up allowance before it is used.

## 3. APK size and start-up cost

```text
before libvlc (0.1.239, debug)                      9,402,524 bytes
libvlc 3.7.2, both ABIs, native libs stored plain  129,261,686 bytes  (0.1.240, refused: over the 64 MiB cap)
libvlc 3.7.2, both ABIs, libs compressed, no fixtures 56,456,221 bytes (53.8 MiB)
coverage build: armeabi-v7a only, with fixtures       42,039,153 bytes (0.1.242)
```

First picture appears 23 to 172 ms after Playing in the first run's logged rows; native heap after the matrix
9 to 11 MB. **PASS** for size: both ABIs fit under the coordinator's 64 MiB cap with about 10 MiB of headroom
(see the [size override request](../investigations/2026-12-10-coordinator-apk-size-override-request.md)).
Start-up cost is only partly measured (no cold start timing yet).

## 2b. Second and third runs on Cast1 (0.1.242 and 0.1.243)

Run 2 (0.1.242, J‑eeac2456eb57) is the table above. Run 3 (0.1.243, J‑556120a52100) added the forced-demuxer
retry, stricter verdicts, the corruption counts in the log and the first real clip: **pass 45, fail 4,
information 4, of 53**. Raw rows are in `artifacts/video-coverage/0.1.243-cast1/logcat.txt` (not committed).

What changed between runs, and what it means:

| File | Run 2 | Run 3 | Reading |
|---|---|---|---|
| `real_TIk49kxEN4I.mp4` (your channel, 192 s) | not present | PASS: 252 pictures, 0 dropped, 215 audio buffers in 8.4 s | Real footage plays cleanly. |
| `mangled_ts_junk_prefix.ts` | FAIL (nothing played) | "PASS via‑ps" | **False pass.** Forcing `ps` advanced the clock 1.8 s with 0 pictures and 0 audio buffers; the verdict accepted time alone. The `ts` retry also failed, partly because my junk bytes contain 0x47, the TS sync byte. Now treated as not recovered; the verdict needs output, not time. |
| `mpg_mpeg2_ac3.mpg` | PASS (picture only) | FAIL: 62 pictures, 0 audio buffers | Real gap, now caught: AC‑3 in MPEG‑PS is silent. Could be libvlc's PS demuxer or my `ffmpeg -f mpeg` mux; re-muxing as `-f dvd` would tell. |
| `mangled_mp4_faststart_truncated.mp4`, `mangled_mp4_fragmented_truncated.mp4` | generous PASS | FAIL | Honest: only 1 picture and 0.16 s are recovered from a cut-off MP4. |
| `mov_prores_pcm.mov` | FAIL | FAIL | Sound, no picture (ProRes). |

**The damaged-file signal does not exist in the counters.** Across all files `demuxCorrupted` was 0, and
`demuxDiscontinuity` was 2 on every clean MP4, 3GP and MOV and on the file with jumping timestamps alike
(1 on the zeroed-gap TS). The plan's idea of a chip driven by those statistics is withdrawn; a reliable signal,
such as libvlc's demuxer log messages (`--file-logging`), is needed first.

The 2160p clips: VP9 is flagged heavy by the new rule (29 % dropped); H.264 and HEVC 2160p are not, because the
1.5 s clips decode fewer than the 24 pictures the rule needs, and 10‑bit HEVC displays nothing. Native heap after
the run was 23 MB (9 MB in run 2).

All eleven videos of the WorldFoundryGDK channel are now downloaded (21 MB, all 320×240 at 30 fps, H.264 with
AAC), including `yrW6g6VryjQ`, which the nine‑month‑old system yt‑dlp could not fetch. All eleven have since run in the coverage runner (section 2c).

## 2c. All eleven channel videos in the coverage runner (build 0.1.350, 2026‑12‑19)

Build 0.1.350 (armeabi-v7a only, `HB_FIXTURES=1 HB_ABIS=armeabi-v7a`, with just the eleven `real_*` files as assets;
APK 57,581,924 bytes, under the 64 MiB cap, so no batches were needed). One owned `check` job, **J‑25e731ffa155** (recipe
`dev/device/video-coverage-real.json`, activity `VideoCoverageActivity`, extra `only=real_`), played all eleven from
assets on Cast1 (`chromecast-test-01`) for 8 s each: **pass 11, fail 0, info 0, of 11**, native heap 23 MB. Raw rows are
in that job's `logcat.txt` (`task chromecast:evidence JOB=J-25e731ffa155`). `disp` is pictures displayed, `lost` pictures
dropped, `aud` audio buffers played.

| File | Length | Result | disp (at t) | lost | aud | Notes |
|---|---|---|---|---|---|---|
| `real_52PXkCp3oKU.mp4` | 52.2 s | PASS | 238 (8151 ms) | 0 | 204 | 7 below the 245 the clock allows; alone (J‑3880f7e1a30a) 252 at 8401 ms, 531 decoded, 215 audio: see below |
| `real_5OHWsrw2A5Q.mp4` | 68.5 s | PASS | 245 (8151 ms) | 0 | 209 | 30.0 pictures per second |
| `real_A57lCTdXqMY.mp4` | 62.7 s | PASS | 245 (8152 ms) | 0 | 209 | |
| `real_aXNZIq05c_s.mp4` | 61.2 s | PASS | 245 (8151 ms) | 0 | 209 | |
| `real_MACy4MwqeKY.mp4` | 68.9 s | PASS | 251 (8401 ms) | 0 | 215 | |
| `real_MFUa0ZCAS50.mp4` | 65.1 s | PASS | 251 (8402 ms) | 0 | 215 | The clip that is black for its first 5 s in the real player; the runner counts its pictures like any other |
| `real_oXRVlcC93JI.mp4` | 46.1 s | PASS | 244 (8152 ms) | 0 | 209 | The dark clip |
| `real_qAHeZh2yPck.mp4` | 72.5 s | PASS | 230 (8151 ms) | 0 | 199 | 15 below 245; alone (J‑f3eec590fd23) 252 at 8402 ms, 531 decoded, 215 audio: see below |
| `real_SqUm7VD4wMY.mp4` | 46.3 s | PASS | 252 (8401 ms) | 0 | 215 | |
| `real_TIk49kxEN4I.mp4` | 192.1 s | PASS | 252 (8401 ms) | 0 | 215 | Same 252 pictures, 0 dropped and 215 audio buffers as run 3 (0.1.243) |
| `real_yrW6g6VryjQ.mp4` | 48.4 s | PASS | 252 (8402 ms) | 0 | 216 | The clip that needed the current yt-dlp |

All eleven are H.264 320×240 at 30 fps with **AAC stereo** (`ffprobe`; the TODO said "AAC or Opus": none is Opus). Every
row has `corrupt=0`, `jumps=2` and `dmg=true`, the same as every clean MP4 in section 2b, so the damaged flag says nothing
here (that signal was already withdrawn). Every file shows its first picture within 155 to 202 ms of opening
(`firstPlayingMs`). The decoder is the hardware `c2.amlogic.avc.decoder`.

**Two rows show fewer pictures than the clock allows, and the cause is not established.** At `t` = 8151 ms a 30 fps clip
has shown 245 pictures, and nine of the eleven did (or 251 to 252 at 8401 ms, which is 30.0 per second). `real_52PXkCp3oKU`
(238) and `real_qAHeZh2yPck` (230) fell 7 and 15 pictures short with `lost=0`, `corrupt=0` and proportionally fewer
decoded pictures (501 and 487 against 517), so the pictures were not dropped after decoding; they were not produced in
time. `ffprobe` shows both files have exactly 245 video packets before 8.151 s, like the other nine, so it is not the file.
Run alone on a fresh process, each gave 252 displayed, 531 decoded, 215 audio buffers at 8401 to 8402 ms (J‑3880f7e1a30a
and J‑f3eec590fd23), the full count. So the shortfall depends on the batch run, not the file: `real_52PXkCp3oKU` was the
first file played (decoder and surfaces cold) and `real_qAHeZh2yPck` the seventh. Evidence still missing: the batch's
logcat rotated out the first file's lines, and the seventh's setup lines look the same as the passing files', so no
log shows what delayed those two. Finding it would need the batch rerun with libvlc's `verbose` extra on; not done,
because both pass and neither lost a picture.

**The deploy said "uncertain", and the build did install.** `task deploy` ended `Installation unconfirmed` (install job
**J‑7cca16592609**, `recovery-required: plugin-error: installer dump did not complete`; automatic readd J‑c42b049daa46
completed, health ready). Cause, from the job's `commands.json`: `pm install-create`, `install-write` and the commit
all returned 0; the following `dumpsys package installs` ran 10.4 s and printed `SERVICE 'package' DUMP TIMEOUT
(10000ms) EXPIRED`, the package service being slow right after the Cast1 reboot, so the coordinator could not read the
installer session and marked the install unverified, not failed. The coverage job then ran the new build (11 files, only
`real_*`), which is the confirmation. Waiting for the shared Gradle lock before the build took about an hour: other
agents held `/tmp/homeboard-tv-gradle-cache.lock` through their test runs.

## 3b. APK above 64 MiB with the coordinator's override (0.1.244)

Coordinator 0.1.389 (`1476a40b`) accepts `LARGE_APK=<bytes>` (no ceiling; 0.1.390 later removed the 512 MiB per-upload bound too, so uploads above 64 MiB are chunked and limited only by free disk). Build 0.1.244 is
**72,734,731 bytes (69.4 MiB)**: both ABIs plus every fixture, including all eleven channel videos. `task deploy` sent
`LARGE_APK` by itself (`dev/deploy.py`, two tests) and the install on Cast1 succeeded (job J‑6165042c197e). The job
receipt records the override:

```json
{
  "apk_size_overrides": [
    {
      "apk": "fefe5d8dfcac9dd2a5c000c46a64035d8297019096159a29b7f5664d5e29a15b.apk",
      "at": 1796917312.996452,
      "bytes": 72734731,
      "declared_bytes": 72734731,
      "default_limit_bytes": 67108864,
      "event": 406847,
      "owner": "91e7a66d81613eb5397d20c6"
    }
  ]
}
```

**PASS**: an APK above the old 64 MiB limit registered and installed, and the receipt shows `apk_size_overrides`. The
129,261,686-byte 0.1.240 build the coordinator mentioned was not uploaded: 0.1.244 exercises the same path.

## 5. The player screen on Cast1 (builds 0.1.246 to 0.1.248)

First on-device test of `VideoPlayerActivity`, opened with `ACTION_VIEW` on an HTTP link to one of the channel videos (served from
this machine with byte ranges), driven by the coordinator's owned remote session. Frames are from the device.

**Controls (0.1.248).** The overlay shows the file name, elapsed and remaining time, the seek bar and five buttons. With the
video paused, Down puts the focus ring on a button, Right, Right reaches **Audio**, and OK opens the panel (Disable, the checked
track, Add a subtitle file). Resume works: reopening showed "Resumed at 0:44 · Start over".

<img src="2026-12-10-video-player/0248-51-paused-audio-focus.png" width="700">

<img src="2026-12-10-video-player/0248-52-paused-audio-panel.png" width="700">

**The gray picture, and a wrong turn.** The first frames showed 80 to 100 % flat gray (0x11) with real picture only in patches,
though the same file plays correctly from the runner, over HTTP and from local storage (1.3 % gray). My first variant tests were
invalid: the manifest's `singleTask` delivered every later launch to the already-running instance, so my extras were never
applied. Redone with the player closed between runs (each run a fresh `WARM` activity), measured as the share of the 4:3
picture area that is flat gray:

| Variant | Flat gray |
|---|---|
| default (hardware decoding, subtitle overlay surface) | 94.0 % |
| software decoding | **1.8 %** |
| no subtitle overlay surface | **3.7 %** |
| controls not built ("bare") | 43.3 % |
| default theme ("plain") | 86.2 % |
| open after first layout ("late") | 68.0 % |

<img src="2026-12-10-video-player/0248-30-default.png" width="700">

<img src="2026-12-10-video-player/0248-30-nosub.png" width="700">

**Cause: hardware decoding together with the subtitle overlay surface.** Removing either fixes the picture; the controls, the
theme and the open timing do not. The subtitle surface is now **off by default** (`VideoEngine.subtitleSurface`); a `sub` extra
turns it on for experiments, and an `opts` extra passes libvlc options, to test whether `:no-mediacodec-dr` keeps hardware
decoding and subtitles together. Open: embedded subtitles are not drawn without the overlay surface.

**A gap in my own matrix.** The coverage runner counted pictures *displayed* and passed this file in every run, because the
count does not say whether the pictures are right. The runner needs a pixel check on the real clips (compare against a frame
decoded on the host); until then a pass means "something was shown".

**Audio-tap spike so far (docs/plans/2026-12-10-video-widget-with-visualizers.md).**

<img src="2026-12-10-video-player/0248-03-spike-C-b.png" width="700">

| Route | Result on Cast1 |
|---|---|
| C. `Visualizer(0)` on the output mix | **Fails**, even with the microphone permission granted: "Cannot initialize Visualizer engine, error: ‑3" |
| A. System capture feeding the hub | **Connects but hears silence** (0.1.249): the hub receives stereo 48 kHz PCM, about 49,000 frames a second, and every level and every 440 and 880 Hz reading is 0.0000 on both channels while libvlc plays the stereo oracle |
| B. libvlc audio callback | Exported by the shipped libvlc.so; needs a binding (see the plan) |

**Library seeding.** The first run of the fixture installer failed: MediaStore's video collection accepts only `video/*` types and
my raw `.h264` file had a generic one, and one bad file aborted the run. Fixed (nominal `video/avc`, `audio/aac`, `audio/ac3`
types; a failure no longer stops the rest); to be rerun.

**Harness note.** The controls auto-hide after 4 s while playing, and one remote command plus a screenshot takes longer, so
stepping through focus needs the video paused first. My earlier "Down does nothing" was this, not a bug.

### Spike, route A (build 0.1.249)

<img src="2026-12-10-video-player/0249-04-A-after.png" width="700">

The capture indicator appears and the hub gets PCM, so the consent and the service work; the samples are all zero. Not explained: the
capture may exclude the app's own playback, or libvlc's output path may not be capturable. **Decision: route B** (see the plan).

**Library seeding, second run:** added 17, already there 72 (from the first, aborted run), failed 1 of 90; the library holds 80
videos and 9 audio files. Which file failed is not shown on screen; the likely one is the zero-byte `broken_empty.mp4`. The
installer should name failures.

<img src="2026-12-10-video-player/0249-01-seed.png" width="700">

### Subtitles on Cast1 (builds 0.1.249 to 0.1.251)

Test clip: `sub_static_srt.mkv`, a flat 0x203040 picture with an SRT subtitle shown for the whole clip, so any text stands out.
Method: `dev/player-probe.py subtitles` opens the clip in the real player over HTTP, chooses the subtitle track through the panel,
and reads the coordinator's real screen capture on the host (in-app `PixelCopy` returns black for libvlc's video surface, so the
earlier in-app probe and the matrix pixel check were removed). Brightness is 45 for a correct picture and about 16 for the gray
failure; "text" counts bright pixels in the lower third.

| Variant (build 0.1.251) | Picture | Subtitle text |
|---|---|---|
| hardware decoding, subtitle surface off | correct | not drawn (no surface to draw on) |
| hardware decoding, subtitle surface on | **wrong (flat gray)** | not drawn |
| hardware decoding, surface on, `:no-mediacodec-dr` | correct | not drawn |
| software decoding, surface off | correct | not drawn |
| software decoding, surface on | correct | **not drawn** |

libvlc's own log, from a logged job on 0.1.250, had one relevant line: "libvlc vout display: can't get Subtitles Surface". Attaching
libvlc only after the layout is in a window (0.1.251) did not change the result. A system font passed as a media option did not
either. **Subtitles are not drawn on Cast1 in any variant; the track selects correctly.** Embedded and external subtitles are
therefore not supported yet. The subtitle surface stays off by default because it breaks hardware decoding; with it off the
Subtitles panel still lists tracks, which would mislead, so the panel should say subtitles are not available until this is solved.


### Subtitles on Cast1: libvlc log and marquee probe (builds 0.1.253 to 0.1.257)

Probe: `SubtitleLogProbeActivity` (debug), recipe `dev/device/subtitle-log-probe.json`. It plays `sub_static_srt.mkv` with libvlc's verbose
log on, a subtitle track selected, and libvlc's own marquee (`--sub-source=marq`, yellow "MARQUEE TEST") switched on. The marquee goes
through the same text renderer and subpicture path as subtitles but needs no track. Each variant was captured 7 s in.

| Variant (software decoding) | Marquee drawn | Subtitle drawn |
|---|---|---|
| `gles2` video output, overlay surface off | no | no |
| `android_display` video output, overlay off | no | no |
| `android_display` video output, overlay on | no | no |
| `gles2`, explicit font `Roboto-Regular.ttf` | no | no |

What libvlc's log says in every variant: the track is decoded by `subsdec` (UTF-8; the ffmpeg decoder's "refusing to decode non validated
subtitle codec" is its fallback skipping), the `freetype` text renderer loads and reads `/system/etc/fonts.xml`, the `marq` filter joins
the subpicture chain, and the picture plays (218 to 231 frames in 9 s). One warning, "subpicture: original picture size is undefined",
appears each time. No error names the text renderer. "can't get Subtitles Surface" appears only with the overlay surface on.

**Conclusion:** overlay surface, video output module and font are ruled out. libvlc's own marquee is invisible too, so on Cast1 (armeabi-v7a)
nothing from libvlc's subpicture pipeline reaches the screen. Not yet separated: a libvlc 3.7.2 armeabi-v7a build problem versus
something about this device. Next: the same probe on the Pixel (arm64-v8a). **Subtitles stay unavailable on Cast1.**
Evidence frames: `docs/diagnostics/subtitle-variants.png` (git-ignored).

### Full matrix through the real player on Cast1 (build 0.1.252, `dev/player-probe.py matrix`)

82 files with a video track, opened over HTTP in the real player and checked for a picture. After the probe was fixed to wait up to
30 s and to accept a dark video (0.1.257): **79 show a picture, 3 do not**. The earlier first run had stopped after 49 files when the
remote session expired; the probe now resumes and restarts the session.

| File | Result | Notes |
|---|---|---|
| `mov_prores_pcm.mov` | black | ProRes picture, known gap |
| `sync_flash_beep.mp4` | black | not investigated |
| `mangled_ts_junk_prefix.ts` | black | junk-prefix recovery does not work yet |
| `real_oXRVlcC93JI.mp4` | **picture** (was a false failure) | a dark demo video, not a uniform fill |
| `real_MFUa0ZCAS50.mp4` | black in the matrix, **picture in a direct run** | black for its first 5 s by design; see below |

`real_MFUa0ZCAS50.mp4` in isolation: the coverage runner plays it from assets and over HTTP (245 frames shown, 0 lost). The real player
run from a recipe (`dev/device/video-player-one.json`) shows a picture at 8 s and 20 s, then **the player activity is gone before 32 s**
(`target-left-foreground`; no key was sent). So the file plays, but the player closes itself about 25 s in. Cause not yet known: the
failed-job evidence carries no logcat. Suspect the end-of-media or error path closing the screen early.

**TextureView variants (build 0.1.258).** After a web search found VLC-Android [issue 2984](https://code.videolan.org/videolan/vlc-android/-/issues/2984)
(subtitles missing with a SurfaceView, shown with a TextureView), `VideoEngine.textureView` was added and the probe re-run: SurfaceView,
TextureView with the overlay off, TextureView with it on, and TextureView with `android_display`. **None draws the marquee or the subtitle**
(0 yellow pixels in all four frames). Seven variants in all (video output, overlay surface, font, view type) show nothing. The remaining
discriminator is the Pixel (arm64): if libvlc draws the marquee there, the cause is specific to the armeabi-v7a build or Cast1.

**Pixel 8 Pro (arm64-v8a, Android 17), build 0.1.259, baseline variant (SurfaceView, software decoding, marquee on, subtitle track selected).**
Recipe `dev/device/subtitle-log-probe-phone.json` (a phone profile cannot take timed captures, so it keeps the final screenshot only). The picture
plays (229 frames in 9 s) and **neither the marquee nor the subtitle is drawn**, as on Cast1. So the cause is not the armeabi-v7a build or
Cast1: libvlc 3.7.2 draws nothing over the video in this app on either device. Suspects left: how this app sets libvlc up (options, the
layout and surface order) or libvlc 3.7.2 itself. Cheapest reference test: official VLC for Android playing `sub_static_srt.mkv` on Cast1.

### Cast1 coverage gaps (2026‑12‑11, builds 0.1.258 and 0.1.260)

Plan: [2026‑12‑11 player closes early](../plans/2026-12-11-player-closes-early.md). Commit `fc893e3`. Evidence:
`artifacts/player-close/<job>/` (not committed). The checks run in the coordinator's `"foreground": "observe"` mode, which keeps
capturing after the app leaves and returns `logcat.txt`; each such job ends `runtime-log-failure` because the device's crash
buffer still holds the old, fixed `SubtitleLogProbeActivity` crash from 01:13 (the `List.of` bug, `43fec7e`), not because of
these runs.

**1. The player "closing itself" in `real_MFUa0ZCAS50.mp4`: resume, then end of media. Not a crash.** On 0.1.258
(J‑32438c884fb1) the same file played from 0 to its end with the process alive throughout (pid 25082), libvlc logged "Decoder is
draining" 65&nbsp;s after the decoder started, and the player closed at the end, as designed. Matching each capture against
frames decoded on the host (`ffmpeg -vf fps=4`, mean absolute difference over the 4:3 picture) dates the failed run
J‑377ea4d4e815: its 8&nbsp;s and 20&nbsp;s captures are the clip at 48.6&nbsp;s and 60.9&nbsp;s, so that run started about
33&nbsp;s in, on a place saved by an earlier probe run, and reached the end before its 32&nbsp;s capture. Reproduced on 0.1.258
(seed J‑8def2680a608 with Back at about 42&nbsp;s, then J‑e610e03f963d: 8&nbsp;s capture at 59.1&nbsp;s, Home in front at
19.5&nbsp;s, "Decoder is draining" 24&nbsp;s after start) and on 0.1.260 with the new `HB_PLAYER` log:

```text
J-4ddff3ca887c (seed)
11:09:28.848 HB_PLAYER: open http://192.168.4.25:8099/real_MFUa0ZCAS50.mp4 start=0 demux=null
11:10:13.286 HB_PLAYER: close: Back at=42401 length=65109
11:10:14.294 HB_PLAYER: stop at=43153 finishing=true
J-ba8e13723f4b (plain open, no from_start)
11:11:28.769 HB_PLAYER: open http://192.168.4.25:8099/real_MFUa0ZCAS50.mp4 start=43153 demux=null
11:11:52.464 HB_PLAYER: ended at=64633 length=65109 start=43153 output=true
11:11:52.468 HB_PLAYER: close: end of media at=64633 length=65109
J-60532385e757 (seed again: close: Back at=43651, stop at=44401)
J-66f6f73fca63 (dev/device/video-player-one.json, now with from_start)
11:15:08.455 HB_PLAYER: open http://192.168.4.25:8099/real_MFUa0ZCAS50.mp4 start=0 demux=null
J-66f6f73fca63: completed     (player in front at the 8, 20 and 32 s captures)
```

**PASS** after the fix: scripted checks and `dev/player-probe.py` pass the `from_start` extra, so a run no longer inherits the
last run's place. Resume itself is unchanged (more than 30&nbsp;s in and under 95&nbsp;%).

**2. `mangled_ts_junk_prefix.ts`: the player closed as if it had played.** From the `HB_PLAYER` log (0.1.260, collected by
J‑4bbdaa9562bc's logcat; the file's own job J‑7bccb5f4c6a4 failed `target-left-foreground` before its first capture):

```text
11:18:54.731 open …/mangled_ts_junk_prefix.ts start=0 demux=null
11:18:55.603 ended at=0 length=0 start=0 output=false
11:18:55.603 open …/mangled_ts_junk_prefix.ts start=0 demux=ts
11:18:55.678 ended at=0 length=0 start=0 output=false
11:18:55.679 open …/mangled_ts_junk_prefix.ts start=0 demux=ps
11:19:00.036 ended at=1801 length=2960 start=0 output=true
11:19:00.098 close: end of media at=1801 length=2960
```

Forced `ps` moves the clock 1.8&nbsp;s with 0 pictures and 0 audio buffers (coverage run 3, section 2b), and the player counted a
clock past 500&nbsp;ms as output, so it showed about 5&nbsp;s of black and closed. **Fixed in `fc893e3`:** a moved clock counts
only with the file's own demuxer, so the remaining demuxers are tried and the screen then says "Nothing playable" (unit test
`aForcedDemuxerThatOnlyMovesTheClockIsNotPlayback`, which fails on the old rule). **Not verified on Cast1 yet:** a deploy of the
fix needs a build, and the working tree now carries another session's unfinished phone-video work, which I did not ship. The
file is still **not recovered, and desktop VLC cannot play it either** (corrected 2026‑12‑11: an earlier note said desktop VLC skips the junk; its log shows the same "lost synchro" and "skipping 1728 bytes of garbage" lines but no stream is ever created). Evidence: the fixture is 4000 junk bytes plus a valid TS, so the real packets start at byte 4000 (alignment 52 of 188); both Android libvlc 3.7.2 (Cast1, `--verbose=2`, J‑6066da56a11e) and desktop VLC 3.0.23 resync at byte 9349, a wrong alignment, lose the PAT and PMT and reach end of file with no elementary stream. Control on the PC: `cvlc … --sout '#std{access=file,mux=mp4}'` writes 160 bytes for this file and a 111 KB MP4 with H.264 and AAC for the clean `ts_h264_aac.ts`; `ffprobe` and `ffmpeg` read the junk file fine. So the player matches VLC here; recovering it would go beyond VLC (strip the junk before libvlc sees it).

**3. `mov_prores_pcm.mov`: no picture, a ProRes decode gap.** The player plays the 3&nbsp;s clip and closes at its end
(`ended at=2702 length=3000 output=true`, J‑88a98c9641a4), which is why every scripted capture shows Home. The coverage runner
already measured it: 76 pictures decoded, 0 displayed, 141 audio buffers. The decoder produces 10-bit 4:2:2 (`yuv422p10le`), which
this libvlc build does not get onto the screen. **Open.**

**4. `sync_flash_beep.mp4`: plays; "black" is the clip.** The test clip is black except an 80&nbsp;ms white flash each second
(8&nbsp;% of the time). The player plays it to the end (`ended at=29904 length=30000 output=true`, J‑e531facd764f, and
`at=29702` in J‑4bbdaa9562bc); all six captures landed between flashes (mean 0.0), which the 92&nbsp;% black odds explain. Not a
player gap; the matrix verdict for this file needs a burst of captures or the pictures-displayed count, not one frame.

| File | Before | Now |
|---|---|---|
| `real_MFUa0ZCAS50.mp4` | player gone before 32&nbsp;s | **PASS** with `from_start` (J‑66f6f73fca63 completed) |
| `mangled_ts_junk_prefix.ts` | black, then closes silently | fix committed and unit-tested; device run pending; not recovered |
| `mov_prores_pcm.mov` | black (sound only) | **open**: ProRes 10-bit 4:2:2 is decoded but not displayed |
| `sync_flash_beep.mp4` | "black" | plays to its end; the probe's single frame misses the flashes |

**All eleven channel videos, full length, real player on Cast1 (build 0.1.260, 2026‑12‑11).** Each ran from the start (`from_start`) in its own observe-mode job
and **all eleven reached the end of media** (`HB_PLAYER ended … output=true`, `close: end of media`, within 0.16 to 0.54 s of the length, closing 1.7 to 2.4 s of wall time after the length (start-up included)); no error or
nothing-playable line. Audio: the AudioTrack frame count at stop is 0.999 to 1.000 of the length at 48 kHz. Pictures: 32 of 32 real screenshots (three per video, two for the dark one) match
the source frame at PASS (corr 0.9991 to 0.9999, mad 0.3 to 1.1), including the dark `real_oXRVlcC93JI` and `real_MFUa0ZCAS50`, which showed no black. Limits: there are no pictures
shown or lost counters at full length (only the 8 s coverage runner has them), audio is judged from that one log line and audio-to-picture sync was not measured, and the first 7 s of each video
cannot be captured. The `real_MFUa0ZCAS50` second run asked for was not done (not run, blocked by the network after the batch). Rows, the capture-clock finding and the method:
[channel videos](2026-12-10-channel-videos.md).

