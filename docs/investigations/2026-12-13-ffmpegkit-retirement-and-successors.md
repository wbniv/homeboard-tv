# FFmpegKit retirement and Android successors

13 December 2026 · Research for [multi-device casting](2026-12-13-casting-to-multiple-devices.md)
and the [phone streaming plan](../plans/2026-12-13-stream-from-phone.md).

**Decision:** FFmpegKit has an official successor, so Will does not want to start a
replacement project. FFmpegKitNext is a candidate for future conversion work, not a
selected dependency. Compare it with libvlc and Media3 when the casting workload is
ready to test.

## Why FFmpegKit was retired

FFmpegKit packaged FFmpeg builds and a wrapper for running FFmpeg and FFprobe from
applications. Its author retired it on 6 January 2025. In his
[first-hand account](https://tanersener.medium.com/saying-goodbye-to-ffmpegkit-33ae939767e1),
Taner Sener identifies two problems:

- **Maintenance:** adapting the wrapper to changing FFmpeg APIs, resolving
  architecture issues and testing across supported platforms exceeded the time he
  had available. The wrapper core had relatively few contributors; the final 6.0
  release required paid contractors and subsequent fixes.
- **Legal uncertainty around distributing binaries:** after an earlier assurance
  from MPEG LA, he says he could not get confirmation from Via-LA, and an IP law
  firm's review raised licensing and patent concerns. The firm advised retirement
  and removal of older binaries as the safest course for his circumstances.

These are the author's reported reasons, not a ruling that FFmpeg or applications
using it are unlawful. The original source remained available, while removal of
prebuilt binaries was announced for February and April 2025. FFmpegKit itself remains
retired; FFmpeg, the underlying multimedia project, is separate.

## What replaced it

| Option | What is available | Tradeoff for Homeboard |
|---|---|---|
| [FFmpegKitNext](https://github.com/arthenica/ffmpeg-kit-next) | Official continuation by the original author, announced July 2026; source and build scripts, no published ready-to-use packages. The project lists 9.0.2 in October 2026. | Builds generate an Android AAR and local Maven repository. Requires us to own the container build, artifact provenance and updates. |
| [ffmpegkit-maintained](https://github.com/ffmpegkit-maintained/ffmpeg) | Independent community project advertises Maven Central Android AARs and compatibility with the original API. | Convenient prebuilt packages, but its maintenance, provenance, source correspondence, security updates and device support have not been independently assessed. |
| [Media3 Transformer](https://developer.android.com/media/media3/transformer/supported-formats) | Android library uses MediaCodec for encoding and supports fragmented MP4 through a configured muxer. | Already related to the Media3 libraries in Homeboard, but supported inputs and outputs differ from FFmpeg. Streaming behavior and the required API version need verification. |
| libvlc | Homeboard already includes libvlc for video playback. | A possible conversion and serving path, but the capabilities of our phone build and its performance for this workload are unverified. |

The [FFmpegKitNext Android guide](https://github.com/arthenica/ffmpeg-kit-next/blob/main/android/README.md)
lists API 24+, several ABIs, and a Kotlin API compatible with Java callers. It builds
shared libraries and an AAR; its source-only distribution requires consumers to
produce the binaries. Our Android work must use the project's build container,
regardless of the guide's host setup examples. The project lists MediaCodec as an
Android system library; that does not establish that a particular codec, hardware
encoder, command or live stream works on the Pixel.

## Licensing and distribution

Per the successor's [license documentation](https://github.com/arthenica/ffmpeg-kit-next/wiki/License),
its wrapper and default generated bundles are LGPL-3.0-or-later; enabling GPL
components makes the resulting bundles GPL-3.0-or-later. Enabled external libraries
must also be checked. A distributed build needs the applicable notices, source and
other license obligations addressed for its actual configuration. Codec patent
questions are separate from open-source license compliance and depend on the
distribution and use. Building our own wrapper would not by itself remove either
set of questions.

## Application to casting

Some Cast targets accept fewer container and codec combinations than Homeboard's
libvlc player. A compatible video and audio stream may only need re-wrapping;
unsupported codecs or dimensions can require transcoding. Neither the need for a
given conversion nor real-time performance can be assumed from a filename.

When that work is taken up:

1. Pin the sources and exact build configuration; record enabled codecs, ABI,
   license notices, source availability and Android page-size compatibility.
2. Compare libvlc, Media3 and a container-built FFmpegKitNext candidate with the
   same fixtures: direct playback, re-wrap, and a conversion that actually requires
   encoding. Check whether the required Media3 APIs exist in Homeboard's version.
3. On the Pixel and an admitted Cast receiver, measure startup, sustained speed,
   real hardware encoder use, network throughput, temperature, battery and APK
   size. Verify picture and audio, pause, cancel, receiver reconnect and seek or
   restart behavior. Follow the coordinator's device workflow.
4. Record the outcome and choose a dependency only when evidence justifies one.
   None of these options has been validated for this casting workflow yet.

## Sources

- [Sener's retirement explanation and July 2026 update](https://tanersener.medium.com/saying-goodbye-to-ffmpegkit-33ae939767e1).
- [Original FFmpegKit repository](https://github.com/arthenica/ffmpeg-kit) and [official FFmpegKitNext repository](https://github.com/arthenica/ffmpeg-kit-next).
- [FFmpegKitNext Android build guide](https://github.com/arthenica/ffmpeg-kit-next/blob/main/android/README.md) and [license documentation](https://github.com/arthenica/ffmpeg-kit-next/wiki/License).
- [Community Android fork](https://github.com/ffmpegkit-maintained/ffmpeg); claims attributed to its maintainers.
- [Android Media3 Transformer formats](https://developer.android.com/media/media3/transformer/supported-formats) and [fragmented MP4 muxer API](https://developer.android.com/reference/androidx/media3/transformer/InAppFragmentedMp4Muxer.Factory).
