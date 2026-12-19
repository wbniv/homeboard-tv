# TV cleanup on the TV itself: no computer, no coordinator

**Status: planned 2026‑12‑19, ready to build (T4). No question is open; the defaults chosen without asking are listed
[below](#decided-without-asking). Step 1, the interim wording, ships first and alone.**

## Context

Homeboard's TV cleanup screen (Settings → More → TV cleanup · Inspect only, `drawCleanupInstructions()` in
[MainActivity.java](../../launcher/app/src/main/java/com/gathin/tvhome/MainActivity.java), strings `hb_cleanup_intro`
and `hb_cleanup_setup` in [homeboard-extra.xml](../../launcher/app/src/main/res/values/homeboard-extra.xml)) tells an
ordinary viewer: "On your computer, open the Homeboard project and run: task cleanup:serve … A new TV must first be
enrolled through the device coordinator." Will, 2026‑12‑19:

- "this project must not have any runtime connection with chromecast-coordinator, only for testing";
- the cleanup is for a "normal user, i'd imagine";
- "can't you just deal with it instead of asking user to do something????"

The earlier plans built the safety core on a computer: the [cleanup and restore plan](2026-11-18-tv-cleanup-and-restore.md)
(reviewed profiles, reversible per-user disabling, a journal with exact original states), the
[standalone connection plan](2026-11-19-cleanup-connections.md) (Wireless debugging pairing, no port‑5555 fallback) and
the [execution plan](2026-11-19-cleanup-execution.md) (review, apply, check result, restore). Disabling another app's
package needs the `shell` user's rights, which only ADB gives, so all of it ran on a computer. This plan moves that work
into Homeboard on the TV. The policy, profile format, journal rules and tests are kept; only where they run changes.

## Approach

