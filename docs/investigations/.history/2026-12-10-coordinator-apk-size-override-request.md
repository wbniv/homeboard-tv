| Date | Change |
|------|--------|
| [2026-12-10](https://github.com/wbniv/homeboard-tv/commit/2187617) | APK size override verified on Cast1; correct the notes that assumed a ceiling |
| [2026-12-10](https://github.com/wbniv/homeboard-tv/commit/485822b) | Forward the coordinator's LARGE_APK opt-in; record that the ceiling is not raised yet |
| [2026-12-10](https://github.com/wbniv/homeboard-tv/commit/60c86e0) | Move YouTube support out of the video player plan into a TODO item |
| [2026-12-10](https://github.com/wbniv/homeboard-tv/commit/db7f162) | Video player plan: YouTube and other sites through yt-dlp |
| [2026-12-10](https://github.com/wbniv/homeboard-tv/commit/e947d03) | Make the APK size override a real request, not a courtesy note |
| [2026-12-10](https://github.com/wbniv/homeboard-tv/commit/278b216) | Request a bounded override for the coordinator's 64 MiB APK cap |

<!--history-meta v1
2187617	author	Will Norris
2187617	added	9
2187617	deleted	6
2187617	files	1
2187617	body	Coordinator 0.1.389 has no administrator ceiling, only a fixed 512 MiB bound. A\n72,734,731-byte build (both ABIs, all fixtures) deployed to Cast1 with\nLARGE_APK sent automatically; the receipt's apk_size_overrides is recorded in\nthe testing record. The item moves from Watch to Done.\n\nCo-Authored-By: Claude Sonnet 5.5 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPt4TfBA2c7TP33nWM
485822b	author	Will Norris
485822b	added	9
485822b	deleted	0
485822b	files	1
485822b	body	Coordinator 0.1.388 adds LARGE_APK=<bytes> bounded by an administrator ceiling.\nThe Taskfile forwards it and deploy.py names the APK size when it exceeds 64 MiB,\ncovered by two tests. support still reports ceiling_bytes 67108864 and\noverride_supported false, so an APK above 64 MiB is still refused until the\nceiling is raised.\n\nCo-Authored-By: Claude Sonnet 5.5 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPt4TfBA2c7TP33nWM
60c86e0	author	Will Norris
60c86e0	added	6
60c86e0	deleted	5
60c86e0	files	1
60c86e0	body	The plan stays about the player. A new options record holds the resolver\noptions, the implementation decisions (LAN yt-dlp service first, interface\nfor a later on-device resolver, rewrite rejected) and the licensing decision\n(NewPipeExtractor is GPL-3.0, Homeboard is MIT). The TODO item carries both\ndecisions. Also adds the coverage recipe.\n\nCo-Authored-By: Claude Sonnet 5.5 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPt4TfBA2c7TP33nWM
db7f162	author	Will Norris
db7f162	added	8
db7f162	deleted	0
db7f162	files	1
db7f162	body	A page link is resolved by a LAN service running yt-dlp and played from the\nresolved URLs (separate audio via input-slave). On-device yt-dlp is deferred\nbecause Python and ffmpeg cannot fit beside libvlc under the 64 MiB cap; the\nsize-override request now names it as a second large dependency.\n\nCo-Authored-By: Claude Sonnet 5.5 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPt4TfBA2c7TP33nWM
e947d03	author	Will Norris
e947d03	added	13
e947d03	deleted	5
e947d03	files	1
e947d03	body	Will still wants the feature; shrinking is a stopgap. The request now says what\nthe override unlocks for video test fidelity, and TODO tracks it under Watch.\n\nCo-Authored-By: Claude Sonnet 5.5 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPt4TfBA2c7TP33nWM
278b216	author	Will Norris
278b216	added	95
278b216	deleted	0
278b216	files	1
278b216	body	The libvlc debug APK is 129 MB against a fixed cap with override_supported\nfalse. The request asks for an opt-in bounded by an owner-set ceiling, with\nvisible policy, honest accounting and a receipt.\n\nCo-Authored-By: Claude Sonnet 5.5 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPt4TfBA2c7TP33nWM
-->
