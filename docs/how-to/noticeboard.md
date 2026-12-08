# Household noticeboard

Implementation build 0.1.218 passed container validation; fleet installation is pending. Physical acceptance
is recorded separately; do not infer installation from this guide.

Add **Household noticeboard** through Add widget. A new instance shows the local
household list, initially empty. No Trello account or network source is required.
The optional icon belongs to the widget; individual messages have no icon picker.
The pin mark indicates a message's pinned state.

On touch, use **⋮ → Configure**. With a remote, hold OK and choose **Configure**.
Add a message, enter its complete text and optionally pin it. Done adds it to the
draft; Save commits the complete noticeboard draft. Cancel leaves saved notes
unchanged. Back from a message form returns to the list without saving that form;
Back from the list discards its draft. Unfinished message text survives recreation.

Select a message to edit, pin/unpin, move earlier/later within its pin group, or
archive it. Archived messages remain available to restore. Widget removal keeps
the underlying note records. Choose noticeboard lets an instance view another
named local list; first use does not require creating a board hierarchy. Instances
sharing a list share its notes, while retaining independent appearance and placement.

In the approved paired-phone editor, add or open Household noticeboard. Enter and
review messages, pin/order/archive changes and the selected board before Update TV.
Those changes remain a draft until Update TV. A conflicting edit requires review;
it does not silently overwrite another edit. The TV owns the saved data; this is
not away-from-home synchronization. Empty messages cannot be committed.

Click the widget title or short OK for the richer view: complete message details,
the archive, and message editing. Back and Restore dashboard return to the original
Home page, focus and widget size. The dashboard may truncate a preview; saved text
and full-message detail retain the complete English/Thai message and line breaks.

Use [Widget appearance](widget-appearance.md) for its header icon, background color
and opacity. Tasks, completion checkboxes, per-message icons, expiry and cloud sync
are outside this first implementation.

[Implementation and acceptance plan](../plans/2026-12-08-noticeboard-and-widget-appearance.md).
