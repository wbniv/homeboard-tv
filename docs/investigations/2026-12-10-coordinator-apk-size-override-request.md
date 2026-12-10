# Coordinator request: a bounded way to override the 64 MiB APK cap

10 December 2026 · Homeboard TV · request, not implemented

Will wants a way to override the coordinator's fixed APK size cap. Homeboard is
adding VLC's engine (libvlc) so it can play any video file, and the resulting
debug APK is 129 MB, double the 64 MiB cap. We are shrinking it so work is not
blocked, but each added engine or model eats the same headroom, and today the
only answer to "this APK is too big" is a refusal with no way forward. Provide an
explicit, bounded, visible override, so a person can deploy a legitimately large
APK without anyone editing coordinator code.

## Status

**Delivered and verified (10 December 2026, coordinator 0.1.389, then 0.1.390).** The opt-in is `LARGE_APK=<bytes>`,
at least the APK's size, on app-register, submit, install, check, profile, simpleperf and record. There is no
administrator ceiling (Will asked for none) and, from 0.1.390, no maximum size: an APK above 64 MiB uploads in
8 MiB chunks and is bounded only by the coordinator's free disk (the APK plus 16 MiB). `support` shows
`apk_upload.chunked_upload: true`. Each upload above 64 MiB leaves an `apk-size-override` event and every job that
uses those bytes records `apk_size_overrides` in its receipt. Homeboard forwards the parameter
(`Taskfile.chromecast.yml`) and `dev/deploy.py` names the APK's size when it exceeds 64 MiB. **Verified:** a
72,734,731-byte debug build (both ABIs, all fixtures) deployed to Cast1 with `task deploy` on 0.1.389; the receipt is
recorded in the [video player testing record](../testing/2026-12-10-video-player.md). The sections below are the
original request and its evidence, kept for the record; the ceiling it proposes was not adopted.

## Evidence

The coordinator is 0.1.387 (b0bbc992). `scripts/wf_device/apk_policy.py` defines
`MAX_APK = 64 MiB`, `MAX_BATCH = 256 MiB`, `MAX_EXPANDED = 256 MiB`, a request
frame derived from `MAX_APK` (base64 is 4/3 of the bytes, plus 1 MiB), and
`policy()` returns `override_supported: False`. `plugins/android/apk.py` also
rejects split APKs ("Split APKs are unsupported; supply complete applications"),
so the usual way to ship large native code per ABI is closed too. The coordinator
owner confirms the refusal is deliberate: the cap was raised from the old limit to
64 MiB in 0.1.386 (`d4e49002`) for Pocket Casts at 41 MB, and no override exists
or is planned.

The failure, from `task deploy DEVICE=chromecast-test-01` for Homeboard 0.1.240:

```text
chromecast: APK size 129261686 bytes exceeds the 67108864-byte upload limit; choose a smaller APK or ask the coordinator administrator about its policy
```

Where the bytes come from (`unzip -lv` on the APK): libvlc native libraries stored
uncompressed, 38.8 MB for armeabi-v7a and 52.1 MB for arm64-v8a, plus 25 MB of
debug-only test video and about 13 MB of the app itself. The APK before libvlc was
9.4 MB (0.1.239).

Our own mitigation, so this request does not read as "we did nothing": compressing
the native libraries inside the APK (about 42 MB instead of 91 MB), moving to short
low-bitrate test clips (25 MB down to 14 MB) and, if still needed, dropping fixtures
from the APK. That brought the debug build to 69,514,166 bytes, still 2,405,302
bytes over the cap, and a release build with no fixtures will sit near 55 MB with
about 12 MB of headroom. One more engine, model or extra ABI would exceed the cap
again.

## Requested behaviour

Keep 64 MiB as the safe default and add an explicit, bounded opt-in.

- **A per-submission opt-in.** For example `LARGE_APK=<bytes>` (or a flag) on
  `app-register` and `deploy`, naming the size the submitter expects. Without it,
  behaviour is unchanged.
- **An owner-set ceiling.** The coordinator administrator sets a hard maximum
  (for example 256 MiB, matching `MAX_EXPANDED`) that no opt-in can exceed. The
  default ceiling stays at 64 MiB until the owner raises it, so nothing changes
  unless someone decides it should.
- **Honest accounting.** The override must raise the request frame and staging
  budgets consistently (the 4/3 base64 request frame is the real constraint behind
  `MAX_REQUEST`), or switch to a chunked upload so the frame no longer scales with
  the APK. Check free disk before accepting; refuse with the number needed.
- **Visible policy.** `support` and the policy output show `max_apk_bytes`, the
  owner ceiling and `override_supported: true`, so a client can see the rule
  before it builds.
- **A better refusal.** When an APK is over the cap and no opt-in was given, say so
  and name the opt-in and the ceiling; when it is over the ceiling, say that.
- **A receipt.** Any job that used the override records the APK size, the cap, the
  ceiling and who or what authorised it, so large uploads are never silent.
- **Cleanup still works.** Large staged blobs are reclaimable through the
  reference-aware staged-APK cleanup that shipped in 0.1.386.

## A second large dependency already queued

Will also asked for YouTube links to play, which needs a resolver such as yt-dlp.
On the device that means a Python runtime, ffmpeg and yt-dlp, tens of MB per ABI,
in the same single APK that serves every device. Next to libvlc it cannot fit under
64 MiB, so the [options record](2026-12-10-video-youtube-resolvers.md) starts with
a resolver service on the LAN, and on-device yt-dlp (so a TV works away from home)
waits for an override.

## Alternatives considered

- **Split APKs or app bundles.** The common Android answer, and a larger change:
  `apk.py` and the install workflow would need split sets, and the cap would still
  apply to each part. The override is simpler and also covers a single big engine.
- **Per-ABI APKs.** Homeboard could build one APK per device ABI, which would shrink
  each below the cap today. It multiplies frozen artifacts and receipts, and a
  single large engine would still exceed it eventually.
- **Shrinking on our side.** Under way (above). It works for now and is not a
  policy.

## Acceptance

With no opt-in, a 129 MB APK is refused with a message that names the opt-in and the
ceiling. With the opt-in and an owner ceiling of at least 129 MB, the same APK
registers, installs on Cast1 and produces a receipt recording the override. An APK
above the ceiling is refused. `support` shows the cap, the ceiling and
`override_supported: true`. The default (no ceiling change) behaves exactly as
0.1.387 does. Tests in the coordinator cover each path, including a free-disk
refusal. Record the receipt in `docs/testing/2026-12-10-video-player.md` and
remove the size caveat from the video player plan.

## Priority

Will still wants this feature; shrinking is a stopgap, not the answer. The
shrunken builds keep video work moving, so there is no hard deadline, but it is a
real request and not a courtesy note. The coordinator owner has passed the 64 MiB
limit to Will as a possible policy change; this request is the concrete version of
that decision.

**What the override unlocks.** Once it exists, Homeboard raises the fidelity of its
video tests instead of working around the cap: one build with both ABIs and the
fixtures together, longer and higher-bitrate clips, real 2160p and 4K HDR samples
for the 4K device, and a full coverage matrix on every device in one deploy. Until
then the coverage build uses one ABI and short low-bitrate clips.
