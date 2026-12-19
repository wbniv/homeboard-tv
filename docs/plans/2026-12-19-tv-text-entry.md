# Typing with the remote: every text field gets Android's keyboard

**Status: built on branch `tv-keyboard`, waiting for a Cast1 slot and review.** TODO item: "No on-screen keyboard for
text fields with the remote" in [TODO.md](../../TODO.md).

## Context

Will, 2026‑12‑19: "'add podcast' section lacks a keyboard for/when remote control". Someone with only a TV remote must be
able to type in every text field.

### What happens today

| TV | What OK on a text field does | Evidence |
|---|---|---|
| 1080p | Opens Android's keyboard on the field. | ▭ Cast1, Remote session J‑db94a3d5b118, 20:50–20:55, on the installed build (0.1.364 or later, whose fields are the same as `main`'s). Find episode, Add podcast → Discover and Timers → Minutes all opened it. In Find episode Back closed only the keyboard. In Discover the keyboard's ✓ moved focus to Search. In Timers Android slid the page up to keep the field visible, which leaves a black strip at the bottom. |
| 4K | Nothing. | Android 14's source, and a unit test that runs the real 4K path (below). **Not seen on a 4K screen**: Cast2 is in personal use. |

### Why

On a 4K TV, [`NativeDashboardHost`](../../launcher/app/src/main/java/com/gathin/tvhome/NativeDashboardHost.java) draws the
dashboard and its `DashboardDialog`s in a `SurfaceControlViewHost`, for sharper text. The activity's own window has the
focus and receives the remote's keys, and `MainActivity.dispatchKeyEvent` hands them to the embedded views.

