# Play MKV videos on Cast screens

14 December 2026 · Proposed plan for review · [Workflow and phone mockups](2026-12-14-mkv-conversion/index.html)

## Direction update: lossless preparation

**Later direction, 14 December:** Will revoked the no-retranscoding restriction. Transcoding is permitted when needed; the current implementation below remains a limited remuxer, and codec choices, track preservation, performance and licensing still need design and verification.

The earlier 14 December direction limited preparation to lossless remuxing and compatible packaging; that restriction is now revoked. Inspect representative failing MKV and MP4 files, including their codecs, track layout and container metadata, before expanding support or attributing buffering to a particular cause. Preserve subtitles, audio tracks and HDR or explain that the file cannot yet be prepared; never silently discard them.

## Engine decision for Dolby audio, 19 December

**AC‑3 and E‑AC‑3 → AAC is decided and built:** Media3 Transformer 1.4.1 with the phone's own Dolby decoder,
video copied, stereo AAC at 192&nbsp;kb/s. Will said yes on 2026‑12‑19. DTS, subtitles, two audio tracks, H.265 and
HDR are refused, each by name. The [Dolby audio plan](2026-12-19-mkv-dolby-audio.md) has the comparison, the build and
its verification. H.265 → H.264 is still open.

## Host evidence, 18 December

The phone-free part of the representative MKV test is recorded in
[the MKV conversion test record](../testing/2026-12-18-nest-mkv-conversion.md): synthetic fixtures for
the common MKV layouts (`dev/mkv-fixtures.sh`), JVM tests that run MkvPreparation on them, a fix for raw
parser messages reaching the user, ffmpeg stand-in conversions played in desktop Chrome with the moov at
either end (`dev/mkv-host-check.py`), and an engine comparison. Android's Matroska extractor drops AC‑3,
E‑AC‑3, DTS and subtitle tracks, so the independent track check is what prevents silent loss. Pixel and
Nest acceptance is held until the streaming rewrite is on `main`; the record holds the ready-to-run steps.

## Implementation in progress

Will asked for implementation, then reported being on a different network and
requested testing wait until returning home. A preliminary Android platform
extractor/muxer path has been added for exactly one H.264 video and one AAC audio
track, with an independent Matroska track declaration check, temporary MP4,
cancellation and cleanup. It rejects additional tracks and unsupported codecs;
it does not implement the encoding path. The broader engine comparison, licensing
and performance decision remain open. No claim of actual MKV compatibility or
device acceptance is made until the complete current changes are built and tested.
One container compile and focused test run passed before the final track parser
and user request to defer testing; those later changes have not been compiled or
tested. Resume container checks, representative source/fixture validation and
coordinator-owned Pixel/Nest acceptance at home before deploying this feature.

The folder-list implementation uses an Android document-tree grant for the
current session, lists subfolders and videos, and checks MKV track metadata in a
background worker. It retains the single-file picker. These changes are also
uncompiled and untested. At home, verify denied or revoked grants, temporary
access during streaming, nested navigation and Back, empty and inaccessible
folders, cloud providers, large lists, cancellation during a check, rotation,
screen readers, Thai, and the distinction between Cast and paired Homeboard
destinations. Verify that unknown and unsupported items remain selectable and
that all status labels are appropriately qualified.

The single-file picker and Share entry now perform the same advisory MKV check
before streaming. Preparation has a Stop-only notification and a Cancel action;
the service guards preparation and server ownership against a later replacement
or cancellation. These lifecycle paths remain unverified until testing resumes.

## Goal and current state

Will wants to play a real MKV selected on the Pixel on the kitchen Nest, using Homeboard's existing phone streaming controls. The phone should prepare a compatible version when necessary, preserve the original, then stream with working sound, pause, seek and stop. This plan covers one destination; simultaneous broadcasting remains [phase 2](2026-12-14-phone-to-nest.md).

