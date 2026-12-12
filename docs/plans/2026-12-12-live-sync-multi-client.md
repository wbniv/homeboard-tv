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

### 4. One shared linear undo history, built from inverse operations

**Decided:** one history per TV, shared by every device and the TV remote. Each live change is one entry: who, what, a time and the **inverse operations**. **Undo** applies the latest entry's inverse as a new change (a new revision, so every device sees it) and moves the entry to a redo slot; **Redo** applies it again; any new change clears the redo slot. Twenty entries are kept (today's limit), stored with the rest of the TV's settings, so they survive a restart.

**Because** whole-state undo entries would, after one device undoes its change, wipe a different device's later change. With inverse operations, undoing "Resize Oscilloscope" while Tablet has since moved a different widget leaves Tablet's move alone. If the very field was changed again afterwards the undo skips that part and reports "Skipped Height: Tablet changed it since".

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
    T-->>P: saved, revision 44 (inverse of the latest entry)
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

## Verification steps

1. Two simulated clients (browser) and a fake TV: client A resizes a widget; client B shows it within 1.5 s with no tap.
2. The fake TV changes its own state (a remote edit): both clients show it within 1.5 s.
3. A and B change the same field 100 ms apart: the later value wins on all three; A sees "B changed it" and **Set** restores A's value as a new change.
4. A deletes a widget; B edits it a moment later: B's edit is refused, B shows the TV's state and the reason.
5. A goes offline, edits, returns: its change is sent once if the target exists and dropped with a reason if not; its page never shows an older state than the TV's.
6. Undo then Redo on A while B has changed a different widget: B's change survives; undoing a field B changed since reports "Skipped".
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
