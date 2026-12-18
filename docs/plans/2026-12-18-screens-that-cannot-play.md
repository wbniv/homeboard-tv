# Say which screens cannot play a video, before trying

**Status: approved by Will, 2026‑12‑18 ("build that kitchen message"); being built.**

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

## Out of scope

Re-encoding H.265 to H.264, or Dolby Digital Plus to AAC, on the phone.

## Verification

1. Test: codec reading for the MP4 and MKV fixtures, including H.265 and AC‑3, and an unreadable file.
2. Test: a Homeboard TV's reported decoders, and an older TV without them, reach the right answer.
3. Test: the Cast table marks a Nest Hub Max as unable to play H.265 and a Chromecast with Google TV as able; an unknown
   model is offered.
4. Test: a marked row is not offered, in the list and under Add a screen, and shows its reason in English and Thai.
5. `task stream:check` and `task check` pass, and the page still fits 384 × 790 dp and 390 × 763 dp.
6. On the phone: choose an H.265 video. The kitchen row says it can't play H.265 and isn't offered; Project Room is.

### Checklist

- [ ] Tests: steps 1–4 written and passing
- [ ] Baseline failures: `task check` on main before the change, recorded
- [ ] Generated files: mockups in the bundle, `.html` with same-name `.png`
- [ ] Real target: step 6 on the Pixel
- [ ] Evidence: test output (steps 1–5)
- [ ] Shared state restored: n/a unless a device is used
- [ ] Docs: this plan, the stream how-to, and the add-a-screen plan's "Which screens can be added"
- [ ] TODO: the "Say which screens cannot play a video" item
- [ ] Commits: on main
- [ ] Cleanup: worktree and branch removed

**Not verified:** (filled in as the work lands)
