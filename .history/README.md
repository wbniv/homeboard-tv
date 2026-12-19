| Date | Change |
|------|--------|
| [2026-12-19](https://github.com/wbniv/homeboard-tv/commit/77e4065) | TV cleanup: the screen names no computer, project or coordinator |
| [2026-12-19](https://github.com/wbniv/homeboard-tv/commit/30b284d) | README: libvlc is rebuilt before distribution, not now |
| [2026-12-19](https://github.com/wbniv/homeboard-tv/commit/9cb7b37) | Licence: leave libvlc's GPL modules out before distribution (Will, 2026-12-19); list the Cast framework |
| [2026-12-19](https://github.com/wbniv/homeboard-tv/commit/51709b4) | Licence: the APK is distributed under GPL-3.0-or-later terms (libvlc includes x264) |
| [2026-12-18](https://github.com/wbniv/homeboard-tv/commit/bff3ffa) | Streaming: added screens join in place and muted; Change, Put it back, scan to add |
| [2026-12-08](https://github.com/wbniv/homeboard-tv/commit/d4efc8f) | Add noticeboards, shared widget appearance and touch sizing fix |
| [2026-12-08](https://github.com/wbniv/homeboard-tv/commit/9d4f891) | Add touch navigation and adaptive phone and tablet settings |
| [2026-12-08](https://github.com/wbniv/homeboard-tv/commit/62abdb3) | Polish podcast cards and add feed discovery and phone subscriptions |
| [2026-12-08](https://github.com/wbniv/homeboard-tv/commit/ab4dfe2) | Add native podcast player and retire external podcast experiments |
| [2026-11-19](https://github.com/wbniv/homeboard-tv/commit/e44944d) | Host Android app widgets with TV setup, full-screen controls and Undo |
| [2026-11-19](https://github.com/wbniv/homeboard-tv/commit/e43d0f7) | Record timer verification and update public documentation |
| [2026-11-19](https://github.com/wbniv/homeboard-tv/commit/97bdbc9) | Add cooking timers and one-off household alarms with phone controls |
| [2026-11-19](https://github.com/wbniv/homeboard-tv/commit/219392c) | Add dashboard and widget screenshots to README |
| [2026-11-19](https://github.com/wbniv/homeboard-tv/commit/015f574) | Publish signed Homeboard APK and update installation guides |
| [2026-11-19](https://github.com/wbniv/homeboard-tv/commit/421d56f) | Verify grocery restoration on Cast1 and record deployment evidence |
| [2026-11-19](https://github.com/wbniv/homeboard-tv/commit/15f1061) | Add phone-first grocery lists and optional pantry stock |
| [2026-11-19](https://github.com/wbniv/homeboard-tv/commit/6b13054) | Add reviewed cleanup execution and seed YouTube favorites |
| [2026-11-19](https://github.com/wbniv/homeboard-tv/commit/eb9adf6) | Add standalone cleanup connections and update setup manual |
| [2026-11-19](https://github.com/wbniv/homeboard-tv/commit/99e0a61) | Add one-page Homeboard TV quick start and printable user guide |
| [2026-11-19](https://github.com/wbniv/homeboard-tv/commit/7db11d2) | Calculate Wan Phra locally and persist offline holiday updates |
| [2026-11-18](https://github.com/wbniv/homeboard-tv/commit/0a7ba57) | Add read-only TV cleanup inspection and recovery foundation |
| [2026-11-18](https://github.com/wbniv/homeboard-tv/commit/539e9fc) | Complete TV controls and wallpaper provider directory |
| [2026-11-17](https://github.com/wbniv/homeboard-tv/commit/67c700a) | Reveal wallpaper previews and align Appearance directions |
| [2026-11-17](https://github.com/wbniv/homeboard-tv/commit/01eb586) | Add dashboard-first phone controls and native world clocks |
| [2026-11-17](https://github.com/wbniv/homeboard-tv/commit/460eea9) | Add a TV-approved phone editor for widgets and dashboard layout |
| [2026-11-17](https://github.com/wbniv/homeboard-tv/commit/4fdbaf9) | Add full-screen widget drilldowns and dense dashboard browsing |
| [2026-11-17](https://github.com/wbniv/homeboard-tv/commit/d77eeab) | Keep the default dashboard on one screen and remove its preview trap |
| [2026-11-17](https://github.com/wbniv/homeboard-tv/commit/10cab3c) | Fix empty Home navigation and add the default dashboard |
| [2026-11-17](https://github.com/wbniv/homeboard-tv/commit/f30db99) | Use automatic Rain location and deploy dashboard updates to both TVs |
| [2026-11-16](https://github.com/wbniv/homeboard-tv/commit/f16c73d) | Add native rain forecast widget and review workflow |
| [2026-11-16](https://github.com/wbniv/homeboard-tv/commit/bce5426) | Add combined calendar ranges and visual grid previews |
| [2026-11-16](https://github.com/wbniv/homeboard-tv/commit/91a9669) | Record combined 0.1.19 deployment and 53 passing menu regressions |
| [2026-11-16](https://github.com/wbniv/homeboard-tv/commit/00d4796) | Add native English and Thai language selection |
| [2026-11-16](https://github.com/wbniv/homeboard-tv/commit/e1dae89) | Verify background-fill opacity on Cast1 in 0.1.14 |
| [2026-11-16](https://github.com/wbniv/homeboard-tv/commit/a6727ae) | Deploy combined wallpaper host and dashboard styles as 0.1.13 |
| [2026-11-16](https://github.com/wbniv/homeboard-tv/commit/ad798a2) | Host Projectivy wallpaper providers with independent UI opacity |
| [2026-11-16](https://github.com/wbniv/homeboard-tv/commit/bed1ea1) | Document dashboard styles and coordinated deployment handoff |
| [2026-11-16](https://github.com/wbniv/homeboard-tv/commit/531779b) | Match Google TV app focus and version each deployment |
| [2026-11-16](https://github.com/wbniv/homeboard-tv/commit/b2c5553) | homeboard: initialize TV dashboard project |

<!--history-meta v1
77e4065	author	Will Norris
77e4065	added	9
77e4065	deleted	9
77e4065	files	1
77e4065	body	Step 1 of docs/plans/2026-12-19-tv-cleanup-on-the-tv.md. The TV cleanup screen told\nviewers to run `task cleanup:serve` on a computer and enrol the TV through the device\ncoordinator. It now says, in English and Thai, that Homeboard will soon switch off TV\napps you don't use right there with the remote, that it isn't ready yet, and that\nnothing on the TV has been changed. The entry is renamed "TV cleanup".\n\nThe user guide says the same; the companion and coordinator instructions move to\ndocs/testing/cleanup-companion.md as a developer and test tool, and README.md and the\ntesting records point there. TvCleanupInterimTest checks both languages for developer\nwords and that the screen opens from Home settings and Back returns.\n\nCo-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPCHYwUTRPwvKp8Taj
30b284d	author	Will Norris
30b284d	added	1
30b284d	deleted	1
30b284d	files	1
30b284d	body	Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPCHYwUTRPwvKp8Taj
9cb7b37	author	Will Norris
9cb7b37	added	8
9cb7b37	deleted	6
9cb7b37	files	1
9cb7b37	body	The notices never listed play-services-cast-framework, which is closed source (Android\nSDK License, per its POM) and cannot sit under the GPL with libvlc's x264. Records the\ndecision, says builds should not be distributed publicly until the LGPL libvlc ships,\nand parks the rebuild (plus the SPAKE2 swap) for before the first public release.\n\nCo-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPCHYwUTRPwvKp8Taj
51709b4	author	Will Norris
51709b4	added	5
51709b4	deleted	0
51709b4	files	1
51709b4	body	Will, 2026-12-19: accepted, as long as the APK stays GPL because of libvlc.\nlibvlc-all 3.7.2's POM says LGPL-2.1, but its libvlc.so contains x264 and\ndeclares GPL-2.0-or-later. README and THIRD_PARTY_NOTICES say how the APK is\nlicensed and where its source is; the About screen says so in English and\nThai; the video player plan's LGPL-2.1 is struck through and corrected. If\nlibvlc is ever rebuilt without its GPL parts, revisit the ADB client.\n\nCo-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPCHYwUTRPwvKp8Taj
bff3ffa	author	Will Norris
bff3ffa	added	1
bff3ffa	deleted	0
bff3ffa	files	1
bff3ffa	body	A screen added to a running video loads where the others are, a little\nahead for the time loading takes, and is moved once, alone, if it is more\nthan 2 s off. The others are sent nothing. It makes no sound until it is\nunmuted: a Homeboard TV opens the video silent, a Cast screen loads it\npaused, mutes it and then plays. A screen that cannot confirm the mute\ndoes not start. A device muted as a whole gets its sound back at the end.\n\nChange screen carries on from the same point with sound, and the old\nscreen plays until the new one does. Remove offers Put it back for 10 s.\nScanning another TV's code during a stream offers to add it. The next\nvideo stays silent on a screen that is muted.\n\nCo-Authored-By: Claude Fable 5.2 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPkvbQYRXDg4Q3ikhX
d4efc8f	author	Will Norris
d4efc8f	added	3
d4efc8f	deleted	0
d4efc8f	files	1
d4efc8f	body	Implement local messages and archive, richer views, per-widget appearance, Trello list selection and remote moves across dashboard edges. Route touch Size actions into the touch arrangement draft.\n\nInclude the researched stereo oscilloscope plan, generated mockups and interactive review, refreshed widget investigations, and validation/deployment records. Android validation passed 843 tests; Chromium and WebKit preview checks passed.
9d4f891	author	Will Norris
9d4f891	added	1
9d4f891	deleted	0
9d4f891	files	1
62abdb3	author	Will Norris
62abdb3	added	1
62abdb3	deleted	1
62abdb3	files	1
ab4dfe2	author	Will Norris
ab4dfe2	added	1
ab4dfe2	deleted	0
ab4dfe2	files	1
ab4dfe2	body	Seed NPR once, support public-feed subscriptions, queue and resume through a Media3 service, and provide native dashboard controls and richer detail. Preserve progress across refresh and episode changes.\n\nInclude confirmed legacy-app configuration retirement, reviewed plans/mockups, and tablet evidence. Validation: 792 Android tests and debug lint passed; attended NPR audio and Home controls confirmed. Remaining fleet connection and broader UI checks are documented.
e44944d	author	Will Norris
e44944d	added	1
e44944d	deleted	0
e44944d	files	1
e43d0f7	author	Will Norris
e43d0f7	added	4
e43d0f7	deleted	0
e43d0f7	files	1
97bdbc9	author	Will Norris
97bdbc9	added	2
97bdbc9	deleted	0
97bdbc9	files	1
219392c	author	Will Norris
219392c	added	74
219392c	deleted	24
219392c	files	1
015f574	author	Will Norris
015f574	added	6
015f574	deleted	2
015f574	files	1
421d56f	author	Will Norris
421d56f	added	6
421d56f	deleted	0
421d56f	files	1
15f1061	author	Will Norris
15f1061	added	10
15f1061	deleted	0
15f1061	files	1
6b13054	author	Will Norris
6b13054	added	3
6b13054	deleted	0
6b13054	files	1
eb9adf6	author	Will Norris
eb9adf6	added	1
eb9adf6	deleted	1
eb9adf6	files	1
99e0a61	author	Will Norris
99e0a61	added	1
99e0a61	deleted	0
99e0a61	files	1
7db11d2	author	Will Norris
7db11d2	added	15
7db11d2	deleted	7
7db11d2	files	1
0a7ba57	author	Will Norris
0a7ba57	added	17
0a7ba57	deleted	6
0a7ba57	files	1
539e9fc	author	Will Norris
539e9fc	added	25
539e9fc	deleted	5
539e9fc	files	1
539e9fc	body	Add fixed configurable clock cards, per-TV phone shortcuts, hold-Back Undo and independent widget background opacity. Add the TV and phone provider directory with reviewed Play/publisher links, QR fallback and Weather v2.11 exclusion; fix first-launch widget identity initialization.\n\nUpdate user guides, plans and compatibility dispositions. Record seven reviewed Cast1 directory/dashboard captures, four phone captures, QR decoding and four provider baselines. Container verification passed 472 JVM tests and lint; 0.1.59 is verified on Cast1 and queued for unreachable Cast2. Store round trips and remaining backend/account-dependent checks stay explicit.
67c700a	author	Will Norris
67c700a	added	1
67c700a	deleted	1
67c700a	files	1
01eb586	author	Will Norris
01eb586	added	7
01eb586	deleted	2
01eb586	files	1
460eea9	author	Will Norris
460eea9	added	9
460eea9	deleted	0
460eea9	files	1
460eea9	body	Serve a temporary local web editor with QR pairing, per-instance configuration, draft preview and revision conflicts. Commit layout and Air settings together with composite Undo and operation receipts. Deploy 0.1.40 to both TVs. Container checks and native Android HTTP integration passed; external physical-phone LAN acceptance remains unverified after connection timeouts.
4fdbaf9	author	Will Norris
4fdbaf9	added	11
4fdbaf9	deleted	1
4fdbaf9	files	1
d77eeab	author	Will Norris
d77eeab	added	4
d77eeab	deleted	4
d77eeab	files	1
d77eeab	body	Apply the default immediately with Undo, fit all four cards even on two-row grids, and allow Right from populated settings, Undo and the final arrangement-preview edge. The actual retained Cast1 dashboard was arranged through the menu and verified with Right to All Apps and Back. Install identical 0.1.32 APKs on both TVs.
10cab3c	author	Will Norris
10cab3c	added	13
10cab3c	deleted	0
10cab3c	files	1
10cab3c	body	Keep saved empty layouts navigable, add a four-widget first-run layout and an explicit preset with preview, Cancel and Undo. Container checks pass 429 JVM tests and lint; the same 0.1.30 APK is installed on both TVs.
f30db99	author	Will Norris
f30db99	added	18
f30db99	deleted	3
f30db99	files	1
f16c73d	author	Will Norris
f16c73d	added	13
f16c73d	deleted	0
f16c73d	files	1
f16c73d	body	Add configurable hourly and following-day rain forecasts, location selection, cached data, animated clouds and adaptive widget layouts. Include English/Thai resources, model tests, an isolated debug review activity and implementation documentation.\n\nRecorded validation: 402 JVM tests, six calendar pipeline checks, lint, resource parity and APK/bundle packaging passed. Cast1 installation and visual acceptance remain pending coordinator transport recovery.
bce5426	author	Will Norris
bce5426	added	7
bce5426	deleted	3
bce5426	files	1
bce5426	body	Combine reviewed offline holiday providers into one event-only Calendar widget with 7/30/custom lookahead, Monday week ranges, source controls and flag-colored date cards. Add replayable JSON normalization and assembly, tests, English/Thai resources and representative grid row/column previews.\n\nValidated 394 JVM tests, six pipeline tests, lint and APK packaging; deployed and visually checked 0.1.21 on Cast1. Live emergency refresh and the validated lunar calculator remain pending.
91a9669	author	Will Norris
91a9669	added	12
91a9669	deleted	13
91a9669	files	1
00d4796	author	Will Norris
00d4796	added	6
00d4796	deleted	0
00d4796	files	1
e1dae89	author	Will Norris
e1dae89	added	4
e1dae89	deleted	2
e1dae89	files	1
a6727ae	author	Will Norris
a6727ae	added	5
a6727ae	deleted	4
a6727ae	files	1
ad798a2	author	Will Norris
ad798a2	added	6
ad798a2	deleted	0
ad798a2	files	1
bed1ea1	author	Will Norris
bed1ea1	added	12
bed1ea1	deleted	0
bed1ea1	files	1
531779b	author	Will Norris
531779b	added	5
531779b	deleted	0
531779b	files	1
531779b	body	Add circular adaptive artwork, independent icon and label focus, and a cached\nring and halo with lifecycle and reduced-motion handling. Preserve Home layout\nwhile allowing larger circular icons in All Apps.\n\nPolish compass label geometry and About source links. Generate APK versionName\nfrom major.minor.versionCode and add containerized bump/deploy tasks with frozen\nartifacts and coordinator evidence.\n\nValidation: 348 unit tests, lint with zero errors, and debug APK assembly.\nDeploy 0.1.4 on Cast1 and verify focus, halo cleanup and the installed About\nversion. Submit the same APK to Cast2; its coordinator preflight fails with\npersonal-install-unverified. Reference motion calibration remains open.
b2c5553	author	Will Norris
b2c5553	added	68
b2c5553	deleted	0
b2c5553	files	1
-->
