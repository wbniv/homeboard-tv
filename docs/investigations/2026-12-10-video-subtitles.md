# Video: why libvlc draws no subtitles in Homeboard TV

11 December 2026 · Homeboard TV · investigation, **parked** · tracked in [TODO.md](../../TODO.md) (Parked) · builds 0.1.249 to 0.1.259

Will, 2026‑12‑10: "i want the ability to play video files like vlc does." Subtitles are part of that. On Cast1 (`chromecast-test-01`)
the [video player](../plans/2026-12-10-video-player.md) plays the picture and the sound, lists the subtitle tracks and selects one
correctly, and then **draws nothing**. This page records what is known, what was tried, and what to do when the work is unparked.
The player ships today saying "Subtitles are not available on this device yet." (`hb_video_subtitles_unavailable`), so nothing is
misleading.

## Summary

| Question | Answer |
|---|---|
| Does the player show subtitles? | **No**, on Cast1 or on the Pixel. The panel says so. |
| Is the track found and selected? | Yes. libvlc lists it and the decoder opens it. |
| Is it a Cast1 or armeabi‑v7a fault? | **No.** The Pixel 8 Pro (arm64‑v8a, Android 17) draws nothing either. |
| Is it the subtitle track? | **No.** libvlc's own marquee text overlay is not drawn either. |
| Is it the overlay surface, the video output, the font or the view type? | **No.** Eight variants, all blank. |
| Cause? | **Unknown.** Either how this app sets libvlc up, or libvlc 3.7.2 itself on Android. |

## What is known

### 1. Hardware decoding and the overlay surface break the picture

`VLCVideoLayout.attachViews(layout, null, enableSubtitles, useTextureView)` makes libvlc add a second, transparent surface for
subtitles. On Cast1 that second surface, together with hardware decoding, turned the picture flat gray (94.0 % of the middle of the
screen one colour). Removing either one fixed it, so the overlay surface is **off by default** (`VideoEngine.subtitleSurface`). With it
off libvlc has nowhere to draw subtitles, which is the first reason none show. libvlc logs "can't get Subtitles Surface" when it is on.
See the [testing record](../testing/2026-12-10-video-player.md).

### 2. The rest of the chain loads cleanly, and still nothing is drawn

libvlc's verbose log (`--verbose=2`, builds 0.1.253 to 0.1.258) shows, in every variant:

