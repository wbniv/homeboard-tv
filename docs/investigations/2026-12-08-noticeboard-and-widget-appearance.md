# Household noticeboard and shared widget appearance

8 December 2026 · Investigation and design recommendation. Will subsequently authorized implementation; see the [execution plan](../plans/2026-12-08-noticeboard-and-widget-appearance.md) for actual progress and validation.

## Recommendation

**Yes: think of the noticeboard as one dashboard-friendly list of message cards.**
It resembles a single Trello list visually, but the first version should remain a
local household noticeboard: no account, board setup or network needed to leave
“Dinner is in the fridge.” A separate Trello presentation could select one real
list from an existing board. Share useful presentation components, without
making local messages depend on Trello or pretending they are synchronized.

**Offer optional icon, background color and background opacity through one
shared widget Appearance workflow.** Make it available across widget types,
with dashboard defaults and optional overrides for each instance. “Every widget
can use it” should not mean “one change makes every widget identical.”

[Interactive appearance sketch](2026-12-08-noticeboard-and-widget-appearance/appearance.html)
· [Original noticeboard proposal](2026-11-19-household-noticeboard-widget.md)
· [Current widget shortlist](2026-11-19-widget-proposals.md).

## Evidence and current baseline

The original noticeboard proposal already specifies local plain-text notes,
pinning, ordering, archive, optional expiry and richer full-screen detail. It is
still a proposal. Its notes deliberately have no task-completion semantics.

The implemented [Trello widget](../plans/2026-11-23-trello-board-widget.md) reads
boards, lists and cards, with richer card details and cached-state/error handling.
Its [guide](../how-to/trello.md) records outstanding live authorization/hosting
acceptance. It does not currently promise editing cards or moving them between lists.
A one-list dashboard mode is a proposed extension, not an existing accepted feature.

