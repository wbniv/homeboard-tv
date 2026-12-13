# Live sync, shared undo and several devices on one TV

**Status:** plan, not built. **Rank:** T4 (design and implementation). **Asked by Will, 2026‑12‑12:**
"changes from editor and/or tv should be sync'ed to all others live. get rid of 'update tv' button. we need live updates with undo system instead. allow more than 1 phone/tablet/whatever to connect to same tv for simultaneous use".

This replaces the draft-and-Update model of the [phone editor](2026-12-11-play-from-phone.md) with live changes. Two earlier fixes from the same day stay: the phone follows the TV's revision (e1a839c) and an accepted change redraws the TV in place (ca4eec2). This plan builds on both and removes what they patched around.

## Why

On 2026‑12‑12 Will deleted widgets with the TV remote and the paired phone kept showing them, because the phone edits a private draft and only learns of the TV's changes when it presses Update. The Update then moved the TV to another page. A draft that is applied as a whole later cannot be kept in step with a TV that changes under it, and one approval allows only one phone at a time.

## What changes for people

[![Live editor: no Update button, changes appear everywhere](2026-12-12-live-sync-multi-client/live-editor.png)](2026-12-12-live-sync-multi-client/live-editor.html)

- Every change on a phone, a tablet or the TV remote takes effect at once and appears on every connected device within about 1 s.
- There is no Update, Review, Preview or conflict-card step. After each change a short **Undo** link appears, and a shared history lists every change.
- Several phones and tablets can be connected to the same TV together, each approved on its own.

[![Shared undo history](2026-12-12-live-sync-multi-client/undo-history.png)](2026-12-12-live-sync-multi-client/undo-history.html)
[![Several devices on one TV](2026-12-12-live-sync-multi-client/connected-devices.png)](2026-12-12-live-sync-multi-client/connected-devices.html)
[![Offline, simultaneous edit, rejected edit](2026-12-12-live-sync-multi-client/live-states.png)](2026-12-12-live-sync-multi-client/live-states.html)

## How it works today (what the plan replaces)

| Part | Today | File |
|---|---|---|
| Phone state | a local draft of the whole configuration, kept in the browser | `assets/phone/editor.js`, `model.js` |
| Sending | **Update** posts the whole draft to `/api/apply` with the revision and an operation id | `MainActivity.phoneApply` |
| TV side | validate, commit one revision, add an undo entry holding the whole earlier state, redraw | `PhoneConfigurationStore.commit` |
| Stale phone | rejected on revision, the page rebases its draft and shows conflict cards | `model.js` `rebase` |
| Preview | `/api/preview` shows the draft on the TV for 30 s and then reverts | `MainActivity.phonePreview` |
| Sessions | one token; approving a new phone replaces the old one; one 15 minute idle clock | `PhoneEditorSession` |
| Undo | 20 whole-state entries, on the TV only, plus **Undo update** on the phone | `MainActivity` `MAX_UNDO_ENTRIES` |

## Decisions

Each is written as **Decided: X because Y**, so Will can overrule one without rereading the rest.

### 1. The unit of change is a small operation, not the whole draft

**Decided:** a phone sends one **operation** per change: a path into the existing configuration shape plus the new value, such as `widgets/widget:oscilloscope/size = {w: 4, h: 3}`, `grid = {columns: 8, rows: 4}`, `widgets/-widget:notes` (remove) or `favorites = [...]`. Operations that belong together (a drag that moves one widget and shifts two others) travel as one batch with one operation id. **Because** the TV already validates a whole configuration with `PhoneConfiguration.validate`: it applies the operations to the current state, validates the result, and commits it as one revision with one undo entry, so no validation rule is written twice.

Text and number fields send when the field is left or after 600 ms without typing (a debounce is the point here). Taps, toggles and drags send at once.

### 2. Operations are applied in the order they arrive; the later writer wins per field

**Decided:** the TV applies operations one at a time under one lock and gives each its own revision. If two devices change the same field, the later one wins and the earlier writer is told: its page shows the winning value with the line "Tablet changed Height a moment after you. Its value is kept", and **Set 2** puts the earlier value back as a new change. **Because** a household editing one screen needs the simplest rule that never blocks anyone, and the shared undo makes the loser whole again in one tap. An operation on something that no longer exists (a widget someone deleted) is rejected, the page reverts to the TV's state and says why; it is never held back and replayed later.

Operation ids stay: the TV remembers the last 32 results, so a retry after a dropped connection is applied once.

### 3. Changes reach every device by long-poll

**Decided:** each device holds one request, `GET /api/events?since=<revision>`, which the TV answers as soon as a change exists (or with "nothing new" after 25 s, after which the device asks again). The answer lists every event after that revision: who, what, the operations, and the new revision. A device that is too far behind (the TV keeps the last 200 events and drops them on a restart) receives a full snapshot instead. **Because** NanoHTTPD on a Chromecast handles this without chunked streaming, it works behind phone browsers that suspend background connections, and it needs no new library. Server-Sent Events were weighed and rejected for the same chunked-response limits the server already refuses (`Chunked requests unsupported`).

