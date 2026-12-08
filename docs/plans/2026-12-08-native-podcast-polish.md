# Native podcast polish

Builds on [the native player](2026-12-07-native-podcast-widget.md), baseline
0.1.208. Requested scope: richer large cards, remembered browsing selection,
paired-phone feed entry and discovery. [Mockups and workflow](2026-12-08-native-podcast-polish/index.html)
precede implementation; these are proposals, not device evidence.

## Design review

Applied the shared [Alan Cooper design filter](/home/will/docs/howtos/alan-cooper-design-filter.md).
Will's observed goal is listening from Home and choosing shows without embedding
another app. The returning listener wants immediate transport; adding a known feed
or finding a show is occasional work. Phone typing is preferable to remote typing
(assumption); both must work. Changing the browsed show must leave audio alone.

Current behavior → cost → change:

- Identical sparse cards at every size → wasted dashboard space → measured compact,
  transport and detailed layouts, with progress, description and next queued item.
- Browsed show forgotten on reopening → repeated selection → remember separately
  for each card; fall back to a subscribed show when removed.
- Feed addresses entered only on device → remote typing → use the existing approved
  phone editor and visibly identify the receiving device. Subscription changes are
  immediate and independent of layout Apply/Undo.
- No discovery → users must find RSS themselves → explicit name/topic search,
  publisher-feed preview, then Subscribe. Never subscribe or play merely by searching.

Ordinary scenario: open Podcasts, find a show, preview its publisher feed, subscribe,
select an episode and play. Return to the dashboard, pause there; reopening restores
the browsed show. Variation: paste a known HTTPS feed in the paired phone editor.
Failure: retain query/address, show a retriable error, leave subscriptions and audio
alone. Session expiry prevents a late phone subscription. Back/Restore retain the
existing page, widget focus and saved size.

## Framework and boundaries

Small cards keep expansion available; transport targets remain at least 48dp.
Medium cards add elapsed/total and progress; wider cards add seek controls; tall
cards add plain episode notes and next queued episode. Unknown duration stays
unknown. No invented artwork or metadata. Use measured pixels and font scale,
not grid-span assumptions. Update only changed text; release observers on detach.

Selection uses existing device settings keyed by widget, with a saved expansion
bundle taking precedence. Subscriptions, playback and queue remain device-wide.

Search uses Apple's public podcast catalog, explicit Search, country from device
locale (US fallback), at most 20 results, bounded response, five-minute cache and
at most 15 uncached searches/minute/device. Keep HTTPS publisher feeds only,
deduplicate them, retain provider order, show title/author and catalog attribution.
Audio and feed preview come from the publisher. Do not consume Apple artwork,
audio previews or other promotional assets. [API and usage conditions](https://performance-partners.apple.com/search-api)
reviewed 2026-12-08; live NPR lookup confirmed feedUrl and collectionName fields.
This provider is an optional discovery dependency; known-feed entry remains usable
when it is unavailable. Search shares the query with Apple; label the provider.

Phone commands reuse the existing same-origin JSON/session boundary. Fetch/search
run on HTTP workers, never the UI thread. A bounded session-owned preview token
binds Subscribe to the fetched feed; token expiry/revocation cannot commit. Retries
of the same token subscribe idempotently. No phone playback or new account system.

## Acceptance

- All 576 card spans, large font and long titles: no clipped visible transport
  targets; content disclosed by available space; expansion always reachable.
- Per-card browsing survives close/reopen and process recreation; deleted show
  selection safely falls back, while current audio remains unchanged.
- Fixture directory: malformed/duplicate/insecure entries, bounded results, cache,
  failures and no subscription on preview/search.
- Phone: known feed and discovered feed preview → Subscribe; empty/error/retry,
  duplicate commit, expired preview/session, correct device identity and no layout
  Undo promise. English/Thai strings and narrow screens.
- Container JVM/lint and browser checks; deploy one frozen new version to the
  standing fleet and record actual device results separately from fixture checks.

Disposition: implement, then report measured checks and remaining hardware limits.

## Implementation and validation

Implemented in **0.1.209**. Cards add measured transport, progress/time, episode
notes and queued-episode detail. The library remembers a subscribed show per card.
Native and paired-phone search lead to a publisher-feed preview and explicit
subscription; direct known-feed entry uses the same preview boundary. No database
schema change, credentials or external podcast app are needed.

**797 Android tests and debug lint passed**, as did Chromium/WebKit component
and complete phone-editor checks. All 576 native card spans were checked at
normal and enlarged fonts. APK packaging passed; source matches its frozen
manifest. All three installs are queued; no installation is yet confirmed. Physical
acceptance remains dependent on debugging connections/admission.
[Validation and deployment record](../testing/2026-12-08-podcast-polish.md).
