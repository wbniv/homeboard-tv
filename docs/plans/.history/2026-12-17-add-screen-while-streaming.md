| Date | Change |
|------|--------|
| [2026-12-17](https://github.com/wbniv/homeboard-tv/commit/a6ac140) | Streaming: rename the multi-screen code to what it will run, every stream |
| [2026-12-17](https://github.com/wbniv/homeboard-tv/commit/58e8584) | Add-a-screen plan: unplayable files are not always known in advance |
| [2026-12-17](https://github.com/wbniv/homeboard-tv/commit/694059e) | Add-a-screen plan: refactor first, one set of features, muted joins |
| [2026-12-17](https://github.com/wbniv/homeboard-tv/commit/c8dde63) | Plan: add a screen to a video that is already playing |

<!--history-meta v1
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