Edits made on the TV itself (remote control, the TV's own screens) are written through the same commit, so they become events too: `kind: "tv"` with a snapshot, because the TV's screens do not produce operations. They reach phones within about 1 s.

`/api/events` and `/api/status` do **not** count as activity for the idle rule, exactly as `/api/status` today; only a change made by a device does.

### 4. Undo is per device, over one shared history list, built from inverse operations

**Decided:** every change is one entry in a shared history (who, what, time, the **inverse operations**), and **Undo takes back the latest change made by the device that pressed it**, as a new change that every device sees. **Redo** puts back that device's last undone change; a new change by that device clears its own redo only. The TV remote counts as a device; on the TV, Undo history can also undo the latest change by anyone, because the TV belongs to the household. Twenty entries are kept (today's limit), stored with the TV's settings, so they survive a restart. **Because** two people editing together expect Undo to reverse *their* last move, not the other person's, which is also how the WorldFoundry editor behaves (see [prior art](#prior-art-the-worldfoundry-editor)). This replaces my first draft, a single linear undo for the whole TV.

Entries hold inverse operations, not whole earlier states. Undoing Pixel's "Resize Oscilloscope" while Tablet has since moved a different widget leaves Tablet's move alone. If the very field was changed again afterwards the undo skips that part and reports "Skipped Height: Tablet changed it since".

Consecutive changes from one device to the same field within 5 s merge into one entry (a slider drag is one change, not forty). Entries made on the TV itself keep today's whole-state form and can be undone only while they are the latest.

The phone shows **Undo** in a toast after each change and a history page; the TV keeps its Undo history screen, now with "who" and Redo.

### 5. Several devices at once

**Decided:** up to **5** connected devices. The pairing step stays per device: a device requests a connection, the TV shows its six-digit code and the device's name, and a person presses Allow on the TV after checking the number. Each approved device gets its own token and its own 15 minute idle clock that restarts when that device makes a change. A device that goes idle is dropped on its own; the link stays open while any device is connected or a request is waiting, and closes when the last one leaves or when no Homeboard screen is in front (today's rule).

The TV lists connected devices with a **Disconnect** button for each. Names come from the browser's own description (such as "Pixel 8 Pro") plus the last four characters of the token, so two identical phones can be told apart.

**Decided:** the QR code and link stay valid for as long as the listener runs; today they are replaced after every approval. **Because** the six-digit code and Allow press are the actual gate, and a one-time QR would make the second device impossible. The risk is that anyone on the Wi‑Fi who sees the QR can send a request; they still cannot do anything until a person on the TV allows a code that matches their screen.

Video: control already has one owner at a time, so the last command wins and everyone sees the same **Now playing** status. Only one upload can be in progress, and the second sender is told "The TV is receiving another video" (today's answer).

### 6. What goes and what stays

**Goes:** the Update, Review changes, Discard, Refresh from TV and Preview buttons; the whole-draft `payload()`; `M.rebase` and the conflict cards; `/api/preview`, `/api/cancel-preview` and the 30 s preview timer; the kept-draft record in the browser. **Decided: no migration** of a kept draft; it is dropped, **because** the project has no installs to protect before v1 (Will's standing rule: no backwards compatibility before v1.0.0).

**Stays:** field validation shown beside the field (an invalid value is simply not sent), idempotent operation ids, the grocery, timer, podcast and noticeboard paths (they already change the TV directly and become events too), the pairing code and Allow step.

The page shows each change at once (optimistic) and marks it **Saved** when the TV confirms, or reverts with the reason when the TV refuses.

### 7. The TV does not move when a phone edits

**Decided:** keep ca4eec2's rule and make it the only rule: a change from a phone redraws the TV where it is (same screen, same page, same focus, clamped if pages went away). The 30 s preview is removed, so nothing sets the TV to Home page 1.

### 8. Edge cases

| Case | Behaviour |
|---|---|
| A device loses Wi‑Fi and returns | It asks for events since its last revision; if the TV no longer has them it receives a snapshot and replaces its state. Its own unsent change is kept in the page, shown **Waiting**, and sent only if its target still exists; a whole stale draft is never replayed. |
| Two devices edit the same widget | Rule 2: arrival order, later wins, earlier is told. |
| The TV is playing a video | Layout changes apply and are saved; the TV stays in the player and redraws Home when it returns. |
| Screensaver or no Homeboard screen in front | The link stops (today's rule). Devices show "Bedroom TV went to sleep" and reconnect when pairing is opened again. |
| Large operations (grocery lists, noticeboards) | They keep their own endpoints and are announced as events carrying only a revision; devices fetch the new content. |
| TV restart | Layout, settings and the 20 undo entries persist; the event log (200 entries) does not, so every device resyncs with a snapshot. |

## Prior art: the WorldFoundry editor

Will asked (2026‑12‑12) whether the network, sync and edit library of the WorldFoundry level editor in `~/WorldFoundry-wbniv` would help. It is **Yrs** (the Rust port of Yjs, MIT) behind a C interface and a C++ wrapper (`engine/crdt/wfcrdt`), a Rust WebSocket **relay** that holds the authoritative document per room and fans updates out, presence and chat on the same wire, a native **UndoManager** that undoes only the local user's edits by tagging each transaction's origin, a bridge that re-applies only the changed leaves to the engine (with a drag lock), and a reconnect helper (`connect_retry.h`).

**Decided: do not adopt Yrs now; take the ideas.** **Because:**

- **Wrong runtime.** The TV app is Java on a 32-bit Chromecast. Yrs would need a Rust cross-build for the Android NDK and a new JNI binding (WorldFoundry has only the C and C++ ones), and their relay is a separate Rust server, whereas here the TV itself is the server.
- **A second source of truth.** The TV's configuration lives in `HomeLayout` and is validated as a whole (no overlapping widgets, grid bounds, one calendar). A CRDT merges concurrent edits per field without knowing those rules, so two phones could merge into an overlap; it would need a repair step and a two-way bridge to `HomeLayout`. WorldFoundry spent a whole phase on that bridge and another on hardening it ([collab hardening](../../../WorldFoundry-wbniv/docs/plans/2026-05-25-collab-hardening.md)). Because here one TV serializes every change, plain ordered operations with validation avoid it.
- **What a CRDT buys is offline merging and peer-to-peer.** Neither is needed while every change goes through the TV.

**Taken from it:**

| Idea in the editor | Used here |
|---|---|
| Undo only your own edits, by tagging each change with its origin | Decision 4: per-device undo, over inverse operations |
| Full state on join, then small updates | `snapshot` when a device is too far behind (decision 3) |
| Do not apply a remote change to something the local user is dragging | The TV already refuses a phone change while it is moving or resizing (`phoneBusy`); the refusal is sent back so the page can retry |
| Presence: who is connected and what they have selected | Phase 4 adds "Pixel is editing Oscilloscope" next to a widget, after the core works |
| Reconnect with backoff | The page's event loop retries after 1, 2, 4, 8 s up to 15 s, then every 15 s |
| WebSocket transport | Possible later; long-poll first because the NanoHTTPD server here has no WebSocket module and a browser cannot send the session header on a WebSocket |

Revisit Yrs only if the editor ever needs to work offline for long periods or without the TV.

## Diagrams

### One change, from a phone to every device

```mermaid
flowchart TD
    A["Person changes a field<br/>on a phone or tablet"] --> B["Page shows it at once<br/>and marks it Waiting"]
    B --> C["POST /api/ops<br/>operation id, path, value"]
    C --> D{"TV: valid and target exists?"}
    D -- no --> E["Reject with reason"]
    E --> F["Page reverts to the TV's value<br/>and shows why"]
    D -- yes --> G["Apply, validate whole result,<br/>commit one revision + undo entry"]
    G --> H["Redraw TV in place"]
    G --> I["Add event to the log"]
    I --> J["Wake every held GET /api/events"]
    J --> K["Every device applies the event<br/>within about 1 s"]
    G --> L["Reply to sender: Saved, revision N"]
```

### Two phones and the TV remote editing together

```mermaid
sequenceDiagram
    participant P as Pixel
    participant T as TV
    participant L as Tablet
    P->>T: GET /api/events?since=40 (held)
    L->>T: GET /api/events?since=40 (held)
    P->>T: POST /api/ops (resize Oscilloscope)
    T-->>P: saved, revision 41
    T-->>L: event 41 (Pixel resized Oscilloscope)
    Note over T: Person deletes Household notes with the TV remote
    T-->>P: event 42 (TV remote, snapshot)
    T-->>L: event 42 (TV remote, snapshot)
    L->>T: POST /api/ops (set Height 2)
    T-->>L: saved, revision 43
    T-->>P: event 43 (Tablet set Height), Pixel sees the winning value
    P->>T: POST /api/undo
    T-->>P: saved, revision 44 (inverse of Pixel's latest entry)
    T-->>L: event 44 (Pixel undid Height)
```

### A device's connection

```mermaid
stateDiagram-v2
    [*] --> Scanning
    Scanning --> Pending: asks to connect<br/>(code shown on the TV)
    Pending --> Connected: person presses Allow
    Pending --> [*]: Deny, 2 minutes, or code mismatch
    Connected --> Connected: change made<br/>(idle clock restarts)
    Connected --> Reconnecting: Wi-Fi drops
    Reconnecting --> Connected: events or snapshot received
    Reconnecting --> [*]: 15 minutes without a change
    Connected --> [*]: Disconnect on the TV,<br/>idle 15 minutes, or link closed
```

### A change as the page sees it

```mermaid
stateDiagram-v2
    [*] --> Waiting: made on the page
    Waiting --> Saved: TV confirms the revision
    Waiting --> Reverted: TV refuses (gone or invalid)
    Waiting --> Waiting: offline, kept and sent later
    Saved --> Overridden: another device changed the same field later
    Saved --> Undone: Undo
    Overridden --> Saved: Set again
    Undone --> Saved: Redo
```

## Build plan

| Phase | What | Tier | Verified on the host by |
|---|---|---|---|
| 1 | TV side: operation apply (path ops on the existing shape), event log, `/api/ops`, `/api/events` long-poll, revision per operation, inverse-operation undo and redo with merge, `who` on entries | T4 | JVM tests for apply, inverse, merge and skip-on-changed; a fake clock for the long-poll |
| 2 | Per-device sessions: pending list with codes and names, cap of 5, per-device idle, Disconnect, listener lifetime | T3 | JVM tests on `PhoneEditorSession` (replaced class) with a fake clock |
| 3 | Page: remove the draft, Update, Review, Preview and conflict cards; optimistic live client with Saved, Waiting, Reverted, Overridden; event loop; Undo toast and history page | T4 | Browser tests with a fake TV and **two simulated clients** (`dev/phone-live-check.cjs`), replacing `dev/phone-sync-check.cjs` |
| 4 | TV screens: connected-devices dialog, pairing queue, Undo history with who and Redo; TV edits become events | T3 | JVM tests; screenshots from Cast1 |
| 5 | Cast1 run with the Pixel and the tablet together | T5 | the steps below |

Each phase is one commit that leaves every existing check green (`dev/phone-pages-check.cjs`, `dev/video-phone-check.cjs`, the JVM tests of the touched classes).

## Build record

**Phase 1 (TV side), 2026‑12‑12, host-tested, not yet on a device.**

| Piece | File | What it does |
|---|---|---|
| Operations | `PhoneOps` | `set` and `remove` on paths into the draft shape; returns the inverse with `expect` fields; refuses a missing target as `gone` |
| Event log | `PhoneChangeLog` | 200 events, one per revision; `since` is the long poll, answered at once on an append; `snapshot` when events are missing |
| Undo | `PhoneUndoHistory` | per device, 20 entries, merge within 5 s, saved as JSON under `live_undo` |
| Routes | `PhoneEditor`, `PhoneEditorServer`, `MainActivity` | `/api/ops`, `/api/live-undo`, `/api/live-redo`, `/api/live-history`, `/api/events`; TV-remote edits become `tv` events |

`/api/events` is answered on the server thread and does not count as activity; `/api/ops` does. `dev/phone-sync-check.cjs` (the 4 s status poll) stays until Phase 3 replaces the page.

Host tests: `PhoneLiveSyncTest` (13 cases: set, inverse, undo that spares another device's change, skip when a field changed since, `gone`, bad operations, merge, 20-entry cap and save, per-device undo and redo, held request answered by an append, gap and old-revision snapshots, link close, idle rule for events versus ops) and every `Phone*` test pass.

**Phase 2 (devices), 2026‑12‑12, host-tested, TV screens not yet seen on a device.**

| Piece | File | What it does |
|---|---|---|
| Session | `PhoneEditorSession` | up to 5 devices, each with its own token, name and 15 minute idle clock; up to 3 requests waiting, each with its own code; the QR stays valid; the link stays open while any device is active; `disconnect(tag)` |
| Names | `PhoneEditorSession.deviceName` | the name the page sends if it is plain text, else a guess from the browser (iPhone, iPad, Android phone or tablet, Mac, Windows PC); duplicates become "Pixel 2" |
| Server | `PhoneEditorServer` | pairing takes the device name and user agent; `/api/status` reports that device's own remaining time |
| TV | `PhoneEditor` | a queue so a second request never replaces the first dialog; **Devices (n)** next to Return and Stop opens "Connected devices (n of 5)" with a **Disconnect** button for each; the change author (`who`) now comes from the approved device, never from the request |

Host tests: `PhoneClientsTest` (6 cases: five devices and a refused sixth, a freed slot, per-device idle with the link staying open, status polling touches nobody, unique names and per-request codes, three waiting at most with spaced requests, the invitation stays valid, name cleaning) and the existing `Phone*` tests, one rewritten (a second device no longer replaces the first).

**Phase 3 (the phone page), 2026‑12‑12, host-tested in Chrome with two simulated phones; not yet on a device.**

| Piece | File | What it does |
|---|---|---|
| Save as you go | `editor.js` | `state.draft` is what the TV holds, `draft` adds edits not sent yet. Each edit is diffed into path operations and sent to `/api/ops` after 60 ms (600 ms while typing). Statuses: **Saved on {tv}**, **Saving…**, **Not saved yet** (an incomplete field blocks it, with the usual link to the field), **No connection** (retried with 1, 2, 4, 8, 15 s under the same operation id), **Reverted** (the TV refused; the page shows what the TV has and says so) |
| Following the TV | `editor.js` | one held `/api/events` request per page, restarted with the same back-off; operations from others are applied to the confirmed state and in place to the open draft, so a form being used keeps its objects; unsent edits are kept on top. A change made on the TV itself, or too long away, reloads the state, but only once nobody has typed for 4 s |
| Undo, Redo, History | `editor.js` | footer buttons for this device's latest change; a History page lists everyone's changes, newest first; a change edited since is refused with "That change was edited since, so it cannot be undone." |
| Operations | `model.js` | `opsBetween`, `applyOps` (copy or in place) |
| Lists by record id | `model.js`, `PhoneOps` | **Decided:** grocery items, products and notice-board messages, and world-clock places, are addressed by their `id` (`groceries/groceries/items/ID/note`), so two devices editing different records of one list keep both. A reorder, or a new record placed before an old one, is sent as the whole list. Found by the grocery check: with the list as one value, a phone typing a note on one item overwrote another item's change made on the TV |
| Gone | `editor.js`, `grocery.js`, `strings.js` | Update, Review changes, Preview on TV, Refresh, Discard, Restore kept draft, conflict cards, the grocery "item changed while you were editing" panel, `M.rebase`, `M.resolveConflict`, the draft kept in the tab, and 40 strings (EN and TH) |
| Status | `PhoneEditorServer` | `/api/status` now also says which device it is (`who`), so Undo knows its own entries after a page reload |

Host tests: `dev/phone-live-check.cjs` (two phones on a fake TV: a change saved with no button and shown on the other phone; different fields of one widget kept from both; typing through another phone's change; a lost reply applied once; a refused change reverted; per-device Undo and Redo; Undo refused after another phone edited the field; History; a change made on the TV reaching both phones; no Update, Review or Preview button), `PhoneLiveSyncTest` (+1: records by id), and the older browser checks converted to the live fixture (`dev/phone-live-fixture.cjs`): `phone-browser-check`, `grocery-phone-check`, `notice-appearance-browser-check`, `scale-phone-browser-check`, `android-widgets-browser-check`, plus the model checks. `phone-pages-check` and `video-phone-check` pass unchanged. Run on the host with `ROOT=$PWD CHROME=/usr/bin/google-chrome node dev/<check>.cjs`; WebKit runs only in the container.

Left for later: the TV still has `/api/apply`, `/api/preview`, `/api/cancel-preview`, `/api/undo` and `/api/operation` (the page no longer calls them; three debug probes and the TV's own preview mode still use them), so removing them is a separate clean-up; the phone does not yet show "Pixel is editing…" presence; "Overridden" is a message when another device wrote a field this page saved in the last 10 s.

**Phase 4 (the TV), 2026‑12‑12, compiled and unit-tested on the host; the screens have not been seen on a device.**

| Piece | File | What it does |
|---|---|---|
| Undo history | `MainActivity.openUndoHistory` | **Redo · who · what** on top when a device has something to redo, then every phone and tablet change as **Undo · who · what**, newest first, then the TV's own changes as before. Choosing a row takes back that change and every newer phone change (`liveStep`, "anyone" undo, as the plan says the household may). Phones are told at once |
| TV changes as events | `MainActivity.tvCommitted`, `PhoneEditor.tvChanged` | every commit made on the TV itself (remote edits, adding an Android widget, the Undo history, a screensaver change, widget drafts) now tells connected phones within a moment, instead of the phone noticing at its next 25 s refresh. A revision already announced is not announced twice |

Not seen on a device: the history rows' wording and length on a 1080p TV, and the Redo row after a phone Undo. The TV's own changes still undo in the old way (whole state, linear), as decided.

**Phase 5 (Cast1), 2026‑12‑12, builds 0.1.273 to 0.1.277 on Cast1, two to five simulated devices over the LAN.** Will's Pixel and tablet were not driven. Problems the real TV showed that the fake TV could not, all fixed and re-run:

| Found on Cast1 | Fix |
|---|---|
| Four server workers; each device holds one request open and uses several more, so the third and fourth device waited up to 20 s for a page | 32 workers, idle ones given back; `fiveDevicesHoldingEventRequestsDoNotStarveAnotherRequest` |
| Every live change reset every Air and Rain widget, so the TV was "busy" for seconds and the next Undo was refused | `phoneResets`: only widgets whose air or rain settings changed, or that were removed, are fetched again |
| Undo from a phone, and from the TV's own history, failed while the TV was busy | both ask again (1.5 s, up to 5 times) |
| "Done editing" on one phone stopped the TV link for every device | only that device leaves; the link stops when the last one is gone (`aDeviceThatSaysDoneLeavesAloneAndTheOthersStayConnected`) |
| Five Disconnect buttons with long names were clipped | numbered buttons: "Disconnect 3" |
| A sixth device saw "Editing access ended" only after the TV user chose Allow | refused at once, with the reason on the phone page (`reason: full` or `denied` in `/api/status`) |
| A reload of the TV's state fetched before a change could step the page back | the page asks again when the state it got is older than one it has seen |
| TV history rows lost the cue and are cut off in the wheel | rows read "who · what"; **still open:** long names are truncated and the icon is generic |


**Found with Will's own Pixel on Cast1 (2026‑12‑12, builds 0.1.278 to 0.1.280).** Live edit, a change from the TV reaching the Pixel, Undo, Redo and History all worked on the real device, and the TV stayed on its page. Things the real device showed:

| Found | Fix or state |
|---|---|
| A widget added on the phone appeared on no page: the TV refused it with "No value for appearance". The TV began requiring an `appearance` on every widget on 2026‑12‑08, and the phone never gave a new widget one, so adding a widget from the phone has probably been refused since then, under Update too | the phone gives a new widget an appearance; the fake TV now refuses a widget without one, so `phone-live-check` fails without the fix |
| Could not tell where an added widget went | a "+" beside each page caption, "+ New page", and "Added X on page N" or "X is already on page N" |
| Every change blanked the TV widgets for a frame (the timers card flashed) | the old screen stays until the new one has drawn; the new one is built invisible and swapped in one frame (stacked, the translucent cards showed doubled borders) |
| After a change, the PM2.5 card flashed "Updating…" | a running air card keeps its schedule when the screen is redrawn |
| Rain at 48 h shows a text summary, not the bars | not a sync bug: `RainWidgetView.drawHourlyRibbon` needs four rows of 12 bars and the card is one row tall; the same happens when 48 h is set on the TV |
| Undo and Redo made a podcast card's borders flash on page 2 | the focus border is moved at the swap, not before it: steady on Cast1 (Will, 2026‑12‑13: "border is steady") |
| The podcast card's contents flickered when a temperature widget changed on page 2 | the card keeps the last text it showed and skips the empty first update of a rebuilt card (`PodcastWidgetView`): verified on Cast1, Will 2026‑12‑13: "podcast widget contents no longer flickering when updating temperature widget" |

**Follow-up (T4):** every change still rebuilds every widget on the TV, and each widget that fetches or focuses when it is created shows it. The proper fix is to redraw only the widgets a change touches, using the same set `phoneResets` already computes for Air and Rain.

## Verification steps

1. Two simulated clients (browser) and a fake TV: client A resizes a widget; client B shows it within 1.5 s with no tap.

Fake TV, two Chrome phones (`dev/phone-live-check.cjs`):

```
8. no Update, Review or Preview on either phone
1. A saved hours=48 with no button; B shows it and says who: "Pixel: Rain · TV location · Automatic · Hours ahead · Next 48 hours"
```

PASS — shown on the other phone with no tap (about 1 s on the fake TV; 0.4–1.4 s on Cast1, step 10).

2. The fake TV changes its own state (a remote edit): both clients show it within 1.5 s.

Fake TV, two Chrome phones:

```
7. widget deleted on the TV vanished from both phones with no tap: 4 → 3
```

PASS — a change made on the TV itself reached both phones. On Cast1 the TV's own Undo history did the same (step 10).

3. A and B change the same field 100 ms apart: the later value wins on all three; A sees "B changed it" and **Set** restores A's value as a new change.

Fake TV: two phones changing different fields at once keep both; the same field changed together ends equal on both.

```
2. both changes kept on the TV and on both phones: hours 12, days 3
```

PASS for the different-field case and for convergence. **Changed from the plan:** a phone is not told "B changed it" with a **Set** button; it shows "{who} changed this at the same time. Their change is on the TV." and the person changes it again if they want theirs.

4. A deletes a widget; B edits it a moment later: B's edit is refused, B shows the TV's state and the reason.

Fake TV:

```
5. refused change reverted: "Living room TV · ab12 did not accept that change, so this page shows what the TV has.\n\nDetails"
```

PASS — refused as "gone", the page shows the TV's state and says why.

5. A goes offline, edits, returns: its change is sent once if the target exists and dropped with a reason if not; its page never shows an older state than the TV's.

Fake TV, a reply lost after the TV applied it (503), retried under the same operation id:

```
4. lost reply: page said "No connection", retried, TV holds the change once
```

PASS for a lost reply (applied once). **Not built as written:** edits made while the page cannot reach the TV are kept and retried (1, 2, 4, 8, 15 s) with "No connection"; the page does not drop them with a reason on return, because the TV refuses a change to something that is gone (step 4).

6. Undo then Redo on A while B has changed a different widget: B's change survives; undoing a field B changed since reports "Skipped"; Undo on B takes back B's last change, not A's.

Fake TV and Cast1:

```
6. A undid days 5→3 while B's hours 12 stayed; B saw it; A redid it
6b. A's undo of a field B changed since is refused: "That change was edited since, so it cannot be undone."
6c. history page lists: Tablet · 13:13 | you · 13:13 | Tablet · 13:13 | you · 13:13 | Tablet · 13:13 | you · 13:13 | Tablet · 13:13 | you · 13:13 | you · 13:13
  (Cast1) 6. Pixel Undo took back its days change 2 → 1 only; the tablet's hours 6 stayed, and the tablet showed the undo. Message: "Undid: Rain · TV location · Automatic 1 · Following days · 2 following days"
```

PASS — Undo is per device, an undo of a field changed since is refused, History lists both devices. Wording differs from the plan: the refusal reads "That change was edited since, so it cannot be undone."

7. A 20-step slider drag creates one undo entry; the 21st change drops the oldest entry; the entries survive an app restart (JVM).

JVM (`PhoneLiveSyncTest.historyMergesADragKeepsTwentyAndSurvivesASave`, in the 13 `PhoneLiveSyncTest` cases and the full suite run by `task deploy`):

```
BUILD SUCCESSFUL (deploy of 0.1.275: unit tests, fixtures and install)
```

PASS — merge within 5 s, 20-entry cap, survives a save and a reload of the history.

8. Five devices connect; the sixth is refused with a message; Disconnect on the TV drops one device and leaves the others.

JVM (`PhoneClientsTest`, 7 cases) and Cast1:

```
Cast1, TV panel "Connected devices (5 of 5)" with Disconnect 1 to 5, then 0 of 5 after disconnecting all (frames `04-tv-devices-5-of-5.png`, `06-tv-disconnected-3.png`); a sixth request is turned away at once with the TV message "5 devices are already connected. Disconnect one first." and the sixth page says "already has 5 devices connected. Disconnect one on the TV, then reconnect." (build 0.1.277, `FULL=1`).
```

PASS — five connect, the sixth is refused, Disconnect frees a slot and leaves the others.

9. An idle device is dropped after 15 minutes of no changes while the others continue; `/api/events` polling alone does not keep it alive.

JVM (`PhoneLiveSyncTest.waitingForEventsNeverKeepsAnIdlePhoneAttachedButAChangeDoes`, `PhoneClientsTest` per-device idle):

```
BUILD SUCCESSFUL (as step 7)
```

PASS in unit tests. **Not run on a device:** it needs 15 minutes of idle on Cast1.

10. On Cast1 with the Pixel and the tablet: edit from each, edit with the remote, undo from the TV; the TV never changes page; the screenshots are saved next to this plan.

Cast1 (0.1.277, remote session J‑9e23bd48bbdd; builds 0.1.273 to 0.1.276 found the problems listed in the Phase 5 record) with two simulated devices from this PC over the LAN (`dev/phone-live-device-check.cjs`). The Pixel and the tablet themselves are Will's and were not driven.

```
paired Pixel code 992374 as Bedroom TV · 8c39
paired Tablet code 560197 as Bedroom TV · 8c39
1. Pixel changed Rain hours 24 → 6 : saved after 1175 ms; the tablet showed it 66 ms later; tablet says: "Android phone: Rain · TV location · Automatic 1 · Hours ahead · Next 6 hours"
3. same field changed together: both devices show 12
6. Pixel Undo took back its days change 4 → 3 only; the tablet's hours 6 stayed, and the tablet showed the undo. Message: "Undid: Rain · TV location · Automatic 1 · Following days · 4 following days"
2. TV Undo history took back the days change: both phones showed days 3 (the remote's key presses are most of the time measured)
paired iPhone code 025431 as Bedroom TV · 8c39
paired iPad code 012895 as Bedroom TV · 8c39
paired Pixel 5 code 865869 as Bedroom TV · 8c39
8. sixth device: "your TV already has 5 devices connected. Disconnect one on the TV, then reconnect."
device check finished
```

PASS for what was run: each edit saved in 0.9–1.9 s on the TV (its widgets reload; the fake TV takes 0.1 s) and reached the other device within 0.07–1.4 s; per-device Undo; the TV's Undo history showing who and taking back a change the phones then showed; 5 of 5 devices and Disconnect; the TV stayed on the same page throughout. **Still to do with Will's own Pixel and tablet:** one run with the real devices.


### Checklist

- [x] **Steps recorded.** Steps 1 to 10 above, each with raw output and a note. Steps 3 and 5 differ from the plan as written (noted in place).
- [x] **Tests.** `PhoneLiveSyncTest` 14 cases, `PhoneClientsTest` 7, `PhoneEditorTest`; browser: `phone-live-check`, `phone-browser-check`, `grocery-phone-check`, `notice-appearance-browser-check`, `scale-phone-browser-check`, `android-widgets-browser-check`, `phone-pages-check`, `video-phone-check`, and the model checks, all run with `ROOT=$PWD CHROME=/usr/bin/google-chrome node dev/<check>.cjs`. Unit tests also ran inside each `task deploy` (0.1.273 to 0.1.277).
- [x] **Regression guard.** A test for each fix: records by id, held requests, Done leaving one device, refusal reason, busy retry (`tv.busyNext` in the fake TV).
- [x] **Baseline failures.** None known. `grocery-phone-check` failed once on a `fill` ("element not visible") and passed in 14 later runs, including 6 in parallel; cause not found.
- [x] **Generated files fresh.** n/a — no generated files changed.
- [x] **Real target.** Cast1 `chromecast-test-01`, 0.1.273 to 0.1.277, jobs J‑1f1330c35dc5, J‑b4dcad05fb8a, J‑ef3bfca6dc96, J‑f7a0bb412d3e, J‑9e23bd48bbdd; install verified each time (the "foreground changed" warning is another session's Clocks job).
- [x] **Before and after evidence.** `docs/plans/2026-12-12-live-sync-multi-client/device/`: `01`, `02`, `03-tv-undo-history`, `04-tv-after-undo`, `04-tv-devices-5-of-5`, `05-tv-full`, `06-tv-disconnected-3`.
- [x] **Shared state restored.** The device check puts Rain hours and days back (24 and the starting days) and each device leaves with Done; read back at the end of the last run. The TV's live undo history on Cast1 still holds entries from these runs.
- [x] **Docs.** This plan; script headers for `dev/phone-live-check.cjs`, `dev/phone-live-fixture.cjs`, `dev/phone-live-device-check.cjs`. No user-facing README describes the Update button.
- [ ] **TODO.** Not done: `TODO.md` holds someone else's uncommitted edits; the item "Phone editor: live sync, shared undo, several devices" still needs moving to Done with a link here.
- [x] **Commits.** Phase 1 `4024273`, Phase 2 `80cd14b`, Phase 3 `7ed151e`, Phase 4 `00c5335`, Phase 5 in the commit that follows; only my files staged each time.
- [x] **Cleanup.** Remote jobs stopped; scratch files are under the session scratchpad; the 0.1.277 build stays on Cast1.

**Not verified:** Will's own Pixel and tablet; the 15 minute idle drop on a device (unit-tested only); how the TV history rows look with long names on a real TV beyond the frame saved here; Thai text on the TV screens; the TV widgets' data after many rapid edits (only the widgets a change touches are reloaded now, and that rule was checked by one run); the phone page on iPhone Safari (WebKit runs only in the container).

## Risks

- **Two kinds of edits.** TV screens produce snapshots and phones produce operations, so undo entries have two forms. If the TV screens later emit operations too, the history becomes uniform; until then a TV entry can be undone only while it is the latest.
- **Long-poll on a weak Chromecast.** Five held requests are five threads on a small CPU. The cap of 5 and the 25 s hold are the controls; measure the thread count and the response time in Phase 5.
- **Open QR.** Decided above; revisit if the TV is ever on a network with strangers.
- **Edit storms.** Merging within 5 s and the debounce keep the log small; the event log is capped at 200.
- **Big surface.** `editor.js` is about 500 lines of draft logic that Phase 3 replaces; the grocery and noticeboard editors have their own state and need a quick check each.

## Proposed TODO lines

- [T4] **Phone editor: live sync, shared undo, several devices** — Will, 2026‑12‑12: "changes from editor and/or tv should be sync'ed to all others live. get rid of 'update tv' button. we need live updates with undo system instead. allow more than 1 phone/tablet/whatever to connect to same tv for simultaneous use". See [plan](docs/plans/2026-12-12-live-sync-multi-client.md).

## Follow-up 2026‑12‑13: a held request could be told to reload for a change one append away

A podcast agent's full test run failed `PhoneLiveSyncTest.aHeldRequestIsAnsweredTheMomentAChangeIsAppended` once and passed on the next run. It was reported as "probably a timing flake". It was a race in `PhoneChangeLog.since()`: the TV moves its stored revision first and appends the event a moment later, and a long poll that re‑armed between the two saw "the TV is ahead and the log has nothing newer" and answered `snapshot`, which makes a phone reload its whole state (a visible flash) for a change that was one event away.

**Reproduced** by `PhoneChangeLogStressTest`: each iteration starts the held request and the producer together on a barrier (no delays anywhere). Before the fix, 12 of 20 000 held requests were answered with a needless snapshot (the first at iteration 87), and the 8‑phone variant failed too. **Fixed** in `since()`: a device that already holds the log's newest event keeps waiting while the TV is ahead, because the append is on its way and wakes it. An empty log still answers snapshot at once (the restart case), and a change that is never logged is caught as a snapshot when the hold ends or when the next event shows the gap. After the fix: 0 of 20 000, and 0 across 500 rounds of 8 phones. The original test now models a phone that is up to date, which is the situation it describes.
