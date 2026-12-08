# Touch interface: second design pass

8 December 2026. **Touch framework implemented; numbered validation and hardware acceptance in progress.**
Supersedes the touch interaction framework in the [December 7 plan](2026-12-07-touch-device-ux.md).
The existing 0.1.211 implementation remains the baseline, with its tests retained.

[Open the interactive design review](2026-12-08-touch-interface-second-pass/index.html).
It includes phone/tablet, both orientations, settings, arrangement, provider
interaction, podcast browsing/discovery, feed entry and recovery states. Data,
playback and subscriptions in the prototype are illustrative and local only.

![Proposed phone and tablet dashboard](2026-12-08-touch-interface-second-pass/dashboard.png)
![Proposed task-oriented settings](2026-12-08-touch-interface-second-pass/settings.png)
![Proposed returning-listener view](2026-12-08-touch-interface-second-pass/podcasts.png)

## What the hardware review exposed

Will rejected Previous/Next on touch: “hello swipe???” and requested another pass
over the whole interface. This changes the acceptance target, not just two labels.

| Baseline finding | Cost | Revised decision |
|---|---|---|
| Two bottom rows of large uppercase buttons | Dashboard loses space; looks and behaves like remote controls | Compact Home/Apps navigation; Settings and Add are toolbar utilities; wide tablet navigation rail |
| Swipe works only on blank background/page band | A populated dashboard often has no natural swipe surface | Horizontal paging over native cards after direction lock; native taps remain taps; explicit boundaries for nested interactive content |
| TV grid squeezed into phone portrait | Air-quality units/labels clip; Calendar becomes a tiny partial grid | Touch cards reflow into readable columns and vertical page content; never scale the entire TV canvas down |
| Settings reuses MenuSpec choices as full-width buttons | TV hierarchy survives underneath different drawing | Task-oriented categories, labeled rows with current values, inline switches, selectors and contextual editors |
| Every panel gets Back and Close settings | Wrong terminology in widget actions; duplicated toolbars | One coherent header: named Back, screen title, context-specific close/commit action |
| Move/Resize shows Left/Up/Down/Right | Touch simulates a remote instead of manipulating a widget | Drag to arrange, resize handles/size choices, preview and Cancel/Done; accessible move actions |
| Podcast detail starts with transport plus discovery/feed forms | Returning listener must scroll past setup to browse | Library and episodes first; Discover/Add feed are explicit secondary flows; mini-player stays available |
| Restore is a full-width row above another title row | Too much chrome for a detail screen | Persistent header Restore dashboard action, title and contextual menu; Back returns one level |
| Provider placeholder says Hold OK and clips | Remote-only instruction; unusable content | Honest fit state with Open widget and Size actions; preserve provider minimums |

Observed screenshots: [Pixel portrait](../testing/2026-12-08-touch-review/pixel-baseline.png)
and [tablet landscape](../testing/2026-12-08-touch-review/tablet-baseline.png).
These are real 0.1.211 captures; the prototype images below are proposals.

The tablet Previous tap reached page 1. The subsequent swipe helper failed and
left an unresolved coordinator recovery; it does **not** establish either swipe
success or an application crash. See the [hardware record](../testing/2026-12-08-touch-review.md).
Other requested hardware acceptance, including podcast polish, remains open.

## Cooper review

Applied the [shared Alan Cooper design filter](/home/will/docs/howtos/alan-cooper-design-filter.md).

- **Profile and goal:** observed use is Will checking a nearby dashboard, touching
  podcast controls and adjusting it directly. Returning use should be fluent.
  Familiar mobile gestures are explicitly requested; other household preferences
  remain assumptions. Keyboard and assistive users need equivalent operations.
- **Ordinary scenario:** swipe to another page, tap Play, open that card's richer
  view, browse a different show, Restore dashboard; original page and size return.
- **Variation:** open Apps, type a filter, visit Settings and return to the same
  filter/scroll. On a tablet, change a setting without replacing the category list.
- **Interruption:** rotate during a draft, dismiss the keyboard, background and
  resume, lose the network during feed preview. Keep location, query and draft;
  never turn a canceled gesture or retry into playback/subscription/layout commit.
