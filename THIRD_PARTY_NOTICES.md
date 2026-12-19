# Third party notices

## World clock map

Natural Earth 1:110m land polygons are public-domain map data. The packaged
`assets/world-clock-land.json` contains rounded polygon rings derived from
`ne_110m_land.geojson`. Source, checksum, transformation and the terms link are
retained in `assets/licenses/world-clock-natural-earth.txt`.

Made with Natural Earth: https://www.naturalearthdata.com/about/terms-of-use/

CleanYourTV by Gathin and contributors: MIT license, retained in LICENSE.
Source: https://github.com/Gathin23/cleanyourtv/tree/ddc3b2cdce299a5f30aa2da2437edc40f3cf6f2e/launcher
Imported source hashes are in docs/upstream/provenance.json.

The imported launcher includes the Outfit font and its SIL Open Font License at
launcher/FONT-LICENSE-OFL.txt. AndroidX dependencies retain their Apache 2.0 terms.
No Luncher code has been copied.

Projectivy wallpaper-provider API by Mickael Despesse (Spocky) and contributors:
Apache License 2.0, retained in launcher/projectivy-api/LICENSE and packaged as
assets/licenses/projectivy-api-apache-2.0.txt. Source revision and SHA-256 hashes
are in launcher/projectivy-api/provenance.json. Original AIDL and parcel classes
are unchanged. This is an independent compatible host, without Projectivy branding
or launcher implementation code.
Source: https://github.com/spocky/projectivy-plugin-wallpaper-provider/tree/60ec7b4306ab16dac83ea10ed9b81f5670b51ee3

Lottie Android by Airbnb and contributors: Apache License 2.0.
Source: https://github.com/airbnb/lottie-android/tree/v6.6.2

## Thai civil-calendar arithmetic

The Thai civil-calendar Java arithmetic is adapted from pythaidate by Mark Hollow,
copyright 2023, MIT license. Reference revision:
`f526c4d9d9ee2a854bf790aaf6d6ee6db90f3f25`.
Original reference files and hashes are in `vendor/pythaidate/`; the MIT notice is
also packaged as `assets/licenses/pythaidate-mit.txt`. The APK uses the Java port,
not a Python runtime. Source: https://github.com/hmmbug/pythaidate

## About source QR assets and verification

The four offline source-link QR images are generated from public URLs with Python
qrcode 8.2. The encoder is not included in the APK. Asset URLs, checksums and
settings are recorded in `dev/about-qr-provenance.json`.
ZXing Core 3.5.4 (Apache-2.0) generates temporary phone-pairing QR codes in the
APK and decodes QR assets in JVM tests: https://github.com/zxing/zxing/releases/tag/zxing-3.5.4.

## Phone widget editor

NanoHTTPD 2.3.1: BSD 3-Clause / Modified BSD. License is retained and packaged as
`assets/licenses/nanohttpd-bsd-3-clause.txt`. The embedded core serves only bundled
editor assets and an authenticated configuration API; it is not the project's
file server or a device-administration interface.
Source: https://github.com/NanoHttpd/nanohttpd/tree/nanohttpd-project-2.3.1

ZXing Core 3.5.4: Apache License 2.0. The Apache 2.0 text is packaged under
`assets/licenses/projectivy-api-apache-2.0.txt`; upstream copyright notices remain
in the dependency. Source: https://github.com/zxing/zxing/tree/zxing-3.5.4

## Cleanup companion source subset

CleanYourTV cleanup/recovery primitives, original fake-TV tests, reference profiles
and test documentation: MIT, copyright 2026 Gathin. Original license and exact
file hashes are retained in `vendor/cleanyourtv-cleanup/LICENSE` and
`vendor/cleanyourtv-cleanup/provenance.json` at source revision
`3ece7766ad5d6af79a2c4dd73e77b4b9623dfeca`. These computer-side files are not bundled
into the TV APK. The Homeboard companion uses an additional strict policy/journal
adapter and coordinator-owned inspection; upstream direct transport is not copied.

## TV cleanup's connection to its own TV

TV cleanup pairs with the TV's own Wireless debugging and runs a fixed set of reviewed commands
([plan](docs/plans/2026-12-19-tv-cleanup-on-the-tv.md)). Its ADB client is vendored as source, with each library's
commit, SHA‑256 hashes and licence files in `vendor/<library>/provenance.json`, by `dev/vendor-adb-client.py`.

