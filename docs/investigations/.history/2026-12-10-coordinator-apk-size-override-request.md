| Date | Change |
|------|--------|
| [2026-12-10](https://github.com/wbniv/homeboard-tv/commit/278b216) | Request a bounded override for the coordinator's 64 MiB APK cap |

<!--history-meta v1
278b216	author	Will Norris
278b216	added	95
278b216	deleted	0
278b216	files	1
278b216	body	The libvlc debug APK is 129 MB against a fixed cap with override_supported\nfalse. The request asks for an opt-in bounded by an owner-set ceiling, with\nvisible policy, honest accounting and a receipt.\n\nCo-Authored-By: Claude Sonnet 5.5 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPt4TfBA2c7TP33nWM
-->