- **Work removed:** no aiming at page buttons or a narrow dedicated swipe strip;
  no selecting a widget twice to act; no opening general Settings to manage it;
  no navigating a four-item menu tree to adjust a simple value.
- **Severity:** clipped cards and unreliable navigation block the goal. Remote
  editing controls and setup-heavy podcast detail create substantial friction.
- **Disposition:** **revise**. The 812 passing Android tests establish software
  behavior for 0.1.211, not a successful touch design. New framework below must
  replace those assumptions before implementation/physical acceptance resumes.

## Navigation and gesture ownership

Phone: Home and Apps share a compact bottom destination bar. Home has an Add
widget action and Settings gear in its top toolbar. Tablet at a usable wide width
uses a labeled Home/Apps rail, with Settings at the bottom; narrow tablet/split
windows use the phone structure. Decide by available width and enlarged text,
not model name. Settings remembers the selected section and scroll.

Home pages swipe horizontally. A short drag follows the finger and snaps back;
a sufficiently long or fast directional gesture settles on one adjacent page.
Cancel/multiple contacts never commit. Swipe left beyond the last Home page opens
Apps; swipe right in its grid restores Home. Page dots communicate
location, hide for one page, and have individually labeled 48 dp hit areas for
direct selection and assistive access; no Previous/Next buttons. For many pages,
use a compact current/total indicator opening a named page chooser instead of
unbounded dots. No permanent swipe tutorial in routine use.

Each Home page can scroll vertically when its readable cards need more height.
Direction locks once: horizontal pages, vertical scrolls; neither becomes a tap.
Swiping from ordinary native card text/background can page. Once the pager takes
over, cancel the child so it cannot also expand or play. Exclude sliders, text
selection, maps, horizontal collections and hosted Android widgets at gesture
start. Do not guess arbitrary provider internals or add app-specific adapters.
Provider requestDisallowInterceptTouchEvent remains authoritative. A slim page
indicator/gutter remains available when provider content covers the page.
Android's system edge gestures keep their insets; do not intercept system Back.

The browser prototype implements pointer swipes and child-control exclusions,
but cannot prove Android event interception, nested scrolling or velocity behavior.

## Readable cards, independent of TV geometry

Preserve widget identity, settings, logical page membership and the saved TV grid.
Default touch order follows saved row/column order within each page. Native cards
get semantic compact/regular/wide layouts with minimum readable heights: phone
usually one column, wider windows two or more only while content remains useful.
Use measured width and font scale; typography is not multiplied to fill height.
More rows scroll instead of squeezing or cutting off content.

Touch arrangement uses an explicit touch presentation draft (order/page/size
keyed by stable widget IDs). Commit stores it separately from the TV grid; no
automatic conversion, silent geometry rewrite or legacy compatibility layer.
Widget addition/removal and content settings still refer to the same actual
widgets. Rotation reflows that presentation without committing layout changes.
No cloud/device synchronization is introduced. Deleted widgets remove their
touch layout references under the existing deletion/Undo boundary.

| Card | Touch summary | Richer view retained |
|---|---|---|
| Rain | Location, next rain, readable hourly trend | Hourly/daily amounts, probabilities, source/location |
| Calendar | Readable agenda or compact day strip | Month/four-week view, selected-day events, coverage/sources |
| Air | PM2.5 value with intact units, category and freshness | 24 h/30 d data, nearby stations/map and provenance |
| World clocks | Local primary time; useful secondary zones | All zones, dates, timezone details and configuration |
| Favorites | Real app icons with labels; scrollable within its bounds | App browser/details/actions |
| Timers/alarms | Running timers and next alarm, direct relevant action | Timer/alarm list, creation, editing and ringing controls |
| Groceries | Short readable list opening its full editor | Full list, quantities, add/edit and recovery |
| Podcasts | Show/episode, direct Play/Pause, measured progress | Library, episodes, notes, queue, discovery and feed entry |
| Trello | Readable available board/list summary | Existing board detail and setup/connection state |
| Android widget | Actual provider view at a supported size | Larger provider plus identity, app/version and fit information |

