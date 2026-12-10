# Video: turning YouTube and other page links into streams

10 December 2026 · Homeboard TV · options and decisions, tracked in TODO.md

Will, 2026‑12‑10: "support youtube urls (there's a program which downloads them,
yt-something)". The [video player plan](../plans/2026-12-10-video-player.md) plays
anything libvlc can open from a URL. A YouTube page link is not media: it has to be
resolved to direct stream URLs first. This record keeps the options and the two
decisions out of the player plan, which stays about the player. The TODO item
**Video: YouTube and other sites (resolver)** carries the same decisions.

## The need

libvlc cannot resolve YouTube itself. Desktop VLC's YouTube script breaks whenever
YouTube changes and is not in the Android build. A resolver turns
`https://www.youtube.com/watch?v=…` into `{title, duration, video URL, optional
separate audio URL, subtitles, expiry}`. YouTube serves 1080p and above as separate
video and audio streams, so the player attaches the audio with libvlc's `:input-slave`
option. Resolved links expire after hours, so resume and Retry resolve again.

## Options

| Option | Where it runs | Sites | Size in the APK | Licence | Updates |
|---|---|---|---|---|---|
| **yt-dlp in a LAN service** | A container on an always-on machine at home, behind `GET /resolve?url=` | About 1,800 | None | Unlicense (separate process) | Rebuild the image, one place |
| **NewPipeExtractor on the device** | Java library inside the APK | YouTube and a handful (SoundCloud, PeerTube, Bandcamp, media.ccc.de) | A few MB, no Python or ffmpeg | **GPL‑3.0**, Homeboard is MIT | New library release, then an app update |
| **yt-dlp on the device** | A library such as youtubedl-android: Python runtime, ffmpeg, yt-dlp | About 1,800 | Tens of MB per ABI | Unlicense, bundled runtimes vary | Self-updating |
| **Rewrite yt-dlp** | Our own code | Whatever we write | Small | Ours | Ours, forever |

Facts checked on 10 December 2026 (GitHub): yt-dlp is Python, about 214,000 stars,
last pushed 10 December; NewPipeExtractor is Java, GPL‑3.0, last pushed 9 December,
latest release v0.27.1 on 10 November, not archived.

## Implementation decisions

1. **Rewriting yt-dlp is rejected.** The cost is not the language but the treadmill:
   YouTube changes its protection every few weeks, and yt-dlp's team ships fixes daily
   across about 1,800 sites. A rewrite would own that chase alone.
2. **One interface, two resolvers.** A `UrlResolver` turns a page URL into the result
   above; `VideoEngine` plays it. A link is tried directly first, and only a page URL
   libvlc cannot open goes to a resolver.
3. **Build the LAN service first.** A container (`dev/resolver/`, listed in the
   container registry) running yt-dlp behind `GET /resolve?url=`. Its address is set
   once from the paired phone and shown in Videos options, with its yt-dlp version and
   an "out of date" state. It costs nothing in the APK and needs no licence decision.
4. **On-device resolution comes second**, for YouTube away from home, as NewPipeExtractor
   if Will accepts its licence (below).
5. **On-device yt-dlp is ruled out for now.** One APK serves every device, and Python
   plus ffmpeg per ABI cannot fit beside libvlc (54 MiB without fixtures) under the
   coordinator's 64 MiB cap. It needs the
   [size override](2026-12-10-coordinator-apk-size-override-request.md).

## Licensing decision (Will's)

NewPipeExtractor is **GPL‑3.0**; Homeboard is MIT. Linking it into the APK makes the
distributed APK GPL‑3.0, which the repository would have to state. libvlc's LGPL‑2.1 is
fine, and yt-dlp running as a separate service raises no licence question. Choose one:

- **Accept GPL‑3.0 for the APK.** Simplest and smallest; Homeboard's distributed
  binary becomes GPL‑3.0.
- **Isolate it in a separate helper app**, so only that app is GPL‑3.0 and the main
  APK stays MIT. More moving parts (two APKs, an intent between them) and each APK
  still counts against the 64 MiB cap.
- **Stay LAN-only.** No licence change; YouTube does not work away from home.

Nothing else waits on this: the `UrlResolver` interface and the LAN service are not blocked and
can be built now; only the on-device NewPipeExtractor resolver depends on the choice.

## Honest limits

Extraction breaks when a site changes, so the service shows its yt-dlp version and
"Resolver out of date". Age‑restricted, private, members‑only and region‑blocked videos
fail with their own reasons. Live streams play as HLS. No account login or cookies are
stored. This is a personal‑use feature: YouTube's terms restrict extraction, and
this adds no downloading, playlists or channels.

## Verification (when built)

Build the resolver container and point Cast1 at it from the paired phone. Open a
public, stable test video link: it resolves, plays with picture and sound (video and
audio from separate URLs), seeks, and resumes after the resolved link expires. Stop
the resolver: Videos shows "Resolver unreachable" with Retry. Give it a private or
region-blocked link: the message names the reason. Record the resolver's yt-dlp
version and, if chosen, repeat on the device with NewPipeExtractor.
