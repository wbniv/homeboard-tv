# Prefer Homeboard over Cast on a TV that runs it: pair a phone once

**Status: decided by Will, 2026‑12‑19; ready to build. Nothing is built.** Will: "why are we expiring TVs in 15 minutes???
do you think people are shuffling TVs around constantly?" So a phone pairs with a TV once and stays approved for it until
it is removed on the TV or forgotten on the phone: no 15‑minute expiry and no periodic re-scan for a paired phone. TODO
entry: "Prefer Homeboard over Cast on a TV that runs it" (T3).

## Context

Will, 2026‑12‑18: "added screens go thru the system media player (even when i was already running homeboard-tv on the
screen) why? can prefer homeboard?" Screenshots J‑bbc1ca79cf53 and J‑1588742cdf2a: Cast1, scanned that session, played
in Homeboard's player; Cast2, not scanned, played in Google's Default Media Receiver.

**Why it happens.** The stream page lists two kinds of screen ([`ScreenFinder`](../../launcher/app/src/main/java/com/gathin/tvhome/ScreenFinder.java)):

1. **Homeboard TVs** with an approval from a scan of the QR code on the TV's top row. The approval is a session token on
   the TV's phone link ([`PhoneEditorSession`](../../launcher/app/src/main/java/com/gathin/tvhome/PhoneEditorSession.java)):
   held in memory on both sides, dropped after 15 minutes without use (`IDLE`), and dropped for every phone whenever the
   link restarts. Since [the remembered-TVs fix](2026-12-18-stream-screens-remembered.md) the phone remembers a scanned
   TV's id, name and address, never its token, so after a restart the TV is listed as **expired**.
2. **Cast screens** from MediaRouter, which need no approval at all.

`ScreenFinder.merge` keeps one row per address. A **ready** Homeboard TV wins; an expired one gives way to the Cast
screen at its address, under the TV's name. So any TV not scanned in the last 15 minutes of use plays through Cast, in
the Default Media Receiver, which plays far fewer formats than Homeboard's libvlc player (no Dolby audio, no software
H.265).

**Where the 15 minutes came from.** It was never decided for streaming. It is the phone widget editor's session rule,
[its plan](2026-11-17-phone-widget-editor.md) step 4 (2026‑11‑17, `460eea9`): "The approved phone gets a temporary
session for that TV. Default expiry is 15 minutes without activity … Pairing does not grant permanent trust or an
indefinitely running network service." `PhoneEditorSession.IDLE` implements it, and streaming reused that session when
[stream from phone](2026-12-13-stream-from-phone.md) was built on the same link. Will's decision replaces the "no
permanent trust" half for paired phones. The other half stands: the TV still listens only while Homeboard is in front.

**What the TV's side looks like** (checked in code, 2026‑12‑19):