Small cards disclose fewer secondary facts; every type still opens more data or
detail. Every card has a host-owned title/expand target and labeled overflow
action. Interactive provider content stays inside its own bounds. Never create
an artificial provider playback/configuration UI. Unsupported fit shows a concise
reason and Open widget/Size, with no Hold OK language on touch.

## Settings and editor inventory

Phone settings is a full-screen hierarchy with familiar rows. Wide settings has
a category pane and detail pane; no duplicated empty category page on the right.
One header holds named parent Back and a labeled close action. Root Back returns
to the originating Home page/Apps query and scroll. Android Back follows the same
stack, first dismissing an open IME without leaving the editor. Dismissed overlays
restore focus to their trigger; modal content hides the dashboard from TalkBack.

| Existing entry/action | Touch location/presentation | Save boundary |
|---|---|---|
| Widgets & restore | Add from Home; Arrange; recovery tools under Dashboard settings | Add review; arrange Done; destructive restore separately confirmed |
| Appearance: palette/icons/font/opacity/grid/scale | Appearance rows with current value; swatches, switches, selectors, slider preview | Existing immediate values retain Undo; multi-value/visual preview uses Cancel/Save |
| Wallpaper/provider/source/options | Appearance → Wallpaper gallery/detail; touch provider parameters | Explicit preview and Save; Cancel/Back restores prior wallpaper |
| Screensaver/idle/everywhere/provider options | Display & idle; native touch list/detail | Preserve existing local-save/Undo and external Android consent boundaries |
| Home behavior / Home button | Dashboard → Startup & Home behavior | Explicit explanation before Android default-Home/accessibility/settings handoff |
| Language | Language selector with native names and current choice | Immediate save/Undo; preserve location after resource update |
| Undo history | Dashboard → Recent changes | Undo names the affected change; no implicit multi-step reset |
| Configure from phone | Connected devices → Configure from another device | Pair invitation, named receiver, explicit local approval, revocation |
| Device settings | System → Android settings | Labeled external-app handoff; return restores origin |
| TV cleanup | Advanced → Device maintenance, only when supported | Inspection/preview/explicit command; never a routine display preference |
| About | About, version/build/license links | Read only |
| Per-widget settings | Card overflow or richer-view menu → Configure | Typed location/source/picker/value editors; retain existing commit/Undo semantics |
| App actions | Apps long press/overflow; Favorites management | Native app info/open; Android-confirmed uninstall distinct from Remove from Home |

Do not keep every old submenu verbatim merely because it has a MenuSpec. Extract
semantic values/actions and group by the person's task. Maintain a reachability
inventory of all nested/custom controls before replacing the renderer. Shared
business actions stay single; TV radial placement/paging belongs only to TV.

Simple rows show value and effect; toggles change on one tap. Numeric controls
use a slider plus readable value and accessible increments. Text editors use
appropriate keyboard, validation beside the field and retained input on failure.
Cancel/Save are outside scrolling content and above IME/insets. Leaving a dirty
multi-field draft offers Keep editing/Discard; rotation and backgrounding retain
it. Immediate-saved changes do not show an unnecessary Save button. Never call
a widget action sheet Close settings. Destructive actions name their scope and
retain existing platform confirmation rather than adding generic confirmations.

## Arrangement and widget setup

Home toolbar → Add widget opens a searchable picker grouped into Homeboard and
installed providers, with previews and provider identity. Choose → configure/
Android permission if needed → placement preview → Add. Cancel drops only the
new pending instance, never another widget. Missing provider/setup failure has
Retry/Cancel with unchanged dashboard. Do not reinstall retired podcast apps.

Card overflow → Arrange opens a clearly scoped draft. Drag by its dedicated
handle to reorder; edge dwell/page chooser moves between pages. Resize handles
snap to valid supported sizes, with Small/Regular/Wide choices and assistive
Move before/after/to page actions. Dragging never starts playback/expansion.
Done commits once with existing Undo; Cancel leaves the saved layout unchanged.
Back/Escape on dirty draft offers Keep editing/Discard. Provider minimums are
shown before an invalid resize, not discovered after clipping. The prototype
demonstrates reorder and size draft commitment; Android cross-page drag/resize
still needs real implementation and evidence.