**Homeboard pairs with its own TV's Wireless debugging, once, and runs the reviewed commands over that local ADB
connection, the way [LADB](https://github.com/tytydraco/LADB) and [Shizuku](https://shizuku.rikka.app/guide/setup/)
do on phones.** The person types the 6‑digit pairing code with the remote on a keypad Homeboard draws over Android's
pairing screen. After that, Homeboard needs nothing more from the person: it reconnects, grants itself the
permission its other features already ask for, and turns Wireless debugging on and off itself.

```mermaid
flowchart TD
    E[Settings → More → TV cleanup] --> P{Homeboard paired<br/>with this TV?}
    P -- "no Wireless debugging<br/>(Android 10 or older)" --> X[Not supported:<br/>manual way out only]
    P -- no --> S[Set up once:<br/>Homeboard opens each Android screen]
    S --> K[Keypad over the pairing screen:<br/>6 digits with the remote]
    K --> C
    P -- yes --> C[Connect over local ADB<br/>Homeboard turns Wireless debugging on if needed]
    C --> I[Read-only inspection:<br/>model, build, packages, Home]
    I --> M{Reviewed profile for this<br/>exact model and build?}
    M -- no --> R[Report only: nothing to apply]
    M -- yes --> CH[Choose apps, nothing pre-ticked]
    CH --> J[Save restore point twice, check it]
    J --> A[Switch off one app at a time, check each]
    A --> D[Done: Wireless debugging left as found]
    D --> RS[Turn apps back on, any time:<br/>here, or Settings → Apps]
```

### Why this route, with evidence

| Question | Answer | Evidence |
|---|---|---|
| Does Wireless debugging pairing work on Google TV, Android 12–14? | Yes on both real devices. | ▭ Cast1, a [Chromecast with Google TV (HD)](https://store.google.com/product/chromecast_google_tv_hd) (`boreal`, Android 14), is enrolled over "wireless debugging, TLS" ([coordinator handoff 2026‑10‑11](../../../chromecast-coordinator/docs/handoffs/2026-10-11-google-tv-session.md)). ▭ Cast2, a [Chromecast with Google TV (4K)](https://store.google.com/product/chromecast_google_tv) (`sabrina`, Android 12), was paired over Wireless debugging by 2026‑11‑08 ([handoff](../../../chromecast-coordinator/docs/handoffs/2026-11-08-orchestration-handoff.md)); [CleanYourTV's troubleshooting](../../vendor/cleanyourtv-cleanup/docs/TROUBLESHOOTING.md) reports the same on `sabrina`. On 2026‑10‑11 Cast2 had "no Wireless debugging switch" and used legacy TCP ([operations](../../../chromecast-coordinator/docs/operations.md)); what changed in between (a firmware update?) was not recorded. AOSP's TV Settings has the screen in [android14‑release](https://android.googlesource.com/platform/packages/apps/TvSettings/+/refs/heads/android14-release/Settings/src/com/android/tv/settings/system/development/WirelessDebuggingFragment.java) but not in android12‑release, so on Android 12 it is the maker's build that adds it. |
| Can an app pair with its own TV? | Yes on phones; not yet tried on a TV. | [LADB](https://github.com/tytydraco/LADB), [Shizuku](https://shizuku.rikka.app/guide/setup/#start-via-wireless-debugging) and [App Manager](https://github.com/MuntashirAkon/AppManager) pair on the device itself. The adbd is the same one the coordinator reaches; only the client moves onto the TV. **Step 3 proves it on Cast1 before anything else is built.** |
| How is the code entered with only a remote? | On a keypad Homeboard draws over the pairing screen, through its own accessibility helper. | Android cancels the code when the pairing screen leaves the front: TV Settings calls `enablePairingByPairingCode()` in `onResume` and `disablePairing()` in `onPause` ([`PairingCodeFragment`, lines 477–494](https://android.googlesource.com/platform/packages/apps/TvSettings/+/refs/heads/android14-release/Settings/src/com/android/tv/settings/system/development/WirelessDebuggingFragment.java)); LADB says the same ("Android will invalidate the pairing information if the dialog gets dismissed"), so phones use split screen and Shizuku uses a notification reply. A TV has neither. An accessibility overlay does not pause the screen below it, and Homeboard's Home button helper already filters remote keys (`flagRequestFilterKeyEvents` in [home_key_service.xml](../../launcher/app/src/main/res/xml/home_key_service.xml)), so the keypad needs no new capability. The pairing port is found by mDNS (`_adb-tls-pairing._tcp` on the TV's own address, which the [adb docs](https://developer.android.com/tools/adb#connect-to-a-device-over-wi-fi) describe). |
| Does Wireless debugging survive a reboot or a network change? | Not reliably; Homeboard switches it back on itself. | In [AdbDebuggingManager (android14)](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/android14-release/services/core/java/com/android/server/adb/AdbDebuggingManager.java) Android writes `adb_wifi_enabled = 0` when Wi‑Fi is switched off, disconnects, or the access point's BSSID changes (a mesh roam counts), and refuses to start on a network not marked "Always allow". [AdbService](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/android14-release/services/core/java/com/android/server/adb/AdbService.java) restores it at boot from `persist.adb.tls_server.enable`, but the same network check runs then; the coordinator records that a TV "may need it turned back on" after a reboot ([tray guide](../../../chromecast-coordinator/docs/tray-user-guide.md)). The pairing itself survives all of this, so no new code is needed ("turn it back on and adb reconnects without a new code", [CleanYourTV](../../vendor/cleanyourtv-cleanup/docs/TROUBLESHOOTING.md)). The port changes each time it starts. |
| Does the pairing last? | 7 days after the last connection, by default. | `AdbKeyStore.isKeyAuthorized()` honours `adb_allowed_connection_time`, default 7 days, for paired keys too (pairing records the time, line 1442); the coordinator found the 7‑day default on all its devices and predicted the first refusals from it ([handoff](../../../chromecast-coordinator/docs/handoffs/2026-11-08-orchestration-handoff.md)). After that, or after "Forget" in Settings, Homeboard asks for one new code. |
| Can Homeboard open the screens itself? | Developer options and Accessibility, yes; the Wireless debugging page, no. | TV Settings answers `android.settings.APPLICATION_DEVELOPMENT_SETTINGS` and `ACCESSIBILITY_SETTINGS` ([manifest](https://android.googlesource.com/platform/packages/apps/TvSettings/+/refs/heads/android14-release/Settings/AndroidManifest.xml)); its Developer options page has its own "Enable developer options" switch at the top ([`DevelopmentFragment`](https://android.googlesource.com/platform/packages/apps/TvSettings/+/refs/heads/android14-release/Settings/src/com/android/tv/settings/system/development/DevelopmentFragment.java)), so the seven presses on the build number may not be needed; CleanYourTV opened it that way on a box whose build number was locked. No public action opens the Wireless debugging page. Once Homeboard holds `WRITE_SECURE_SETTINGS`, it sets `adb_wifi_enabled` itself, the same setting TV Settings' Enabled and Disabled choices write. |

**Rejected, in one line each:**

- **Port 5555 after USB debugging, with an "Allow USB debugging?" prompt.** One press instead of a code, but
  [Google says](https://developers.google.com/cast/docs/android_tv_receiver/debugging?hl=en) retail Android TV devices do
  not listen until `adb tcpip 5555` is run over USB, Cast2 lost its listener at every restart, and an open port 5555 is
  plain-text ADB on the home network. The [connection plan](2026-11-19-cleanup-connections.md) already ruled it out.
- **The phone does the pairing and the cleanup over the LAN.** The key and the restore path would live on a phone that
  may be gone; the TV could not restore itself. Ranked lower on standing obligations: a second device must be present
  for every restore.
- **The phone only types the code, which it sends to the TV.** No accessibility helper needed, but it needs a phone and
  a new LAN endpoint that accepts a pairing secret while Homeboard is in the background (its phone server stops in
  `onStop`). Kept as a later option if the keypad proves awkward.
- **Read the code off the screen** (accessibility `canRetrieveWindowContent`). No typing at all, but the helper would
  gain the right to read every app's screen. The keypad keeps it keys-only.
- **`WRITE_SECURE_SETTINGS` alone.** It needs ADB once anyway and cannot disable packages.

### The pairing, step by step

```mermaid
sequenceDiagram
    participant U as Person with the remote
    participant H as Homeboard on the TV
    participant S as Android Settings
    participant A as adbd on the same TV
    H->>S: open Developer options
    U->>S: Wireless debugging → Enabled → Allow on this network
    U->>S: Pair device with pairing code
    S->>A: start pairing (new code, new port)
    A-->>H: mDNS _adb-tls-pairing._tcp at the TV's own address
    H->>U: keypad over the pairing screen (helper overlay)
    U->>H: 6 digits
    H->>A: pair on 127.0.0.1 (TLS + SPAKE2), Homeboard's public key
    A-->>S: paired: "Homeboard" under Paired devices
    H->>A: connect to _adb-tls-connect._tcp, key authentication
    H->>A: pm grant net.biohack.homeboard WRITE_SECURE_SETTINGS
    H->>H: helper off again if it was off, Homeboard back in front
    H->>A: read-only inspection
```

Homeboard comes back to the front by itself: an app with a bound accessibility service may start an activity from
the background.

### The states

```mermaid
stateDiagram-v2
    [*] --> Unsupported: no Wireless debugging
    [*] --> NotPaired
    NotPaired --> SettingUp: Set up
    SettingUp --> Keypad: pairing service seen
    Keypad --> Keypad: wrong code, new code shown
    Keypad --> SettingUp: Back
    Keypad --> Paired: paired
    Paired --> Connected: connect
    Connected --> Paired: leave, Wireless debugging left as found
    Paired --> DebuggingOff: Wi‑Fi changed, reboot, switched off
    DebuggingOff --> Connected: Homeboard turns it on (allowed network)
    DebuggingOff --> AskPerson: new network, or Developer options off
    AskPerson --> Connected: person turns it on, no new code
    Paired --> NotPaired: forgotten in Settings, or 7 days unused
    Connected --> Applying: Switch off N apps
    Applying --> Connected: every result checked
    Applying --> Unknown: connection lost mid-change
    Unknown --> Connected: Check what happened
```

## What the person does, once

Homeboard opens each screen and shows what is already done; the person does only what Android reserves for them.
English as in TV Settings ([TvSettings](https://android.googlesource.com/platform/packages/apps/TvSettings/+/refs/heads/android14-release/Settings/res/values/strings.xml),
[SettingsLib](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/android14-release/packages/SettingsLib/res/values/strings.xml),
[SystemUI](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/android14-release/packages/SystemUI/res/values/strings.xml));
Thai from the same files' `values-th`. Google's builds may word them slightly differently.

| # | Only when | Homeboard opens | The person | In Thai |
|---|---|---|---|---|
| 1 | Developer options is off | Developer options | Turns on **Enable developer options** at the top. If the page refuses, Homeboard opens **About** instead: press OK on **Android TV OS build** seven times. | **เปิดใช้ตัวเลือกสำหรับนักพัฒนาแอป**; or **เกี่ยวกับ** → **บิลด์ของระบบปฏิบัติการ Android TV** |
| 2 | Homeboard's helper is off | Accessibility | Turns on **Home button** (Homeboard) and confirms. Homeboard turns it off again after pairing unless **Home settings → Home button** is on. | **ปุ่มหน้าหลัก** (Homeboard) |
| 3 | Always | Developer options | **Wireless debugging** → **Enabled**; on **Allow wireless debugging on this network?** ticks **Always allow on this network** → **Allow**; then **Pair device with pairing code**. | **การแก้ไขข้อบกพร่องผ่าน Wi-Fi** → **เปิดใช้**; **อนุญาตเสมอในเครือข่ายนี้** → **อนุญาต**; **จับคู่อุปกรณ์ด้วยรหัสการจับคู่** |
| 4 | Always | (its own keypad) | Types the **Wi‑Fi pairing code** with the remote: left and right choose a digit, OK types it. | **รหัสการจับคู่ Wi‑Fi** |

Nothing else, ever, unless Android drops the pairing (Settings → Paired devices → **Forget**, or 7 days without
use: step 4 again, with step 3's last item) or the TV joins a network not yet allowed (step 3's **Allow**). Homeboard
checks the state by reading `Settings.Global` (`development_settings_enabled`, `adb_wifi_enabled`) and listening for
changes, never by waiting a fixed time.

## Safety

- **Read-only first.** A connection starts with inspection only: identity (`ro.product.*`, `ro.build.fingerprint`),
  package lists with enabled state for user 0, the Home activity, and what is running. That is the existing
  `cleanup/inventory.py` command set.
- **Only reviewed profiles.** Profiles ship inside the APK, built from `cleanup/profiles/*.json` by a Gradle task, so the
  computer companion and the TV read one source. A profile matches the exact manufacturer, model, product, board and
  build fingerprint; anything else is a report with nothing to apply. Nothing is downloaded. There are no approved
  profiles today ([profiles README](../../cleanup/profiles/README.md)); the first two are reviewed in step 9.
- **Never a general shell.** One class, `CleanupCommands`, builds every command from an enum and a package name that
  must match `[A-Za-z0-9_.]+` and appear in the matched profile or the journal. No string from a screen, the phone page
  or the network reaches `shell:`. A test fails the build if any other class opens an ADB stream. The connection opens
  only from the TV cleanup screens and closes when they close.
- **A restore path Homeboard runs itself.** The journal rules of the [execution plan](2026-11-19-cleanup-execution.md),
  ported to Java and tested against the same fixtures: intent written before each change and the checked outcome after,
  two private copies (credential storage and device-protected storage) verified before the first change, exact original
  states (Android's default is kept apart from "enabled"), a lost reply becomes **Check what happened**, never a blind
  retry. **Turn apps back on** restores only what this journal changed.
- **A way back without Homeboard.** `pm disable-user` is per-user and reversible: Settings → Apps → the app → **Enable**
  turns the app back on, and Homeboard opens that page for each app when its connection cannot be made. Android shows
  **Enable** only for an app that came with the TV and is not signed with the TV maker's system key, so **Homeboard
  switches off no other app**. It reads both facts from the installed package, in the report and again right before each
  change; if it cannot read them, it leaves the app alone and says so. A factory reset clears everything too. The Apply
  confirmation says so, and says to turn the apps back on before uninstalling Homeboard.
- **The key.** An RSA key made on the TV, held in Android Keystore where the TLS stack can use it; otherwise wrapped
  with a Keystore AES key in no-backup storage. It never leaves the TV and is never backed up or logged; pairing codes
  are never logged or kept. It shows in Settings as "Homeboard" (Android lists only the first word of a key's name), where the person can forget it.
- **Wireless debugging later turned off.** Nothing breaks: the apps stay as they are and the journal keeps. Next time,
  Homeboard turns it on itself when Developer options is on and the network was allowed before; otherwise it says so and
  opens Developer options (mockup below). It never turns Developer options on, never changes the 7‑day limit
  (`adb_allowed_connection_time`) and never keeps a background connection.
- **Left as found.** If Wireless debugging was off when a session began, Homeboard turns it off when the session ends;
  if it was on (the test TVs), it stays on. Other computers' pairings are never touched.

## The build

1. **Interim wording, now (T1).** Replace the developer and coordinator text, and rename the entry:

   | String | English | Thai |
   |---|---|---|
   | `hb_cleanup_title` | TV cleanup | ปรับลดแอปทีวี |
   | `hb_cleanup_intro` | Soon Homeboard will switch off TV apps you don't use, and switch them back on whenever you like, right here with the remote. | อีกไม่นาน Homeboard จะปิดแอปทีวีที่คุณไม่ได้ใช้ และเปิดกลับได้ทุกเมื่อ ทำได้ที่นี่ด้วยรีโมต |
   | `hb_cleanup_setup` | It isn't ready yet. Nothing on this TV has been changed. | ฟีเจอร์นี้ยังไม่พร้อมใช้งาน ยังไม่มีการเปลี่ยนแปลงใด ๆ บนทีวีเครื่องนี้ |

   The user guide [tv-cleanup.md](../how-to/tv-cleanup.md) says the same; its companion and coordinator instructions move
   to `docs/testing/cleanup-companion.md` as a developer and test tool, and [README.md](../../README.md)'s two cleanup
   paragraphs point there. `task cleanup:serve`, `cleanup:standalone` and the coordinator transport stay as they are,
   outside the app.
2. **The ADB client.** [libadb-android](https://github.com/MuntashirAkon/libadb-android) 3.1.1 under its Apache‑2.0
   option, with [spake2-java](https://github.com/MuntashirAkon/spake2-java) (LGPL‑3.0), BouncyCastle and
   conscrypt-android, vendored with commit, hashes and licences as `vendor/cleanyourtv-cleanup` is, and listed in
   [THIRD_PARTY_NOTICES.md](../../THIRD_PARTY_NOTICES.md). Its README says it has never had a security audit; Homeboard
   uses only pairing, connect and the `shell:` service through `CleanupCommands`.
3. **Probe on Cast1, before anything else (gate).** A debug-only screen pairs with Cast1's own adbd through the keypad,
   connects, runs `id` and forgets the pairing. If it cannot, stop and report; nothing below is built.
4. **Pairing and connection:** the keypad overlay in the helper, mDNS discovery of both ports on the TV's own address
   (with the port typed on the keypad when mDNS shows nothing), the key, the self-grant of `WRITE_SECURE_SETTINGS`,
   Wireless debugging on and off, and the states above.
5. **The screens** in the mockups, English and Thai, remote-only, on the existing settings panel style.
6. **Port the policy and journal** (`cleanup/core.py`, `workflow.py`, `inventory.py`, about 460 lines) to Java behind
   `CleanupCommands`, running the Python tests' fixtures as JSON on both sides.
7. **Rehearse on a disposable app.** A debug-only profile lists the `fixture` app only; switch it off and back on on
   Cast1 and Cast2, including a lost connection mid-change and the Settings → Apps way back.
8. **Remove the old wording for good:** the interim strings go, the entry opens the real screens.
9. **First real profiles**, Chromecast HD then 4K, reviewed package by package from the upstream example lists, each
   applied and restored on its own TV with every kept function checked ([cleanup and restore plan](2026-11-18-tv-cleanup-and-restore.md#acceptance-and-screenshot-proof)).

### Mockups

Remote-only, 1920 × 1080 TV screens scaled down; English and Thai. The first page is the way in, including the
interim screen that ships first; the second the cleanup itself; the third the error, not-paired and
Wireless-debugging-off states. App names on the choose screen are examples, not a reviewed list.

[![The way in: interim screen, not set up, Settings with Homeboard's hint, the keypad](2026-12-19-tv-cleanup-on-the-tv/setup.png)](2026-12-19-tv-cleanup-on-the-tv/setup.html)
[![The same in Thai](2026-12-19-tv-cleanup-on-the-tv/setup-th.png)](2026-12-19-tv-cleanup-on-the-tv/setup-th.html)

[![Connected, choose, switching off, turning back on](2026-12-19-tv-cleanup-on-the-tv/cleanup.png)](2026-12-19-tv-cleanup-on-the-tv/cleanup.html)
[![The same in Thai](2026-12-19-tv-cleanup-on-the-tv/cleanup-th.png)](2026-12-19-tv-cleanup-on-the-tv/cleanup-th.html)

[![Wrong code, Wireless debugging off, not supported, connection lost](2026-12-19-tv-cleanup-on-the-tv/states.png)](2026-12-19-tv-cleanup-on-the-tv/states.html)
[![The same in Thai](2026-12-19-tv-cleanup-on-the-tv/states-th.png)](2026-12-19-tv-cleanup-on-the-tv/states-th.html)

## Decided without asking

- **The route:** local ADB through the TV's own Wireless debugging; no port 5555, no phone in the path.
- **Code entry:** a keypad over the pairing screen through Homeboard's existing Home button helper, keys only; the
  helper is turned on for pairing only when it was off, and off again afterwards.
- **Developer options:** opened directly; the build-number presses only when that page refuses.
- **`WRITE_SECURE_SETTINGS` self-grant** during the first connection. Homeboard's screensaver and Home button already
  ask people to grant it with `adb`; it is what lets Homeboard switch Wireless debugging and the helper back off.
- **Wireless debugging left as found**; Developer options and the 7‑day limit never changed by Homeboard.
- **The client library:** libadb-android under Apache‑2.0, with its LGPL‑3.0 SPAKE2 dependency, vendored. Homeboard's
  source is public under MIT, so the LGPL's relinking terms are met by rebuilding. **Settled by Will, 2026‑12‑19:** "A,
  as long as the APK stays GPL because of libvlc anyway." The APK is already distributed under GPL terms because
  libvlc-all carries GPL x264. **Condition:** if libvlc is ever rebuilt without its GPL parts, revisit the ADB client and
  choose a permissive SPAKE2 (BoringSSL's, as Shizuku pairs). The client stays behind the small `TvAdb` interface
  (pair, connect, one shell command) so that swap touches one class.
- **The condition now has its answer: it will.** Will decided on 2026‑12‑19 that libvlc is rebuilt without its GPL
  modules before the first public release, because the GPL cannot cover the bundled closed-source Cast framework. The
  APK then stops being GPL, so spake2-java is replaced before release: most likely by BoringSSL's own SPAKE2 through a
  small JNI bridge (the code adbd itself runs), otherwise by Homeboard's own Java SPAKE2 on BouncyCastle. That work is
  parked in [TODO.md](../../TODO.md) under the "libvlc without its GPL modules" item. Until then pairing builds on
  spake2-java, reached only through Homeboard's narrow `Spake2` interface (`launcher/spake2`: `adbClient()`,
  `adbServer()`, `start`, `finish`, `destroy`, and adb's names with their NUL). libadb's `PairingAuthCtx` calls only
  that interface, a recorded replacement in its `provenance.json`; `Spake2Java` is the one class that names the library,
  so the swap touches that class and its tests. `Spake2Test` pins the behaviour a replacement must keep (one key from
  one password, different keys from different passwords, fresh messages, wrong sizes and order refused), then it must
  pair with a real TV.
- **Profiles ship in the APK**, from the same JSON the companion reads; no download, no brand-level fallback.
- **The interim screen stays reachable** with an honest "not ready yet", rather than hiding the entry.
- **The companion and coordinator transport stay** as developer and test tools; the app never talks to the coordinator.

## Out of scope

- Using the same connection for Homeboard's other one-time `adb` steps (the Android widgets bind permission, the
  screensaver and Home button setup screens). Natural next uses, each its own change once this lands.
- TVs without Wireless debugging (Android 10 and older, or makers who removed it): report only.
- Uninstalling apps, clearing data, or replacing the TV's launcher.

## Verification

1. Test: the interim strings name no computer, project, `task`, companion or coordinator, in English and Thai; the
   cleanup screen still opens and Back returns (resource test plus the existing menu test).

   `task check` on step 1 over main at 9d11fe3; pushed as 77e4065:

   ```
   $ task check
   Ran 7 tests in 0.559s      OK      (calendar)
   Ran 71 tests in 176.793s   OK      (cleanup)
   Ran 8 tests in 1.224s      OK      (deploy)
   BUILD SUCCESSFUL in 32m 6s
   TEST-com.gathin.tvhome.TvCleanupInterimTest.xml: tests="3" skipped="0" failures="0" errors="0"
   ```

   **PASS**
2. Test: `CleanupCommands` builds only its enum's commands, refuses a package name outside the profile or journal and
   any name failing `[A-Za-z0-9_.]+`, and is the only class that opens an ADB stream (a source scan test).

   ```
   $ dev/container.sh run ./gradlew --no-daemon :app:testDebugUnitTest --tests "com.gathin.tvhome.TvAdbTest" --tests "com.gathin.tvhome.PairingKeypad*" --tests "com.gathin.tvhome.Spake2Test" --tests "io.github.muntashirakon.adb.PairingCryptoTest" --tests "com.gathin.tvhome.Cleanup*" --tests "com.gathin.tvhome.TvCleanup*"
   BUILD SUCCESSFUL in 3m 49s
   TEST-com.gathin.tvhome.TvAdbTest.xml tests="12" skipped="0" failures="0" errors="0"
   TEST-com.gathin.tvhome.PairingKeypadKeysTest.xml tests="2" skipped="0" failures="0" errors="0"
   TEST-com.gathin.tvhome.Spake2Test.xml tests="6" skipped="0" failures="0" errors="0"
   TEST-io.github.muntashirakon.adb.PairingCryptoTest.xml tests="2" skipped="0" failures="0" errors="0"
   ```

   **PASS**
3. On Cast1 (coordinator job, test only): the debug probe pairs Homeboard with Cast1's own adbd through the keypad,
   `id` prints `uid=2000(shell)`, the pairing is forgotten, and the coordinator's next readd ends `ready`.

   Homeboard 0.1.352 (`da34dd80…`, J‑8802959e08ef), sessions J‑841c59ac3e06 (pair) and J‑8263b5438179 (forget):

   ```
   $ node dev/tv-cleanup-probe-e2e.cjs
   2026-12-19T06:16:07Z ok   Developer options opened with Homeboard's hint over it
   2026-12-19T06:18:45Z ok   the pairing screen shows a code and Homeboard's keypad over it
   RESULT: PASS - uid=2000(shell)
   2026-12-19T06:19:26Z ok   Homeboard paired with its own TV and ran id as uid=2000(shell)
   FAIL: timed out waiting for: Developer options (the relaunch reused the open probe; the script was fixed)
   $ FORGET_ONLY=1 node dev/tv-cleanup-probe-e2e.cjs
   2026-12-19T07:15:21Z ok   the pairing "Homeboard" is forgotten on the TV
   RESULT: PASS
   $ task chromecast:readd DEVICE=chromecast-test-01
   J-f26d7ef85d00: completed {"error": null, "health": "ready"}
   ```

   [On screen](../testing/2026-12-19-tv-cleanup-on-the-tv/step3-probe-pass-cast1.png): paired on 127.0.0.1:41077, connected on
   127.0.0.1:39443, `id` → `uid=2000(shell)`, the helper off again as found.
   [The keypad over the pairing screen](../testing/2026-12-19-tv-cleanup-on-the-tv/step3-keypad-cast1.png) (an earlier run).
   [Paired devices afterwards](../testing/2026-12-19-tv-cleanup-on-the-tv/step3-forgotten-cast1.png), names covered. **PASS**, in two runs:
   the pairing and the forget were not done in one unbroken run of the final script.
4. Test: the state machine reaches every state in the diagram from fakes for Settings values, mDNS and the ADB client,
   including a wrong code, a forgotten key, Wireless debugging off on an allowed and on a new network, and a lost reply.

   The same run:

   ```
   TEST-com.gathin.tvhome.TvCleanupFlowTest.xml tests="15" skipped="0" failures="0" errors="0"
   TEST-com.gathin.tvhome.TvCleanupSessionTest.xml tests="8" skipped="0" failures="0" errors="0"
   ```

   **PASS**
   Again with the fixes from the first Cast1 runs (steps 2, 4, 5 and 6 together):
   ```
   $ dev/container.sh run ./gradlew --no-daemon :app:testDebugUnitTest --tests 'com.gathin.tvhome.TvCleanup*' --tests 'com.gathin.tvhome.TvAdb*' --tests 'com.gathin.tvhome.PairingKeypad*' --tests 'com.gathin.tvhome.Cleanup*' --tests 'io.github.muntashirakon.*'
   BUILD SUCCESSFUL in 5m 25s
   CleanupPolicyTest 20 0 | PairingKeypadKeysTest 2 0 | TvAdbTest 12 0 | TvCleanupFlowTest 16 0 | TvCleanupInterimTest 3 0 | TvCleanupScreensTest 7 0 | TvCleanupSessionTest 8 0 | AdbStreamEndTest 6 0 | PairingCryptoTest 2 0
   total 76 failed 0
   ```
   Each pair is tests, then failures. **PASS**
5. Test: the Java policy and journal pass every case of `cleanup/tests/test_core.py` and `test_workflow.py`, read from
   the shared JSON fixtures; the Python tests still pass (`task cleanup:check`).

   The same run, then the Python tests:

   ```
   TEST-com.gathin.tvhome.CleanupPolicyTest.xml tests="20" skipped="0" failures="0" errors="0"
   $ task cleanup:check
   Ran 74 tests in 91.016s
   OK
   ```

   **PASS**
6. Test: every screen in the mockups renders from the real code in English and Thai at 1920 × 1080 and fits, with focus
   reachable by the remote alone; screenshots saved under `launcher/app/build/reports/cleanup/`.

   The same run:

   ```
   TEST-com.gathin.tvhome.TvCleanupScreensTest.xml tests="6" skipped="0" failures="0" errors="0"
   TEST-com.gathin.tvhome.TvCleanupInterimTest.xml tests="3" skipped="0" failures="0" errors="0"
   ```

   [English](../testing/2026-12-19-tv-cleanup-on-the-tv/step6-screens-en.png) and
   [Thai](../testing/2026-12-19-tv-cleanup-on-the-tv/step6-screens-th.png). **PASS.** They differ from the mockups in
   layout only: each app is one row instead of two lines, and switching off has no progress bar. The guidance line and
   the keypad over Android's own screens are drawn by the helper; step 3 shows them on the TV.
7. On Cast1 and Cast2: full setup from the not-paired state through the keypad to a read-only report; then Wireless
   debugging switched off from Settings, and Homeboard switches it back on and reconnects with no new code.

   Cast1, first-time setup with 0.1.377 (sha256 `b28d2f3d…f955`): pairing forgotten, Homeboard's own permission taken away
   and its helper off before it started:

   ```
   $ node dev/tv-cleanup-e2e.cjs setup
   — setup
   2026-12-19T14:51:38Z ok   the helper was turned on by hand and Homeboard opened the next screen by itself
   2026-12-19T14:54:27Z ok   paired with one code; Homeboard came back by itself with the read-only report
   RESULT: PASS
   ```

   <img src="2026-12-19-tv-cleanup-on-the-tv/cast1-setup.png" width="700" alt="On Cast1: before Set up, the keypad, and the report afterwards">

   **PASS** on Cast1.

   Cast1, Wireless debugging switched off in Settings, with 0.1.375 (sha256 `1f1f5d60…dcea5`). The record is what
   Homeboard wrote on the TV, because the test's own remote ends with Wireless debugging:

   ```
   $ node dev/tv-cleanup-e2e.cjs wireless
   — wireless
   2026-12-19T13:33:57Z ok   Wireless debugging switched off in Settings; this test's own remote ended with it
   Cleanup rehearsal
   rehearsal: watching Wireless debugging
   rehearsal: Wireless debugging went off
   rehearsal: opening TV cleanup
   12-19 20:34:01.354 PAIRED
   12-19 20:34:01.360 DEBUGGING_OFF
   rehearsal: Wireless debugging went on
   12-19 20:34:06.304 CONNECTED
   12-19 20:34:13.856 inspected: 1 offered, 0 off
   Wireless debugging now: on
   Log
   2026-12-19T13:36:37Z ok   Homeboard switched it back on and reconnected with no new code
   RESULT: PASS
   ```

   **PASS** on Cast1. Homeboard was connected again 5 seconds after it was switched off. Cast2: **not run**, it is in
   personal use.
8. On Cast1 and Cast2: the disposable `fixture` app switched off and back on through Homeboard, with exact original
   state; a connection cut mid-change ends in **Check what happened** and the right result; the Settings → Apps →
   **Enable** way back works; Wireless debugging is on at the end, as found.

   On Cast1 with 0.1.372 (sha256 `e5a2d1cf…8d81`):

   ```
   $ node dev/tv-cleanup-e2e.cjs offon cutafter cutbefore
   — offon
   2026-12-19T12:40:55Z ok   Homeboard switched the app off and checked it
   2026-12-19T12:41:02Z ok   Android's own page has no Open: the app is off
   2026-12-19T12:42:22Z ok   Android's own page has Open again after Homeboard turned it back on
   — cutafter
   2026-12-19T12:44:12Z ok   cut after the change: Check what happened gives the right answer
   2026-12-19T12:44:44Z ok   turned back on after the cut
   — cutbefore
   2026-12-19T12:46:34Z ok   cut before the change: Check what happened gives the right answer
   RESULT: PASS
   ```

   Off, back on, and both cuts: **PASS** on Cast1. Settings → Apps → **Enable**: **not verified**. Android shows no
   **Enable** for an app that did not come with the TV, so this app cannot show it (see the findings); it needs a reviewed
   preinstalled app, in step 9. Cast2: **not run**, it is in personal use.
9. On each TV with its own reviewed profile: apply, use the TV (casting, streaming, the remote, Home, updates, inputs),
   restore, and compare the package states with the inspection before.
10. `task check` passes.

    On the branch with main merged in (2026‑12‑19):

    ```
    $ task check
    Ran 7 tests in 0.194s
    OK
    Ran 81 tests in 53.591s
    OK
    Ran 9 tests in 0.443s
    OK
    > Task :app:lintDebug
    BUILD SUCCESSFUL in 13m 5s
    ```

    **PASS**: 1507 app tests, 0 failed, 2 skipped. The first run failed one test, which keeps every command to the TV in
    `CleanupCommands`: a debug screen for the step 9 readings sent its own. The screen was removed, not the rule.

### Findings on Cast1, 2026‑12‑19

- **spake2-java 2.2.1 could not pair.** Its Ed25519 arithmetic overflowed and sign-extended a byte, so the right code
  failed while the TV kept showing it. The vendored copy is two commits later (39dc3b8); `PairingCryptoTest` fails at
  2.2.1 and passes there. Its debug prints, one of them SPAKE2's private scalar, are dropped when vendoring.
- **The keypad's window takes focus.** The helper's key filter alone missed keys sent with `input keyevent`, and was off
  when no remote-button feature was set. A focused accessibility overlay gets every key, and the pairing screen below
  stays open with the same code.
- **The pairing service ends before its reply is handled.** mDNS reports `_adb-tls-pairing._tcp` lost first, then the
  pairing succeeds, so a lost service means nothing while a code is on its way.
- **Android lists only the first word of a key's name,** so the pairing is called "Homeboard".
- **Wireless debugging was off after a restart of Cast1** until it was switched on again.
- **0.1.366 crashed on opening TV cleanup:** the page redrew inside its own first drawing. The visit now opens before the
  page is drawn; a test opens it as the ring menu does.
- **A wrong code leaves Android's code as it was** (0.1.367: 962740 typed for 562740, refused). Homeboard said "Android
  shows a new code"; it now asks to check the code above and type it again.
- **Home pressed on the keypad, then Set up, did nothing** (0.1.367). Set up now works from there, and shows the keypad
  again when the pairing screen is still open.
- **Set up's explanation was covered by the Android screen it opened.** The next step, and what Android's warning about
  the helper means, now stand on Homeboard's screen before Set up is pressed.
- **libadb-android told a finished command from a failed one by timing.** On 0.1.367 the pairing worked, then Homeboard
  said "couldn't connect" although the TV had run its command, and the next visit's check stopped. When the TV closes a
  command's stream, 3.1.1 throws if the reader is already waiting, ends normally if it is not, and drops what was not yet
  read of a large block. It took a lost connection for the end of the output, and missed an answer that came before it
  began to wait. [`vendor/patches/libadb-android-stream-end.patch`](../../vendor/patches/libadb-android-stream-end.patch)
  fixes all of these; `AdbStreamEndTest` runs a small adbd on a real socket, 5 of its 6 tests fail on 3.1.1, and all 6 pass
  with the patch.
- **The inventory check refused every real TV** (0.1.369, "Invalid package inventory"). Android's framework is a package
  named `android`, the only name without a dot, and CleanYourTV's name pattern needs one. The rule came from the Python
  companion, whose test TVs never had that package; both test TVs have it now, and the
  19 Python core and workflow tests gave 21 errors before the fix. Only the inventory accepts the name: a profile or a change still needs a dotted one.
- **Every change was refused as "stale"** (0.1.370), before anything was sent. One inspection takes about 4 seconds on
  Cast1, and the Java port read the clock once, before the inspections; by the second one the inventory was from the
  future. The Python reads the clock at each check, and now so does the Java. The fake TVs answered at once, so one of
  them now takes 12 seconds.
- **Down from the list of apps landed on Back** (0.1.370): a wide row's middle is above it. It now goes to the list's own
  button, such as **Review 1 app**.
- **Settings offers Enable only for apps that came with the TV.** Switched off on Cast1, the rehearsal app's page in
  Settings showed **Uninstall** and no **Enable**. Android's source says why: the button needs a preinstalled app that
  is not signed by the TV's maker
  ([EnableDisablePreference, android14](https://android.googlesource.com/platform/packages/apps/TvSettings/+/refs/heads/android14-release/Settings/src/com/android/tv/settings/device/apps/EnableDisablePreference.java)).
  The plan had promised this way back for every app. Safety now says what is true, and Homeboard enforces it (below).
- **Homeboard's reading of the rule agrees with Settings on Cast1.** It read origin and signature for all 147 installed
  apps. The real Settings pages of 15 apps were then read: the 10 preinstalled apps it allows all show **Disable**; the
  one signed by the maker and the Home app show none; the installed test app shows only **Uninstall**. The print spooler
  and the permission controller showed none either, though origin and signature allow both: Android keeps a short list
  of [essential packages](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/android14-release/packages/SettingsLib/src/com/android/settingslib/Utils.java),
  now part of the rule, by name. `com.google.android.ext.services` is on that list too; its page stayed empty.
- **"provision" is a guess.** The maker chooses the name of the TV's setup package, also on that list, so any name with
  "provision" in it is refused. Homeboard also reads the name from Android's own setting
  (`config_deviceProvisioningPackage`) and refuses that app when the TV names one. Cast1 gives no name there, and
  its setup app has no "provision" in its name either: only the rule for names that suggest setup and the `com.google.*`
  rule keep it. Another maker's setup app needs a look by a person when its profile is reviewed.
- **A release knows no rehearsal app.** In a release APK built from the branch (sha256 `4440ed1e…464f`), neither
  `org.example.rehearsal` nor the names of the cleanup debug screens, nor the commands they send, occur in the code or
  the manifest; two strings that belong there were found, so the search works. `task release` itself stops at a lint
  error in `ScopeCaptureService.java`, a file this branch does not change: the APK was built with `:app:assembleRelease` alone.
- **A test screen could delete a TV's real Android widgets.** Homeboard deletes every widget its layout does not mention,
  also when a screen resumes, and the cleanup probe had a layout of its own. Found in the source by another agent. Cast1's
  four dashboard pages show no "Widget unavailable" tile, so nothing on them was lost. A widget kept only in the undo
  history could not be checked. The cleanup test screens now have a widget host of their own, tested.
- **The report said "Nothing was changed" right after switching off the last app** (0.1.371). It now says how many apps
  Homeboard has switched off.

### Step 9: the review of a Chromecast's own apps, proposed and waiting for Will

**Proposal: ship no list for Chromecasts.** Nothing has been switched off. The apps below are the two upstream lists for
the Chromecast with Google TV HD and 4K (build `UTTC.250917.004`), read against Cast1 (a Chromecast HD on the newer
`UTTA.260813.002`). "Unsure" counts as leave alone.

| Package | Name on the TV | What it does | What stops without it | What uses it | Settings could undo it | Source | Verdict |
|---|---|---|---|---|---|---|---|
| `com.google.android.feedback` | Market Feedback Agent | Sends crash and bug reports to Google | Reporting an app's crash | None seen | Yes | [HD list](https://github.com/Gathin23/cleanyourtv/blob/3ece7766ad5d6af79a2c4dd73e77b4b9623dfeca/examples/google-chromecast-gtv-hd/debloat.txt) | Leave alone: nothing gained |
| `com.google.android.play.games` | Google Play Games | Game sign-in, saves and achievements | Those, in games that use them | Games | Yes | [HD list](https://github.com/Gathin23/cleanyourtv/blob/3ece7766ad5d6af79a2c4dd73e77b4b9623dfeca/examples/google-chromecast-gtv-hd/debloat.txt) | Leave alone: nothing gained |
| `com.google.android.videos` | Google Play Movies & TV | Plays films bought from Google | Purchased films, says upstream | Purchases | Yes | [HD list](https://github.com/Gathin23/cleanyourtv/blob/3ece7766ad5d6af79a2c4dd73e77b4b9623dfeca/examples/google-chromecast-gtv-hd/debloat.txt) | Leave alone |
| `com.google.android.marvin.talkback` | Android Accessibility Suite | The screen reader | A blind person could not use the TV | Accessibility | Yes | [HD list](https://github.com/Gathin23/cleanyourtv/blob/3ece7766ad5d6af79a2c4dd73e77b4b9623dfeca/examples/google-chromecast-gtv-hd/debloat.txt) | Leave alone, always |
| `com.google.android.tv.remotecontrol.logging` | Its package name | Logs remote control use | Unknown | One service running | Yes | [HD list](https://github.com/Gathin23/cleanyourtv/blob/3ece7766ad5d6af79a2c4dd73e77b4b9623dfeca/examples/google-chromecast-gtv-hd/debloat.txt) | Unsure |
| `com.google.android.federatedcompute` | Its package name | Trains Google models on the device | Unknown; upstream warns of Play Store or Assistant trouble | Personalization module | Yes | [Android](https://source.android.com/docs/core/ota/modular-system/ondevicepersonalization) | Unsure |
| `com.google.android.ondevicepersonalization.services` | Its package name | Personalization on the device | The same warning | Federated compute | Yes | [Android](https://source.android.com/docs/core/ota/modular-system/ondevicepersonalization) | Unsure |
| `com.google.android.adservices.api` | Android System | Privacy Sandbox: the ad interfaces for apps | The same warning | Apps that show ads | Yes | [Android](https://source.android.com/docs/core/ota/modular-system/adservices) | Unsure |
| `com.google.android.ext.adservices.api` | Android System | The same, for older Android | The same warning | Apps that show ads | Yes | [HD list](https://github.com/Gathin23/cleanyourtv/blob/3ece7766ad5d6af79a2c4dd73e77b4b9623dfeca/examples/google-chromecast-gtv-hd/debloat.txt) | Unsure |
| `android.autoinstalls.config.google.gtvpai` | Device configuration | List of apps to install during setup | Nothing after setup, says upstream | First setup | Yes | [HD list](https://github.com/Gathin23/cleanyourtv/blob/3ece7766ad5d6af79a2c4dd73e77b4b9623dfeca/examples/google-chromecast-gtv-hd/debloat.txt) | Leave alone: nothing gained |
| `com.google.android.apps.tv.dreamx` | Not read | The Google screensaver | The screensaver, and the Google Home panel | Screensaver setting | Yes, page not read | [4K list](https://github.com/Gathin23/cleanyourtv/blob/3ece7766ad5d6af79a2c4dd73e77b4b9623dfeca/examples/google-chromecast-gtv-4k/debloat-keep-cast.txt) | Leave alone |
| `com.google.android.tungsten.setupwraith` | Not read | First setup; holds the Cast credentials | Casting from phones; it can also lose the Wi‑Fi | Cast, Wi‑Fi, Home | Yes, page not read | [HD list](https://github.com/Gathin23/cleanyourtv/blob/3ece7766ad5d6af79a2c4dd73e77b4b9623dfeca/examples/google-chromecast-gtv-hd/debloat.txt) | Leave alone, always |
| `com.google.android.backdrop` | Not read | The older Google screensaver | The screensaver | Screensaver | **No**: signed by the maker | [4K list](https://github.com/Gathin23/cleanyourtv/blob/3ece7766ad5d6af79a2c4dd73e77b4b9623dfeca/examples/google-chromecast-gtv-4k/debloat-keep-cast.txt) | Leave alone |
| `com.android.tv.feedbackconsent` | Tv Feedback Consent | Asks before sending feedback | Unknown | Feedback | **No**: signed by the maker | [HD list](https://github.com/Gathin23/cleanyourtv/blob/3ece7766ad5d6af79a2c4dd73e77b4b9623dfeca/examples/google-chromecast-gtv-hd/debloat.txt) | Leave alone |
| `com.android.printspooler` | Print Spooler | Printing | Printing | Android | **No**: essential | [HD list](https://github.com/Gathin23/cleanyourtv/blob/3ece7766ad5d6af79a2c4dd73e77b4b9623dfeca/examples/google-chromecast-gtv-hd/debloat.txt) | Leave alone |

**What a person would gain, measured on Cast1 with nothing changed:**

| | Cast1 |
|---|---|
| Memory, total and still available | 1,406 MB and 380 MB |
| Reviewed apps with a process of their own | 3 of 15: the screensaver 9.2 MB, setup 8.7 MB, remote logging 5.0 MB |
| Apps that could be offered if only the name rule changed | None was running: **0 MB** |
| Home screen rows | None of the 15 is the Home app, which draws them; whether one supplies a row was not tested |
| Storage | Switching off an app that came with the TV removes nothing from the system partition; not measured further |

A debug screen took these readings, read-only; it is no longer in the code, because only `CleanupCommands` may send a
command to the TV (commit `dba7807` has it). This is one reading, on a TV used for tests. An app that was not running then may run at another time.

**The options:**

1. **Keep the rule (recommended).** Nothing named `android.*`, `com.android.*` or `com.google.*` is ever offered.
   Chromecasts get no list, and TV cleanup serves TVs whose maker adds its own apps.
2. **Allow single named apps through that one rule,** each reviewed as above. Still refused: every other app with those
   names; the core-package list; Home, and anything with a process running during the inspection; system user IDs; every
   app Settings could not switch back on; every name that suggests casting, setup, the remote, input, network, updates,
   voice, accessibility or the screensaver; shared user IDs; and apps already off. The screen reader's package name
   escapes those words, so it would need a refusal of its own.
3. **Review a TV from another maker first.** That is where an app can be both unwanted and busy. It needs such a TV.

### Decided while building

- **A profile matches five fields, not the TV's serial.** The Python review compared the whole identity, serial included,
  so a shipped profile would have fitted one TV only and put its serial in a public repository. Both languages now need
  manufacturer, model, product, board and fingerprint, all exact; a profile may also pin one TV by serial.
- **Package commands name only the matched profile's apps and the journal's,** as Safety says; the first port allowed
  every shipped profile's.
- **The rehearsal app is `org.example.rehearsal`,** the `fixture` app built with `-PfixtureId`: cleanup always keeps
  `net.biohack.homeboard*`, and that rule stays.
- **spake2-java is the pure-Java module,** not upstream's JNI one, so the build needs no NDK.
- **The visit survives Android's screens.** On a TV, Homeboard closes its menus whenever another screen covers it, so
  after pairing the person would have landed on the dashboard. The same visit now shows again, over Home settings. The
  Home button, or opening another app, ends a connected visit: no connection stays behind.
- **What a check finds is said and written down:** "is off", "is on, as it was before", or "has changed". **Turn apps back
  on** lists only apps that are still off on the TV, so one enabled in Settings → Apps leaves the list.
- **A cut while turning an app back on** ends in **Check what happened** too. A refusal before any change does not: it
  says Homeboard stopped, and **Check again** makes a new connection.
- **Without a connection,** each app Homeboard switched off has a button that opens its own page in Settings.
- **The state digest leaves out which apps are running.** Processes start and stop between two inspections on a real TV,
  so almost every change would have been refused. A chosen app that is running is still refused, before each change.
- **Only the "Packages:" section of `dumpsys package` is read:** Android lists the factory copy of each updated system app
  again under "Hidden system packages:", which looked like a duplicate. Both fixes are in the Python and the Java.
- **A release's source archive holds `vendor/libadb-android`, `vendor/spake2-java` and `cleanup/profiles`,** which the app
  is now built from; a test compares the archive with the Gradle files.
- **No way back through Settings, no switching off.** `dumpsys package` prints each app's flags and a 32-bit hash of each
  certificate it is or was signed with. An app is eligible only with `SYSTEM` (or `UPDATED_SYSTEM_APP`) and no hash in
  common with the package `android`. Different hashes are always different certificates, so a collision could only keep
  an app. A reviewed profile carries the same facts (`came_with_tv`, `signatures`, `platform_signatures`), and
  `task cleanup:check` refuses one that lists an app without this way back. Java and Python run the same cases. Restoring
  never depends on the rule.
- **One exception, in debug builds only:** `org.example.rehearsal`, which a person's TV never has. The name is in
  `src/debug`; the same class in `src/release` holds nothing, and a test keeps the name out of `main` and `release`.
- **Step 8 of the build is in the rehearsed version:** the interim screen and its two strings are gone, every build opens
  the real screens, and `TvCleanupWordingTest` checks every cleanup and keypad string in both languages.

### Checklist

- [x] Tests: steps 1, 2, 4, 5 and 6 written and passing
- [ ] Baseline failures: `task check` on main before the change was **not run**; failures found later are compared with main one by one
- [x] Generated files: mockups `setup`, `cleanup` and `states` (English and Thai) with same-name `.png`, checked by `dev/plan-mockup-check.cjs`; evidence image `cast1-setup.png`
- [ ] Real target: steps 3, 7 and 8 pass on Cast1, except Settings → Apps → **Enable**; Cast2 not used, it is in personal use; step 9 waits for Will
- [x] Evidence: test output and device results pasted under each step
- [x] Shared state restored: Cast1 ends with Wireless debugging on, the coordinator `ready`, the helper off, the pairing and Homeboard's permission removed, the rehearsal app removed and no app left disabled; Cast2 was never touched
- [x] Docs: [tv-cleanup.md](../how-to/tv-cleanup.md), the developer page, [README.md](../../README.md), [THIRD_PARTY_NOTICES.md](../../THIRD_PARTY_NOTICES.md)
- [ ] TODO: the "TV cleanup on the TV" item moves to `[verify T4]`, then Done
- [ ] Commits: on the branch `tv-cleanup`, pushed; the merge waits for Will's answer on step 9
- [ ] Cleanup: worktree and branch removed after the merge

**Not verified, after the build:**

- The Cast2 halves of steps 7 and 8, and all of step 9.
- Settings → Apps → **Enable** for an app Homeboard switched off: it needs a reviewed app that came with the TV.
- Leaving TV cleanup switches Wireless debugging off again when it was off before. Only tests of the code show it: on
  Cast1 the coordinator closes Homeboard as soon as the lost connection returns, before anyone can leave.
- If Homeboard is stopped during a visit, Wireless debugging stays on. That is how it is built, and it was not tried.
- A later visit has no way to type the connection port when mDNS finds nothing.
- The **About** route to Developer options was not tried on a TV: Developer options was already on there.
- Homeboard's hint can stay over another app opened in the middle of setup.
- A command to the TV has no time limit of its own.
- Whether Cast1 lost an Android widget kept only in the undo history to the cleanup probe.

**Not verified (at planning time):**

- That the accessibility overlay draws over TV Settings' pairing screen and leaves it resumed on Cast2 (it does on
  Cast1).
- That mDNS on Cast2 sees its own `_adb-tls-pairing._tcp` advertisement (Cast1 does); Cast2's connect advertisement has lapsed
  while reachable before ([coordinator TODO, 2026‑11‑28](../../../chromecast-coordinator/TODO.md)).
- That Google's TV Settings opens Developer options with its top switch when Developer options is off, as AOSP does.
- Whether Wireless debugging is back on after a reboot of Cast2 (on Cast1 it was not).
- Whether libadb-android could use a Keystore-held key directly: the key is wrapped with a Keystore AES key instead.
- Wireless debugging over Ethernet: AOSP 14 TV Settings labels an "Ethernet pairing code", but neither TV was tried wired.
