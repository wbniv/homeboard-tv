# Say which screens cannot play a video, before trying

**Status: approved by Will, 2026‑12‑18 ("build that kitchen message"); built 2026‑12‑18 for Cast screens; Homeboard TVs are always
offered (decided 2026‑12‑18, see [As built](#as-built)); step 6 waits on the phone.**

## Context

Will, 2026‑12‑18, streaming a 47‑minute H.265 MP4 to Project Room and Bedroom TV: "i tried to also stream to kitchen, but did
not work". The kitchen Nest Hub Max has no H.265 decoder, so the failure was expected, but the page offered the screen and
then said only "This screen couldn't play this video". It should say why, before anyone tries.

## Approach

```mermaid
flowchart TD
    V[Video chosen] --> R[Phone reads its codecs<br/>MP4 and MKV]
    S[Screens listed] --> C{What the screen can decode}
    C -- "Homeboard TV" --> T[The TV reports its decoders<br/>with its approval status]
    C -- "Cast screen" --> K[Table by Cast model name,<br/>from Google's supported media list]
    C -- "unknown model" --> U[Unknown: offer it, as today]
    R --> M{Can it play this video?}
    T --> M
    K --> M
    M -- yes --> O[Row offered as today]
    M -- no --> N["Row shows the reason:<br/>Can't play H.265 video"<br/>and is not offered]
    M -- unknown --> O
```

1. **The video's codecs.** When a video is chosen, read its video and audio codec: MP4 through Android's `MediaExtractor`, MKV
   through the existing Matroska track reader (`MatroskaTracks`). An unreadable file keeps today's behaviour.
2. **What a screen can decode.**
   - A **Homeboard TV** adds the codecs its decoders support (`MediaCodecList`) to the approval status it already returns
     to the phone. An older TV that doesn't send them counts as unknown.
   - A **Cast screen** is looked up by its Cast model name in a small table built from Google's
     [Cast supported media](https://developers.google.com/cast/docs/media) page, with that page cited beside the table.
     A model not in the table is unknown.
3. **The row.** A screen that certainly cannot decode the video's codec shows why ("Can't play H.265 video", and the same for
   an audio codec such as Dolby Digital Plus) in its second line, in the screen list and under Add a screen, and is not
   offered. Unknown means offered, as today: the check never blocks a screen it isn't sure about.
4. **After a failure.** When a screen still fails, its row names the reason where the receiver gives one, instead of only
   "This screen couldn't play this video".

### Mockups

The first step of the build draws them in [the bundle](2026-12-18-screens-that-cannot-play/), from the add-a-screen
mockups: the screen list with the kitchen marked for an H.265 video, Add a screen with the same, and a failure that names
its reason; English and Thai, 384 × 790 dp. Nothing in the code changes before they exist.

[![The screen list, Add a screen and a named failure, in English](2026-12-18-screens-that-cannot-play/cannot-play.png)](2026-12-18-screens-that-cannot-play/cannot-play.html)
[![The same three states in Thai](2026-12-18-screens-that-cannot-play/cannot-play-th.png)](2026-12-18-screens-that-cannot-play/cannot-play-th.html)

## As built

**Decided 2026‑12‑18: a Homeboard TV is never marked "can't play".** It plays through libvlc, which uses the hardware decoder when there is one and decodes in software otherwise (AC‑3 and E‑AC‑3 always, H.265 when the processor keeps up), so a codec missing from its `MediaCodecList` does not mean it cannot play the video. The same evening, Cast1 (Bedroom TV) played Will's 47‑minute H.265 MP4 in Homeboard (screenshot J‑bbc1ca79cf53). No decoder list is added to `/api/status`, and verification step 2 is replaced by this decision. If a TV is ever seen too slow for a file, that is a separate warning, measured first.

### The Cast table

Built only from Google's [Supported Media for Google Cast](https://developers.google.com/cast/docs/media), read 2026‑12‑18
(the page says "Last updated 2024‑09‑18 UTC"). The page lists video codecs per device; for these devices it lists no audio codecs
(its audio list is for Chromecast Audio, Google Home and Google Home Mini), so **audio is unknown for every Cast screen**. A device
the page lists without a video codec it lists for some other device cannot decode it; any other codec is unknown. The table is
`ScreenCodecs.CAST` in [ScreenCodecs.java](../../launcher/app/src/main/java/com/gathin/tvhome/ScreenCodecs.java).

| Device, as the page names it | Cast model name looked up | H.264 | H.265 | VP8 | VP9 | AV1 |
| --- | --- | --- | --- | --- | --- | --- |
| Nest Hub Max | `Google Nest Hub Max` | yes | **no** | no | yes | no |
| Google Nest Hub | `Google Nest Hub` | yes | **no** | no | yes | no |
| Chromecast with Google TV, HD | `Chromecast HD` | yes | yes | no | yes | no |
| Chromecast with Google TV, 4K | `Chromecast`: not looked up, unknown | – | – | – | – | – |
| Chromecast Ultra | `Chromecast Ultra` | yes | yes | yes | yes | no |
| Google TV Streamer | `Google TV Streamer` | yes | yes | no | yes | yes |
| Chromecast 1st, 2nd and 3rd Gen. | `Chromecast`: not looked up, unknown | – | – | – | – | – |

- The page has one list for **Chromecast with Google TV** and does not split HD from 4K; both models get it.
- **`Chromecast` is not in the table.** The 1st to 3rd gen. Chromecasts (no H.265) use that name, and Android names the 4K
  Chromecast with Google TV (H.265) `Chromecast` too, as [DisplayModeMatrix](../../launcher/tester/shared/com/gathin/tvhome/DisplayModeMatrix.java)
  records, so the name may not tell them apart. Unknown means offered, so leaving it out can only offer a screen, never hide one.
- `Chromecast HD` as the HD model's Cast name comes from its Android model name (Cast1 is one); the Cast name itself was not
  read from a device here. Were it different, that screen would be unknown and offered, as before.
- **Dolby Vision is never "no":** the page lists it only under Chromecast Ultra, yet marks Dolby Vision profile 8 "compatible
  with HEVC decoder".
- The kitchen's model name, `Google Nest Hub Max`, is what the chromecast-coordinator records for it.

### Deviations from the plan

- **MP4 codecs are read from the file's own boxes, not `MediaExtractor`.** Robolectric has no media framework, so
  `MediaExtractor` could not read the fixtures in verification step 1; the box reader (`moov/trak/mdia/minf/stbl/stsd`, the
  first sample entry's type) is a few lines and is tested on real files. MKV uses the existing Matroska reader, which now also
  returns each track's CodecID.
- **Homeboard TVs are not judged yet, so they stay unknown and offered.** The plan has a TV report its `MediaCodecList`
  decoders with its approval status. But a Homeboard TV plays through libvlc with hardware decoding *enabled, not forced*
  (`media.setHWDecoderEnabled(true, false)` in [VideoEngine.java](../../launcher/app/src/main/java/com/gathin/tvhome/VideoEngine.java)),
  so a codec missing from its hardware decoders still plays, decoded in software: AC‑3 and E‑AC‑3 always, H.265 when the
  processor keeps up. Marking such a TV "Can't play" would block a screen that plays the video. Whether to report decoders
  anyway, and what a missing one should mean (offered with a warning, or only above some resolution), needs a decision; the
  `/api/status` endpoint can carry the list either way. Until then no audio codec is ever marked, since the Cast page names none.
- **Failure reasons** come from the receiver's `detailedErrorCode`
  ([ErrorData](https://developers.google.com/cast/docs/reference/web_receiver/cast.framework.messages.ErrorData)), with the
  numbers from the Cast SDK's `MediaError.DetailedErrorCode`: decode, format not supported, network. Any other code, or none,
  keeps "This screen couldn't play this video".
- A screen chosen before the video (the list keeps it) that cannot play it keeps **Stream to …** off, and the page says
  "kitchen: Can't play H.265 video".

## Out of scope

Re-encoding H.265 to H.264, or Dolby Digital Plus to AAC, on the phone.

## Verification

1. Test: codec reading for the MP4 and MKV fixtures, including H.265 and AC‑3, and an unreadable file.

    ```
    <testsuite name="com.gathin.tvhome.VideoCodecsTest" tests="4" skipped="0" failures="0" errors="0">
    mp4: h264_aac, hevc_aac (hvc1), h264_ac3, h264_eac3 · mkv: the same four, plus h264_aac_live and h264_aac_srt
    anUnreadableFileIsUnknown: words named .mp4, .mkv and .avi, and an empty .mkv · namesPeopleKnow
    ```

    PASS. The MP4 fixtures are the tiny MKV clips copied into MP4 without re-encoding (`dev/mkv-fixtures.sh --tiny`).

2. Test: a Homeboard TV's reported decoders, and an older TV without them, reach the right answer.

    Not built: see [As built](#deviations-from-the-plan). A Homeboard TV decodes in software what its hardware lacks, so
    its `MediaCodecList` cannot say what it cannot play; every Homeboard TV is unknown and offered, as before. Escalated
    for a decision.

    NOT RUN.

3. Test: the Cast table marks a Nest Hub Max as unable to play H.265 and a Chromecast with Google TV as able; an unknown
   model is offered.

    ```
    <testsuite name="com.gathin.tvhome.ScreenCodecsTest" tests="4" skipped="0" failures="0" errors="0">
    aNestHubMaxCannotPlayH265 · aChromecastWithGoogleTvCanPlayH265 ("Chromecast HD", "Chromecast Ultra", "Google TV Streamer")
    anUnknownModelIsOffered ("Chromecast", "BRAVIA 4K", "", null) · theReceiversReasonIsNamed
    <testsuite name="com.gathin.tvhome.CastScreenContractTest" tests="26" skipped="0" failures="0" errors="0">   (aRejectedVideoNamesTheReceiversReason)
    ```

    PASS.

4. Test: a marked row is not offered, in the list and under Add a screen, and shows its reason in English and Thai.

    ```
    <testsuite name="com.gathin.tvhome.StreamCannotPlayTest" tests="4" skipped="0" failures="0" errors="0">
    theKitchenSaysWhyAndIsNotOffered · theListsFitAScreenTheSizeOfAnIPhone12 · aChosenScreenThatCannotPlayKeepsStartOff · aFailureNamesItsReason
    ```

    PASS. "Can’t play H.265 video" and "เล่นวิดีโอ H.265 ไม่ได้", unticked and disabled; Project Room (`Chromecast HD`) and
    Bedroom TV (`Chromecast`, unknown) offered. Drawn as `launcher/app/build/reports/stream-page/*-cannot-play-*.png`.

5. `task stream:check` and `task check` pass, and the page still fits 384 × 790 dp and 390 × 763 dp.

    ```
    $ task stream:check          (branch cannot-play, 2026‑12‑18T14:17Z)
    BUILD SUCCESSFUL in 1m 42s
    exit=0
    $ task check
    BUILD SUCCESSFUL in 4m 28s
    111 actionable tasks: 54 executed, 57 up-to-date
    exit=0
    179 suites 1344 tests 0 failures 0 errors 1 skipped
    cannot play, choose, phone, en: needs 370 dp of 790      cannot play, add, phone, en: needs 425 dp of 790
    cannot play, choose, phone, th: needs 374 dp of 790      cannot play, add, phone, th: needs 431 dp of 790
    cannot play, choose, iphone12, en: needs 370 dp of 763   cannot play, add, iphone12, en: needs 426 dp of 763
    cannot play, choose, iphone12, th: needs 374 dp of 763   cannot play, add, iphone12, th: needs 432 dp of 763
    ```

    PASS. StreamPageLooksTest's 384 × 790 and 390 × 763 page checks pass unchanged within `task check`.

6. On the phone: choose an H.265 video. The kitchen row says it can't play H.265 and isn't offered; Project Room is.

    NOT RUN: no devices in this run (Will was watching on Cast1 and Cast2), and the change is not deployed.

### Checklist

- [x] Tests: steps 1, 3 and 4 written and passing; step 2 not built (escalated)
- [x] Baseline failures: `task check` on main at `771f76c` before the change: `BUILD SUCCESSFUL in 4m 24s`, exit 0, no failures
- [x] Generated files: mockups in the bundle, `cannot-play.html` and `cannot-play-th.html` with same-name `.png`, checked by `dev/plan-mockup-check.cjs`
- [ ] Real target: step 6 on the Pixel, after a deploy
- [x] Evidence: test output (steps 1, 3, 4, 5) above
- [x] Shared state restored: n/a, no device was used
- [x] Docs: this plan, [the stream how-to](../how-to/stream-from-phone.md), and the add-a-screen plan's [Which screens can be added](2026-12-17-add-screen-while-streaming.md#which-screens-can-be-added)
- [x] TODO: the "Say which screens cannot play a video" item is `[verify T3]`
- [x] Commits: on main
- [x] Cleanup: worktree and branch removed

**Not verified:**

- Step 6 on the Pixel with the kitchen Nest Hub Max: needs a deploy.
- The Cast model names the phone really sees for Project Room, Bedroom TV and the kitchen; the kitchen's `Google Nest Hub Max`
  is from the chromecast-coordinator, `Chromecast HD` from Android's model name.
- What the Nest Hub Max's receiver sends when it refuses H.265, and so which failure words appear there.
- Homeboard TVs (step 2).