Today the Cast path rejects filenames other than MP4 and WebM. An MKV is a container, not a particular video or audio codec. The earlier Nest experiment proved picture and sound for a generated MP4 and a later seek, but not MKV conversion or end-to-end playback from the production phone UI. The [Cast implementation plan](2026-12-14-phone-to-nest.md) records those open acceptance checks. Do not use the earlier experiment as proof that this feature works.

## Design review: Alan Cooper filter

Apply the [shared design filter](/home/will/docs/howtos/alan-cooper-design-filter.md). Primary user: Will, selecting a familiar file and screen, wants to watch rather than choose codecs. Entry: Share a video to Homeboard or open the paired phone streamer; select one Cast screen. The default action remains **Stream to Kitchen**. After selection, inspect the file; after the user presses Stream, prepare only if required, with understandable progress, a working Cancel and a clear outcome. Do not expose codec choices in the main flow. Reuse the existing filename, destination and player controls; do not add a separate conversion app or require an account or server.

The important exceptions are insufficient storage, a file or track the phone cannot read or convert, inability to keep preparation running, and an unavailable screen. Explain what the user can do next and retain the original selection. Preparing can consume time, battery and temporary space: show a plain-language notice and measured or conservative space requirement before starting work where it matters. Keep time estimates optional and evidence-based; never invent a percentage when progress is unknown. The [mockups](2026-12-14-mkv-conversion/index.html) show selected, preparation, playback and recovery, and the diagram shows both fast and slower paths. English and Thai, screen readers, large text, orientation and cancellation are acceptance criteria.

## Proposed interaction