Android opens its keyboard only for a field whose window has focus
([`onViewFocusChangedInternal`, lines 3004–3015](https://github.com/aosp-mirror/platform_frameworks_base/blob/android14-release/core/java/android/view/inputmethod/InputMethodManager.java#L3004-L3015):
it returns when `!view.hasWindowFocus()`). For any other field it logs
["Ignoring showSoftInput() as view=… is not served"](https://github.com/aosp-mirror/platform_frameworks_base/blob/android14-release/core/java/android/view/inputmethod/InputMethodManager.java#L2139-L2141).
An embedded hierarchy gets window focus only when its `SurfaceView` is focused
([`requestEmbeddedFocus`](https://github.com/aosp-mirror/platform_frameworks_base/blob/android14-release/core/java/android/view/SurfaceView.java#L1953-L1971))
or it is touched. Homeboard's `SurfaceView` is not focusable, and a remote does not touch.

```mermaid
sequenceDiagram
    participant R as Remote
    participant A as Activity window (has focus)
    participant E as Embedded 4K views (no focus)
    participant K as Android's keyboard
    R->>A: OK
    A->>E: dispatchKeyEvent hands the key on
    E->>K: TextView asks: showSoftInput(field)
    K--xE: refused, the field's window has no focus
```

### Fields affected

| Where the field is drawn at 4K | Fields | Broken at 4K |
|---|---|---|
| `DashboardDialog` (embedded) | podcast search, feed address, find episode; notice message, board name; grocery name, quantity, note; world clock texts and place search; appearance colour; timer name, minutes, seconds, date, time | yes |
| Overlay of the activity (embedded) | calendar days | yes |
| Android's `AlertDialog` (its own window) | rain city, address, latitude, longitude; air‑quality latitude, longitude; temperature place | no |
| Touch screens only | app search, two widget filters | not on a TV |

## Approach

**One factory, `TextEntry.field(activity, palette, label)`, makes every text field.** On a touch device it returns a plain
`EditText`. On a TV it returns a field that knows whether its window can have a keyboard:

- **It can** (1080p, and `AlertDialog`s at 4K): the keyboard opens on the field itself, as today.
- **It cannot** (drawn in the embedded surface): OK opens a small ordinary window of the activity with the real field and
  Android's keyboard, and returns the text.

```mermaid
flowchart TD
    OK["OK, a pointer click, or a<br/>screen reader's click on a field"] --> T{TV?}
    T -- no --> P[Plain EditText]
    T -- yes --> E{Drawn in the embedded<br/>4K surface?}
    E -- no --> I[Android's keyboard<br/>on the field itself]
    E -- yes --> W[Typing window of the activity:<br/>same text, hint, type, limit, masking]
    W --> K[Android's keyboard<br/>once the window has focus]
    K -- "✓ or Done" --> D[Text goes back once;<br/>the field's own action runs,<br/>or focus moves to the next control]
    K -- Back --> C[Keyboard closes,<br/>focus on Done]
    C -- OK --> D
    C -- Back --> X[Cancelled: old text kept,<br/>focus on the field]
```

```mermaid
stateDiagram-v2
    [*] --> Field
    Field --> Typing: OK
    Typing --> Review: Back closes the keyboard
    Review --> Typing: OK on the text
    Typing --> Field: ✓ accepts
    Review --> Field: OK on Done accepts
    Review --> Field: Back or Cancel keeps the old text
```

Details that matter:

- The window sits at the top of the screen, clear of the keyboard, and is sized with Android's own 1080p measurements, not
  the 4K surface's (`NativeDashboardActivity.windowContext()`).
- The keyboard is asked for when the window gains focus, not after a delay.
- When an ordinary window closes over the 4K dashboard, the activity gains focus and used to call `restoreFocus()`, which
  moved focus to a dashboard tile behind the open dialog. It now leaves focus alone while an embedded dialog is open. This
  also affected the rain, air‑quality and temperature dialogs.
- Some remotes send Enter for OK. On a one‑line field Android then only moves to the next control, so the field treats
  Enter from a device without letter keys as OK.
- Android shows `setError` in a popup that needs a real window; at 4K the field shows the message as a toast instead.
- At 4K, Find episode filters when the text is accepted, not on each letter.

**Guard:** `TextEntryGuardTest` fails the build when code or a layout under `src/main` makes a text field any other way.

**Debug probe:** `TextEntryProbeActivity` (debug source set only) draws the real dashboard through the embedded path on a
1080p TV, by overriding `embedDashboard`. The app never overrides it, and the class is not in release builds. The probe has
its own dashboard layout and its own Android widget host: Homeboard deletes widgets its layout does not mention, so sharing
the host with an empty layout would delete the household's. Podcasts and timers in the probe are the TV's real ones, so the
checks type there but never subscribe, start or save.

**One slip:** on 2026‑12‑19 at about 22:25 a stray OK in the probe started the TV's podcast (NPR News Now, "3am ET, December
08"). It was paused at 22:26, at 3:21. The position before that is unknown. Since then a frame is looked at before each OK.

### Found on Cast1, and fixed in the same change

The first run with the remote (0.1.380, 2026‑12‑19 22:18–22:32, 4K drawing forced on the 1080p output) showed the keyboard
working, and defects that still kept a person from using it. Tests then reproduced each one and found two more.

| Defect | Which TVs | Cause | Fix |
|---|---|---|---|
| **Arrows passed fields by.** Down from "Feed address" went to "Preview feed"; Down from "Feed address" in Discover went to "Search"; nothing led to Find episode from beside it, or to the widget colour at all. | **Every TV**, 1080p and 4K | Android finds the next control by a text field's *cursor*, a sliver at the left edge. A control in the right half is not above that sliver, so the next full‑width button won. | `TextEntry.Field.getFocusedRect` gives the whole field. With a remote, Up and Down also leave a one‑line field at the first press, instead of first moving the cursor to the end of the text. |
| **A redraw took the focus out of an open screen,** and OK then did nothing. | 4K | At 1080p a dialog has its own window, whose focus nothing behind it can take. Embedded dialogs share one window with the dashboard, and `render` ends by focusing a card. On Cast1 it happened when the list of installed apps had loaded. | `DashboardDialog.cover`: nothing below the top dialog can take the focus or be read out. It holds for every embedded dialog and every kind of redraw. It is worked out from the dialogs that are open, so they may close in any order. |
| **Controls were drawn at half size:** text fields, check boxes, and every other size that comes from Android's theme. | 4K | `getResources()` is scaled to the 4K surface, but the activity's *theme* was not. | `NativeDashboardActivity.getTheme` builds the theme from the same scaled resources. |
| **Android's own prompts were drawn at double size:** rain, air quality, temperature, equalizer, sound source and the video folder. | 4K | The opposite mix: they are ordinary windows, measured with the 4K surface's scale. | `DashboardDialogs.window` and `WidgetExpansion.prompt` give them, and what is in them, ordinary measurements. |
| **After a failed "Preview feed" nothing was highlighted.** | 4K | Hiding the keyboard also cleared the focus of the activity's window. At 4K that window holds the podcast screen too, and Android then highlighted the first thing in it: the dashboard behind. | Only a touch device clears the focus there. The same line in the temperature place search is fixed too. |

The second run (0.1.381, 2026‑12‑20 00:39–00:56, the same forced 4K) typed in every field on the list and found four more.

| Defect | Which TVs | Cause | Fix |
|---|---|---|---|
| **No highlight after a screen change, and at 4K dead arrows.** All four editors (notices, groceries, clocks, widget colours) on nearly every screen change, and podcasts. | **Every TV** | A screen that replaces its contents takes the focused control away. Android leaves the focus nowhere, or on a scrolling area or frame, where nothing shows it. At 4K it was often the dialog's own frame, and from there no arrow leads anywhere. | `DashboardDialog.keepFocus`: after each layout, before it is drawn, such a focus goes to a control. It covers every dialog on both drawing paths, so no screen has to remember it. |
| **Closing a screen above another left the arrows dead.** Opening podcasts from the notification, or timers from the screensaver, does this while an editor is open. | 4K | Android offers the focus to the first view that takes it while the closed screen is being removed, and the frame of the screen below took it. | The focus moves to the screen below before the closed one is removed. |
| **Down needed two presses** in a field with text. | Every TV, with a keyboard or a remote that presents itself as one | The rule made an exception for keyboards. | Up and Down leave from the text's first or last line, for every device: at once in a one‑line field. Left and Right stay with the text. |
| **A selected number was added to, not replaced** (1 made 7 into 71). | 4K | The typing window didn't take over the field's selection. | It does, and a cursor placed in the middle stays there. |

The third run (0.1.383, 2026‑12‑20 01:34–01:47) covered the ordinary 1080p dashboard, Thai and one of Android's own prompts. It found:

| Finding | Which TVs | Cause | Result |
|---|---|---|---|
| **A field across the whole screen was passed by** when a small button sat beyond it. Seen on the test screen only: Up from its first button passed the field above. | Every TV | The first fix above. Android prefers the control whose *centre* is nearest, and the middle of a wide field is far from a small button at the left. No real screen had that layout: `arrowsReachEveryField` tries every control beside every field on 12 screens, at both sizes. | Fixed. The field now answers with the part of it above or below the focused control. `arrowsVisitAWideFieldBetweenSmallButtons` fails without it. |
| **A selected number is still added to** (1 makes 7 into 71) in calendar days. | Cast1, forced 4K and ordinary 1080p alike | The TV's keyboard. The test screen in 0.1.384 reports who moves the selection: "0–6 by the app", and once the keyboard is open, "6–6 by the keyboard". | Left alone: Homeboard doesn't fight the keyboard. What to do for short numbers is a design question in the [sweep](#interface-sweep). |
| **A popup on the 4K drawing gets no keys.** Back closed the screen under the test popup, and the popup stayed. | 4K | The same one as the keyboard: the embedded window never has the focus. "Podcast options" and the icon picker in widget appearance are popups of this kind. Neither was opened. | Not part of this change: its own item in [TODO.md](../../TODO.md), "Pop-up menus get no remote keys on a 4K TV". |

**What Will saw was probably the first defect.** It needs no 4K TV: after OK on "Feed address", the natural next press, Down,
skips the field, so no keyboard ever opens. On a 4K TV the keyboard was refused as well.

### Rejected

| Alternative | Why not |
|---|---|
| Use the typing window on every TV | 1080p already works, with live filtering in Find episode. It would replace good behaviour to make the two paths look alike. |
| Give the embedded surface window focus | The keyboard would then have to support embedded windows, which depends on the Android version (Homeboard embeds from Android 11), and Android does not move an embedded field clear of the keyboard. It would also change where every remote key goes. |
| Draw every dialog with a field as an ordinary window at 4K | Loses the 4K drawing for those screens, and the calendar field is not in a dialog. |
| A hidden proxy field in the activity's window | The keyboard would not know where the visible field is and could cover it; cursor and selection would have to be copied by hand. |
| Our own keyboard | Android's works. Ours would lose its languages (Thai), voice typing and typing from a phone. |
| Send people to the phone editor | The report is about someone who has only the remote. |

## Mockups

[![The typing window on a 4K TV](2026-12-19-tv-text-entry/typing.png)](2026-12-19-tv-text-entry/typing.html)

[![The typing window in Thai](2026-12-19-tv-text-entry/typing-th.png)](2026-12-19-tv-text-entry/typing-th.html)

[![All states in English](2026-12-19-tv-text-entry/states.png)](2026-12-19-tv-text-entry/states.html)

[![All states in Thai](2026-12-19-tv-text-entry/states-th.png)](2026-12-19-tv-text-entry/states-th.html)

### Alan Cooper design filter

[The shared filter](/home/will/docs/howtos/alan-cooper-design-filter.md), applied 2026‑12‑19.

- **Scope and baseline:** every text field on a TV; `main` at `b66fee6`.
- **Primary profile and goal:** someone on the sofa with only the remote who wants to add a podcast. Evidence: Will's
  report. That others type rarely and in short texts is an assumption.
- **Scenarios:** type and accept; change of mind (Back); a notice of several lines; a wrong value.
- **Findings:** OK did nothing at 4K, with no message, so the person could not finish or know why → OK opens the keyboard.
- **Principles:** the window shows one field and two buttons, named as the field is. Nothing changes until Done. Back undoes
  one step at a time and never loses the old text.
- **Acceptance:** the steps below. **Open:** nobody has yet used it on a 4K TV.

## Interface sweep

Will, 2026‑12‑19: "update plan: sweep interface for all places that need a keyboard interface on tv/tablet/phone/etc".
The fix above covers the fields that already exist in the native dashboard. The sweep looks at every screen on every kind of
device, and also finds places where a person needs to type and has no field at all.

**Where to look**

- **The dashboard app:** every widget, editor, dialog, menu, search and filter; Home settings and Quick settings; the inherited
  launcher settings; the stream page and the video player; TV cleanup's pairing keypad; first-time setup; the screensaver.
- **Web pages Homeboard serves or uses:** the phone editor, the enrollment page, the watch page and the cleanup page.
- **Android's own screens we send people to:** Settings, widget configuration, sign-in. We can't change these; record what happens.

**Devices and input**

| Device | Ways to type |
|---|---|
| TV, 1080p | remote; remote with a physical keyboard attached |
| TV, 4K (embedded drawing) | remote; remote with a physical keyboard attached |
| Tablet | touch, portrait and landscape; physical keyboard |
| Phone | touch, portrait and landscape; physical keyboard |
| Phone or computer browser (web pages) | touch; physical keyboard |

**Questions for each place**

1. Does the keyboard open when the person selects the field, and only then?
2. Is it the right keyboard: numbers for numbers, an address keyboard for addresses, Thai and English?
3. Does the field stay visible above the keyboard, also with large text and in landscape?
4. Do Done, Search and Next do what they say, and is the next control reachable afterwards?
5. Does Back close the keyboard first and keep what was typed?
6. Can a physical keyboard reach, fill and leave the field, with Tab, Enter and Escape?
7. Is the field named for TalkBack?
8. Would picking be better than typing here (a number stepper, a list, or finishing on the phone)?
9. **Missing:** is there something the person must name, search for or enter, with no way to type it?

**Design question: replacing a short number.** The TV's keyboard puts the cursor after the old number, so a person must delete it
before typing a new one. Calendar days is the only field that selects its text, but timer minutes and seconds behave the same.

| Option | For the person | Cost |
|---|---|---|
| **Steps: − 7 +** (proposed for calendar days) | Left and Right change the number, with no keyboard at all. OK on the number still types. | A new control with its own layout, in English and Thai. Large numbers take many presses. |
| Start empty, with the old number as the hint | Type 1 and it is 1. Back keeps the old number. | At 1080p the field itself is emptied and must be put back on Back. |
| A Clear button beside the field | Plain to see, but one more stop for the arrows on every number field. | Small. |
| Leave it | Delete, then type. | None. |

It needs a mockup and Will's choice before it is built.

**Output:** one table in this plan with a row per place and a column per device. Each cell says *works*, *broken*, *missing* or
*not applicable*, with how it was checked (device, test or code), or *not checked*. A cell read only from code says so.

**What happens to the findings**

- Same cause, or fixed by the shared text entry: fixed in this plan.
- Anything else: its own ranked TODO item, linked from the table.
- A new field or a change of design: proposed to Will with a mockup before it is built.

The sweep doesn't hold back the 4K fix, which can land first.

## Verification

1. On the old code, the new 4K tests fail because Android refuses the keyboard, and the Enter test fails at 1080p.

    ```
    $ dev/container.sh run ./gradlew --no-daemon :app:testDebugUnitTest --tests 'com.gathin.tvhome.TextEntry*' -i     # main b66fee6 plus the tests
    TextEntryGuardTest > everyTextFieldComesFromTextEntry FAILED
    TextEntryTest > uhdPodcastFields FAILED
    TextEntryTest > uhdTimer FAILED
    TextEntryTest > hdEnterFromARemoteTypesInPlace FAILED
    TextEntryTest > uhdScreenReaderClickTypes FAILED
    TextEntryTest > uhdNoticeMessageAndBoard FAILED
    TextEntryTest > uhdAppearanceColour FAILED
    TextEntryTest > uhdFindEpisodeFiltersAndGoesToTheFirstMatch FAILED
    TextEntryTest > uhdCalendarDaysRunsTheFieldsOwnDone FAILED
    TextEntryTest > uhdWorldClockSearch FAILED
    TextEntryTest > uhdBackKeepsTheOldTextAndTheFieldKeepsFocus FAILED
    TextEntryTest > uhdFeedAddress FAILED
    TextEntryTest > uhdGroceries FAILED

    reasons given:
    Android refused the keyboard: the field's window has no focus
    Make these with TextEntry.field(activity, palette, label), or nobody can type in them with a remote on a 4K TV
    OK asked for no keyboard
    TextEntryTest: tests=13 failures=12
    ```

    **PASS.** Eleven 4K tests and the 1080p Enter test fail. The thirteenth, plain OK at 1080p, passes on `main`, as Cast1 showed. Three of the 16 tests call the new class, so they cannot compile there.

2. On the new code, `TextEntryTest` and `TextEntryGuardTest` pass.

    ```
    $ dev/container.sh run ./gradlew --no-daemon :app:testDebugUnitTest --tests 'com.gathin.tvhome.TextEntry*' -i
    TextEntryTest: tests=16 skipped=0 failures=0 errors=0
    TextEntryGuardTest: tests=2 skipped=0 failures=0 errors=0
    ```

    **PASS.**

3. The guard fails when a plain `EditText` is put back.

    ```
    TextEntryGuardTest > everyTextFieldComesFromTextEntry FAILED     # run of step 1, where the fields are plain EditTexts
    ```

    **PASS.** `theGuardSeesEachWayToMakeOne` also checks each way of writing one.

4. `task check` passes on the final commit (tests and lint).

    ```
    $ git rev-parse HEAD; git status --short | wc -l
    1d616339f616e98e19888f53ea8fad8d13c56cd3
    0
    $ task check; echo "check exit $?"
    BUILD SUCCESSFUL in 4m 33s
    check exit 0
    $ task build; echo "build exit $?"
    build exit 0
    (unit tests, summed from launcher/app/build/test-results) tests 1454 failures 0 errors 0 skipped 2
    ```

    **PASS** on `1d61633` (0.1.384), the code that was installed on Cast1. The commit after it changes the end-to-end script and this plan only.

5. Cast1, debug probe, embedded path: OK on a plain field opens no keyboard; OK on a `TextEntry` field opens the typing window and Android's keyboard; typing and ✓ return the text.

    0.1.381, session J‑91f445e80bf8, what the frames showed:

    ```
    OK on "Before: EditText"   key 23 · surface [3840, 2160] · field window focus false · no keyboard
    OK on "After: TextEntry"   typing window, keyboard shown; OK on q -> the window says "afterq"
    Feed address               typing window, keyboard shown; q; Done -> the field says "q", highlight on "Preview feed"
    ```

    <a href="2026-12-19-tv-text-entry/cast1-4k-feed.png"><img src="2026-12-19-tv-text-entry/cast1-4k-feed.png" width="480" alt="Cast1, forced 4K drawing: the typing window for the feed address with Android's keyboard"></a>

    The same on 0.1.384, session J‑96db17fc3c69, by the script:

    ```
    $ JOB=J-96db17fc3c69 node dev/tv-text-entry-e2e.cjs; echo "e2e exit $?"
    ok   the dashboard is drawn through the embedded 3840×2160 surface
    ok   an ordinary EditText there gets no keyboard: its window has no focus
    ok   OK on a TextEntry field opens the typing window and Android's keyboard
    ok   Back closes only the keyboard
    ok   OK on Done puts the text in the field
    ok   Back again cancels and keeps the old text
    e2e exit 0
    ```

    **PASS.** The run just before it stopped after the fourth line: the field said "afterq", but the script read only the top 45% of
    the frame, and the field is now lower than that. It reads 57% now. The app was not changed between the two runs.

6. Cast1, debug probe, Add podcast → Discover: type a name with the remote, accept, reach Search.

    0.1.381: the search field typed and returned its text through the typing window. Nothing was searched for or subscribed to.

    **PASS.**

7. Cast1, debug probe: Back closes only the keyboard and lands on Done; Back again keeps the old text and the field has focus.

    0.1.381: the probe's field kept "after", the feed address "q", and calendar days 7. 0.1.383, in Thai: the notice message typed
    q; Back closed the keyboard and highlighted เสร็จสิ้น (Done); Back again returned to the empty field, which had the focus.

    **PASS.**

8. Cast1, ordinary 1080p dashboard: the keyboard still opens on the field in Add podcast.

    0.1.383, session J‑6e9c02803aa9, arrows only, from Home 2/4: Podcasts, Add podcast, Feed address, Down, OK.

    ```
    Down from "Feed address"   the feed field has the focus (0.1.380 went to "Preview feed")
    OK                         keyboard on the field, no typing window; OK on q -> "q"
    Back                       keyboard closed, the text stays
    Discover, Down, OK, q      "q" in the search field
    Back, Back                 the library, highlight on "Restore dashboard"
    ```

    <a href="2026-12-19-tv-text-entry/cast1-1080p-feed.png"><img src="2026-12-19-tv-text-entry/cast1-1080p-feed.png" width="480" alt="Cast1 at 1080p: the keyboard open on the feed address field itself"></a>

    **PASS.**

9. The release build has no `TextEntryProbeActivity`.

    ```
    $ dev/container.sh run ./gradlew --no-daemon :app:processReleaseMainManifest :app:compileReleaseJavaWithJavac; echo "release exit $?"
    release exit 0
    release manifests with the probe: 0 of 3
    release classes: TextEntry$TypingWindow.class TextEntry$Field.class TextEntry.class
    ```

    **PASS** on `1d61633`.

10. On a 4K TV: step 6 on the real dashboard.

    **NOT RUN.** Cast2 is the only 4K TV, and it is in personal use. Every 4K result here is 4K drawing forced on Cast1's 1080p output.

11. Interface sweep: the table in "Interface sweep" has a row for every place and no empty cell. A search of the code and the web
    pages for text inputs finds none that is missing from the table. Every *broken* or *missing* cell links to its fix or its
    TODO item.

12. The defects found on Cast1 have tests that fail on 0.1.380 and pass now: arrows, redraws, typing during a redraw, sizes, prompts, failed preview.

    On `9127edd` (0.1.380) with the new tests:

    ```
    hdArrowsReachEveryField FAILED
      podcast search Down from Button 'Feed address' missed Field 'abc' and went to Button 'Search'
      feed address Down from Button 'Feed address' missed Field 'abc' and went to Button 'Preview feed'
      feed address Up from Button 'Preview feed' missed Field 'abc' and went to Button 'Discover'
      find episode: no arrow leads to Field 'abc'
      widget colour: no arrow leads to Field '#222834'
    uhdRedrawLeavesTheOpenScreenItsFocus FAILED
      podcast search: Button 'Restore dashboard' lost the focus to RainWidgetView … (and the same on every other screen)
    uhdRedrawWhileTypingKeepsTheText FAILED
    uhdControlsAreTwiceTheirHdSize FAILED
      feed address: Field 'Public HTTPS feed address' text is 36.0, at 1080p 36.0
    uhdPromptsKeepTheirHdSize FAILED
      rain coordinates: DialogTitle 'Coordinates' text is 80.0, at 1080p 40.0
    uhdFailedPreviewKeepsTheFocus FAILED
      expected:<[Button 'Preview feed]'> but was:<[FrameLayout 'null]'>
    hdFailedPreviewKeepsTheFocus PASSED      (this defect is 4K only)
    ```

    On `6f92b64` (0.1.381) with the second set of tests:

    ```
    uhdEveryScreenChangeKeepsAFocus FAILED
      expanded widget:podcast opened: the focus is on a frame, LinearLayout 'null'
      notice editor opened: the focus is on a frame, ScrollView 'null'
      notice editor, Button 'Archived messages': the focus is on a frame, Modal 'null'
      … 19 places
    hdEveryScreenChangeKeepsAFocus FAILED
      notice editor, Button 'Archived messages': nothing has the focus
      … 18 places
    uhdClosingAScreenAboveAnotherGivesTheArrowsBack FAILED
      expected null, but was:<the focus is on a frame, Modal 'null'>
    uhdTypingWindowKeepsTheSelection FAILED
      all of it is selected expected:<[0, 1]> but was:<[1, 1]>
    arrowsInsideTheText FAILED
    ```

    On `0b1f52d` (0.1.383) with the test for a wide field, before that field's rule was changed:

    ```
    arrowsVisitAWideFieldBetweenSmallButtons FAILED
      Down from row 0 went to Button 'row 3'
      Up from row 3 went to Button 'row 0'
    ```

    The same run showed that leaving a wide field can still pass a small button when a wide one follows (Down from row 2 went to
    row 4). That is Android's rule for every wide control, not only fields, and no screen with a field has such a layout:
    `arrowsReachEveryField` now checks the way out of every field too.

    On this change:

    ```
    <testsuite name="com.gathin.tvhome.TextEntryTest" tests="31" skipped="0" failures="0" errors="0">
    <testsuite name="com.gathin.tvhome.TextEntryGuardTest" tests="2" skipped="0" failures="0" errors="0">
    ```

    **PASS.**

13. Cast1: the same screens in forced 4K and at ordinary 1080p, one in Thai, with the arrows alone. Nothing is subscribed, started or saved.

    | Screen | Forced 4K | Ordinary 1080p |
    |---|---|---|
    | Podcast search | typed and returned (0.1.381) | typed (0.1.383) |
    | Feed address | typed and returned (0.1.381) | typed (0.1.383) |
    | Find episode | reached with the arrows (0.1.381) | reached with the arrows (0.1.383) |
    | Timer minutes | 5 to 51, on to Seconds (0.1.381) | 5 to 51, one Down to "Start timer" (0.1.383) |
    | Notice message | typed and returned (0.1.381); in Thai (0.1.383) | not checked |
    | Calendar days | typed, but 71 where 1 should replace 7 (0.1.383, Thai) | the same (0.1.383, Thai, opened from the test screen) |
    | Rain coordinates, Android's own prompt | normal size, number keyboard opens (0.1.383, Thai) | not checked |
    | Highlight when the notice editor opens, and arrows after closing it and Podcasts | yes (0.1.383) | not checked |

    The TV had no Android widgets before or after, and was left on Google TV Home. One slip in the first run started the TV's
    podcast, as noted above.

    The wide field on 0.1.384: Down from "Before" and Up from "Podcasts" both land on "After" (both passed it by on 0.1.383).

    **PASS,** except the selected number, which is the TV keyboard's doing.

### Checklist

- [x] **Steps recorded.** 1 to 9, 12 and 13. Step 10 was not run, and step 11 is the sweep, which follows this landing.
- [x] **Tests.** 33 new: `TextEntryTest` (31) and `TextEntryGuardTest` (2). Counts under steps 2 and 12.
- [x] **Regression guard.** Fails on `main`, passes here (steps 1 to 3 and 12).
- [x] **Baseline failures.** None in `task check`. `task release` fails on `main` on a lint error in `ScopeCaptureService`, which has its own TODO item; here the release code was compiled instead.
- [x] **Generated files fresh.** n/a: nothing generated ships. The mockups were rendered again after their last change.
- [x] **Real target.** Cast1, 0.1.380 to 0.1.384, four runs. Not a 4K TV.
- [x] **Before and after evidence.** Test output in steps 1 and 12, frames in steps 5 and 8. Frames that show the home's location are not in the repository.
- [x] **Shared state restored.** Cast1 is on Google TV Home, with no session open. It had no Android widgets before or after. The podcast position moved in the first run, as noted above.
- [x] **Docs.** A rule in [AGENTS.md](../../AGENTS.md), this plan and the [plan index](README.md).
- [ ] **TODO.** The item on `main` stays in progress until the sweep is done. The pop-ups and the debug probe screens have their own items there.
- [x] **Commits.** On `tv-keyboard`: `9127edd` (0.1.380), `6f92b64` (0.1.381), `0b1f52d` (0.1.383), `1d61633` (0.1.384), then the end-to-end script and this record. 0.1.382 is another build's number.
- [ ] **Cleanup.** After the landing: the worktree and branch, and the frames saved from Cast1.

### Not verified

- A real 4K TV (step 10). Cast2 is the only one, and it is in personal use.
- TalkBack itself. The tests check the label, hint and click action it uses, not its speech.
- A keyboard app other than the Chromecast's own, and a physical keyboard. The tests send a keyboard's keys.
