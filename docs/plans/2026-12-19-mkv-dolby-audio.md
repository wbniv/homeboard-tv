# MKVs with Dolby audio: sound on Cast screens

**Status: built 2026‑12‑19 (Will: "ofc" to adding Media3 Transformer, option A); steps 1 to 3 pass, steps 4 and 5 wait for the next deploy.** TODO: **MKV
Dolby audio on Cast screens**. It answers the audio half of the older TODO item **MKV converter choice** (AC‑3 and
E‑AC‑3 to AAC); the HEVC half is not part of this plan.

## Context

Will's own MKVs are x264 video with Dolby Digital Plus 5.1 audio (E‑AC‑3), going by their names. On 2026‑12‑18 the
phone's folder list said "Cannot prepare: unsupported tracks" for each of them, so Stream to the kitchen Nest Hub Max was
off ([MKV test record](../testing/2026-12-18-nest-mkv-conversion.md#device-run-18-december), step 4). The same record
showed why converting is the fix: the `h264_eac3.mkv` fixture plays **with no sound** in its original form and as a
remux, and **with sound** once its audio is AAC. Homeboard TVs already play these files (libvlc decodes Dolby audio in
software), so this concerns only Cast screens: the Nest Hub Max and the Chromecasts.

Will, 2026‑12‑19, on whether they should get a plan: "why wouldn't they? what are you actually asking?" They should.
This plan finds out what it costs and brings one decision.

## Findings

### 1. The Pixel decodes AC‑3 and E‑AC‑3 itself; it has no DTS decoder

Read on 2026‑12‑19 at 05:57 (+07:00) with the chromecast-coordinator's `platform-facts` workflow (job `J‑15c583789907`,
12 s): it runs Android's `MediaCodecList` through `app_process` from a helper file that it pushes to `/data/local/tmp`
and deletes afterwards. Nothing was installed or launched, and the Pixel's foreground was not touched. The
coordinator classes this workflow as invisible during personal use. The Pixel 8 Pro runs Android 17.

| Codec on the Pixel 8 Pro | Type | Channels | Kind |
| --- | --- | --- | --- |
| `c2.dolby.eac3.decoder.ac3` (alias `c2.dolby.eac3.decoder`) | `audio/ac3` decoder | 1–6 | vendor, not software-only |
| `c2.dolby.eac3.decoder.eac3` | `audio/eac3` decoder | 1–8 | vendor, not software-only |
| `c2.android.aac.encoder` | `audio/mp4a-latm` encoder | 1–6 | AOSP software; AAC‑LC, HE, HEv2, LD, ELD; 8–510 kb/s |
| any DTS decoder | — | — | **none** |

So the earlier record's open point ("Pixel AC‑3/E‑AC‑3 decoders: unverified") is settled: **yes for AC‑3 and E‑AC‑3,
no for DTS**. These decoders are Dolby's, licensed by the phone's maker; Homeboard would only call them.

**Android in general does not promise them.** The [Android 17 CDD](https://source.android.com/docs/compatibility/17/android-17-cdd),
read 2026‑12‑19, requires handhelds to encode and decode AAC‑LC, HE‑AAC and AAC‑ELD (§2.2.2, `[5.1/H-0-3]` to
`[5.1/H-0-5]`). It does not mention AC‑3 or E‑AC‑3 anywhere, and neither does the
[Android 16 CDD](https://source.android.com/docs/compatibility/16/android-16-cdd)'s list of required decoders (§5.1.2).
An AAC encoder is on every phone; a Dolby decoder only on phones whose maker licensed one. The Pixel has one. Other
phones were not checked.

**The decoder is not the whole problem.** Android's own Matroska reader drops these tracks before any decoder sees them.
AOSP [MatroskaExtractor.cpp](https://android.googlesource.com/platform/frameworks/av/+/refs/heads/main/media/module/extractors/mkv/MatroskaExtractor.cpp)
(read 2026‑12‑19) handles `A_AAC`, `A_VORBIS`, `A_OPUS`, `A_MPEG/L3`, `A_FLAC`, `A_MPEG/L2`, PCM and `A_MS/ACM`. Every
other audio CodecID, `A_AC3`, `A_EAC3` and `A_DTS` included, reaches `"%s is not supported."` and is skipped. Media3's
Matroska extractor reads them, and it is already in the app: `media3-exoplayer` 1.4.1 brings it.

### 2. What the Cast screens accept

Google's [Supported Media for Google Cast](https://developers.google.com/cast/docs/media), read 2026‑12‑19 (the page says
"Last updated 2024‑09‑18 UTC"), lists AC‑3 and E‑AC‑3 **only under "Audio passthrough"**: the receiver hands the
compressed audio to an HDMI sink that decodes it. Its audio codec list (FLAC, HE‑AAC, LC‑AAC, MP3, Opus, Vorbis, WAV)
is given for Chromecast Audio and Google Home. Its MP4 media-type table pairs H.264 with AAC or MP3. The same
`platform-facts` read on both Chromecasts shows what passthrough means here:

| Screen | Dolby decoder | HDMI sink accepts | E‑AC‑3 heard? |
| --- | --- | --- | --- |
| Nest Hub Max, kitchen | none listed by Google | no HDMI: its own speaker | no (fixture: silent) |
| Chromecast HD, `chromecast-test-01` (`J‑c23c7968339a`) | none | PCM, IEC 61937 wrapper, **no AC‑3 or E‑AC‑3** | no, on its present TV |
| Chromecast, Project Room, `chromecast-test-02` (`J‑bd2be09937ad`) | none | PCM, **AC‑3, E‑AC‑3** (LG TV) | only by passthrough, untested |

**One output serves every Cast screen: H.264 copied as it is and AAC‑LC stereo, in MP4.** That is what MkvPreparation
already produces for H.264 + AAC files, and the prepared file is shared by every Cast screen in a stream
([StreamSource](../../launcher/app/src/main/java/com/gathin/tvhome/StreamSource.java)).

### 3. Patents and licences, for the options that bring their own decoder

- **AC‑3**: the last patents expired in 2017. MainConcept, a Dolby codec vendor,
  [2024‑09‑26](https://blog.mainconcept.com/dolby-digital-audio-in-ffmpeg): "the last Dolby AC‑3 patent expired in 2017".
  Fedora ships FFmpeg's `ac3`, `dca` (DTS) and `truehd` decoders in its patent-cleared build
  ([`enable_decoders`](https://src.fedoraproject.org/rpms/ffmpeg/raw/rawhide/f/enable_decoders), read 2026‑12‑19).
- **E‑AC‑3**: the same MainConcept post said the patents were "still active until early 2026".
  [Phoronix, 2026‑01‑31](https://www.phoronix.com/news/Dolby-Digital-Plus-E-AC3-2026) names US7516064 as the last one.
  [Google Patents](https://patents.google.com/patent/US7516064B2/en) shows it as "Expired - Lifetime", with an
  expiry of 2026‑01‑30. Fedora's list still leaves out `eac3`. No lawyer has confirmed it, and patents in Thailand
  and Spain were not checked.
- **The Dolby decoder route uses none of this.** The Pixel's decoder is the phone maker's, licensed by them.
- **Homeboard already ships FFmpeg's E‑AC‑3 decoder.** It is inside libvlc, which Homeboard TVs use to play these
  files, so a bundled FFmpeg decoder would add no new kind of exposure. The open libvlc licence question is a separate
  TODO item: the binary says GPL‑2.0+.
- **Media3's FFmpeg module** is Apache‑2.0 code around an FFmpeg that you build yourself.
  [Its README](https://github.com/androidx/media/blob/release/libraries/decoder_ffmpeg/README.md): "not provided via
  Google's Maven repository". Its [build script](https://github.com/androidx/media/blob/release/libraries/decoder_ffmpeg/src/main/jni/build_ffmpeg.sh)
  does not enable GPL parts, so the result is LGPL‑2.1+, and maps `audio/ac3`, `audio/eac3`, TrueHD and DTS to FFmpeg's
  decoders. The ready-built alternative, Jellyfin's `org.jellyfin.media3:media3-ffmpeg-decoder` 1.9.0+1
  ([Maven Central](https://repo1.maven.org/maven2/org/jellyfin/media3/media3-ffmpeg-decoder/)), is declared
  **GPL‑3.0**, weighs 2.9 MB and needs Media3 1.9.0 (Homeboard pins 1.4.1).

### 4. The encoder, the channels and the wait

- **AAC encoder**: `c2.android.aac.encoder` is on the Pixel (above) and on every handheld (CDD). Homeboard would use
  only the platform's encoder.
- **Stereo, not 5.1.** The Nest plays through its own speaker, and one prepared file serves every Cast screen. A
  Homeboard TV in the same stream gets the original file with its 5.1 audio, as it does now. Media3 1.4.1's
  `ChannelMixingMatrix.create` has default coefficients only for 1↔2 channels
  ([source](https://github.com/androidx/media/blob/1.4.1/libraries/common/src/main/java/androidx/media3/common/audio/ChannelMixingMatrix.java)),
  so the 5.1 → 2 and 7.1 → 2 coefficients are given explicitly. They follow the ITU‑R BS.775 downmix: centre and
  surrounds at −3 dB, LFE dropped, scaled so the result cannot clip.
- **Ahead of time, as now.** `StreamSource` prepares the whole MKV once, the first time a Cast screen needs it. Every
  Cast screen waits on "Preparing video" until the file is complete, then plays it from the phone's server. The
  conversion takes the same place. A Homeboard TV in the same stream does not wait.
- **How long, for a 2 h film: not measured on the phone.** The Pixel could not run the app: Will was using it. The
  wait has two parts. The first is copying the video samples, the same work as today's remux, whose device time is
  also unmeasured (record row 2d). The second is decoding and encoding 7,200 s of audio. A host stand-in for the libvlc
  option shows how much the encoder matters. VLC 3.0.23 `#transcode{acodec=mp4a,ab=192,channels=2}` with the video
  copied ran 60 s of H.264 + E‑AC‑3 5.1 in 9.4 s, while the host was loaded (load average 17 on 8 threads); FFmpeg's
  built-in AAC encoder alone ran 600 s in 67 s. That is about 6 to 9 times real time, roughly 15 to 20 minutes for
  2 h. Android's AAC encoder is a different implementation (Fraunhofer's), whose speed on the Pixel is verification step 4.
  **Measured over 5 minutes for a 2 h film would change the plan:** it would then need a follow-up that streams while
  converting.

## Options

Ranked by what each obliges Homeboard to keep doing and by the gates outside it, not by how much there is to build.

| | Option | Phones it works on | New dependency | Standing obligations | Outside gates |
| --- | --- | --- | --- | --- | --- |
| **A** | **Phone's Dolby decoder + [Media3 Transformer](https://developer.android.com/media/media3/transformer) 1.4.1** | Phones with a Dolby decoder (the Pixel: yes). No DTS | Transformer, effect and muxer AARs: 315 + 236 + 51 KB, Java only, Apache‑2.0, Google | Upgrade with the Media3 the app already pins | None: the decoder is the maker's |
| A′ | Phone's Dolby decoder, pipeline built by hand from Media3's Matroska reader, MediaCodec and MediaMuxer | Same as A | None | Homeboard owns a codec pipeline: timestamps, encoder priming, end of stream, interleaving, every device quirk | None |
| C | libvlc on the phone, `#transcode` with the video copied | Every phone; DTS too | None: libvlc is in the APK already | A little-used libvlc path (stream output) to keep working across libvlc upgrades; slow AAC encoder (finding 4); ties the phone's streaming to libvlc | Open libvlc licence question (GPL‑2.0+); FFmpeg's E‑AC‑3 decoder (US patent expired 2026‑01‑30, unconfirmed) |
| B | FFmpeg decoders through Media3's module | Every phone; DTS too | Native FFmpeg per ABI, about 3 MB; built by Homeboard (LGPL) or Jellyfin's (GPL‑3.0) | Rebuild for FFmpeg security fixes; LGPL relinking terms; a native build in the container | Same E‑AC‑3 patent question as C |
| D | Convert on a Homeboard TV with libvlc, then serve to the Cast screen | Any phone, when a Homeboard TV is on | None | The TV becomes a transcoding server: a second transfer, TV storage, a protocol | A Homeboard TV must be on and paired |
| E | No conversion: say so | — | None | Wording only | None |

Under E the folder label reads "Dolby audio: Cast screens can't play it · Homeboard TVs can", and a Cast screen is not
offered for the file. That is also what A does on a phone without a Dolby decoder, and for DTS on any phone.

**Rejected:** B and C mostly cover phones Will does not use, at the price of the patent and licence questions, and C's
encoder is slow. D needs a TV switched on, and the kitchen's main use is when none is. A′ gives the same result as A but
makes Homeboard maintain a transcoder. A and A′ are close; the decision below is between them.

## Recommendation

**A: convert the Dolby audio with the phone's own decoder through Media3 Transformer, and refuse with a named reason
where that is impossible.**

```mermaid
flowchart TD
    V[MKV chosen,<br/>a Cast screen involved] --> M[Matroska track list<br/>MatroskaTracks]
    M --> H{H.264 video and<br/>one audio track,<br/>nothing else?}
    H -- "no: subtitles, 2 audio,<br/>HEVC, HDR" --> X["Cannot prepare: subtitles<br/>(names the first reason)"]
    H -- yes --> A{Audio codec}
    A -- "A_AAC" --> R[Remux, as today<br/>Appears suitable for preparation]
    A -- "A_AC3 / A_EAC3" --> D{Phone has a decoder<br/>for audio/ac3 or audio/eac3?}
    D -- "yes (Pixel)" --> C[Dolby audio will be<br/>converted to stereo]
    D -- no --> N["This phone can't convert<br/>Dolby audio · Homeboard TVs play it"]
    A -- "A_DTS, other" --> T["Cannot prepare: DTS audio"]
    C --> P[Stream pressed:<br/>Transformer copies H.264,<br/>decodes Dolby, downmixes,<br/>encodes AAC stereo → MP4]
    P --> S[Phone serves the MP4<br/>to every Cast screen]
    X --> O[Cast screens not offered;<br/>Homeboard TVs offered]
    N --> O
    T --> O
```

1. **The label says what will happen, and why not.** `MkvPreparation.eligible` becomes a plan with three outcomes:
   remux, convert the audio, or refuse with a reason. It is built from the Matroska CodecIDs (`MatroskaTracks` already
   reads them) and from `MediaCodecList`. It no longer depends on Android's extractor, which hides AC‑3, E‑AC‑3 and DTS
   tracks. A refusal names its first reason: DTS audio, subtitles, two audio tracks, H.265 video, HDR, or "this phone
   can't convert Dolby audio". That replaces "unsupported tracks", which on 2026‑12‑18 did not say whether Will's files
   were refused for their audio alone.
2. **Converting.** A new `DolbyAudioPreparation` runs Media3 Transformer 1.4.1 (the same version as `media3-exoplayer`)
   on its own looper thread: `setAudioMimeType(AAC)` and a `ChannelMixingAudioProcessor` with the explicit downmix
   coefficients, with the video untouched, so Transformer copies it. Cancel stops Transformer and deletes the partial
   file. The space check and the `HB_MKV prepared` debug line work as in `remux`.
3. **Progress.** Preparing shows a percentage and the time left, from Transformer's `getProgress` for a conversion and
   from bytes read for a remux. A two-hour film should not sit on an unmoving "Preparing video".
4. **Unchanged.** Homeboard TVs get the original file. The prepared file is deleted when the stream ends. The
   cannot-play table ([ScreenCodecs](../../launcher/app/src/main/java/com/gathin/tvhome/ScreenCodecs.java)) stays
   video-only, since a convertible file's audio reaches the screen as AAC.

```mermaid
sequenceDiagram
    participant W as Will
    participant P as Phone: StreamService
    participant X as Transformer<br/>(Dolby decoder, AAC encoder)
    participant N as Kitchen Nest
    participant T as Homeboard TV
    W->>P: Stream (kitchen + Bedroom TV)
    P->>T: original MKV URL
    T-->>W: plays at once (libvlc, 5.1)
    P->>N: row: Preparing video · 0 %
    P->>X: MKV → MP4 (H.264 copied, AAC stereo)
    loop every second
        X-->>P: progress
        P-->>W: Preparing video · 37 % · about 3 min left
    end
    X-->>P: prepared MP4
    P->>N: load MP4 URL
    N-->>W: plays with sound
```

### Decided without asking (say if you disagree)

- **Stereo AAC‑LC at 192 kb/s.** One prepared file serves every Cast screen. 5.1 AAC for a Chromecast could come later.
- **No FFmpeg bundle (B) for now.** Will's phone does not need it, and it brings the E‑AC‑3 patent question and a native
  build. Revisit it if a phone without a Dolby decoder matters, for example before the public v1.
- **DTS files are refused, by name.** The Pixel has no DTS decoder.
- **No E‑AC‑3 passthrough track** for the Project Room Chromecast, whose LG TV accepts E‑AC‑3. The receiver plays a
  single audio track, and AAC reaches every screen.

## The decision for Will

**Decided 2026‑12‑19: yes.** Will, asked whether Homeboard may add Media3 Transformer: "ofc". Option A is built; A′ and E are not. The question is kept below for the record.

**May Homeboard add Google's Media3 Transformer library so that the phone converts Dolby audio to stereo AAC with its
own Dolby decoder?** It comes from the same Media3 family and version the app already ships. It is Apache‑2.0, Java only,
and its three files total about 0.6 MB before shrinking.

- **If yes (recommended):** your x264 + Dolby Digital Plus MKVs read "Dolby audio will be converted to stereo" in the
  folder list. Stream to the kitchen shows "Preparing video" with a percentage, then the film plays with sound. A
  Homeboard TV in the same stream starts at once with the original 5.1 sound. Files that still can't be prepared say
  why.
- **If no:** the same result on your Pixel, built by hand from parts already in the app (option A′). Homeboard then
  maintains its own audio transcoding code: more of its own code to keep working on each phone, and no Google upkeep.
- **If you want neither:** option E. The files say "Dolby audio: Cast screens can't play it · Homeboard TVs can", and
  nothing converts.

### Mockups

Three states, English and Thai, 384 × 790 dp: the folder list with a file that will be converted and refusals that name
their reason; preparing for the kitchen while a Homeboard TV already plays; and a phone without a Dolby decoder (also
what option E shows on any phone).

[![Folder list, preparing and a phone without a Dolby decoder, in English](2026-12-19-mkv-dolby-audio/dolby-audio.png)](2026-12-19-mkv-dolby-audio/dolby-audio.html)
[![The same three states in Thai](2026-12-19-mkv-dolby-audio/dolby-audio-th.png)](2026-12-19-mkv-dolby-audio/dolby-audio-th.html)

## Out of scope

HEVC to H.264, subtitles as WebVTT, choosing among several audio tracks, and streaming while converting. Each is its own
follow-up. The last one depends on the time measured in step 4.

## Verification

1. Test: the plan for each MKV fixture, with a fake codec list. `h264_aac` remuxes. `h264_ac3` and `h264_eac3` convert
   when the phone has a decoder for their type, and are refused with "this phone can't convert Dolby audio" when it
   does not. A new `h264_dts` fixture is refused naming DTS. `h264_aac_srt` names subtitles, `h264_aac_2audio` names two
   audio tracks and `hevc_aac` names H.265. **Before:** the same test on today's code shows `h264_eac3` refused as
   "unsupported tracks" (the regression guard for Will's files).

   **Before** (`a6d3294`, in a detached worktree; `planStep1BeforeTheChange` asks the folder list's rule as it was,
   `eligible ? hb_folder_can_prepare : hb_folder_unsupported`, for the words the plan wants):

   ```text
   $ dev/container.sh run ./gradlew --no-daemon -q :app:testDebugUnitTest \
       --tests com.gathin.tvhome.MkvPreparationFixturesTest.planStep1BeforeTheChange
   exit=1
   org.junit.ComparisonFailure: expected:<[]> but was:<[
     h264_ac3.mkv: shows "Cannot prepare: unsupported tracks", plan wants "Dolby audio will be converted to stereo · playback unverified"
     h264_eac3.mkv: shows "Cannot prepare: unsupported tracks", plan wants "Dolby audio will be converted to stereo · playback unverified"
     hevc_aac.mkv: shows "Cannot prepare: unsupported tracks", plan wants "Cannot prepare: H.265 video"
     h264_aac_2audio.mkv: shows "Cannot prepare: unsupported tracks", plan wants "Cannot prepare: 2 audio tracks"
     h264_aac_srt.mkv: shows "Cannot prepare: unsupported tracks", plan wants "Cannot prepare: subtitles"]>
   ```

   **After** (`MkvPreparationFixturesTest`: real fixture bytes; fake codec lists `DOLBY` = `audio/ac3` and
   `audio/eac3`, `NO_DOLBY` = none; and Robolectric's own `MediaCodecList` with `c2.dolby.eac3.decoder.eac3`
   added). The manifest's `expect` column is now the plan: `REMUX`, `CONVERT`, `REFUSE AUDIO_CODEC DTS`,
   `REFUSE VIDEO_CODEC H.265`, `REFUSE AUDIO_TRACKS 2`, `REFUSE SUBTITLES`. The new `h264_dts.mkv` is in it.

   ```text
   com.gathin.tvhome.MkvPreparationFixturesTest tests 14 skipped 0 failures 0 errors 0
      planMatchesTheManifestForEveryFixture
      eachFixtureSaysWhatWillHappenOrNamesItsFirstReason
      dolbyAudioIsRefusedByNameOnAPhoneWithoutADecoder
      withNoDecoderInThePhonesListDolbyIsRefused
      thePhonesOwnDecodersDecide
      prepareRefusesWithTheNamedReasonAndLeavesNoOutput
      subtitlesAreRefusedEvenThoughAndroidReportsTwoUsableTracks
      longFixturesWhenGenerated            (long_h264_aac REMUX, long_h264_eac3 CONVERT)
      and the six remux tests from 2026-12-18
   com.gathin.tvhome.MatroskaTracksTest tests 5 skipped 0 failures 0 errors 0   (counts, first codecs, PQ and HLG are HDR)
   ```

   **PASS.**
2. Test: the downmix coefficients take 5.1 and 7.1 to stereo without clipping, LFE dropped; cancelling a conversion
   part-way deletes the output; the conversion's progress reaches the screen row and the preparing card.

   ```text
   com.gathin.tvhome.StereoDownmixTest tests 4 skipped 0 failures 0 errors 0   (16-bit PCM through Media3's own ChannelMixingAudioProcessor)
      fullScaleOnEveryChannelDoesNotClip
      theLfeIsDropped
      leftStaysLeftAndTheCentreGoesToBothAtMinus3dB
      stereoPassesUnchangedAndMonoReachesBoth
   com.gathin.tvhome.DolbyAudioPreparationTest tests 5 skipped 0 failures 0 errors 0   (a fake engine in Transformer's place)
      cancellingPartWayStopsTheEngineAndDeletesTheOutput
      aFinishedConversionIsKeptAndItsProgressReachesTheStreamPage   (true:37 then true:100; every call on the "dolby-audio" looper)
      aFailedConversionGivesTheLocalizedMessageAndLeavesNothing
      noSpaceIsRefusedBeforeStarting
      theAudioEncoderIsAskedFor192Kbps
   com.gathin.tvhome.StreamSourceTest      progressIsSharedWhileThePreparationRunsAndGoneAfter   (25 % in 60 s: 180,000 ms left)
   com.gathin.tvhome.StreamActivityTest    aConversionShowsHowFarItHasGotOnTheCardAndTheScreensRow,
                                           theTimeLeftIsInWholeMinutesAndHours, theProgressIsInThaiToo
   com.gathin.tvhome.StreamDolbyAudioPageTest  card "Converting the Dolby audio to stereo · 37 % · about 3 min left",
                                           row "Preparing video · 37 %", in English and Thai
   ```

   **PASS.** Transformer itself does not run in the JVM (Robolectric has no codecs); its run on the phone is step 4.
3. `task check` passes; the stream page still fits 384 × 790 dp and 390 × 763 dp with the new labels, in English and
   Thai.

   ```text
   $ task check            (worktree dolby-audio, after the change)
   BUILD SUCCESSFUL in 17m 13s
   tests 1374 skipped 1 failures 0 errors 0        (lintDebug in the same run)

   StreamDolbyAudioPageTest (drawn to build/reports/stream-page/*-dolby-*.png):
   en-phone-dolby-preparing: needs 751 dp of 790
   th-phone-dolby-preparing: needs 743 dp of 790
   en-iphone12-dolby-preparing: needs 758 dp of 763
   th-iphone12-dolby-preparing: needs 750 dp of 763
   en-phone-dolby-no-decoder-list: needs 314 dp of 790
   th-phone-dolby-no-decoder-list: needs 318 dp of 790
   en-iphone12-dolby-no-decoder-list: needs 314 dp of 763
   th-iphone12-dolby-no-decoder-list: needs 318 dp of 763
   ```

   **PASS.** The baseline on `a6d3294` had 1,350 tests, 2 skipped, 0 failures. The skip that went is
   `longFixturesWhenGenerated`, which runs now that `--long` has been generated.
4. On the Pixel, the seeded `h264_ac3` fixture and a 22‑minute E‑AC‑3 fixture (`dev/mkv-fixtures.sh --long`, new layout)
   prepare. The `HB_MKV prepared` line gives the time per minute of video, the box order and both tracks' first and last
   timestamps. Pass: both prepare, and the measured rate puts a 2 h film under 5 minutes. Otherwise record the rate
   and open the stream-while-converting follow-up.

   **Pending deploy.** Will was using the Pixel: nothing was installed or started on it, on Cast1, Cast2 or on the
   kitchen Nest. Recipe, through the coordinator only:

   1. `dev/mkv-fixtures.sh --samples --long` (the long set now also writes `long_h264_eac3.mkv`: 22 minutes, E‑AC‑3
      5.1, 64 MB). Put `h264_ac3.mkv`, `h264_eac3.mkv`, `h264_dts.mkv` (30 s each) and `long_h264_eac3.mkv` in
      `artifacts/video-fixtures/assets/` with their `manifest.tsv` rows, build with `HB_FIXTURES=1 HB_ABIS=arm64-v8a`
      (`LARGE_APK` if over 64 MiB), deploy with the parent session's `task deploy DEVICE=phone-pixel-8-pro`, and launch
      `FixtureInstallActivity` through a coordinator job. Pass: its `HB_FIXTURES` line lists the files.
   2. In a coordinator-owned Pixel session, open the folder list on `Movies/Homeboard-fixtures`. Pass: both Dolby
      files say "Dolby audio will be converted to stereo · playback unverified", and `h264_dts` says "Cannot prepare:
      DTS audio".
   3. Stream `h264_ac3.mkv`, then `long_h264_eac3.mkv`, to the kitchen in a reviewed `phone-cast:start` group. Read the
      phone's log for `HB_MKV prepared convert ms=… in=… out=… boxes=… audioEncoder=… channels=2 rate=… audioBitrate=…
      video=N@first..last audio=N@first..last`. Pass: both lines appear with `channels=2`, the audio's last timestamp
      is within 100 ms of the video's, and `ms` for the 22-minute file times 120 / 22 is under 300,000. Otherwise
      record the rate and open the stream-while-converting follow-up.

5. On the Pixel with the kitchen Nest: stream `h264_eac3` and confirm sound. Then Will streams one of his own MKVs to the
   kitchen and to a Homeboard TV together: the TV starts at once, the kitchen after "Preparing video", both with sound
   and in step at the white flash and beep markers (fixture) or by ear (his film). Pass: sound on the Nest, confirmed
   by Will, and the Nest ends as it was found.

   **Pending deploy.** Recipe: after step 4's deploy, a reviewed `phone-cast:start` group with the kitchen Nest
   streams the 30 s `h264_eac3.mkv`. `task chromecast:cast:receiver-status DEVICE=<kitchen>` runs before (volume and
   mute recorded) and twice during playback (position advancing). Will confirms the sound. Then Will streams one of
   his own MKVs to the kitchen and a Homeboard TV together: the TV starts at once, the kitchen after "Preparing video
   · N %". Pass: sound on the Nest, confirmed by Will; the closing `receiver-status` shows the Nest back on its own
   display with the volume as recorded.

### Checklist

- [x] Tests: steps 1 and 2 written and passing; step 1's before-run recorded failing: `planStep1BeforeTheChange` on `a6d3294`, five rows wrong
- [x] Baseline failures: `task check` on main before the change: none (`a6d3294`: 1,350 tests, 2 skipped, lint passed, 20 min 39 s)
- [x] Generated files: the mockups and their PNGs (`dev/plan-mockup-check.cjs`, passed 2026‑12‑19 for the plan); the new
  `h264_dts` and long E‑AC‑3 fixtures: `h264_dts.mkv` committed (100,878 bytes), `long_h264_eac3.mkv` generated and not
  committed; the stream page drawn by `StreamDolbyAudioPageTest`
- [ ] Real target: steps 4 and 5 on the Pixel and the kitchen Nest: pending deploy, recipes above
- [ ] Evidence: test output, `HB_MKV prepared` lines, Nest observer reads: test output recorded above; the device lines wait for steps 4 and 5
- [ ] Shared state restored: the Nest as found; no fixture left in the Pixel's library unless seeded on purpose: no device was touched; applies at steps 4 and 5
- [x] Docs: [stream how-to](../how-to/stream-from-phone.md), the [MKV conversion plan](2026-12-14-mkv-conversion.md), the
  [MKV test record](../testing/2026-12-18-nest-mkv-conversion.md)'s engine table (Pixel decoders now known): all three updated
- [x] TODO: this item, and the audio half of **MKV converter choice**: marked `[verify T3]`; the H.265 half is left open
- [x] Commits: on main: `8b28651` (build), `6f5b42a` (merge of main), `68adc1b` (TODO), pushed
- [x] Cleanup: worktree and branch removed (`dolby-audio` and the detached baseline worktree; its generated `artifacts/mkv-fixtures` went with it, and step 4 regenerates them with `dev/mkv-fixtures.sh --samples --long`)

**Built differently from the plan, and why:**

- **The card's heading.** While a Homeboard TV already plays, the card keeps "Now streaming" (and its transport
  keys) and shows the bar and the progress words under the file's name; mockup 2 shows "Preparing video" as the
  heading there. "Preparing video" stays the heading while nothing plays yet, as before.
- **Refusals in the screen list.** A refused MKV marks every Cast screen with its reason ("Can't play Dolby Digital
  Plus audio", "Cannot prepare: subtitles"), which is what mockup 3 shows. `ScreenCodecs`' table stays video-only,
  as the plan says; the refusal comes from the MKV's plan, through `MkvPlan.cannot`.
- **`media3-muxer` is named in `build.gradle`.** Transformer brings it only at runtime, and the conversion wraps its
  muxer to log each track's first and last timestamps. It is the same AAR, so it adds nothing.
- **The `HB_MKV prepared` line** now says `remux` or `convert`, and the conversion's line has the encoder, channels,
  sample rate and bitrate but not the decoder: Transformer 1.4.1 keeps the decoder's name in a field that is not
  public.
- **Mono and 3, 4 and 5 channels** get matrices too (mono at −3 dB in each speaker); 7 channels have no common
  Android layout and fail with the general message.
- **The size check before converting** is the remux's (free space at least the source's size plus 128 MB). The
  output is smaller than the source, so it errs on the safe side.

**Not verified, for this plan:**

- How long the conversion takes on the Pixel (step 4).
- Whether Will's files have only one video and one audio track. If they also carry subtitles, conversion alone will not
  unblock them; the named reason in step 1 will show it at once.
- Whether the Project Room Chromecast plays E‑AC‑3 by passthrough today. It would need an MP4, and it does not change
  the plan.
- Dolby decoders on phones other than the Pixel.
- That Transformer 1.4.1 on the Pixel copies the H.264 samples rather than re-encoding them (step 4's
  `videoEncoder=null` in the log line will show it), and the moov position of its MP4.
- The folder list's colours and words on the phone itself: the list is a dialog over a document tree, which the JVM
  tests do not open; its words come from `MkvPlan.label`, which they do test.
- The APK size on the phone: the release bundle grew by 288,787 bytes (49,952,496 → 50,241,283), the debug APK by
  299,671 bytes.
