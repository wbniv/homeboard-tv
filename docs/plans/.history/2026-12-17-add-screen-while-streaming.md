| Date | Change |
|------|--------|
| [2026-12-18](https://github.com/wbniv/homeboard-tv/commit/29cceb2) | Add-a-screen plan: two real screens under 1 s apart by eye |
| [2026-12-18](https://github.com/wbniv/homeboard-tv/commit/9ba9500) | Add-a-screen plan: first real screens together; TODO: say which screens cannot play a video |
| [2026-12-18](https://github.com/wbniv/homeboard-tv/commit/eee81a2) | Stream page: remember approved TVs, and one name per screen |
| [2026-12-18](https://github.com/wbniv/homeboard-tv/commit/ab4af95) | Go to a time: guard the sheet title's heading role for API 26 and 27 |
| [2026-12-18](https://github.com/wbniv/homeboard-tv/commit/03f56a8) | Go to a time: plan results for steps 4 and 17, how-to, TODO |
| [2026-12-18](https://github.com/wbniv/homeboard-tv/commit/98fc795) | Add-a-screen plan: Will chose Go to a time over bookmarks |
| [2026-12-18](https://github.com/wbniv/homeboard-tv/commit/bb6dd13) | Add-a-screen plan: merged to main, worktrees and branches removed |
| [2026-12-18](https://github.com/wbniv/homeboard-tv/commit/00fe997) | Add-a-screen plan: results for 0.1.344 |
| [2026-12-18](https://github.com/wbniv/homeboard-tv/commit/32c06df) | Stream page: fit a screen the size of an iPhone 12's; write up resume |
| [2026-12-18](https://github.com/wbniv/homeboard-tv/commit/1fdef21) | Record the first real-TV run of joining, and bump to 0.1.343 |
| [2026-12-18](https://github.com/wbniv/homeboard-tv/commit/bff3ffa) | Streaming: added screens join in place and muted; Change, Put it back, scan to add |
| [2026-12-17](https://github.com/wbniv/homeboard-tv/commit/8a61114) | Add-a-screen plan: mockups for bookmarks, next to Go to a time |
| [2026-12-17](https://github.com/wbniv/homeboard-tv/commit/b72942a) | Streaming: one system for one screen or several, with one set of features |
| [2026-12-17](https://github.com/wbniv/homeboard-tv/commit/a6ac140) | Streaming: rename the multi-screen code to what it will run, every stream |
| [2026-12-17](https://github.com/wbniv/homeboard-tv/commit/58e8584) | Add-a-screen plan: unplayable files are not always known in advance |
| [2026-12-17](https://github.com/wbniv/homeboard-tv/commit/694059e) | Add-a-screen plan: refactor first, one set of features, muted joins |
| [2026-12-17](https://github.com/wbniv/homeboard-tv/commit/c8dde63) | Plan: add a screen to a video that is already playing |

<!--history-meta v1
29cceb2	author	Will Norris
29cceb2	added	1
29cceb2	deleted	1
29cceb2	files	1
29cceb2	body	Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPCHYwUTRPwvKp8Taj
9ba9500	author	Will Norris
9ba9500	added	4
9ba9500	deleted	0
9ba9500	files	1
9ba9500	body	Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPCHYwUTRPwvKp8Taj
eee81a2	author	Will Norris
eee81a2	added	2
eee81a2	deleted	1
eee81a2	files	1
eee81a2	body	ScreenApprovals keeps each approved TV's id, name, address and last\napproval time (never its token) and lists them as expired in a new\nprocess; at most eight, the oldest approval replaced, and a different\nTV at a remembered address replaces it. ScreenFinder.merge names a Cast\nrow after the Homeboard TV at its address, with the Cast name in the\nrow's second line.\n\nCo-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPCHYwUTRPwvKp8Taj
ab4af95	author	Will Norris
ab4af95	added	4
ab4af95	deleted	0
ab4af95	files	1
ab4af95	body	task check's lint caught setAccessibilityHeading, which needs API 28.\nPlan records the full check: 1319 tests, 0 failures, lint clean.\n\nCo-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPCHYwUTRPwvKp8Taj
03f56a8	author	Will Norris
03f56a8	added	32
03f56a8	deleted	4
03f56a8	files	1
03f56a8	body	Built and tested in the container; not yet tried on the phone.\n\nCo-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPCHYwUTRPwvKp8Taj
98fc795	author	Will Norris
98fc795	added	5
98fc795	deleted	3
98fc795	files	1
98fc795	body	Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPCHYwUTRPwvKp8Taj
bb6dd13	author	Will Norris
bb6dd13	added	6
bb6dd13	deleted	4
bb6dd13	files	1
bb6dd13	body	Co-Authored-By: Claude Fable 5.2 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPkvbQYRXDg4Q3ikhX
00fe997	author	Will Norris
00fe997	added	31
00fe997	deleted	0
00fe997	files	1
00fe997	body	The page-fit numbers at both sizes, the resume tests, the full suite\nand where 0.1.344 is installed.\n\nCo-Authored-By: Claude Fable 5.2 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPkvbQYRXDg4Q3ikhX
32c06df	author	Will Norris
32c06df	added	59
32c06df	deleted	1
32c06df	files	1
32c06df	body	Will, 2026-12-18: "check size on iPhone 12, too". At 390 x 763 dp (its\n390 x 844 points less the notch and the home bar) two screens needed\n765 dp. The cards are now 8 dp apart and the page's own padding is\nsmaller: 743 dp there, 738 dp of 790 on the Pixel. The fit test runs at\nboth sizes, in English and Thai, with one screen and with two, and\nprints what the page needs.\n\nThe plan and the how-to now describe "Continue where it stopped" and\nthe page that fits, with pictures drawn from the real page.\n\nCo-Authored-By: Claude Fable 5.2 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPkvbQYRXDg4Q3ikhX
1fdef21	author	Will Norris
1fdef21	added	21
1fdef21	deleted	1
1fdef21	files	1
1fdef21	body	Co-Authored-By: Claude Fable 5.2 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPkvbQYRXDg4Q3ikhX
bff3ffa	author	Will Norris
bff3ffa	added	20
bff3ffa	deleted	2
bff3ffa	files	1
bff3ffa	body	A screen added to a running video loads where the others are, a little\nahead for the time loading takes, and is moved once, alone, if it is more\nthan 2 s off. The others are sent nothing. It makes no sound until it is\nunmuted: a Homeboard TV opens the video silent, a Cast screen loads it\npaused, mutes it and then plays. A screen that cannot confirm the mute\ndoes not start. A device muted as a whole gets its sound back at the end.\n\nChange screen carries on from the same point with sound, and the old\nscreen plays until the new one does. Remove offers Put it back for 10 s.\nScanning another TV's code during a stream offers to add it. The next\nvideo stays silent on a screen that is muted.\n\nCo-Authored-By: Claude Fable 5.2 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPkvbQYRXDg4Q3ikhX
8a61114	author	Will Norris
8a61114	added	17
8a61114	deleted	1
8a61114	files	1
8a61114	body	Will: "maybe a way to bookmark and then click to resume from bookmark?\nmake mockups and we'll see". Neither is built until he has chosen.\n\nCo-Authored-By: Claude Fable 5.2 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPkvbQYRXDg4Q3ikhX
b72942a	author	Will Norris
b72942a	added	3
b72942a	deleted	1
b72942a	files	1
b72942a	body	The phone had two ways to stream, and the one you started with decided\nwhat you could do later. Every stream is now a StreamSession: a list of\nscreens, one or more. The page, the notification and the lock screen read\none StreamState. BroadcastActivity, CastDestinations and the\nsingle-screen half of StreamService are gone.\n\nThe same on every screen now: a missed reply is waited out for two\nminutes, quick skips add up, a busy screen asks before it is replaced, an\nMKV is prepared once and shared by Cast screens, another video can be\nchosen while streaming, the stream ends by itself, and the phone's volume\nkeys work. An idle Nest is not called busy. ScreenContractTest runs the\nsame tests against a Homeboard TV and a Cast screen.\n\nCo-Authored-By: Claude Fable 5.2 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPkvbQYRXDg4Q3ikhX
a6ac140	author	Will Norris
a6ac140	added	31
a6ac140	deleted	16
a6ac140	files	1
a6ac140	body	StreamBroadcast is StreamScreens, its runtime StreamSession, the two\nreceivers HomeboardScreen and CastScreen. StreamBroadcastServers was used\nonly by tests and is gone. No behaviour change. The plan gains Go to a\ntime, an icon on Change screen, and Will's answer on changing screens.\n\nCo-Authored-By: Claude Fable 5.2 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPkvbQYRXDg4Q3ikhX
58e8584	author	Will Norris
58e8584	added	1
58e8584	deleted	1
58e8584	files	1
58e8584	body	Co-Authored-By: Claude Fable 5.2 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPkvbQYRXDg4Q3ikhX
694059e	author	Will Norris
694059e	added	114
694059e	deleted	49
694059e	files	1
694059e	body	Will: added screens come up muted, Change screen keeps its sound, and the\ntwo streaming systems call for refactoring, normalization and\nharmonization. Stage 1 is now that refactor, with a feature table that\nsays how each feature behaves on every kind and number of screens.\n\nCo-Authored-By: Claude Fable 5.2 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPkvbQYRXDg4Q3ikhX
c8dde63	author	Will Norris
c8dde63	added	177
c8dde63	deleted	0
c8dde63	files	1
c8dde63	body	Will, while streaming: "i want to add a screen (and later be able to\nremove it, ofc)". Every stream would run on the multi-screen code, so a\nnormal stream gets Add a screen and Remove beside Change screen.\n\nCo-Authored-By: Claude Fable 5.2 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPkvbQYRXDg4Q3ikhX
-->
