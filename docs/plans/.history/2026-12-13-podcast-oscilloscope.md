| Date | Change |
|------|--------|
| [2026-12-13](https://github.com/wbniv/homeboard-tv/commit/e4badc2) | Podcasts on a TV: two columns, a mono scope, and episodes on a timeline (Variant B) |
| [2026-12-13](https://github.com/wbniv/homeboard-tv/commit/6c8db7e) | Plan: finding earlier episodes (Earlier row, browse by date, search) and the 200-episode limit |
| [2026-12-13](https://github.com/wbniv/homeboard-tv/commit/8934912) | Plan: the speed chip gets a visual hint (label, five notches, what OK does next) |
| [2026-12-13](https://github.com/wbniv/homeboard-tv/commit/a53de44) | Plan: episodes on a timeline as a variant, and feeds that refresh themselves instead of a Refresh button |
| [2026-12-13](https://github.com/wbniv/homeboard-tv/commit/3fcbd71) | Plan: a mono oscilloscope on the Podcasts full screen, with the layout refined around it |

<!--history-meta v1
e4badc2	author	Will Norris
e4badc2	added	8
e4badc2	deleted	0
e4badc2	files	1
e4badc2	body	The TV layout of the Podcasts full screen is rebuilt to the plan's\nVariant B mockup. Left: one now-playing card with show, episode, the bare\nmono scope, a progress bar with elapsed and remaining time, and one\ntransport row (back 15, pause, forward 30, and a speed chip with a label,\nfive notches and an "OK -> next" caption while focused). Title row: Add\npodcast, Up next, Podcast options; Refresh and Unsubscribe live only in\nthe options popup. Right: show chips, "Episodes - last 7 days" with\n"Updated N ago", a 7-day overview strip (EpisodeTimelineStrip) and the\nrows on a rail grouped by day with gap markers. The focused row shows\nPlay, Resume or Pause and Add to queue; OK opens the details as before.\nFocus is restored to the same row, button or chip after a re-render.\n\nPodcastTimeline.TIMELINE=false draws Variant A: plain rows in the same\ncolumns. The screen fetches the selected feed on opening only when the\nstored fetch time is older than 30 minutes. The touch layout is unchanged.\nMainActivity passes reducedMotion() to the new constructor parameter.\n\nCo-Authored-By: Claude Sonnet 5.5 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPt4TfBA2c7TP33nWM
6c8db7e	author	Will Norris
6c8db7e	added	38
6c8db7e	deleted	0
6c8db7e	files	1
6c8db7e	body	The mockups for these landed in the previous commit.\n\nCo-Authored-By: Claude Sonnet 5.5 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPt4TfBA2c7TP33nWM
8934912	author	Will Norris
8934912	added	1
8934912	deleted	1
8934912	files	1
8934912	body	Co-Authored-By: Claude Sonnet 5.5 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPt4TfBA2c7TP33nWM
a53de44	author	Will Norris
a53de44	added	15
a53de44	deleted	1
a53de44	files	1
a53de44	body	Co-Authored-By: Claude Sonnet 5.5 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPt4TfBA2c7TP33nWM
3fcbd71	author	Will Norris
3fcbd71	added	63
3fcbd71	deleted	0
3fcbd71	files	1
3fcbd71	body	Mockups of the proposed screen and of today's, a diagram of how the widget's renderer is shared,\nand the verification checklist. Nothing is built yet.\n\nCo-Authored-By: Claude Sonnet 5.5 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPt4TfBA2c7TP33nWM
-->
