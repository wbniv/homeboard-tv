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

## Verification steps

1. Two simulated clients (browser) and a fake TV: client A resizes a widget; client B shows it within 1.5 s with no tap.
2. The fake TV changes its own state (a remote edit): both clients show it within 1.5 s.
3. A and B change the same field 100 ms apart: the later value wins on all three; A sees "B changed it" and **Set** restores A's value as a new change.
4. A deletes a widget; B edits it a moment later: B's edit is refused, B shows the TV's state and the reason.
5. A goes offline, edits, returns: its change is sent once if the target exists and dropped with a reason if not; its page never shows an older state than the TV's.
6. Undo then Redo on A while B has changed a different widget: B's change survives; undoing a field B changed since reports "Skipped"; Undo on B takes back B's last change, not A's.
7. A 20-step slider drag creates one undo entry; the 21st change drops the oldest entry; the entries survive an app restart (JVM).
8. Five devices connect; the sixth is refused with a message; Disconnect on the TV drops one device and leaves the others.
9. An idle device is dropped after 15 minutes of no changes while the others continue; `/api/events` polling alone does not keep it alive.
10. On Cast1 with the Pixel and the tablet: edit from each, edit with the remote, undo from the TV; the TV never changes page; the screenshots are saved next to this plan.

## Risks

- **Two kinds of edits.** TV screens produce snapshots and phones produce operations, so undo entries have two forms. If the TV screens later emit operations too, the history becomes uniform; until then a TV entry can be undone only while it is the latest.
- **Long-poll on a weak Chromecast.** Five held requests are five threads on a small CPU. The cap of 5 and the 25 s hold are the controls; measure the thread count and the response time in Phase 5.
- **Open QR.** Decided above; revisit if the TV is ever on a network with strangers.
- **Edit storms.** Merging within 5 s and the debounce keep the log small; the event log is capped at 200.
- **Big surface.** `editor.js` is about 500 lines of draft logic that Phase 3 replaces; the grocery and noticeboard editors have their own state and need a quick check each.

## Proposed TODO lines

- [T4] **Phone editor: live sync, shared undo, several devices** — Will, 2026‑12‑12: "changes from editor and/or tv should be sync'ed to all others live. get rid of 'update tv' button. we need live updates with undo system instead. allow more than 1 phone/tablet/whatever to connect to same tv for simultaneous use". See [plan](docs/plans/2026-12-12-live-sync-multi-client.md).