**Folder browser addition:** Will chose a folder-based list with per-file
compatibility indications. Android's system folder picker grants access to one
chosen tree; Homeboard lists that folder and subfolders, checks video metadata in
the background and labels results as checking, eligible for preparation,
unsupported, or uncertain. Never say a file will play solely from a filename or
metadata. Selecting an eligible or uncertain file keeps the existing video and
destination flow; selection of another folder is explicit. The current file
picker remains available for providers that do not support folder access. A
paired Homeboard destination has different capabilities and must not receive
Cast-specific compatibility claims. Apply the same [Alan Cooper filter](/home/will/docs/howtos/alan-cooper-design-filter.md): prioritize the goal of finding the video, allow navigation immediately while checks run, preserve accessibility and clear reasons, and never imply a guarantee before receiver playback. The [updated mockup](2026-12-14-mkv-conversion/index.html#folder) illustrates the list and states.

1. Select a screen and MKV in either order. Display its name and size. Inspect metadata on a background worker; the Stream action becomes available when the destination and usable source are ready. A compatible Homeboard TV continues receiving its original file through the existing path; this plan adds preparation for Cast destinations, not a blanket conversion of every MKV.
2. On **Stream to Kitchen**, choose the least costly verified path: direct Cast only when the actual receiver/container combination is demonstrated; otherwise remux supported streams into a compatible MP4; encode only tracks that need conversion and only where the chosen engine supports it. Unknown or unsupported combinations fail clearly rather than claiming compatibility from an extension. Do not silently drop audio, selected subtitles, HDR or multiple tracks: see track policy below.
3. For preparation, show **Preparing video for Kitchen**, filename, truthful progress when available, and **Cancel**. Explain that the phone needs temporary space and must remain available; its screen may be off only after verified on the device. Show the space requirement before work when calculable, otherwise check a conservative budget and explain uncertainty. For substantial encoding, show a plain-language time/battery notice; preparation is initiated by the Stream action, not a separate settings flow.
4. The first implementation finishes a private temporary MP4 before loading it on the receiver. Verify the file is finalized and seekable; expose it using the existing random-token, receiver-IP-restricted Range server. Load the real filename as metadata. Then show the existing playback controls and receiver-confirmed status. An explicit Stop or Cancel stops only the owned work and cleans temporary data; a lost receiver must not affect an unrelated Cast session.
5. On failure, explain the next action: free space and retry; choose a different video or screen; or stop and retry after a connection or source-access failure. Keep the selected source available while its access grant remains valid. A stopped or failed job never changes or deletes the original.

## Workflow

```mermaid
flowchart TD
  A[Choose video and screen] --> B[Inspect container and tracks]
  B --> C{Destination and tracks verified compatible?}
  C -->|Directly playable| D[Serve original with restricted Range access]
  C -->|Compatible tracks| E[Prepare MP4: remux]
  C -->|Needs supported conversion| F[Prepare MP4: encode needed tracks]
  C -->|Cannot prepare safely| X[Explain and offer another video or screen]
  E --> G[Finalize and verify seekable temporary file]
  F --> G
  G --> D
  D --> H[Receiver confirms playback]
  H --> I[Existing play, pause, seek and stop controls]
  E -->|Cancel or failure| J[Stop work and delete partial output]
  F -->|Cancel or failure| J
  I -->|Stop or finish| K[Close server and remove temporary output]
```

## Conversion and lifecycle design

- **Track and capability inspection:** read real container, video/audio codec, profile, level, dimensions, frame rate, color/HDR, duration, audio language/channels and subtitle tracks. Record unknowns. Match against a conservative, tested capability profile for the selected receiver; Google documents that support varies by receiver and codec. The default receiver does not provide an assumed general-purpose sender-side capability API. Test the actual Nest, and treat other Cast models separately. Direct compatibility of a file must be established, not inferred from `.mkv`, `.mp4` or a MIME string.
- **Track policy:** preserve a selected/default audio track with correct language and channels where supported; otherwise convert it to a tested AAC profile or fail with a useful explanation. Keep video untouched for an eligible remux; if encoding is required, choose a measured H.264/AAC MP4 profile for the actual receiver and source, and make quality changes explicit where material. Define behavior for multiple audio tracks and subtitle formats before shipping: never silently discard a default/forced subtitle or claim it is present. If retaining or rendering a required subtitle is unsupported, block with an explanation and a choice of another file/screen. Do not silently turn HDR into SDR; preserve supported HDR or clearly disclose any tested tone mapping, otherwise report unsupported. Test aspect ratio, rotation, timestamps and audio sync.
- **Storage and seek:** start with a complete finalized MP4 in app-private cache, not a growing file: the existing HTTP server requires known length, repeatable random reads and correct Range responses. Compute available-space checks from output estimates plus muxing overhead and safety margin; guard against changing free space and unknown content length throughout. On low storage, write failure or revoked source access, terminate cleanly. Verify MP4 seek tables, moov placement, timestamps, beginning/middle/end ranges, concurrent reads and byte-for-byte stable output while serving. Seek works only after receiver readiness, following the existing `SeekTarget` contract. A future live or fragmented pipeline needs its own receiver, seeking, buffering and resource proof; it is not assumed here.
- **Ownership and cleanup:** one preparation/stream job owns its source URI grant, worker, temporary output, foreground notification and receiver session. Support provider-backed `content://` URIs without assuming a local path or persisted permission; handle non-seekable or unavailable providers explicitly. The in-use output is not evicted; remove partial files on cancellation, success after playback, receiver loss, app restart and abandoned-job recovery. Define atomic publication, safe per-job paths and bounded retention. Verify process death, screen-off, notification Stop, cancellation during every stage and job replacement. Never expose a source path, bearer URL or private media in public evidence.
- **Service and platform:** preserve the paired Homeboard streaming path and existing transport UI. Use an Android foreground service and appropriate current platform rules for user-initiated long work; check target-SDK service type/time limits, permissions and notification behavior against current Android documentation before implementation. Establish how long conversions behave across backgrounding, screen lock, process death and system restrictions on the Pixel; do not promise uninterrupted work before measurement. The plan must not assume charging or require the user to unlock a device for coordinator tests.

## Engine decision and phases

1. **Baseline and representative source.** Restore product phone-to-Nest playback acceptance first, or isolate and document any coordinator limitation. Inspect Will's actual MKV locally with an approved file access method; do not commit it, its title or private metadata. Record sanitized technical track details and a reproducible generated fixture with equivalent codecs and track structure. Test original behavior, and prepare same-content remux and genuinely encoding-required fixtures. If the actual file is already direct-playable, still test both preparation paths with representative fixtures.
2. **Compare before choosing.** In the project build container, evaluate existing libvlc, Android Media3 Transformer and official FFmpegKitNext against the same tests. Media3 can transmux compatible samples and encode through device codecs; its actual input/track support, output and hardware availability need testing. FFmpegKitNext is source-only; do not build a replacement project. Pin exact candidate sources, enabled libraries, toolchain and ABI configuration; check packaging size, 16 KB page compatibility, security updates and redistribution obligations. Compare license terms, notices, source/relinking requirements, GPL-enabled components and codec patent questions for the *actual* shipped configuration. Refer to the [existing research](../investigations/2026-12-13-ffmpegkit-retirement-and-successors.md). Record a decision with evidence; no engine is selected by this plan.
3. **Implement preparation.** Add a small inspect/prepare interface with deterministic result types and tests, integrate its worker with `StreamService`, existing storage/URI handling and phone controls. Implement complete-file remux and a tested encode path; prevent unintended transcoding or format degradation. Build with the container and preserve the original Homeboard path. If a representative encoding-required source cannot be supported within practical device, licensing or format limits, ship the verified remux subset only with clear errors and leave encoding open; do not label full conversion complete.
4. **Acceptance and rollout.** Run container `task check`, `task build` and `task bundle`; verify license artifacts. Use coordinator-owned, complete sessions for Pixel and Nest, plus Cast1 and tablet regression. Coordinator support for a combined phone-driven Nest test is currently unproven; resolve that supported workflow or clearly record the missing acceptance rather than bypass ownership. Deploy each working build using `task deploy` and the normal versioned fleet policy. Document only verified formats and observations.

## Acceptance and measurements

| Scenario | Pass evidence |
|---|---|
| Actual MKV with compatible tracks | Inspect, remux without video re-encoding, play picture and sound on Nest, pause/resume, seek forward/back and stop. Record source track profile and private evidence safely. |
| Encoding-required fixture | Demonstrate a real incompatible track is converted and playable with correct audio/video sync; confirm which tracks were encoded and measure quality, output size and duration. |
| Multiple tracks, subtitles, HDR | Each supported case retains the intended track and appearance; unsupported cases are explicitly explained before playback. Include forced subtitles, unknown metadata and HDR. |
| Range and seeks | Verify finalized MP4 length and valid byte ranges; seek near start, middle and end, repeated seeks and receiver readiness; no false arrival or truncated output. |
| Lifecycle | Cancel during probe/remux/encode/play; low space, file access loss, network loss, target replacement and service/process death; original intact, no stale server, worker or orphan output. Screen-off and notification controls checked on Pixel. |
| Performance | For short and long representative clips record startup and total preparation time, speed relative to video duration, peak/free storage, phone battery and temperature, encoded quality, APK size and sustained playback stalls. Use measured results to define supported limits; do not promise real-time conversion. |
| Regressions | Original MP4/WebM Cast playback and existing paired Homeboard streaming to Cast1/tablet still work; select/switch destination and controls, English/Thai, accessibility, rotation and large text. |

## Sources and decisions still open

- [Google Cast supported media](https://developers.google.com/cast/docs/media) describes receiver-dependent containers and codecs.
- [Media3 Transformer formats](https://developer.android.com/media/media3/transformer/supported-formats) and [transformations](https://developer.android.com/media/media3/transformer/transformations) describe input/output and transmuxing behavior.
- [FFmpegKitNext Android guide](https://github.com/arthenica/ffmpeg-kit-next/blob/main/android/README.md) describes its source-only Android build; its [license guidance](https://github.com/arthenica/ffmpeg-kit-next/wiki/License) depends on build configuration.
- Pending measurements decide the converter, practical size/time limits, multi-track handling and whether a later streaming conversion path is worthwhile. None is approved merely by approving this plan.