- [libadb-android](https://github.com/MuntashirAkon/libadb-android/tree/c849886ebc6d48e7b46d967e78a6bb65c90c3b74) 3.1.1
  by Muntashir Al-Islam: used under its Apache License 2.0 option (it is GPL‑3.0‑or‑later OR Apache‑2.0), retained in
  [`vendor/libadb-android/LICENSES/Apache-2.0`](vendor/libadb-android/LICENSES/Apache-2.0).
- [spake2-java](https://github.com/MuntashirAkon/spake2-java/tree/39dc3b803874bebbaf0237bc9d6bba2ea0b3f31b) 2.2.1 by
  Muntashir Al-Islam, the pure-Java module, at commit 39dc3b8 (two arithmetic fixes after the tag): GNU Lesser General
  Public License 3.0, retained in [`vendor/spake2-java/LICENSE`](vendor/spake2-java/LICENSE). Its complete source is in
  this repository and the APK is rebuilt from it. A permissive SPAKE2 replaces it before the first public release, when
  libvlc loses its GPL modules; only `launcher/spake2` names it.
- [Bouncy Castle](https://www.bouncycastle.org/) `bcprov-jdk15to18` 1.81:
  [Bouncy Castle licence](https://www.bouncycastle.org/licence.html) (MIT-style).
- [Conscrypt for Android](https://github.com/google/conscrypt/tree/2.5.3) 2.5.3: Apache License 2.0.

Homeboard's only changes to the two vendored libraries drop debug `System.out` lines (one printed SPAKE2's private
scalar), point libadb's `PairingAuthCtx` at Homeboard's own `Spake2` interface, and correct how libadb's streams open and
end ([`vendor/patches/`](vendor/patches/)). Each changed file says so, and each `provenance.json` lists the changes.

## How the APK is licensed

The repository source is MIT (see [LICENSE](LICENSE)). The distributed APK is a combination:

- Homeboard's own source: MIT.
- libvlc-all 3.7.2 (VideoLAN): GPL‑2.0‑or‑later. Its Maven POM says LGPL‑2.1, but the shipped `libvlc.so`
  includes x264 and states "Licensed under the terms of the GNU General Public License, version 2 or later."
- Apache‑2.0 libraries: AndroidX, Media3, ZXing, Lottie and the Projectivy API.
- Google Play services Cast framework 21.2.0 (`play-services-cast-framework`): closed source, under Google's
  [Android Software Development Kit License](https://developer.android.com/studio/terms.html) (its Maven POM).
- nanohttpd 2.3.1: BSD‑3‑Clause. Outfit font: SIL Open Font License.
- spake2-java (for TV cleanup, through libadb-android, which is Apache‑2.0): LGPL‑3.0. Bouncy Castle: MIT-style.
  Conscrypt: Apache‑2.0.

**The conflict, and the decision (2026‑12‑19).** The GPL cannot cover the closed-source Cast framework, which is
packed into the APK and is not a system library, so an APK holding both GPL libvlc and the Cast framework cannot be
distributed under the GPL's terms. Will decided on 2026‑12‑19 to rebuild libvlc without its GPL modules: Homeboard
uses libvlc only to play video on the TV and never asks it to encode, so x264 and the other GPL modules do nothing
for it (the Nest conversions use Android's own codecs through `MediaMuxer` and Media3 Transformer). With them gone,
libvlc is LGPL‑2.1, which may sit beside closed-source libraries as long as users can replace it, and `libvlc.so` is
a separate file in the APK. Until that build ships, APKs built from this repository still hold the GPL libvlc
and should not be distributed publicly. See [TODO](TODO.md).

The complete corresponding source, including the build files, is the
[Homeboard TV repository](https://github.com/wbniv/homeboard-tv) at the tag or commit the APK was built from.
libvlc's own source is in VideoLAN's [libvlcjni](https://code.videolan.org/videolan/libvlcjni) and VLC repositories.

**The ADB client's SPAKE2.** Will accepted spake2-java's LGPL‑3.0 on 2026‑12‑19 "as long as the APK stays GPL
because of libvlc anyway". It will not stay GPL, so that choice is being revisited (LGPL‑3.0 asks that the
combined work's terms allow reverse engineering for debugging, which the Cast framework's terms may not).
