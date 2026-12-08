# Appearance for individual widgets

Implementation build 0.1.218 passed container validation; fleet installation is pending; see the
[plan](../plans/2026-12-08-noticeboard-and-widget-appearance.md) for actual acceptance.

On touch, use a widget's **⋮ → Widget appearance**. On TV, hold OK and choose
**Widget appearance**. The paired-phone editor exposes the same choices in a
widget's Appearance section. These settings describe one widget instance.

- **Header icon:** Automatic, None, or a named pin, house, mug, star or list icon.
  Automatic avoids redundant decoration, including an icon on a clock face.
- **Background color:** inherit the dashboard palette, or enter an explicit
  `#RRGGBB` color. Text and focus styling adapt to custom background colors.
- **Background opacity:** inherit the dashboard setting, or choose 0–100%.
  This changes fills, not the opacity of text, icons, graphs or controls.

Inherit color and opacity independently. Changing dashboard defaults updates
inheriting widgets; it does not replace explicit overrides. Use defaults clears
this widget's overrides. Native Save commits once with Undo; Cancel/Back discards
the appearance preview. Phone changes use its shared Review / Update TV / Undo
workflow. Resetting appearance does not edit messages, feeds, subscriptions,
credentials, layout or other widgets sharing the same content.

The native editor previews background, text and the selected icon. The phone
layout preview styles the host frame. Neither preview is physical evidence that
all transparent combinations are legible over every wallpaper; choose a more
opaque background when needed. At 0% the widget remains present and operable.

For Android provider widgets, Homeboard styles its own frame/title. Provider
content controls its own colors and may have an opaque background. No provider
recoloring adapter is included. Trello labels, weather/air-quality meanings and
user-assigned clock-city colors retain their own meaning.

Click/short OK still opens the richer widget view. Back/Restore returns to the
original page, focus and size.
