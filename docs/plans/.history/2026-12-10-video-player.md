| Date | Change |
|------|--------|
| [2026-12-10](https://github.com/wbniv/homeboard-tv/commit/4452c99) | Video player: record runs 2 and 3, withdraw the damaged-counter claim, queue the coverage gaps |
| [2026-12-10](https://github.com/wbniv/homeboard-tv/commit/60c86e0) | Move YouTube support out of the video player plan into a TODO item |
| [2026-12-10](https://github.com/wbniv/homeboard-tv/commit/db7f162) | Video player plan: YouTube and other sites through yt-dlp |
| [2026-12-10](https://github.com/wbniv/homeboard-tv/commit/a4ff2fd) | Video player foundation: libvlc 3.7.2, engine wrapper, fixtures, coverage runner |
| [2026-12-10](https://github.com/wbniv/homeboard-tv/commit/a23c3ee) | Video player: embed libvlc for VLC-wide coverage and support URLs |
| [2026-12-10](https://github.com/wbniv/homeboard-tv/commit/e5a393f) | Plan the video player (on-device files, Cast1 first) and queue its follow-ons |

<!--history-meta v1
4452c99	author	Will Norris
4452c99	added	12
4452c99	deleted	8
4452c99	files	1
4452c99	body	Run 3 on Cast1 (0.1.243): 45 pass, 4 fail, 4 info of 53; real footage plays cleanly.\ndemuxCorrupted was always 0 and demuxDiscontinuity was 2 on clean MP4s, so the\nplan no longer claims they drive a damaged chip. The runner now needs a picture\nor audio for a pass, not just a moving clock (the junk-prefixed TS was a false\npass). All eleven channel videos are downloaded; TODO tracks the matrix run and\nthe gaps.\n\nCo-Authored-By: Claude Sonnet 5.5 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPt4TfBA2c7TP33nWM
60c86e0	author	Will Norris
60c86e0	added	10
60c86e0	deleted	57
60c86e0	files	1
60c86e0	body	The plan stays about the player. A new options record holds the resolver\noptions, the implementation decisions (LAN yt-dlp service first, interface\nfor a later on-device resolver, rewrite rejected) and the licensing decision\n(NewPipeExtractor is GPL-3.0, Homeboard is MIT). The TODO item carries both\ndecisions. Also adds the coverage recipe.\n\nCo-Authored-By: Claude Sonnet 5.5 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPt4TfBA2c7TP33nWM
db7f162	author	Will Norris
db7f162	added	57
db7f162	deleted	8
db7f162	files	1
db7f162	body	A page link is resolved by a LAN service running yt-dlp and played from the\nresolved URLs (separate audio via input-slave). On-device yt-dlp is deferred\nbecause Python and ffmpeg cannot fit beside libvlc under the 64 MiB cap; the\nsize-override request now names it as a second large dependency.\n\nCo-Authored-By: Claude Sonnet 5.5 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPt4TfBA2c7TP33nWM
a4ff2fd	author	Will Norris
a4ff2fd	added	62
a4ff2fd	deleted	20
a4ff2fd	files	1
a4ff2fd	body	libvlc 3.7.2 is the newest release that builds at compileSdk 34. VideoEngine\nwraps it so the app and tests never touch native types; the debug-only\nVideoCoverageActivity plays every generated fixture and logs a matrix.\ndev/video-fixtures.sh generates 40 clips including 18 mangled ones. The plan now\nsays damaged files play what is recoverable and adds play-from-phone.\n\nCo-Authored-By: Claude Sonnet 5.5 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPt4TfBA2c7TP33nWM
a23c3ee	author	Will Norris
a23c3ee	added	157
a23c3ee	deleted	116
a23c3ee	files	1
a23c3ee	body	ExoPlayer plays only what the device decoders and extractors handle, which\ncontradicts the goal of playing whatever is thrown at it. The plan now embeds\nlibvlc 3.7.8 (LGPL-2.1, two ABIs), measures a format coverage matrix on Cast1,\nflags heavy files instead of rejecting them, and adds Open a URL with entry on\nthe paired phone. The fallback-engine and URL follow-on TODOs are folded in;\nthe network-share and DLNA items now describe browse and credential work.\n\nCo-Authored-By: Claude Sonnet 5.5 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPt4TfBA2c7TP33nWM
e5a393f	author	Will Norris
e5a393f	added	259
e5a393f	deleted	0
e5a393f	files	1
e5a393f	body	Plan with Cooper review, three diagrams, seven mockup states and 13\nverification steps. TODO gains the player plus follow-ons for network shares,\nDLNA, URLs and streams, USB and folder grants, 4K and HDR, a fallback decode\nengine, touch controls and VLC parity extras. The candidates entry no longer\nlists temperature and humidity, which shipped.\n\nCo-Authored-By: Claude Sonnet 5.5 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPt4TfBA2c7TP33nWM
-->