- the demuxer finds the track ("Track Type=subtitle");
- `subsdec` opens as the subtitle decoder and reads the text as UTF‑8 (the ffmpeg decoder's "refusing to decode non validated subtitle
  codec" is only its fallback skipping);
- the `freetype` text renderer loads and reads `/system/etc/fonts.xml` with no error;
- the `marq` marquee filter joins the subpicture chain;
- the video plays (214 to 231 frames in 9 s);
- one warning each time: "subpicture: original picture size is undefined". The other warnings are harmless (window requests 0, 1 and
  3 "not implemented", a late picture, a late audio buffer).

```mermaid
flowchart LR
    T["subtitle track<br/>(SRT in an MKV)"] --> D["subsdec<br/>decoder: loads"]
    D --> F["freetype<br/>text renderer: loads"]
    M["marq filter<br/>(our test overlay): loads"] --> S
    F --> S["subpicture chain<br/>warns: original picture<br/>size is undefined"]
    S --> V["video output<br/>gles2 or android_display"]
    V --> W["screen: <b>nothing drawn</b>"]
    classDef ok fill:#dff5e1,stroke:#2e7d32;
    classDef bad fill:#fde0e0,stroke:#c62828;
    class T,D,F,M ok;
    class W bad;
```

Everything up to the subpicture chain reports success. The log does not say where the text is lost, and libvlc logs nothing when it
draws a subtitle, so the loss is between "chain built" and "pixels on screen".

### 3. The marquee test separates the track from the drawing path

libvlc's marquee (`--sub-source=marq --marq-marquee="MARQUEE TEST"`, yellow, size 72, centred) goes through the same text renderer and
subpicture path but needs no subtitle track. If it showed, the track would be the problem. **It never shows**, so the drawing path is.
Each frame was measured for yellow pixels: 0 in every variant.

### 4. Eight variants on Cast1, one on the Pixel, all blank

The probe is `SubtitleLogProbeActivity` (debug only) with the recipes `dev/device/subtitle-log-probe.json` (Cast1, timed captures) and
`dev/device/subtitle-log-probe-phone.json` (a phone profile cannot take timed captures, so only the last frame is kept). It plays
`sub_static_srt.mkv`, a flat `#203040` picture with a subtitle shown for the whole clip, so any text stands out. Software decoding is
used in the probe so that the gray‑picture fault cannot hide the result.

| Device | View | Overlay surface | Video output | Other | Marquee | Subtitle |
|---|---|---|---|---|---|---|
| Cast1 | SurfaceView | off | `gles2` | | no | no |
| Cast1 | SurfaceView | off | `android_display` | | no | no |
| Cast1 | SurfaceView | on | `android_display` | | no | no |
| Cast1 | SurfaceView | off | `gles2` | explicit `Roboto-Regular.ttf` | no | no |
| Cast1 | TextureView | off | `gles2` | | no | no |
| Cast1 | TextureView | on | `gles2` | | no | no |
| Cast1 | TextureView | on | `android_display` | | no | no |
| Cast1 | SurfaceView | off | `gles2` | hardware decoding, track chosen in the panel | n/a | no |
| Pixel 8 Pro | SurfaceView | off | `gles2` | | **no** | **no** |

[![Cast1: gles2 and android_display, overlay surface, font](2026-12-10-video-subtitles/subtitle-variants.png)](2026-12-10-video-subtitles/subtitle-variants.png)
[![Cast1: SurfaceView against TextureView](2026-12-10-video-subtitles/subtitle-variants-texture.png)](2026-12-10-video-subtitles/subtitle-variants-texture.png)
[![Pixel 8 Pro baseline](2026-12-10-video-subtitles/subtitle-pixel-baseline.png)](2026-12-10-video-subtitles/subtitle-pixel-baseline.png)

The image captions say what each frame shows: a flat blue picture with no yellow text and no subtitle. The first sheet is the first four
rows, the second is the TextureView rows, and the third is the Pixel.

## What the web says

A search for the same symptom found related reports and no fix:

- [VLC‑Android #2984](https://code.videolan.org/videolan/vlc-android/-/issues/2984): with `attachViews(layout, null, true, useTexture)`
  on libvlc‑android 3.6.0‑eap9, subtitles do not show with a SurfaceView and do with a TextureView, at lower quality. **We tried the
  TextureView and it did not help**, so our case differs.
- [VLC‑Android #2790](https://code.videolan.org/videolan/vlc-android/-/issues/2790): `--sub-source=marq{...}` shows nothing on
  Android. Open with no answer on the page, and the same symptom as ours.
- [VideoLAN forum 432729](https://forum.videolan.org/viewtopic.php?p=432729): forcing hardware decoding removed embedded subtitles
  (libVLC 1.6.4, 2015), with a reply that the second surface was missing.
- [VLC‑Android #2347](https://code.videolan.org/videolan/vlc-android/-/issues/2347) and
  [VideoLAN forum 532916](https://forum.videolan.org/viewtopic.php?p=532916): subtitles lost on HDR and 4K files on Android TV.

None mentions libvlc 3.7 or a flat gray picture caused by the subtitle surface.

## What is not known

1. Whether **official VLC for Android** draws `sub_static_srt.mkv` on Cast1. This is the key reference: it uses the same libvlc.
2. Whether the unmodified upstream libvlcjni sample app draws a marquee on the Pixel, which would separate our setup from libvlc.
3. What "subpicture: original picture size is undefined" implies. libvlc normally falls back to the video size, but it is the only
   warning that appears with the marquee.
4. Whether libvlc 3.7.8 behaves differently. We use 3.7.2 because 3.7.8 needs `compileSdk 36`.
5. Whether the marquee draws with hardware decoding. Only software decoding was probed, because hardware decoding plus the overlay turns
   the picture gray.

## What was done

| Build | Step | Result |
|---|---|---|
| 0.1.243 | First full format matrix | Subtitle overlay and hardware decoding found to give a gray picture |
| 0.1.246 | Subtitle surface off by default | Picture correct; subtitles not drawn |
| 0.1.249 to 0.1.251 | Four decoding and overlay variants through the real player, with host‑side frame metrics (`dev/player-probe.py subtitles`) | None draws text |
| 0.1.251 | libvlc attached only once the layout is in a window | No change |
| 0.1.252 | Player panel says subtitles are unavailable | Shipped |
| 0.1.253 | Verbose‑log probe | First run failed: libvlc modifies the options list and the probe passed an immutable `List.of`; fixed in 43fec7e |
| 0.1.254 | Verbose‑log probe, overlay on | Decoder and renderer load; nothing drawn |
| 0.1.255 to 0.1.256 | libvlc marquee added; overlay on, then off | Marquee not drawn either |
| 0.1.257 | Four variants: video output, overlay, font | All blank |
| 0.1.258 | `VideoEngine.textureView` and four view‑type variants, after the web search | All blank |
| 0.1.259 | Same probe on the Pixel 8 Pro | Blank, same as Cast1 |

Related fixes made on the way: the matrix probe now resumes after a remote session expires and accepts a dark video as a picture.

## Recommended next steps when this is unparked

```mermaid
flowchart TD
    A["1. Official VLC for Android<br/>plays sub_static_srt.mkv on Cast1"] -->|draws subtitles| B["our setup is wrong:<br/>diff options, view order, library init"]
    A -->|draws nothing| C["libvlc on this hardware:<br/>go to step 3 or 4"]
    B --> B2["2. Upstream libvlcjni sample app<br/>with --sub-source=marq, then add our<br/>changes one at a time until it stops"]
    C --> D["3. Try libvlc 3.7.8 or a nightly<br/>(needs compileSdk 36)"]
    D -->|still blank| E["4. Draw it ourselves"]
    E --> E1["4a. External or text subtitles:<br/>parse SRT and ASS, draw in an Android view<br/>over the video, follow libvlc's clock"]
    E --> E2["4b. libvlc video callbacks (vmem):<br/>libvlc blends subtitles into the frame<br/>and we show it. Shares the JNI binding with<br/>the Video widget's audio tap"]
```

1. **Reference test.** Install official VLC for Android on Cast1 and play `sub_static_srt.mkv`. Needs Will's OK to install a third‑party
   app on a fleet device. Half an hour, and it decides which branch follows.
2. **If VLC draws it, bisect our setup.** Build the unmodified upstream libvlcjni sample, add `--sub-source=marq`, confirm the marquee on
   the Pixel, then move our options, layout and attach order across one at a time until it stops drawing. First suspects: attaching
   views after the layout is in a window, `Media.setHWDecoderEnabled`, and the options in `VideoEngine.options()`.
3. **If VLC does not, try a newer libvlc.** 3.7.8 needs `compileSdk 36` (see the Gradle notes in the video player plan), so budget for a
   toolchain bump. Re‑run the probe unchanged.
4. **Draw them ourselves.**
   - **4a, text subtitles.** Parse SRT and ASS (external files and extracted embedded text) and draw in an Android view over the video,
     following libvlc's playback time. No dependence on libvlc's drawing. Bitmap subtitles (PGS, VobSub) are not covered.
   - **4b, libvlc video callbacks (vmem).** libvlc blends subtitles into the frame itself and hands us the picture. It would cover
     bitmap subtitles too, but it gives up the hardware path and needs a JNI binding. The Video widget's audio tap
     ([plan](../plans/2026-12-10-video-widget-with-visualizers.md), route B) needs the same kind of binding, so build them together.
5. **Keep the probe.** `SubtitleLogProbeActivity` and its recipes are debug‑only, and the `VARIANTS` list takes a new idea in one line.

**Recommendation:** do step 1 first. It costs the least and picks the branch. If a native binding is written for the audio tap, revisit
4b at the same time.

## Unpark when

- Will wants subtitles for a real use, or
- the native libvlc binding for the Video widget's audio tap lands (makes 4b cheap), or
- libvlc is upgraded for another reason (re‑run the probe first), or
- official VLC for Android has been run on Cast1 and the answer is known.

## Evidence

- Testing record: [docs/testing/2026‑12‑10‑video‑player.md](../testing/2026-12-10-video-player.md), sections "Subtitles on Cast1" and the
  libvlc log and marquee probe.
- Frames: the three images above. More under `docs/diagnostics/` (git‑ignored): `player-probe-subtitles/`, `subtitle-variants*.png`.
- Code: `VideoEngine` (`subtitleSurface`, `textureView`, `recreateLibVlc`), `VideoPlayerActivity` (the "not available" notice),
  `SubtitleLogProbeActivity`, `dev/player-probe.py`, `dev/device/subtitle-log-probe*.json`.