## Podcast and paired-browser flows

Returning listener opens **Library** with remembered per-card show, selected
episode/scroll and available mini-player. Phone: show list → episodes → notes;
tablet: library/episode panes with useful widths. Queue and episode overflow
carry secondary actions; do not repeat three large action buttons for every row.
Play is explicit. Selecting another show leaves playback alone. Restore dashboard
is always visible, outside scrolling content, and returns page/focus/saved size.

**Add podcast** offers Discover and Feed address. Discover uses the existing
Apple catalog with attribution; explicit Search → results → publisher-feed
preview → Subscribe. Known feed goes address → Preview → Subscribe. Loading,
empty, error/retry, duplicate and already-subscribed states retain input; no
autoplay or implicit subscription. No new catalog/backend/account is proposed.
Unsubscribe is in the show menu with Undo and its actual playback effect stated.

The **paired phone browser** remains a remote editor with a visible named receiving
device. It uses the same search/preview/Subscribe boundary and retained-draft/
expired-session states, but is not the native phone app. Pairing permission,
receiver identity and session revocation remain real backend boundaries. Mockup
pairing/subscriptions are simulations, not hardware/browser acceptance.

## Access, orientation and mixed input

- 48 dp minimum hit areas, labeled icons, selected-state announcements, headings
  and useful TalkBack order. Page dots offer selection and scroll accessibility
  actions; no routine task requires performing a raw swipe or drag.
- Keyboard Tab follows visual order, Enter/Space activates, Escape/Android Back
  returns one level; arrow keys move within lists/pagers without stealing text
  editing. Touch after keyboard use does not switch to TV menus. Remote input on
  a tablet uses the touch hierarchy with visible focus; actual TV stays unchanged.
- Portrait/landscape/split width reflow rather than change tasks. Retain page,
  scroll, query, draft, selected show and player state. Avoid inaccessible native
  provider widths; no auto-rotation setting change during ordinary app use.
- Check 200% text, long English/Thai strings, IME open, reduced motion, contrast,
  system navigation/gesture insets and TalkBack on real devices. Prototype
  labels/keyboard checks are not a substitute for Android accessibility testing.

## Implementation and acceptance sequence

```mermaid
flowchart LR
    H[Home pages: swipe and readable cards] --> A[Apps: search and scroll]
    H --> S[Settings: phone list or tablet panes]
    H --> W[Widget: richer view]
    H --> E[Arrange or Add: draft]
    S --> C[Contextual editor]
    W --> P[Podcasts: library and episodes]
    P --> D[Discover or known feed]
    D --> V[Publisher preview then Subscribe]
    C -->|Cancel or Save| R[Restore original location]
    E -->|Cancel or Done| R
    W -->|Restore dashboard| R
```

1. Finish the owned tablet recovery and retain failed-job evidence. Complete
   prototype walkthroughs of ordinary use, dirty draft, provider interaction and
   returning listener on all four width/orientation combinations.
2. Extract touch navigation/state and readable card presentation; implement real
   direction-locked paging with child cancellation/exclusions. Meaningful tests:
   native-card swipe, child tap, slider/provider ownership, canceled gesture,
   end boundaries, nested vertical scroll, reduced motion and assistive paging.
3. Replace touch menu copying with semantic settings and contextual editors;
   run full reachability and commit/cancel/origin-state regression checks.
4. Implement Add/Arrange and adapt every richer widget view, including Podcasts.
   Reuse backend/feed/media and phone security logic; keep default Home/data.
5. Run container checks/build/bundle and deploy a new numbered frozen APK to the
   standing fleet. Record tablet/Pixel physical touch, actual rotation, TalkBack,
   keyboard/touch transitions, IME and nested/provider gestures independently.
6. Resume the requested podcast hardware acceptance: live discovery preview,
   explicit subscription and cleanup; actual paired-browser known-feed entry;
   per-card selection after close/reopen and process recreation. Keep initial
   subscriptions and playback intact, removing only test-created additions.

