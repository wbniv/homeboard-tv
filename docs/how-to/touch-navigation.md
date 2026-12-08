# Homeboard on a phone or tablet

Use **Home** and **All Apps** at the bottom. Wide windows use a navigation rail.
Open **Settings** from the toolbar gear or the rail. These destinations retain
Home's page and the Apps filter/scroll; attaching a keyboard does not switch to
TV menus. Android Back dismisses text entry before leaving a section.

**Swipe horizontally over ordinary native card content to change Home pages.**
Each page scrolls vertically when its cards need more room. Sliders, text fields,
horizontal collections and Android provider widgets keep their own gestures.
Use the labeled page dots to select a page directly; they hide on a one-page
Home. For many pages, the page indicator opens a chooser. Swipe left past the
last Home page to open All Apps; swipe right across its grid to restore Home.
There are no Previous/Next buttons. This behavior was introduced in 0.1.215.

Touch cards reflow and keep readable heights, independently of the TV grid. Open
a card's title for its richer view; direct controls retain their own action. The
card's **⋮** menu offers Configure, Arrange and Remove. A provider that cannot fit
shows the limitation rather than cropping its controls. Its full view remains
available from the card title.

**Arrange widgets** opens a draft: drag by the handle, choose Small/Regular/Wide,
or choose a destination page. A resize target offers the same size steps by
horizontal dragging. The handle/menu also offers Move before/after without
requiring a drag. Unsupported provider sizes are disabled. **Done** saves the
touch arrangement with Undo; **Cancel** or Back offers Keep editing/Discard if
needed. This does not rewrite the saved TV grid. Starting in the 0.1.219 correction, widget Size actions also open this touch editor; directional resizing is used on TV. Rotation/recreation retains the
draft. Add widget has a searchable native picker and a separate Add confirmation;
Android binding/setup retains its own review and cancellation boundaries.

Settings uses categories organized around Dashboard, Appearance, Display & idle,
Language, Connected devices, System and About. Phones show scrolling lists; wide
windows retain the category pane. Back goes to the parent; the close icon returns
to the originating Home/Apps location. Ordinary values retain immediate-save/Undo.
Preview editors offer Save/Done and Cancel; closing never silently commits them.
TV grid scale is labeled separately from touch card sizes.

Every widget still has a richer full-screen presentation and a persistent
**Restore dashboard** action returning to its page, focus and size. Podcasts open
on the library; Add podcast separates discovery and known-feed entry from
listening. Browsing keeps playing audio unchanged. The paired-browser editor also
has separate Discover/Feed address tabs and identifies the receiving device.

[Current design and acceptance](../plans/2026-12-08-touch-interface-second-pass.md).
Hardware rotation, TalkBack and mixed-input results are tracked separately from
container and browser checks.
