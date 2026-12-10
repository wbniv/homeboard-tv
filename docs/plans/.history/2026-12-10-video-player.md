| Date | Change |
|------|--------|
| [2026-12-10](https://github.com/wbniv/homeboard-tv/commit/a23c3ee) | Video player: embed libvlc for VLC-wide coverage and support URLs |
| [2026-12-10](https://github.com/wbniv/homeboard-tv/commit/e5a393f) | Plan the video player (on-device files, Cast1 first) and queue its follow-ons |

<!--history-meta v1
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