The initial design pass made no implementation claim. The subsequently authorized
native implementation is recorded below. No broad TV settings redesign, credential
change, layout reset or retired-app installation.
Those boundaries do not defer touch Add/Arrange or settings polish again: they
are required parts of this revised workflow, sequenced above.

## Prototype validation

Container Chromium checks exercise actual pointer swipes, page-dot selection,
app filter/origin restoration, drag draft versus commit, Keep editing/Discard,
remembered show selection, search/preview/subscription without autoplay, provider
controls, paired-browser identity and four orientation layouts. Fifteen captures
include the principal flows, phone landscape, tablet portrait and enlarged text.
The screenshot review caught an overlapping review-frame layout in phone
landscape; the review gallery now stacks previews when the phone is wide.
[Machine-readable scope](2026-12-08-touch-interface-second-pass/validation.json).
These checks validate the design prototype only. Native Android gesture
interception, actual rotation, IME, accessibility services and live network/feed
behavior retain the hardware gates above.


## Authorized implementation

Will requested “implement and test.” The native touch framework is implemented
for the new numbered deployment, including real pager interception, readable
scrolling cards, isolated touch layout drafts, drag/size/page controls, accessible
alternatives, searchable Add/provider pickers, semantic settings, compact exits,
and separated podcast listening/discovery/feed flows. The existing feed/player,
phone authorization and Android provider setup remain shared business logic.
See [implementation, native fixtures and acceptance](../testing/2026-12-08-touch-second-pass.md).

The final 0.1.214 source passes 822 Android tests and lint with zero errors.
The implementation review remains **conditional** until physical phone/tablet
navigation, rotation, assistive use and live podcast scenarios pass. Native view
fixtures and browser checks establish their stated software scope only.

Implementation detail from the content inventory: Groceries currently has no
purchased/check state in its data model. Its touch summary opens the existing
full list/editor; this pass does not invent a separate checked-state protocol.
The review mockup has been corrected to show the existing list semantics. Native media cards retain their actual transport controls.

## Physical swipe correction — 8 December

Will reports only Android edge-Back arrows, with no middle-screen navigation.
The owned 0.1.214 Pixel capture shows one Home page, so its current page-only
swipe has no destination. Revise the workflow: swipe left beyond the final Home
page opens All Apps; swipe right in its grid restores Home and the saved page.
Search input and provider/slider gestures retain ownership; vertical scroll remains
vertical. Native blank-surface direction locking and separate touch-page bounds
also need regression coverage. The destination bar remains an accessible alternative.
This removes a dead gesture and retains location, matching the shared Cooper
filter's navigation, direct manipulation and recovery requirements. Settings and
podcast failures remain separate physical observations pending focused inspection.

## Touch resize correction after 0.1.218

Will reports directional resize does not work on touch. Rain’s nested Size action
still opens the remote D-pad resize mode, and shared resize entry points lack an
input-context guard. Reuse the existing arrangement mockup/workflow above: touch
Size opens Arrange with Small/Regular/Wide choices and the resize gesture, keeping
the separate touch layout and its Done/Cancel/Undo boundary. TV retains directional
resizing. No new touch arrow controls or TV-grid writes.

Cooper filter: the goal is a readable card size on the device in hand. Use visible
touch choices and direct manipulation; eliminate remote-only instructions. Verify
Rain and shared entry points, actual size selection, Cancel/Done/Undo and unchanged
TV spans; retain the existing TV resize regression as a TV scenario.

The focused TouchNavigationTest run passed 25 cases with zero failures/errors. Both touch resize entry-point regressions passed, including a real size-choice click, saved touch size and Undo; the remote Back-cancel scenario passes with TV configuration. A new numbered 0.1.219 deployment is running full checks before fleet submission.

0.1.219 touch resize correction passed 843 Android tests and lint, built and froze its APK, and verified matching source inputs. Cast1 J‑96659e107fe3 and tablet J‑711eab404f63 installed successfully; Pixel J‑59235fa474fc failed (see deployment receipt). The touch fix is installed on the tablet; its attended resize retest remains pending. [Machine-readable results](../testing/2026-12-08-touch-second-pass/resize-219.json).