Trello exposes a list's cards through its REST API, so selecting one list is a
reasonable source boundary. API availability does not establish our authorization,
complete-data handling or physical acceptance. [Atlassian list API](https://developer.atlassian.com/cloud/trello/rest/api-group-lists/).

Source inspected: `WidgetKind.java`, `HomeLayout.java`, `MainActivity.java` and
`TrelloWidgetView.java`. Homeboard currently has shared palette/background-opacity
behavior: MainActivity derives `uiBackgroundOpacity` from `layout.uiOpacityPercent`
and passes it to native widgets. There is no common per-instance icon/color/opacity
contract in HomeLayout. The [background-opacity plan](../plans/2026-11-18-widget-background-opacity.md)
requires changing fills while keeping text, artwork and wallpaper independent.
The new touch host also supplies a title/actions frame around native content;
any appearance implementation must account for both frame and content fills.

## What “one list” means

| Choice | Local noticeboard | Trello: selected-list presentation |
|---|---|---|
| First-use work | Add a message | Connect Trello, choose board, choose list |
| Source of truth | Homeboard's local note store | Trello |
| Dashboard | One ordered column of messages | Cards from the chosen list, in source order |
| Editing | Add/edit/pin/archive through native touch or approved phone editor | Read-only initially; editing remains in Trello |
| Offline | Local notes remain usable | Show last-good snapshot with freshness/status |
| Removal | Remove the widget without silently deleting its notes | Retain existing widget-removal versus disconnect distinction |
| Richer view | Complete messages, selected-note detail, archive and note actions | Complete list/cards and selected-card detail; retain board context |

Recommend one visible list per noticeboard widget instance. A household can add
another instance for another named noticeboard; do not make a board/list hierarchy
mandatory during first use. Multiple widgets viewing the same local board share
records but keep their own appearance and layout.

Start with text, pin order and archive. Expiry can remain an optional detail from
the original proposal. Tasks, assignees, completion checkboxes and workflow columns
belong to the tasks/chores or Trello designs unless a real noticeboard scenario
justifies adding them. A note card is not automatically a task card.

## Icons: widget identity versus message identity

**Widget header icon:** a common optional choice for all widgets. Offer
Automatic, None and Choose icon; a curated, named vector set is sufficient first.
Examples include a pin for household messages or a mug for kitchen timers. Keep
the widget title available; an icon must not become its only accessible name.
Automatic uses a suitable type default, including no icon when redundant—do not
put a clock icon on a clock face. Appearance choices never change the widget type.

**Individual message icon:** a separate optional field, if later needed to scan
different messages. It must not overwrite the widget header icon. Defer it from
the smallest useful noticeboard release; message text and pinning already provide
identity and priority. The sketch illustrates widget icons only.

Do not require arbitrary image uploads, remote image URLs or an emoji keyboard
for the first icon picker. Searchable named icons, a clear None choice and a
preview work with touch, a remote, keyboard and assistive input.

## Shared appearance contract

| Setting | Dashboard default | Per-widget choice |
|---|---|---|
| Header icon | Automatic by widget type | Use default / None / Choose icon |
| Background color | Existing dashboard palette surface | Use dashboard / named swatch / custom color |
| Background opacity | Existing widget-background opacity setting | Use dashboard / explicit 0–100% |
| Text and focus | Readable palette-derived text, non-color state labels and visible focus | Recomputed for the chosen background; not faded with the fill |

Make overrides independent. A widget may inherit color while overriding opacity.
“Use dashboard” stores inheritance rather than copying today's value. Changing a
dashboard default updates inheriting widgets; explicit overrides remain intact.
Reset appearance clears this widget's overrides only and supports Undo.

Opacity controls the widget background, not the complete view: text, icons,
graphs, app artwork, focus outlines and player controls remain legible. At 0%,
the background is transparent; the widget is still present and operable. Do not
multiply a custom opacity by the global value or apply both outer and inner fills
as accidental double layers. Use one effective style and intentional fill ownership.

Color is decorative identity, not a replacement for meaning. Retain weather chart
legends, air-quality meaning, Trello label colors and named states. A custom blue
frame must not recolor an overdue state or make a Trello label appear user-edited.
No promise that every transparent combination is readable over every wallpaper:
preview the actual wallpaper and offer a more opaque background when needed.

For hosted Android widgets, apply choices to Homeboard's title/frame only.
Provider content may draw its own opaque background or supply its own theme.
Say “Provider content controls its own colors” beside the preview; do not fade
the provider's controls or build provider-specific recoloring adapters. This
follows the [Android widget adoption boundary](2026-12-07-android-widget-adoption-lessons.md).

## Proposed interaction and return

On touch, widget **⋮ → Appearance** opens a contextual editor. On TV, hold OK
opens widget actions with Appearance alongside Configure/Arrange/Remove, avoiding
another nested general-settings path. The approved phone editor offers the same
fields and target identity. Global defaults remain under dashboard Appearance.

Show the widget name, a live draft preview, Icon, Background color and Background
opacity. Keep inheritance explicit. Save commits one appearance change with one
Undo; Cancel, Back or closing discards the preview. Retain drafts over rotation,
and prevent an old paired-phone draft from overwriting a newer edit silently.
The preview changes presentation only; it never starts playback, subscribes,
changes a feed/list, or contacts Trello just to try a color.

![Local messages, Trello list and shared appearance workflow](2026-12-08-noticeboard-and-widget-appearance/workflow.svg)

Every widget retains short-click/OK expansion. Appearance remains recognizable
in the richer view, with room for detail rather than simply stretching the card.
Back and visible Restore dashboard return to the original page, focus and size.
An optional header icon must not displace Restore or essential controls at small
sizes. A compact noticeboard shows a useful headline/count; larger sizes add full
message previews. Full screen adds complete text, archive and actions.

## Implementation implications

Keep a common appearance value attached to each stable widget instance, separate
from its source records, credentials and placement. Resolve nullable overrides
against dashboard defaults before rendering. Use the same resolver in TV cards,
touch cards, rich views and phone previews. Update existing widget rendering
sites deliberately; a universal settings panel alone does not implement styling.

Share bounded card/list presentation where useful, but keep local notes and
Trello snapshot repositories separate. Start the Trello list selector with stable
board/list IDs, source ordering and a clear missing/deleted-list state. Never
silently select a different list after removal or invent an empty result on error.
No legacy compatibility layer is needed for a feature not yet implemented.

## Alan Cooper review

Applied the [shared design filter](/home/will/docs/howtos/alan-cooper-design-filter.md).

- **Profile/goal:** a household member leaves a message and recognizes its place
  on a nearby phone/tablet or distant dashboard. Will's request is evidence;
  assumptions about other household members remain unvalidated.
- **Ordinary scenario:** add “Dinner in fridge,” see it immediately, optionally
  distinguish the noticeboard with a pin and warmer background, then return Home.
- **Variation:** an existing Trello user wants one relevant list, with no duplicate
  local copy presented as editable/synchronized Trello data.
- **Interruption:** cancel a color preview or rotate while editing; keep the saved
  widget and note content intact. Offline Trello retains an honest cached view.
- **Findings:** mandatory Trello setup blocks a simple local message; duplicated
  appearance menus add friction; forced icons and faded text harm clarity.
  Local-first notes, shared optional controls and background-only alpha address these.
- **Disposition:** conditional recommendation. The sketches establish proposed
  structure, not usability or implemented compatibility. Validate before coding;
  no new implementation is authorized by this investigation alone.

## Acceptance and next decisions

Before implementation, confirm the local-noticeboard plus separate Trello-list
direction and whether a per-message icon is useful enough to add later. The
recommended starting point is one local list and widget-level icons only.

Test every current widget kind, and require the common appearance contract for
future kinds: inherit/override/reset/Undo, per-instance isolation, process restart,
deleted-widget cleanup, current palette changes and failed-save rollback. Cover
two widgets sharing content with different styles, clock defaults, partial Trello
data, provider-owned backgrounds and nested frame fills. Use actual long Thai and
English titles, large text, 0/50/100% opacity, bright/dark/moving wallpaper,
small/large/Fill Home and richer views. Verify TV focus, native touch, keyboard,
screen-reader labels and phone draft conflicts, then capture physical evidence.

This report and companion sketches are investigation artifacts. No noticeboard,
selected-list mode or common per-widget appearance feature is implemented here.
