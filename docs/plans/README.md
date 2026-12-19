# Plans — homeboard-tv

*Index of the plans in this directory — one row per `*.md`, **oldest → newest** by the commit that first
introduced it, with a one-sentence summary, the commit(s) that touched it, and a category. Summaries can be
auto-generated from each plan's TL;DR (refine as needed); the shared `check-plan-index.sh` drift hook flags
missing rows on commit.*

**Categories** (adapt to the project): `Feature` · `Fix` · `Investigation` · `Tooling` · `Docs` · `Infra` · `Platform`.

| Plan | Summary | Commit(s) | Category |
|---|---|---|---|
| [First integration: Bangkok air quality](2026-11-15-air-quality.md) | Adds a public AirBKK PM2.5 widget with station selection and visible source data. | [`b2c5553`](https://github.com/wbniv/homeboard-tv/commit/b2c5553) | Feature |
| [Flexible Home grid](2026-11-15-flexible-home-grid.md) | Defines responsive Home columns, spanning panels, per-panel sizing and focus behavior. | [`b2c5553`](https://github.com/wbniv/homeboard-tv/commit/b2c5553) | Feature |
| [Homeboard TV menus: icons, no scrolling, goal directed](2026-11-15-menu-redesign.md) | Groups remote-friendly menus into compact screens with labeled actions and clear recovery. | [`b2c5553`](https://github.com/wbniv/homeboard-tv/commit/b2c5553) | Feature |
| [Homeboard TV project foundation](2026-11-15-project-foundation.md) | Records product identity, CleanYourTV provenance, container builds and release boundaries. | [`b2c5553`](https://github.com/wbniv/homeboard-tv/commit/b2c5553) | Platform |
| [Homeboard TV: widgets first, All Apps to the right](2026-11-15-widget-home.md) | Sets the widgets-first Home, rightward All Apps flow and separate tile management actions. | [`b2c5553`](https://github.com/wbniv/homeboard-tv/commit/b2c5553) | Feature |
| [About dialog, free grid placement and per-widget air quality](2026-11-16-about-move-air-widgets.md) | Tracks the About view, free grid placement and independent location-aware air widgets. | [`b2c5553`](https://github.com/wbniv/homeboard-tv/commit/b2c5553) | Feature |
| [Palette-driven surfaces, condition trends and directional panel resizing](2026-11-16-palette-trend-resize.md) | Tracks palette-derived UI, condition-colored PM2.5 trends, panel resize and current Cast2 verification blocker. | [`b2c5553`](https://github.com/wbniv/homeboard-tv/commit/b2c5553) | Feature |
| [PM2.5 30-day history and sparklines](2026-11-16-pm25-30-day-sparkline.md) | Adds a bounded 30-day history and condition-colored 24-hour and 30-day traces. | [`b2c5553`](https://github.com/wbniv/homeboard-tv/commit/b2c5553) | Feature |
| [Compass pie menu redesign](2026-11-16-pie-menu-redesign.md) | Replaces card menus with compass choices, then revises reversible actions around Undo, bounded grid controls, clearer Restore wording and an About page. | [`9cb567a`](https://github.com/wbniv/homeboard-tv/commit/9cb567a) | Feature |
| [Google TV app icons and glowing focus](2026-11-16-google-tv-app-focus.md) | Matches circular app artwork, focus geometry and halo to Cast2's reference and records numbered deployments and device validation. | [`531779b`](https://github.com/wbniv/homeboard-tv/commit/531779b) | Feature |
| [Home favorite app sizes](2026-11-16-home-favorite-app-sizes.md) | Adds independent Home artwork, separate dense icon/banner grids on both surfaces, reflow and Undo; records the combined-build handoff. | [`be49bd7`](https://github.com/wbniv/homeboard-tv/commit/be49bd7), [`9b2da17`](https://github.com/wbniv/homeboard-tv/commit/9b2da17), [`6a0366b`](https://github.com/wbniv/homeboard-tv/commit/6a0366b), [`4f3dd10`](https://github.com/wbniv/homeboard-tv/commit/4f3dd10) | Feature |
| [Projectivy wallpaper plugin host](2026-11-16-projectivy-plugin-host.md) | Hosts the public wallpaper-provider v1 API, adds independent UI opacity and groups dense All Apps artwork and circular masking under Icons. | [`ad798a2`](https://github.com/wbniv/homeboard-tv/commit/ad798a2), [`81a9270`](https://github.com/wbniv/homeboard-tv/commit/81a9270) | Feature |
| [Visible wallpaper preview](2026-11-17-visible-wallpaper-preview.md) | Reveals media beside directional controls without changing saved opacity; Up opens Icons and Down opens Background. | Working tree | Fix |
| [Multi-source holiday and Buddhist flower-work calendar](2026-11-16-thai-calendar-widgets.md) | Implements the combined Calendar display with persisted range settings and reviewed offline JSON; plans live providers for Thai closures, Spanish/Catalunya/Tarragona/Tivissa, US federal and mainland China holidays and Buddhist dates, feeding one event-only Calendar widget with flag-color card edges and a configurable shared holiday lookahead and separate Monday-week ranges. | Plan in progress | Feature |

| [Language setting and English/Thai translation](2026-11-16-language-setting-and-translations.md) | Implements a native language compass and core English/Thai resources; tracks remaining review and acceptance gates. | Worktree implementation | Feature |

| [Rain widget: hourly outlook and the following days](2026-11-16-rain-widget.md) | Implements configurable hourly and following-day rain forecasts, location lookup, animated clouds and adaptive 1×1-to-full-screen layouts; records container checks and pending Cast1 validation. | Implemented; Cast1 validation pending | Feature |

| [First-page rain and a bounded Favorites widget](2026-11-16-first-page-rain-and-favorites-container.md) | Implements Rain and a resizable Favorites container on page 1, with internal scrolling, directional wedges, remote focus handoff and preserved app order. | 0.1.23 built; Cast1 deployment queued | Feature |

| [Rain defaults to device location](2026-11-17-rain-default-device-location.md) | Implements automatic use of granted device location, fixed-place overrides, bounded lookups and permission-aware fallback. | 0.1.26 installed on Cast1 and Cast2 | Fix |

| [Calendar one-row resize](2026-11-17-calendar-one-row.md) | Allows a persisted 2×1 minimum and a compact calendar strip, with resize and device acceptance checks. | 0.1.27 installed on both TVs; Cast1 resize verified | Fix |

| [Default dashboard and empty-page navigation](2026-11-17-default-dashboard-and-empty-page-navigation.md) | Keeps all four default widgets on one screen, applies the preset immediately with Undo and fixes Right to All Apps. | 0.1.32 installed on both TVs; actual Cast1 Right/Back verified | Fix / Feature |

| [Every widget: full-screen detail and dashboard restoration](2026-11-17-widget-full-screen.md) | Implements richer full-screen content for all widget types, four-week Calendar detail, rain amount/probability charts, nearby station maps and a dense Favorites banner grid/app panel; Back restores Home. | 0.1.36 installed on both TVs; core Cast1 checks passed | Feature |

| [Default dashboard: hourly rain and bottom Favorites](2026-11-17-default-dashboard-hourly-rain.md) | Proposes shallow full-width hourly rain, compact air quality with 24-hour/30-day sparklines and a full-width bottom Favorites row. | 0.1.35 installed on both TVs; Cast1 layout and navigation verified | Feature / Fix |

| [Configure Homeboard widgets from a phone](2026-11-17-phone-widget-editor.md) | Adds a TV-hosted local web editor with temporary TV-approved pairing, per-instance widget/layout controls, draft preview, atomic Apply and Undo. | 0.1.40 installed on both TVs; native HTTP and browser UI passed; physical-phone LAN acceptance pending | Feature |

| [World clock widget](2026-11-17-world-clock-widget.md) | Implements configurable city clocks, shared city colors, an offline map, full-screen duration comparison and TV/phone settings inspired by wald3n.com. | 0.1.44; container checks and Cast1 core/map/restoration/hold checks passed; timeline auto-scroll limitation recorded | Feature |

| [Phone controller: Alan Cooper goal-directed design review](2026-11-17-phone-editor-goal-directed-design.md) | Dashboard-first phone editing, directly reorderable lists, contextual controls, one explicit TV update and conflict/draft recovery. | 0.1.47 installed on both TVs; native HTTP/browser checks passed; physical-phone LAN pending | UX / Feature |

| [World clock saved preset](2026-11-17-world-clock-saved-preset.md) | Uses Will’s captured six-place, 24-hour, 8×1 clock as the default for new TV and phone-created widgets. | 0.1.47 installed on both TVs; native preset creation and browser checks passed | Feature |

| [World clock in the fixed top bar](2026-11-17-world-clock-header.md) | Places filled city cards left of settings, outside the dashboard grid, with fixed-slot navigation, phone controls and safe data transition. | 0.1.52 installed on both TVs; Cast1 native checks passed | UX / Feature |

| [Phone icons for each TV](2026-11-17-phone-tv-shortcuts.md) | Adds named home-screen shortcut guidance, per-TV identity URLs and icon metadata without saving pairing credentials. | 0.1.52 installed on both TVs | Feature |
| [Hold Back to undo on TV](2026-11-17-hold-back-undo.md) | Makes one-second Back undo one saved change on Home/All Apps, with progress, confirmation and preserved short Back/editor behavior. | Implemented; Cast1 verified, Cast2 install queued | UX / Fix |
| [Opacity belongs to widget backgrounds](2026-11-18-widget-background-opacity.md) | Removes full-screen palette dimming from widget opacity and keeps wallpaper/video brightness independent. | Implemented; Cast1 verified, Cast2 install queued | UX / Fix |

| [Wallpaper provider inventory and compatibility testing](2026-11-18-wallpaper-provider-compatibility.md) | Inventories all ten catalog entries and eight additional projects/leads, with per-provider cases and isolated coordinator testing. | 18 dispositions; partial compatibility evidence collected | Investigation / Tooling |

| [Provider testing spike and user installation](2026-11-18-provider-testing-spike-and-installation.md) | Defines a bounded 18-provider spike, security exclusions, evidence requirements and a Google Play first installation flow without bundled APKs. | Implemented 0.1.59; seven Cast1 screenshots passed; Cast2 queued | Investigation / UX |
| [Thai years and time presentation](2026-11-18-thai-years-and-time-presentation.md) | Thai BE years, localized duration units and selective metadata clock/stopwatch icons, following Parking Space and Python TUI conventions. | Implementation authorized; verification in progress | Localization / UX |

| [Optional TV cleanup and restore](2026-11-18-tv-cleanup-and-restore.md) | Copies reviewed existing cleanup/recovery code and tests into an optional companion integration, with strict protection, scan-only defaults, restore-first gates, mockups and Cast1/Cast2 screenshot proof. | Read-only inspection milestone implemented; real cleanup gates open | Feature / Safety |
| [Client-side Wan Phra calculation](2026-11-19-client-side-wan-phra.md) | Implements the pinned Java Thai civil calendar and shared flower anchors, with independently checked 2024–2027 observances and screenshot acceptance. | Working tree | Feature |
| [Two-year offline holiday updates](2026-11-19-offline-holiday-updates.md) | Implements persistent annual data, source updates, safe publication, native refresh controls and rollover checks, with explicit publisher/coverage limits. | Working tree | Feature |

| [Publish Homeboard TV APK downloads on biohack.net](2026-11-19-biohack-apk-publication.md) | Publishes a signed public APK, a biohack.net download page, versioned hosting and updated installation guides, with phone/desktop review previews. | Public 0.1.73 published | Infra / Docs |

| [Grocery list: phone entry, products and household staples](2026-11-19-grocery-list-widget.md) | Designs Phase 1 phone-first list entry and persistent staples, Phase 2 products/units and reported stock, and the Phase 3 purchase/sync boundary, with TV/phone mockups and workflow diagrams. | Merged into main; Cooper revision in 0.1.81; Cast2 unconfirmed | Feature / UX |

| [Opt-in ads that pay the user (Homeboard Rewards)](2026-11-19-ads-that-pay-the-user.md) | Designs off-by-default rewards: a 50% commission share paid to PromptPay without stored balances, gated sponsored offers, a PDPA consent ladder, a no-commerce build, the data boundary, a legal checklist and kill criteria, with TV/phone mockups. | Plan proposed | Feature / Policy |

| [Groceries: Cooper goal-directed design review](2026-11-19-grocery-goal-directed-design.md) | Applies shared Cooper filter v1.0 to quick capture, staple review, contextual quantities and recoverable drafts. | Merged into main; Cast1 0.1.81 verified | UX |

| [Grocery Phase 3: away-from-home and offline shopping](2026-11-19-grocery-shopping-sync.md) | Records required offline resilience, the selected API Gateway/Lambda/DynamoDB backend, durable phone operations, purchase/Undo semantics and distinct TV delivery, with mockups and state/backend diagrams. | AWS backend selected; implementation planned | Feature / UX |

| [Cooking timers and event alarms](2026-11-19-cooking-timers.md) | Defines cooking-first duration timers, one-off event alarms, background sound, native sizes and direct phone controls with lifecycle and screenshot acceptance. | [`97bdbc9`](https://github.com/wbniv/homeboard-tv/commit/97bdbc9) | Feature / UX |
| [Publish cooking timers and household alarms](2026-11-19-timers-publication.md) | Updates the signed public download, user guides and website with reviewed timer screenshots and scoped publication checks. | [`97bdbc9`](https://github.com/wbniv/homeboard-tv/commit/97bdbc9) | Release / Docs |

---

## How this index was derived

- **Order** = each plan's *creation* commit (oldest commit that touched the file), by committer date.
- **Commit(s)** = the full `git log --follow` set per plan, oldest → newest.
- **Summaries / categories** are concise editorial descriptions of each plan.
- **Updated** 2026-11-19 with cooking timers and their public-release workflow.
- **Seeded** 2026-11-15 via `seed-plan-index.sh` — eight plan rows, with summaries
  and categories filled by hand.
- **Updated** 2026-11-16 to ten plans, including the Google TV app focus implementation.
- **Draft added** 2026-11-16 for Home favorite app sizes, bringing the index to eleven plans.

- [Standalone cleanup connections](2026-11-19-cleanup-connections.md): private pairing,
  connection, identity confirmation and inspection; container/browser fixture proof.

- [Cleanup execution and recovery](2026-11-19-cleanup-execution.md): full inventory,
  reviewed selections, recovery-before-confirmation, execution and saved sessions.
- [Default YouTube favorite](2026-11-19-default-youtube-favorite.md): seed installed
  YouTube on new dashboards while preserving saved choices.
| [Android app widgets](2026-11-19-android-app-widgets.md) | Hosts installed Android widgets with saved instances, expansion, Undo and explicit Chromecast permission setup; records device and provider acceptance gates. | This change | Feature |
| [Timers on every page](2026-11-20-timers-on-every-page.md) | Plans the shared timer tick and visible indicators across Home, All Apps and expanded widgets, with staged acceptance. | `aa27069`, `2e38b41`, `2fd314a`, `2b05cbd` | Feature |
| [Native 4K dashboard](2026-11-23-native-4k-dashboard.md) | Tracks automatic native 4K in ordinary Homeboard, the native 100% workspace and explicit remaining device acceptance. | `c3234b6` | Investigation |
| [Rendering resolution in About](2026-11-25-rendering-status.md) | Shows measured dashboard and rendering-surface sizes separately from TV output, with device checks and deployment evidence. | This change | Feature |
| [Screensaver shortcut](2026-11-23-screensaver-shortcut.md) | Adds the top-row shortcut and records Cast1 chooser/Back acceptance with other device and presentation checks pending. | `c3234b6` | Feature |
| [Trello board widget](2026-11-23-trello-board-widget.md) | Plans a read-only board widget and richer expanded view; implementation and controlled fixture checks are underway, with live integration acceptance still open. | `ff92b1a` | Feature |
| [Air-quality startup without a preference wait](2026-11-23-air-quality-startup.md) | Loads saved air settings and cache on a worker; preserves selections/history and records Cast1 0.1.130 acceptance with other installs queued. | `2c370f4`, `de27e5b` | Fix |
| [What a screensaver app must offer Homeboard (Stage 5)](2026-11-26-screensaver-companion-contract.md) | The preview metadata a screensaver app declares so Homeboard can play it on Home and in Preview; both halves built, with Cast1 Preview, Home idle and timer-interruption checks passed; app settings awaits the external chooser. | [`12e5c64`](https://github.com/wbniv/homeboard-tv/commit/12e5c64) | Docs |
| [Home's top row: Start screensaver and Homeboard settings](2026-11-26-top-row-start-screensaver.md) | A button that starts the chosen screensaver; Device settings and Screensaver settings move inside Homeboard settings; D1–D3 accepted and implemented on main; top-row device acceptance remains open. | [`d778920`](https://github.com/wbniv/homeboard-tv/commit/d778920) | Docs |
| [Screensaver browsing without Previous and Next](2026-11-26-screensaver-browsing.md) | Authorizes a continuous remote-friendly list with separate actions and stable focus; diagrams and interactive mockup are ready, implementation pending. | [`4e5d198`](https://github.com/wbniv/homeboard-tv/commit/4e5d198) | UX / Docs |
| [4K wallpapers and video](2026-11-28-4k-wallpapers-and-video.md) | On the native 4K renderer still provider images decode at 3840 × 2160 in one hardware bitmap, animated stay 1080p and 4K video is proven by on-device readback; Cast2 and Cast1 verified. | [`558da13`](https://github.com/wbniv/homeboard-tv/commit/558da13) | Feature |
| [Animated wallpapers from large sources](2026-11-28-animated-wallpapers-from-large-sources.md) | Animated sources over a source-pixel budget show their first frame as a still; smaller ones animate at a capped size. Code and probe matrix landed with provisional limits; Cast1 and Cast2 runs wait for LX‑837191. | [`45c04cb`](https://github.com/wbniv/homeboard-tv/commit/45c04cb) | Feature |

- [Screensavers: choose, configure and get more](2026-11-20-screensavers.md): one Screensaver
  screen for built-in, provider and Android screensavers, with mockups; plan for review.
- [Screensavers Stage 0: the probe recipe](2026-11-20-screensavers-stage0-probe.md): how the
  plan's eleven device questions are answered through the coordinator, and the two
  coordinator additions the write tests need; draft for review.
- [Control interface: one command model, links and a local listener](2026-11-20-control-interface.md):
  one vocabulary and state for navigation-only links, a shell-only receiver, an opt-in LAN
  listener with devices approved on the TV, and in-process callers; plan for review.
- [Home button: make the remote's Home open Homeboard on Google TV](2026-11-20-home-button.md):
  Home settings → Home button, through the accessibility helper with a runtime target, honest
  running state, repair and Undo; Cast1 physical repeat/routing and recovery checks
  passed, Cast2 0.1.119 install verified. Update/helper acceptance and precise timing
  remain open; see the [current evidence](../testing/2026-11-23-home-button.md#remaining-checks).

| [4K tester: API information for comparison videos](2026-12-01-4k-tester-video-identification.md) | Shows Android display/product information, source build fields, rendering dimensions and a read-only API dump in the existing tester. | API layout verified at 1080p/tablet/UHD; current matrix rollout tracked below; camera comparison, edge cases and Lazada submission open | Feature / Tooling |
| [4K tester mode matrix and readable details](2026-12-03-4k-tester-mode-matrix.md) | Fixed resolution/rate axes for comparison, labeled API sections, full exact output retained. | 0.1.201 Cast1 verified; variant parity, mode/failure recovery checks passed; remaining fleet installs await connection and Cast2 UHD check awaits personal use | Feature / Tooling |
| [Shared Android widget host interaction](2026-12-07-android-widget-touch-controls.md) | Gives provider controls ordinary touch dispatch, separates title expansion, and retains remote navigation with cross-provider acceptance gates. | `3b19bb8`; 0.1.202 container checks and Cast1 remote restoration passed; tablet recovery/install passed; broader touch acceptance open | Fix |
| [AntennaPod and Pocket Casts widget compatibility](2026-12-07-podcast-widget-compatibility.md) | Tests existing podcast providers in Homeboard, keeping app audio, hosted controls and dashboard restoration as separate outcomes. | Retired at Will’s direction; historical display/app-audio evidence retained, hosted playback unverified; [removal progress](../testing/2026-12-07-retire-podcast-apps.md) | Investigation |
| [Touch device UX redesign](2026-12-07-touch-device-ux.md) | Replaces remote-dependent phone/tablet navigation with visible destinations, safe paging, adaptive settings and explicit restoration/editing. | Proposed; reported screen-switching/settings-exit blockers define first acceptance | Feature / Fix |
| [Native podcast widget](2026-12-07-native-podcast-widget.md) | Homeboard-owned subscriptions, library, player and richer detail; assesses AntennaPod/Pocket Casts backend reuse with adaptive mockups and diagrams. | 0.1.209 installed/launch-verified on tablet; richer cards, browsing memory, phone feed entry/discovery implemented; 797 tests/lint passed; broader acceptance open | Feature |

- [Native podcast polish](2026-12-08-native-podcast-polish.md): richer cards,
  per-card selection, paired-phone feed entry and discovery; mockups and acceptance.

- [Touch navigation and settings implementation](../testing/2026-12-08-touch-navigation.md):
  production phone/tablet navigation, adaptive settings and preview controls; TV
  menus preserved; updated mockups and explicit hardware acceptance limits.

| [Touch interface: second design pass](2026-12-08-touch-interface-second-pass.md) | Replaces the rejected button-led touch design with swipe paging, readable cards, contextual editing/settings and podcast flows, with interactive phone/tablet mockups. | Implemented; numbered checks/hardware acceptance in progress | Feature |
| [Noticeboard and widget appearance](2026-12-08-noticeboard-and-widget-appearance.md) | Implements local messages, per-widget appearance, Trello list selection and remote movement across dashboard edges. | Working tree; physical acceptance pending | Feature |
| [Stereo oscilloscope](2026-12-08-stereo-oscilloscope.md) | Implements shared stereo audio acquisition, responsive waveforms and richer views; records Cast1 NPR evidence and remaining capture acceptance. | Implemented in 0.1.220; partial hardware acceptance | Feature |
| [Stereo spectrum analyzer](2026-12-08-spectrum-analyzer.md) | Plans stereo frequency analysis and shared Homeboard PCM processing, audible EQ controls, Before/After taps and responsive richer views. | Initial analyzer implemented; processor pending | Feature |
| [Advanced audio visualizer](2026-12-08-audio-visualizer.md) | Researches MilkDrop, 3DO, modern scene techniques and a trivial-only retro option; shared audio, scene gallery and all-size mockups. | Design only | Feature |
| [Temperature & humidity](2026-12-08-temperature-humidity.md) | Outdoor weather, complete TV span gallery, touch sizes, richer detail and shared weather data plan. | Initial implementation deployed; acceptance pending | Feature |
| [Magnet-link sharing](2026-12-10-magnet-sharing.md) | Records the magnet-only sharing decision and acceptance requirements for future seeding and source adapters. | Plan only | Feature |
| [Video player](2026-12-10-video-player.md) | Plays on-device video files and URLs on Cast1 through an embedded libvlc for VLC-wide format coverage, with a Videos widget and library, phone URL entry, resume, audio/subtitle tracks and honest errors; network shares, DLNA and 4K tracked as follow-ons. | [`e5a393f`](https://github.com/wbniv/homeboard-tv/commit/e5a393f) | Feature |
| [Video widget with Spectrum analyzer and Oscilloscope](2026-12-10-video-widget-with-visualizers.md) | A dashboard video tile that plays with sound beside the Spectrum analyzer and Oscilloscope, a library seeded with every fixture, and the decision (fork libvlc if needed, upstream first) on getting libvlc's audio into the shared audio layer. | Plan only; audio-tap spike next | Feature |
| [Video: play from a phone](2026-12-11-play-from-phone.md) | Plays a phone's video on the TV in two layers: a resumable upload from the paired-phone page, and Share → Play on Homeboard TV streaming with Range from a token-protected, LAN-only phone server over the control interface. | Plan for review | Feature |
| [The real player "closes itself" on Cast1: resume, not a crash](2026-12-11-player-closes-early.md) | Traces the player leaving mid-clip on Cast1 to a resumed saved place reaching the end, adds a `from_start` extra and `HB_PLAYER` log, and stops a clock-only forced demuxer counting as playback. | [`fc893e3`](https://github.com/wbniv/homeboard-tv/commit/fc893e3); device verification recorded | Fix |
| [Video: VLC parity extras](2026-12-11-video-vlc-parity-extras.md) | Adds a More panel (speed, picture size, audio delay), chapters and an audio-only screen to the player, with playlists, saved streams and folder auto-advance designed but deferred by Will, and subtitle delay and online search blocked on subtitles drawing. | Plan for review | Feature |
| [Audio-reactive screensaver](2026-12-11-audio-reactive-screensaver.md) | Adds a "When sound plays" layer (Calm by default, Spectrum, Oscilloscope) to the built-in screensavers that fades with Homeboard's own podcast sound, through an optional audio-frame callback and order-proof hub holders; Cast1 probe first. | Plan for review | Feature |
| [Live sync, shared undo and several devices on one TV](2026-12-12-live-sync-multi-client.md) | Replaces the draft-and-Update phone editor with live operations, one long-poll event channel, a shared undo history built from inverse operations and up to five devices approved one by one; planned, not built. | [`f92b755`](https://github.com/wbniv/homeboard-tv/commit/f92b755) | Feature |
| 2026‑12‑13 | [Stream a video from the phone to the TV, no upload first](2026-12-13-stream-from-phone.md) | The Homeboard app on the phone serves the file over Wi‑Fi with Range; the TV plays the link; the phone can sleep | plan |
| 2026‑12‑13 | [Podcasts full screen: a mono oscilloscope](2026-12-13-podcast-oscilloscope.md) | The scope widget's renderer, shared, as a bare mono trace under the now‑playing lines | plan |
| 2026‑12‑13 | [The phone page, redesigned](2026-12-13-phone-page-redesign.md) | App bar and tab bar, a Play page with a VTR and scrubber, drag and drop, and a settings pattern | plan |
| 2026‑12‑13 | [The QR code on the top row is the real code](2026-12-13-top-row-qr.md) | The scannable pairing code in the top row, always there, with the dialog one press away | built |
| 2026‑12‑13 | [A fast deploy gate: device check first, full suite after](2026-12-13-fast-deploy-gate.md) | Quick checks, install, the feature's e2e on the device, then the full suite in the background | built |
| 2026‑12‑13 | [The scrubber keeps its target until the TV arrives](2026-12-13-scrubber-pending-target.md) | A ring that stays and a flowing line until the TV is there, and big ▶▶ ◀◀ skip marks over the video | plan |
| 2026‑12‑13 | [The TV player's menu on the phone](2026-12-13-phone-player-options.md) | Audio, subtitles, speed, picture, delay and chapters from the Pixel, and a pause that stays out of the picture | plan |
| [Show where a video jump lands](2026-12-13-tv-jump-orientation.md) | Adds a TV jump timeline and phone scrubber fixes; device acceptance remains open. | [`3b24f8a`](https://github.com/wbniv/homeboard-tv/commit/3b24f8a) | Feature |

| [Stream to a tablet](2026-12-13-stream-to-tablet.md) | Uses the paired tablet receiver for phone video sources; physical playback acceptance remains open. | [`d1c233d`](https://github.com/wbniv/homeboard-tv/commit/d1c233d) | Feature |
| [Play a phone video on a Nest or Chromecast](2026-12-14-phone-to-nest.md) | Draft for review: Cast playback, Phase 2 simultaneous broadcasting to multiple screens, and a separately tracked MKV conversion test. | Draft for review | Feature |
| [Play MKV videos on Cast screens](2026-12-14-mkv-conversion.md) | Proposed conversion, phone workflow, engine comparison and real-device acceptance. | Draft for review | Feature |
| [Test phone-hosted video on the Nest Hub Max](2026-12-14-nest-hub-max-phone-stream-test.md) | Records coordinator-owned Cast playback and seek experiments with a Pixel-hosted MP4 and explicit evidence limits. | [`727cae8`](https://github.com/wbniv/homeboard-tv/commit/727cae8) | Investigation |
| [Broadcast a phone video to multiple screens](2026-12-14-multi-screen-broadcast.md) | Mixed-screen selection and independent Cast/Homeboard group controls are implemented; physical playback acceptance remains open. | Implementation in progress | Feature |
| [Add a screen to a video that is already playing](2026-12-17-add-screen-while-streaming.md) | Refactors the phone's two streaming systems into one with one set of features, then puts Add a screen (joins muted) and Remove beside Change screen. | Draft for review | Feature |
| [Stream page: remembered TVs, one name per screen, and Cast1's missing Cast](2026-12-18-stream-screens-remembered.md) | Approved TVs survive an app restart as "approval expired"; a Cast screen takes the name of the Homeboard TV at its address; why Cast1 stopped announcing Cast. | Built, phone check open | Fix |
| [Say which screens cannot play a video, before trying](2026-12-18-screens-that-cannot-play.md) | The phone reads a video's codecs and each screen's decoders, and marks a screen that cannot play it ("Can't play H.265 video") instead of offering it. | Approved, being built | Fix |
| [Watch together: measure before building](2026-12-18-watch-together-measurements.md) | Compares three ways to get a video to friends over the internet, including browsers passing pieces to each other, and checks whether Cast1 can keep step. | Draft for review | Investigation |
| [MKVs with Dolby audio: sound on Cast screens](2026-12-19-mkv-dolby-audio.md) | The Pixel decodes AC‑3 and E‑AC‑3 itself, so the phone converts Dolby audio to stereo AAC (Media3 Transformer) before a Cast screen plays the file; refusals name their reason. | Waiting for Will's decision | Feature |
| [Prefer Homeboard over Cast: pair a phone once](2026-12-19-prefer-homeboard-pairing.md) | A scan from the Homeboard app pairs the phone with that TV until removed (a Keystore key pair); the phone renews its session itself, so a paired TV plays in Homeboard whenever Homeboard is in front; threat model, Remove on the TV, Forget on the phone. | Decided, ready to build | Feature |
| [TV cleanup on the TV itself: no computer, no coordinator](2026-12-19-tv-cleanup-on-the-tv.md) | Homeboard pairs once with the TV's own Wireless debugging (code typed with the remote on its keypad over Settings) and inspects, cleans up and restores by itself; the developer wording goes first. | Decided, ready to build | Feature |
| [Typing with the remote: every text field gets Android's keyboard](2026-12-19-tv-text-entry.md) | On a 4K TV the dashboard is drawn in a surface without window focus, so Android refused its keyboard; one shared `TextEntry.field` opens an ordinary typing window there and types in place everywhere else. A sweep of every place to type on TV, tablet, phone and web follows. | Built on `tv-keyboard`, not merged | Fix |
