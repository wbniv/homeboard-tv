| Date | Change |
|------|--------|
| [2026-12-19](https://github.com/wbniv/homeboard-tv/commit/a2ebde5) | Remembered-screens plan step 6: PASS, Cast1 announces Cast again after a real restart |
| [2026-12-19](https://github.com/wbniv/homeboard-tv/commit/598ece2) | Remembered-screens plan step 6: Cast1 never rebooted; J-6572b8c89c9a was a plain readd |
| [2026-12-19](https://github.com/wbniv/homeboard-tv/commit/6b26437) | Remembered-screens plan step 6: Cast1 restarted, still announces no Cast |
| [2026-12-18](https://github.com/wbniv/homeboard-tv/commit/314cfdb) | Remembered TVs plan: results for steps 1-5, how-to, TODO |
| [2026-12-18](https://github.com/wbniv/homeboard-tv/commit/bb4f999) | Cast1 missing Cast: receiver runs without discovery since about 2026-12-11; stopped by a force stop, needs a restart |
| [2026-12-18](https://github.com/wbniv/homeboard-tv/commit/70c5f29) | Stream screens plan: mockups of remembered TVs and one name per screen |
| [2026-12-18](https://github.com/wbniv/homeboard-tv/commit/f624a02) | Plan: remember approved TVs, one name per screen, and Cast1's missing Cast |

<!--history-meta v1
a2ebde5	author	Will Norris
a2ebde5	added	11
a2ebde5	deleted	0
a2ebde5	files	1
a2ebde5	body	Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPCHYwUTRPwvKp8Taj
598ece2	author	Will Norris
598ece2	added	27
598ece2	deleted	2
598ece2	files	1
598ece2	body	The readd ran no reboot (no reboot phase, empty commands, no reboot\nrecord) and the inspect after it (J-52964963c0f9) reads an uptime of\n963,539 s, last boot 2026-12-07T19:51Z. A TLS device needs\nACK_WIRELESS_DEBUG_LOSS=true for REBOOT=true to be admitted. The\npost-'restart' scans therefore show the force-stopped receiver, not a\nfresh boot; the fresh-boot FAIL is withdrawn and the step is unchanged.\n\nCo-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPCHYwUTRPwvKp8Taj
6b26437	author	Will Norris
6b26437	added	3
6b26437	deleted	0
6b26437	files	1
6b26437	body	Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPCHYwUTRPwvKp8Taj
314cfdb	author	Will Norris
314cfdb	added	92
314cfdb	deleted	12
314cfdb	files	1
314cfdb	body	Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPCHYwUTRPwvKp8Taj
bb4f999	author	Will Norris
bb4f999	added	65
bb4f999	deleted	1
bb4f999	files	1
bb4f999	body	Part 3 of the stream-screens plan: the cause is inside Google's Cast receiver\n(no mDNS or SSDP after a receiver restart), not Homeboard, a setting or the\ncoordinator. A force-stop experiment left the receiver stopped; restarting\nCast1 waits for Will (Wireless debugging may need turning back on).\n\nCo-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPCHYwUTRPwvKp8Taj
70c5f29	author	Will Norris
70c5f29	added	3
70c5f29	deleted	0
70c5f29	files	1
70c5f29	body	Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPCHYwUTRPwvKp8Taj
f624a02	author	Will Norris
f624a02	added	92
f624a02	deleted	0
f624a02	files	1
f624a02	body	Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPCHYwUTRPwvKp8Taj
-->
