# The phone page, redesigned: navigation, a Play page with a VTR and scrubber, drag and drop

**Status: plan for review, 2026‑12‑13.** The native app's half of stage 1 is built (below); the web page's redesign needs Will's go‑ahead on the direction and the stage order.

## Why

Will, 2026‑12‑13: "i want you to add more than the stop button (and change it to vtr stop icon). i want a full vtr and scrubber on the phone display", then "the whole phone page needs functional and visual redesigns". Earlier the same day: "oh phone editor, widgets should be drag and dropable" (agreed, see [the live‑sync plan](2026-12-12-live-sync-multi-client.md)), and a real test of streaming where tapping Stop streaming left the video playing on the TV.

## What is wrong today

[![The phone page today: overview, Play, Arrange, a widget](2026-12-13-phone-page-redesign/phone-today.png)](2026-12-13-phone-page-redesign/phone-today.png)

Left to right: the dashboard overview, Play on the TV, Arrange dashboard, and a widget's settings. Seen in these four screens:

- **No navigation.** Only a Back link. Play and Arrange are reached from buttons inside other pages.
- **The bottom bar covers the list.** "Saved on Living room TV · ab12 · Undo · History" sits over the content, and the text of the card behind it shows through.
- **The same facts twice.** "Connected" under every heading and again in the bar; the dashboard map on both the overview and Arrange.
- **Headings that repeat the summary.** The page title of a widget is "Rain · TV location · Automatic".
- **Play has no controls.** Nothing says what the TV is playing, and nothing pauses, stops or seeks it. (The phone can already pause and stop through the TV's video control, but no screen shows it.)
- **Stop did not stop.** In the streaming test, Stop streaming closed the phone's file server and never told the TV, so the video kept playing from its buffer.
- **Drag and drop does not exist.** A card moves only through a select‑then‑handle flow on one page.

## What changes for people

[![The proposed phone page: Dashboard, Play with a VTR, a widget](2026-12-13-phone-page-redesign/phone-redesign.png)](2026-12-13-phone-page-redesign/phone-redesign.html)

On every screen: one **app bar** (the TV's name, a connection dot, and Undo, Redo and History as icons) replaces the heading, the "Connected" line and the bottom bar, so nothing covers the content. The app bar says "Saved" only while saving, and says what is wrong when the TV cannot be reached, because a permanent "Saved just now" is noise (see the review below). One **tab bar** at the bottom with three tabs: Dashboard, Play and Devices. Apps, favorites and shortcuts are a row at the foot of the Dashboard, and adding a widget is the "+ Add" beside each page's title, since an action is not a place.

1. **The TV's top bar is a chip,** not a section of its own.
2. **Dashboard is a page carousel with a live map.** Swipe between TV pages. Drag a card to move it, drop it on another card to swap, or on the page dots to send it to another page. "+ Add" sits beside the page title and adds to that page.
3. **Play shows what the TV is playing,** with the title and where it comes from (for a stream: "from this phone · 115 MB sent · screen can be off").
4. **A scrubber.** Drag to seek: the target time shows while dragging and is applied on release. Elapsed and remaining time beside it.
5. **A VTR row:** ■ stop (ends the TV's playback and the stream), ◀◀ back 10 s, ▶ or ❚❚ in the largest button, ▶▶ forward 30 s. Stop uses the VTR stop square.
6. **Widget settings** are titled with the widget's name only. Few‑choice settings are segmented buttons, numbers are steppers, sub‑pages are rows with a chevron, and the one dangerous action (Remove) comes last.

The states that do not show in the first mockup:

[![Stopped with Resume, a removed card with Undo, and the TV unreachable](2026-12-13-phone-page-redesign/phone-states.png)](2026-12-13-phone-page-redesign/phone-states.html)

7. **Stop is reversible.** After Stop, the card says "Stopped at 12:04 of 45:25" with **Resume from 12:04** and Start over, so an accidental Stop costs one tap. Stop is smaller than the playback keys and set apart from them.
8. **Removing a card does not ask.** It goes at once and a toast offers **Undo** for a few seconds (the Undo and Redo icons in the app bar keep working after).
9. **When the TV cannot be reached,** the app bar turns amber and says so, a banner says changes are kept on the phone and will be sent, the controls dim, and **Try again now** is the one button.

The native app's stream screen gets the same VTR and scrubber, because it is where you land after choosing a video.

## Review against Alan Cooper's principles

Asked for by Will on 2026‑12‑13 ("what does alan cooper think?"). This is my reading of his published ideas (mainly *About Face* and goal‑directed design), not anything he said about this plan. It changed the plan in seven places:

| Principle | What it changed |
| --- | --- |
| Design for the situation: a remote control is picked up, pressed and put down | The page opens on **Play** when the TV is playing, and otherwise on the last tab and page used. |
| Navigation is overhead | Four tabs became three. "Add" (an action) and "More" (a junk drawer) went. |
| Keep dangerous controls away from common ones, and make them reversible | Stop is smaller, set apart, and followed by **Resume** (mockup state 7). |
| Report exceptions, not normal conditions | "Saved" shows only while saving or when something is wrong (state 9). |
| Don't ask, undo | Removing a card has no confirmation and a few seconds of Undo (state 8). |
| Direct manipulation needs a non‑drag route | "Move to another page" stays as a row next to drag and drop. |
| Design for a named person | If someone else in the household casts a video, Play and its Stream button are all they need to find. |

## How

```mermaid
sequenceDiagram
  participant P as Phone page or app
  participant T as TV phone editor
  participant V as TV player
  loop every second while Play is showing
    P->>T: video-status
    T->>V: read position, length, playing
    T-->>P: title, positionMs, lengthMs, playing
  end
  P->>T: video-control seek (positionMs)
  T->>V: seek
  P->>T: video-control stop
  T->>V: close the player
  P->>P: app only: stop serving the file
```

| Piece | Change |
| --- | --- |
| TV: `video-control` | New actions `seek` (absolute `positionMs`) and `skip` (relative `deltaMs`), next to `pause`, `play` and `stop`. `NowPlaying.Player` gains `seek`. Status already carries title, position, length and playing. |
| Phone page | New shell (app bar, tab bar), a Play page built from the status poll, and the scrubber and VTR row. Polling slows to every 5 s while the tab is hidden. |
| Native stream screen | The same status poll and VTR row. Stop sends the TV a stop first, only when the TV's title matches the file being served, then ends the service. |
| Layout and styles | `editor.js`, `editor.css`, `strings.js` (English and Thai). The bottom action bar goes away. |

## Stages

1. **Shell and Play:** app bar, tab bar, the Play page with now‑playing, scrubber and VTR, opening on Play when the TV is playing, the TV's seek and skip, the Stop fix, and the native app's VTR. Built first: it is what was asked for and it removes the overlap. **Done so far (2026‑12‑13):** the TV's `seek` and `skip`, the Stop that closes the TV's player, and the native stream screen's VTR and scrubber. The web page's shell and Play tab are still to do.
2. **Dashboard:** the page carousel and drag and drop (the earlier agreement).
3. **Widget settings:** the segmented, stepper and row pattern across every widget.
4. **Add and More:** apps, favorites, shortcuts, history and devices on the new shell.

## Verification

### Checklist

- [ ] Seek and skip work on the TV's player (unit test of `NowPlaying`, and on Cast1)
- [ ] The scrubber shows the target while dragging and seeks once on release
- [ ] Stop ends the TV's playback and the stream, and does not stop a different video started on the TV since
- [ ] The VTR and scrubber work from the web page and from the native app, with the Pixel's screen off
- [ ] No bottom bar overlaps content at 390 px and at 360 px wide
- [ ] Every control is reachable and labelled for a screen reader; touch targets are at least 48 dp
- [ ] Thai strings added for everything new
- [ ] Tests run; baseline failures listed
- [ ] Evidence recorded in this plan (screenshots from the Pixel)
- [ ] Docs and TODO updated; shared state restored; cleanup done

**Not verified:** nothing yet.