| Fact | Where | Consequence |
| --- | --- | --- |
| The phone link is plain HTTP on the TV's site-local address, port 8765 (up to 8776 when taken; the port is saved). | `PhoneEditor.start`, `PhoneEditorServer` | Anything on the home network can read what crosses it. A long-lived secret must never be sent on it. |
| It listens **only while a Homeboard screen is in front** (Home or the player); it stops when the last one leaves. | `HomeboardScreens.whenHidden(hidden)` in `PhoneEditor.start` | With Google TV's home or another app in front, or the TV asleep, nothing answers. Pairing does not change that. |
| A session token grants everything a phone can do: edit the dashboard, timers, podcasts, videos. | `PhoneEditorServer.serve` allow-list | A paired phone gets the same, with no new scope rules (see part 4). |
| The phone app gets its token from the browser page it scanned into, through `homeboard://stream?tv=…&token=…&tvId=…`. | `videos.js`, `StreamActivity.readLink` | Pairing starts from that same hand-over: the token is fresh proof of a scan. |
| "Identity" today is the `tvId` string, which `/api/status` gives anyone. | `ScreenApprovals` check | Today the address comes from the QR on the real screen; after pairing it comes from memory, so the TV must prove who it is. |
| App data is not backed up (`android:allowBackup="false"`) on phone or TV: one APK. | `AndroidManifest.xml` | Pairing records do not travel to a new phone or a reset TV. |
| The [control interface plan](2026-11-20-control-interface.md#keys) already chose long-lived per-device keys with no expiry, revoked by Remove: "an automation that silently stops working every month is worse than a revocable key". | that plan, "Keys" | The same household rule, now for phones. Its bearer key is not reused (see Considered). |

## Approach

Pair a phone with a TV once. After that the phone gets each short session from the TV by itself, with a signature, and
a paired TV always plays in Homeboard when Homeboard answers. Nothing the person sees expires.

```mermaid
flowchart TD
    A[Stream page opens, or a Cast screen appears<br/>at a paired TV's address] --> B{Remembered TV<br/>paired?}
    B -- "no" --> E[Expired, as today]
    B -- "yes" --> C[Renew: signed challenge<br/>to the remembered address]
    C -- "signed session" --> R[Ready: Homeboard row]
    C -- "refused, nothing listening<br/>or no answer" --> N[Not open]
    C -- "phone unknown to the TV" --> V[Removed on the TV]
    C -- "TV signature wrong" --> I[Different TV]
    N -- "Cast at that address" --> K1[Cast row, TV's name:<br/>Homeboard isn't open on this TV]
    N -- "no Cast" --> D1[Disabled row:<br/>open Homeboard or turn the TV on]
    V -- "Cast there" --> K2[Cast row: removed on the TV,<br/>scan to pair again]
    E -- "Cast there" --> K3[Cast row: scan its code<br/>to use Homeboard]
    R --> P[Plays in Homeboard's player]
```

**Considered and not taken.** Silent renewal of the 15‑minute approval within a longer window (a week, say): it keeps a
bearer token on disk on both sides, sends it in clear for days, and still makes Will re-scan, which is what he rejected.
The control interface's random bearer key, stored as SHA‑256 on the TV: over plain HTTP the long-lived key itself would
cross the network at every renewal, where a key pair sends only signatures. Status quo with a "Scan to use Homeboard"
hint: the hint's wording ships anyway, for TVs a phone has never paired with.

### 1. Pairing (once per phone and TV)

```mermaid
sequenceDiagram
    autonumber
    participant P as Phone app
    participant B as Phone browser
    participant T as TV, Homeboard in front
    B->>T: scan: POST /api/pair with the invitation
    T-->>B: session token, the code changes
    B->>P: homeboard://stream with tv, token, tvId
    P->>P: Keystore: new P-256 key "pair:tvId",<br/>not exportable, unlocked device only
    P->>T: POST /api/pair-phone with the token,<br/>phone public key, name "Pixel 8"
    T->>T: keep pairId, name, public key, paired, last used<br/>(no secret), at most 8 phones
    T-->>P: pairId and the TV's public key
    P->>P: remember tvId, name, address, port, pairId, TV key<br/>(no token, no private key)
    T->>T: notice: Pixel 8 paired. Remove it under Devices.
```

- The scan is the consent, as it is today. The TV says so in the corner and lists the phone under **Devices**.
- Only the Homeboard app pairs. A browser that scans the code gets today's session and is not remembered (part 4).
- One key per TV on the phone, so forgetting one TV deletes only its key.
- The TV makes its own P-256 key once, in its Android Keystore, and keeps the paired phones in `paired-phones`
  preferences.
- A ninth phone is refused with "This TV has 8 paired phones. Remove one under Devices first." Nothing is removed
  without a person choosing it.

### 2. Silent renewal

```mermaid
sequenceDiagram
    autonumber
    participant P as Phone app
    participant T as TV, Homeboard in front
    P->>T: POST /api/paired-session with pairId, phone nonce
    T-->>P: TV nonce (single use, 30 s), tvId,<br/>TV signature over tvId and both nonces
    P->>P: check the TV signature with the pinned TV key
    alt signature wrong
        P->>P: Different TV: send no phone signature
    else signature right
        P->>T: POST /api/paired-session with pairId, TV nonce,<br/>phone signature over tvId, pairId, TV nonce
        T->>T: check the phone signature with the stored key,<br/>burn the nonce, last used = now
        T-->>P: session token, as from a scan
    end
    Note over P,T: Only the session token crosses the network afterwards, as today.<br/>The private keys never do.
```

- **The session token stays short-lived, and nobody sees it.** It still lapses after 15 minutes idle and whenever the
  link restarts, which bounds what a sniffed token is worth; the phone simply asks for a new one. The pairing does not
  lapse.
- **When the phone renews**: when the stream page starts; when a Cast screen appears at a paired TV's address (the TV
  woke, or Homeboard came back); when a session lapses during a stream (today that ends the stream's control); and,
  while the page is in front and a paired TV is **not open**, again with backoff (10 s, 20 s, 40 s, capped at 60 s).
  Never in the background.
- **A TV that moved** (a new DHCP address): when the remembered address does not answer, the phone tries the addresses of
  the Cast screens it can see, on the remembered port. The TV's signature says which one is the TV, and the address is
  updated. An mDNS announcement for Homeboard belongs to the control interface plan and is not added here.

### 3. Remove and forget

```mermaid
sequenceDiagram
    autonumber
    participant W as Will at the TV
    participant T as TV
    participant P as Phone app
    W->>T: Devices, then Remove 2 (Pixel 6a), confirm
    T->>T: delete the record, drop its live session at once
    P->>T: next renewal: POST /api/paired-session with pairId
    T-->>P: 401 unpaired
    P->>P: Removed on the TV: delete the Keystore key,<br/>row says scan to pair again
    Note over P: Forget this TV on the phone
    P->>T: renew, then POST /api/paired-forget (best effort)
    T->>T: delete the record
    P->>P: delete the key and the record, whatever the answer
```

- **Remove** on the TV takes effect at once: the record and any session it holds go. A video already playing keeps
  playing until someone stops it on the TV; the phone can no longer control it.
- **Remove all paired phones** is a new button. **Disconnect phones · new code** keeps its meaning (every session ends,
  the code changes) and paired phones come back by themselves; the Devices panel says so in one line.
- **Forget this TV** on the phone (⋮ on a paired row) deletes the key and the record, and tells the TV when it can reach
  it. When it cannot, the TV keeps listing the phone, with when it was last used, until someone removes it there.

### 4. Editing the dashboard from a paired phone

**Decided: the same pairing covers the editor, when the editor is opened from the Homeboard app.** The editor's
15 minutes is the same rule Will just rejected for streaming, the dashboard's changes are all undoable and named by device
in the undo history, and a split scope would leave Will scanning to edit a TV his phone already streams to.

- ⋮ on a paired row gets **Edit this TV's dashboard**. The app renews a session and opens the editor page in the browser
  with it in the URL fragment (`#session=…`); the page takes it, clears the fragment with `history.replaceState`, and
  keeps it in memory, as it does a scanned session today.
- When that session lapses (15 minutes idle, or the link restarted), the page's **Reconnect** opens the app
  (`homeboard://edit?tvId=…`), which renews and reopens the page. No scan.
- **A browser alone cannot be paired**, so an iPhone, or a phone without the app, keeps today's rule: scan, then
  15 minutes idle. A plain HTTP page is not a secure context, so the browser offers no Web Crypto signing; the only thing
  it could keep is a bearer secret sent in clear, which this plan does not do. If Will wants browsers remembered too,
  that is its own decision, with that risk stated.

### Approval states on the phone

```mermaid
stateDiagram-v2
    [*] --> Expired: remembered, never paired
    [*] --> Checking: remembered and paired
    Expired --> Checking: scan from the app,<br/>pairing done
    Checking --> Ready: signed session
    Checking --> NotOpen: refused or no answer
    Checking --> Removed: 401 unpaired
    Checking --> DifferentTv: TV signature wrong
    Ready --> Checking: session lapsed, or<br/>Homeboard restarted its link
    NotOpen --> Checking: Cast appears at its address,<br/>page reopened, or backoff
    Removed --> Checking: scan again (pairs again)
    DifferentTv --> Checking: scan the TV wanted
    Ready --> [*]: Forget this TV
    NotOpen --> [*]: Forget this TV
```

`ScreenApprovals.State` becomes `CHECKING, READY, EXPIRED, NOT_OPEN, REMOVED, IDENTITY_CHANGED`; `UNREACHABLE` is folded
into `NOT_OPEN`, whose words say the honest cause (the link listens only while Homeboard is in front). No compatibility
shim: nothing is released yet.

### 5. One row per screen

`ScreenFinder.merge` picks the row by this table. "Cast there" means a Cast screen at the TV's address.

| TV state | Cast there | Row detail (English) | Row detail (Thai) | Plays through |
| --- | --- | --- | --- | --- |
| Ready | either | Homeboard · Connected | Homeboard · เชื่อมต่อแล้ว | Homeboard |
| Checking, paired | yes | Homeboard · Checking… | Homeboard · กำลังตรวจสอบ… | Homeboard if the check answers within 5 s of Play, else Cast |
| Not open | yes | Cast · Homeboard isn't open on this TV | Cast · Homeboard ไม่ได้เปิดอยู่บนทีวีเครื่องนี้ | Cast |
| Not open | no | Homeboard isn't open on this TV. Open it, or turn the TV on. | Homeboard ไม่ได้เปิดอยู่บนทีวีเครื่องนี้ เปิด Homeboard หรือเปิดทีวี | cannot be chosen |
| Removed | yes | Cast · Removed on the TV. Scan its code to pair again. | Cast · ถูกลบออกที่ทีวีแล้ว สแกนโค้ดเพื่อจับคู่อีกครั้ง | Cast |
| Removed | no | Removed on the TV. Scan the QR code on its top row to pair again. | ถูกลบออกที่ทีวีแล้ว สแกนคิวอาร์โค้ดที่แถวบนสุดเพื่อจับคู่อีกครั้ง | cannot be chosen |
| Expired (never paired) | yes | Cast · Scan its code to use Homeboard | Cast · สแกนโค้ดบนทีวีเครื่องนี้เพื่อใช้ Homeboard | Cast |
| Different TV | either | as today: "This is a different TV now…" | as today | Cast if there |

The 5 s at Play is a failure guard on the check's own answer, not a delay: Play waits for the renewal's result event and
takes Cast only when the guard passes without one.

### Mockups

[![Four phones: paired with Homeboard open; paired but the TV asleep; removed on the TV; a new phone](2026-12-19-prefer-homeboard-pairing/phone-rows.png)](2026-12-19-prefer-homeboard-pairing/phone-rows.html)
[![The same four phones in Thai](2026-12-19-prefer-homeboard-pairing/phone-rows-th.png)](2026-12-19-prefer-homeboard-pairing/phone-rows-th.html)
[![The TV: the paired notice, the Devices panel with paired phones, Remove confirmed, no paired phones](2026-12-19-prefer-homeboard-pairing/tv-phones.png)](2026-12-19-prefer-homeboard-pairing/tv-phones.html)
[![The TV's four states in Thai](2026-12-19-prefer-homeboard-pairing/tv-phones-th.png)](2026-12-19-prefer-homeboard-pairing/tv-phones-th.html)

The TV's Devices panel keeps today's pattern (numbered rows in the text, numbered buttons, because five names do not fit
on five buttons).

### 6. When Homeboard is not in front, or the TV is asleep

The TV's phone link does not listen then, so no phone can reach Homeboard, paired or not. The phone falls back to Cast
where the TV announces Cast (Cast1, Cast2, the kitchen Nest), which also wakes a sleeping TV, and says why on the row.
A TV that announces no Cast cannot be chosen then, and its row says how to fix that. Cast1 was in that state when this
plan was written ([part 3 of the remembered-TVs plan](2026-12-18-stream-screens-remembered.md#3-why-cast1-does-not-announce-cast));
since its restart on 2026‑12‑19, about 01:20Z, it announces Cast again, as "Bedroom TV".

**Waking Homeboard is not in this plan.** Two ways exist, both bigger than this change: the Android TV Remote protocol
(a second pairing, with the TV's system, which is how Home Assistant launches apps), or a Homeboard listener that runs
when Homeboard is not in front and may bring it forward, which is the [control interface plan](2026-11-20-control-interface.md)'s
stage 2 and its Decision 1 ("may a command take the screen"). A TV whose Home button opens Homeboard (a device setting)
lands on Homeboard when it wakes, which makes most of this moot without any code.

## Threat model

Who on the home network could do what, before and after. "Use" means stream to the TV and, from the app, edit its
dashboard, timers and podcasts.

| Who | Today | After pairing |
| --- | --- | --- |
| Anyone on the Wi-Fi, nothing else | Cast any video to any Cast screen, with no authentication (Google's receiver). Reach the phone link and ask to be allowed, which needs Allow on the TV. | The same. Pairing adds nothing for them. |
| Someone in the room, or with a fresh photo of the QR | Scan: use the TV until 15 minutes idle. The code changes at first use, so a photo works once. | The same through a browser. Through the Homeboard app the scan pairs: use the TV **until removed on the TV**. The TV shows a notice and lists the phone. **This is the loosening Will chose.** |
| A guest who scanned from the app | Nothing after 15 minutes idle. | Can use that TV from the home Wi-Fi until removed under Devices. |
| A passive sniffer on the LAN | Reads session tokens in clear; a token kept busy keeps working until the link restarts. | The same for session tokens. It never sees a private key, so it cannot renew one. |
| An active attacker (ARP or DHCP spoofing) | Can take over a session in flight, as with any plain HTTP. | The same, plus: a device impersonating a paired TV gets nothing, because it cannot sign as the TV, which is stronger than today's `tvId` check. Pairing itself trusts the network at the moment of the scan, as today. |
| A thief with the phone | Nothing after 15 minutes idle. | With the phone unlocked and on the home Wi-Fi, can use paired TVs. Remove it on each TV. The key works only while the phone is unlocked (`setUnlockedDeviceRequired`, Android 9 and later). |
| A copy of the phone's app data | Nothing (no tokens stored). | Nothing usable: the record holds public data, and the private key cannot leave the phone's Keystore. |
| A copy of the TV's app data | Nothing. | Public keys and names only. Nothing to sign with. |
| A web page in a browser on the LAN | Refused by the Host and Origin checks. | The same; the new endpoints sit behind the same checks. |

**Lifecycle.**

- **A new phone, or the app reinstalled or reset:** the Keystore key is gone, so it scans once and pairs again. The old
  entry stays on the TV, with when it was last used, until someone removes it.
- **The TV reset, or Homeboard reinstalled:** the paired list and the TV's key are gone (no backup). Phones see a new
  `tvId`, so their rows read "different TV"; one scan each pairs again.
- **A lost phone:** Remove it on each TV (Devices, then Remove); it is refused at its next renewal, and any session it
  holds ends at once.
- **A guest:** Remove them under Devices when they leave. Nothing expires by itself, per Will's decision.

## Decisions

- **Will, 2026‑12‑19: a paired phone stays approved until removed.** "why are we expiring TVs in 15 minutes??? do you
  think people are shuffling TVs around constantly?"

### Decided without asking

Conventional security defaults within Will's decision:

1. ECDSA P-256 with SHA-256; phone key in the Android Keystore, not exportable, StrongBox when the phone has it, usable
   only while the phone is unlocked; one key per TV (`pair:<tvId>`).
2. The TV holds only public keys, so there is nothing to hash; its own signing key is in its Keystore.
3. Challenge and response with single-use nonces that live 30 s; both sides sign a context string (`hb-pair-v1|tv|…`,
   `hb-pair-v1|phone|…`) so a signature cannot be replayed for the other role.
4. The session token stays short-lived (15 minutes idle, and dropped when the link restarts), renewed silently; only
   the pairing is long-lived.
5. The pairing covers the editor when it is opened from the app (part 4). A browser alone is not remembered.
6. At most 8 paired phones per TV; a ninth is refused with a message, never by dropping one.
7. No expiry by disuse. Removal is by a person: Remove, Remove all, or Forget this TV.
8. Rate limit: ten failed renewals a minute from one address block it for 5 minutes, as the control interface plan does.
9. Never logged: keys, nonces, signatures, tokens. Logs name the phone.
10. Only the Homeboard app pairs, and only from a scan.
11. Remove takes effect at once and ends that phone's live session. "Disconnect phones · new code" keeps its meaning;
    "Remove all paired phones" is added.
12. Plain HTTP stays (the control interface plan's Decision 3); the design does not depend on it, because no long-lived
    secret crosses the network.

Nothing is left for Will to decide in this plan. Remembering browser-only devices, and waking Homeboard when it is not in
front, are separate decisions, not needed here.

## Build plan

| Piece | Change |
| --- | --- |
| `PairingKeys` (phone, new) | Keystore wrapper behind an interface: create, sign, delete, per TV; a software key pair for JVM tests. |
| `ScreenApprovals` | Record `pairId` and the TV public key; the states above; renewal with the two-step challenge; Forget; address move by Cast addresses. Saved JSON never holds a token or a private key. |
| `ScreenFinder.merge` | The table in part 5. Play on a checking paired TV waits for the check's answer (guarded). |
| `StreamActivity` | Pair after `readLink`; ⋮ on paired rows with Edit this TV's dashboard and Forget this TV; the paired notice. A `homeboard://edit` link that renews and reopens the editor. |
| `PairedPhones` (TV, new) | The paired list in `paired-phones` preferences, the TV key, nonces, the cap. |
| `PhoneEditorSession` | Links a renewed session to its `pairId`, so Remove drops it. |
| `PhoneEditorServer` | `/api/pair-phone`, `/api/paired-session`, `/api/paired-forget`; rate limit. |
| `PhoneEditor` | Devices panel: paired phones with Remove and Remove all, the hint line, the paired notice. |
| Editor page (`assets/phone/`) | Accepts `#session=…` from the app, clears it, and offers Reconnect through the app when it lapses. |
| Strings | English and Thai for every row and panel line in the mockups. |
| Docs | [The how-to](../how-to/stream-from-phone.md): pairing, Remove, what "isn't open" means. [The phone widget editor plan](2026-11-17-phone-widget-editor.md) step 4: a note that paired phones renew. |

### As built (2026‑12‑19)

| Piece | Where | What it does |
| --- | --- | --- |
| `PairingCrypto` (new, shared) | phone and TV | The three signed context strings (`hb-pair-v1\|tv\|tvId\|phoneNonce\|tvNonce`, `hb-pair-v1\|phone\|tvId\|pairId\|tvNonce`, `hb-pair-v1\|unpaired\|tvId\|nonce`), nonces, P‑256 key parsing (any other curve is refused), signature checks. A field that could hold the separator is refused. |
| `PairingKeys` (new) | phone and TV | Android Keystore: P‑256, `PURPOSE_SIGN`, SHA‑256, StrongBox where the device has it, `setUnlockedDeviceRequired` for the phone's keys. Only the public half is ever read out. If the Keystore refuses StrongBox or "unlocked only" (a phone with no lock screen), it retries without that flag and logs which; it never falls back to a key outside the Keystore. `Software` is for JVM tests only. |
| `PairedPhones` (new) | TV | The `paired-phones` preferences (`pairId`, name, public key, paired, last used), the TV key `hb-tv-pairing`, single-use 30 s nonces (at most 64 outstanding), the cap of 8, the rate limit, and `onRemoved`, which ends the removed phone's session at once. |
| `PhoneEditorSession` | TV | `joinPaired` (a session for a phone that proved itself; it replaces any session the same pairing holds), `claimPairing` (only a session that scanned the code may pair, once), `pairedAs`, `pairIdOf`, `dropPaired`. |
| `PhoneEditorServer` | TV | `/api/pair-phone`, `/api/paired-session` (both steps), `/api/paired-forget`, behind the same Host and Origin checks. A 401 carries the TV's signature over the phone's nonce. |
| `PhoneEditor`, `MainActivity` | TV | The Devices panel (paired phones with Remove, connected devices with Disconnect, Remove all, Disconnect phones · new code, Back) with confirmations, the paired notice; TV panel buttons too long for one row are as wide as their words and wrap (`PanelButtons`). |
| `ScreenApprovals` | phone | States `CHECKING, READY, EXPIRED, NOT_OPEN, REMOVED, IDENTITY_CHANGED`. Pairs after a scan's session checks out; saves `pairId` and the TV key, never a token or a private key; renews a paired TV on start, when its session lapses, when a Cast screen appears, and with backoff while the page is in front (`tick`); tries Cast screens' addresses for a TV that moved; deletes the key only on a 401 the TV signed; Forget tells the TV with a session of its own, then deletes the key whatever the answer. |
| `ScreenFinder` | phone | `merge` follows the table in part 5; a paired TV being checked carries its Cast screen as `fallback`; `sameScreen` keeps a chosen screen chosen when its row turns from Cast to Homeboard or back; `target` plays through the fallback when the check has not answered. |
| `HomeboardScreen` | phone | A 403 during a stream to a paired TV renews the session and sends the request again, once. |
| `StreamActivity` | phone | Pairing keys and the phone's name (`Build.MODEL`); Play waits for the check's answer with a 5 s guard; ⋮ with Edit this TV's dashboard and Forget this TV; the paired and "8 phones" notices; `homeboard://edit?tvId=…`. |
| Editor page | `assets/phone/editor.js` | Takes `#session=…`, which the existing `replaceState` clears, and polls with it; when that session ends, **Reconnect** opens `intent://edit?tvId=…` in the app. |

## Verification

1. Test (phone, `PairingKeysTest`, `ScreenApprovalsTest`): a pairing saves `pairId` and the TV key, and the saved JSON
   holds no token and no private key; a new `ScreenApprovals` lists a paired TV as checking and reaches ready with no
   scan; 401 gives removed and deletes the key; a wrong TV signature gives different TV and sends no phone signature;
   refused and timed-out connections give not open.

   **PASS** (2026‑12‑19T00:35Z, `dev/container.sh run ./gradlew --no-daemon :app:testDebugUnitTest --tests …PairingKeysTest --tests …PairedPhonesTest --tests …PhoneEditorServerPairingTest --tests …ScreenApprovalsTest --tests …ScreenFinderTest --tests …StreamPageLooksTest --tests …PhoneEditorTest --tests …StreamApprovalLinkTest`, `BUILD SUCCESSFUL in 10m 31s`):

   ```
   PairingKeysTest: tests=4 failures=0 errors=0
      ok   aKeySignsAndOnlyItsSignatureChecksOut
      ok   aSignatureMadeForOneRoleNeverPassesForAnother
      ok   aDeletedKeyCannotSign
      ok   onlyP256PublicKeysAndPlainFieldsAreAccepted
   ScreenApprovalsTest: tests=21 failures=0 errors=0
      ok   aScanFromTheAppPairsAndOnlyPublicValuesAreSaved
      ok   aNewProcessListsAPairedTvAsCheckingAndReachesReadyWithNoScan
      ok   removedOnTheTvGivesRemovedAndDeletesTheKey
      ok   aWrongTvSignatureGivesDifferentTvAndSendsNoPhoneSignature
      ok   refusedAndTimedOutConnectionsGiveNotOpen
      ok   notOpenIsRetriedWithBackoffOnlyWhenTicked
      ok   aSessionThatLapsedDuringAStreamIsRenewed
      ok   forgetThisTvTellsTheTvAndDeletesTheKey
      ok   forgetThisTvWithTheTvAwayStillDeletesTheKey
      ok   aNinthPhoneIsToldAndKeepsNoKey
      (and the 11 earlier tests, all ok)
   ```

2. Test (TV, `PairedPhonesTest`): a good signature gives a session; an unknown `pairId`, a bad signature, a reused or
   31‑second-old nonce are refused; Remove ends the live session at once; the ninth pairing is refused and no paired
   phone is dropped; a pairing unused for a year still renews (no expiry).

   **PASS** (same run):

   ```
   PairedPhonesTest: tests=9 failures=0 errors=0
      ok   aGoodSignatureGivesASession
      ok   anUnknownPairingIsRefusedWithTheTvsSignature
      ok   aBadSignatureIsRefused
      ok   aNonceCannotBeReplayedNorUsedAfter30SecondsNorByAnotherPairing
      ok   removeEndsTheLiveSessionAtOnce
      ok   theNinthPhoneIsRefusedAndNoPairedPhoneIsDropped
      ok   aPairingUnusedForAYearStillRenews
      ok   whatTheTvKeepsIsPublic
      ok   tenFailuresAMinuteBlockTheEleventhForFiveMinutes
   ```

3. Test (`PhoneEditorServerPairingTest`): a renewed session can open the editor and apply a change, named by its
   device in the undo history; a browser session from a scan still lapses after 15 minutes idle; the rate limit blocks
   the eleventh failure in a minute.

   **PASS** (same run):

   ```
   PhoneEditorServerPairingTest: tests=7 failures=0 errors=0
      ok   aRenewedSessionOpensTheEditorAndItsChangeIsNamedByItsDevice
      ok   aBrowserSessionFromAScanStillLapsesAfter15MinutesIdle
      ok   theRateLimitBlocksTheEleventhFailureInAMinute
      ok   onlyAScanPairsAndEachScanPairsOnce
      ok   theNinthPhoneIsToldWhy
      ok   anUnknownPairingIs401WithTheTvsSignatureAndForgetDeletesIt
      ok   theNewEndpointsKeepTheOriginCheck
   PhoneEditorTest: tests=12 failures=0 errors=0   (the existing editor tests, unchanged)
   StreamApprovalLinkTest: tests=3 failures=0 errors=0
   ```

4. Regression test for Will's report (`ScreenFinderTest`): a paired TV whose session lapsed, with a Cast screen at its
   address, ends as a Homeboard row once renewal answers. It must fail on the current code (expired gives Cast).

   **PASS**, and seen failing on the old behaviour. With the pairing branch in `ScreenApprovals.remember` switched off
   (every remembered TV listed as expired, as before), 2026‑12‑19T00:56Z:

   ```
   ScreenFinderTest > aPairedTvWhoseSessionLapsedEndsAsAHomeboardRowOnceRenewalAnswers FAILED
       org.junit.ComparisonFailure: expected:<[homeboard:cast2]> but was:<[cast:pr]>
   BUILD FAILED in 2m 5s
   ```

   With the change: `ok   aPairedTvWhoseSessionLapsedEndsAsAHomeboardRowOnceRenewalAnswers` (the step 1 run).

5. Test (`ScreenFinderTest`): every row of the table in part 5, in both languages' strings.

   **PASS** (the step 1 run): `ok   everyRowOfThePlansTableInBothLanguages`, 10 rows, each checked against
   `StreamActivity.detail` in English and Thai.

6. Test: a TV that moved is found at a Cast screen's address and its address updated; a different TV there is not.

   **PASS** (the step 1 run): `ok   aTvThatMovedIsFoundAtACastAddressAndADifferentTvThereIsNot`.

7. `StreamPageLooksTest`: the four mocked phone states fit 384 × 790 dp and 390 × 763 dp, English and Thai.

   **PASS** (the step 1 run): `ok   pairedStatesFitThePhone`, `ok   pairedStatesFitAnIPhone12`; ⋮ only on states 1
   and 2. Drawings in `launcher/app/build/reports/stream-page/<lang>-<device>-paired-N.png`.

   ```
   paired screens, phone, en, state 1: needs 370 dp of 790      paired screens, phone, th, state 1: needs 374 dp of 790
   paired screens, phone, en, state 2: needs 376 dp of 790      paired screens, phone, th, state 2: needs 412 dp of 790
   paired screens, phone, en, state 3: needs 317 dp of 790      paired screens, phone, th, state 3: needs 326 dp of 790
   paired screens, phone, en, state 4: needs 314 dp of 790      paired screens, phone, th, state 4: needs 318 dp of 790
   paired screens, iphone12, en, state 1: needs 370 dp of 763   paired screens, iphone12, th, state 1: needs 374 dp of 763
   paired screens, iphone12, en, state 2: needs 378 dp of 763   paired screens, iphone12, th, state 2: needs 412 dp of 763
   paired screens, iphone12, en, state 3: needs 318 dp of 763   paired screens, iphone12, th, state 3: needs 326 dp of 763
   paired screens, iphone12, en, state 4: needs 314 dp of 763   paired screens, iphone12, th, state 4: needs 318 dp of 763
   ```

8. `task stream:check` and `task check` pass.

   **PASS**, both on `fa358c9` (0.1.364, main merged in).

   ```
   task check          BUILD SUCCESSFUL in 16m      total 1421 failed 0 skipped 2   (unit tests, then lintDebug)
     skipped MkvPreparationFixturesTest longFixturesWhenGenerated
     skipped StreamVideoHarnessTest twoReceiversFetchAndSeekRealVideoIndependently
   task stream:check   BUILD SUCCESSFUL in 2m 18s   total 336 failed 0 skipped 0
   ```

   Both skips were for generated video fixtures missing from the worktree; `stream:check` had its fixture and ran the second.
9. E2E from the host against Cast1 (`dev/paired-stream-e2e.cjs`, new): scan token from a fresh invitation, pair, drop
   the session (Disconnect phones · new code), renew silently, start a fixture video, Remove on the TV through a remote
   session, renewal answers 401.

   **Keystore EC check on Cast1: PASS** (`E2E_STEPS=pair E2E_DEVICE=chromecast-test-01 node dev/paired-stream-e2e.cjs`,
   install J‑248eaf9634fd of 0.1.351, remote session J‑11ecd1f71dd2): the Chromecast HD's Android Keystore makes and
   signs with a P‑256 key.

   ```
   2026-12-19T05:24:45Z remote session J-11ecd1f71dd2 on chromecast-test-01
   2026-12-19T05:25:10Z ok   scanned http://192.168.4.61:8765 and paired (TV e1562596-4bef-4c6e-9ba8-f4ceaa05d6eb); the TV's Keystore key is EC P-256 (prime256v1) and is pinned
   2026-12-19T05:25:10Z test pairing forgotten on the TV: 200
   RESULT: PASS
   ```

   **Full run on Cast1: PASS** (0.1.363, install J‑da38df2c8765, remote session J‑657cda361a8b; frames in
   `artifacts/paired-stream/chromecast-test-01/`). Two earlier runs failed in the script, not in pairing: J‑3c573677ac8f
   assumed where focus starts and opened the Rain widget, and J‑7c1e6e1aee14 read the dimmed code behind the open panel.
   The script now finds focus in the frames and reads only the panel.

   ```
   2026-12-19T07:29:17Z remote session J-657cda361a8b on chromecast-test-01
   2026-12-19T07:29:56Z ok   scanned http://192.168.4.61:8765 and paired (TV e1562596-4bef-4c6e-9ba8-f4ceaa05d6eb); the TV's Keystore key is EC P-256 (prime256v1) and is pinned
   2026-12-19T07:29:56Z ok   the same scan cannot pair a second time (403)
   2026-12-19T07:31:16Z ok   Disconnect phones · new code ended the session and changed the code
   2026-12-19T07:31:17Z ok   renewed with no scan: the TV's signature checked out, the session is approved for 15 minutes, as "Pairing e2e"
   2026-12-19T07:31:26Z ok   a renewal leaves the code on the top row as it was
   2026-12-19T07:31:37Z ok   the renewed session started the fixture video, and it plays
   2026-12-19T07:31:47Z ok   stopped; Home is back
   2026-12-19T07:33:25Z ok   Remove ended the paired session at once
   2026-12-19T07:33:25Z ok   the next renewal answers 401, signed by the TV
   RESULT: PASS
   ```

   The captures showed a fault the steps did not test: two labels in the Devices panel were cut. Buttons there are now as
   wide as their words and wrap, as in the mockup (`PanelButtons`, `PanelButtonsTest`, English and Thai).

   **Again on the merged build: PASS** (0.1.364, install J‑f0bec0def0ee, remote session J‑b4fda12a90a1). The Devices panel
   shows every label whole.

   ```
   2026-12-19T08:55:19Z remote session J-b4fda12a90a1 on chromecast-test-01
   2026-12-19T08:55:52Z ok   scanned http://192.168.4.61:8765 and paired (TV e1562596-4bef-4c6e-9ba8-f4ceaa05d6eb); the TV's Keystore key is EC P-256 (prime256v1) and is pinned
   2026-12-19T08:55:52Z ok   the same scan cannot pair a second time (403)
   2026-12-19T08:56:46Z ok   Disconnect phones · new code ended the session and changed the code
   2026-12-19T08:56:47Z ok   renewed with no scan: the TV's signature checked out, the session is approved for 15 minutes, as "Pairing e2e"
   2026-12-19T08:56:54Z ok   a renewal leaves the code on the top row as it was
   2026-12-19T08:57:04Z ok   the renewed session started the fixture video, and it plays
   2026-12-19T08:57:10Z ok   stopped; Home is back
   2026-12-19T08:58:17Z ok   Remove ended the paired session at once
   2026-12-19T08:58:17Z ok   the next renewal answers 401, signed by the TV
   RESULT: PASS
   ```

10. Pixel and Cast1: scan once in the app, force-close, wait 20 minutes, reopen: Cast1 reads "Homeboard · Connected" and
    the video plays in Homeboard's player (TV capture shows Homeboard, not the Default Media Receiver).
11. Pixel and Cast1 with Google TV's home in front: the row reads "Cast · Homeboard isn't open on this TV" and the video
    plays through Cast; open Homeboard, and the row turns Homeboard after the next Cast route change or backoff.
12. Pixel and Cast1: Edit this TV's dashboard opens the editor with no scan; a change shows on the TV and in its undo
    history under the Pixel's name.
13. Pixel and Cast1: Remove the Pixel on the TV; the phone's row reads "Removed on the TV…", plays through Cast; scan,
    and it is paired again.
14. A paired TV that announces no Cast, Homeboard not in front: the row cannot be chosen and says why. Forget this TV on
    the phone: the TV's Devices panel no longer lists the phone. Unit test (`ScreenFinderTest`), since no TV here is in
    that state any more.

    **PASS** (the `task check` run in step 8): `ScreenFinderTest`: tests=8 failures=0 errors=0, with
    `aPairedTvWithNoCastCannotBeChosenWhileHomeboardIsNotOpenAndForgetRemovesItFromTheTv`. Not seen on a device.

15. Steps 10–13 with the phone in Thai.

   **Steps 10–13 and 15: pending the Pixel.** They run on Cast1, after the volume and Dolby checks that have the Pixel
   first. Recipe:

   1. Install the same build on both: `task deploy DEVICE=phone-pixel-8-pro,chromecast-test-01`. Then
      `task chromecast:remote-start DEVICE=…` for each, and `task chromecast:remote-frame JOB=…` on both after every step.
   2. Step 10: Cast1 on Home (`remote-launch APP=homeboard-tv`). On the Pixel, the stream page → scan Cast1's code; the TV
      says "Pixel 8 Pro paired". Force-close the app, wait 20 minutes (the TV's session lapses at 15), reopen: the row
      reads "Homeboard · Connected". Play a video: Cast1's frame shows Homeboard's player.
   3. Step 11: Home on Cast1 until Google TV's home is in front. The row reads "Cast · Homeboard isn’t open on this TV" and
      Play goes through Cast. `remote-launch APP=homeboard-tv`: the row turns to Homeboard within 60 s.
   4. Step 12: ⋮ → Edit this TV's dashboard opens the editor with no scan. Change one widget setting and update: Cast1
      shows it, and its undo history names "Pixel 8 Pro". Undo it.
   5. Step 13: on Cast1, the code tile → Devices → Remove → Remove. The row reads "Cast · Removed on the TV…" and Play goes
      through Cast. Scan: paired again.
   6. Step 15: the Pixel in ไทย, then 10–13 again. Put the language back.
   7. Leave the Pixel paired with Cast1.

### Checklist

- [x] Tests: steps 1–7 and 14 written and passing; step 4 seen failing on the old code
- [x] Baseline failures: none. The last full check on main before the branch passed (`1efc866`, 0.1.349, 21 commits before the branch point); not run at the branch point itself
- [x] Generated files: mockups in the bundle, `.html` with same-name `.png` (`dev/plan-mockup-check.cjs`: PASS, 4 mockups, 2026‑12‑19)
- [ ] Real target: steps 10–13 and 15 on the Pixel with Cast1
- [ ] Evidence: step 9 has its job IDs and captures (`artifacts/paired-stream/chromecast-test-01/`); steps 10–13 and 15 wait for the Pixel
- [x] Shared state restored: test pairings removed from Cast1 (0.1.364 is left installed there); the Pixel's pairing with it kept, since Will wants it
- [x] Docs: this plan, [the how-to](../how-to/stream-from-phone.md), the remembered-TVs plan's merge rule, the phone widget editor plan's step 4
- [x] TODO: `[verify T3]` on the "Prefer Homeboard over Cast" item
- [x] Commits: `7ad49b7`, `20c428a`, `a491d55` and their merge to main
- [x] Cleanup: worktree, branch and scratch removed

**Not verified:**

- Steps 10–13 and 15: nothing has run on a real phone. The phone's Keystore key, the scan from the app, the ⋮ menu, the
  editor hand-off and the Thai rows are covered by unit tests with software keys only.
- Step 14 on a device: no TV here is without Cast any more.
- Cast2: 0.1.351 was installed there; no pairing check ran, because it is in personal use.
