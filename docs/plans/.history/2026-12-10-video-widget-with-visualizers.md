| Date | Change |
|------|--------|
| [2026-12-11](https://github.com/wbniv/homeboard-tv/commit/69d5be4) | Audio spike caveat: Cast1 has no audio output, so its capture and Visualizer results are not conclusive |
| [2026-12-11](https://github.com/wbniv/homeboard-tv/commit/fa94a10) | Audio-tap spike result: route B (libvlc callback binding) |
| [2026-12-10](https://github.com/wbniv/homeboard-tv/commit/8020ae8) | Video widget plan, audio-tap spike, library seeding, 27 new fixtures, focus fix |

<!--history-meta v1
69d5be4	author	Will Norris
69d5be4	added	1
69d5be4	deleted	0
69d5be4	files	1
69d5be4	body	Co-Authored-By: Claude Sonnet 5.5 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPt4TfBA2c7TP33nWM
fa94a10	author	Will Norris
fa94a10	added	10
fa94a10	deleted	0
fa94a10	files	1
fa94a10	body	On Cast1 the Visualizer is unavailable (error -3) and system capture connects but\nreads silence while libvlc plays the stereo oracle, so the decision is the\ncallback binding, upstream first, fork if needed. Records the spike frames and the\nsecond library-seeding run (80 videos and 9 audio files; one failure to name).\n\nCo-Authored-By: Claude Sonnet 5.5 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPt4TfBA2c7TP33nWM
8020ae8	author	Will Norris
8020ae8	added	249
8020ae8	deleted	0
8020ae8	files	1
8020ae8	body	Plan: a dashboard video tile with sound beside the Spectrum analyzer and\nOscilloscope; fork libvlc if needed, upstream first (libvlc 3.7.2 exports the\nnative audio-callback API, upstream libvlcjni has no wrapper). Debug-only spike\nactivity and a hub probe report what system capture and the Visualizer hear;\nFixtureInstallActivity seeds MediaStore with every fixture. The generator adds\noracle (known tones), layout, sync, seek and stress files, verified on the host.\nThe player moves focus itself (Down no longer swallowed by touch mode) and gains\nplain/bare/late diagnostic extras for the gray-picture bisect.\n\nCo-Authored-By: Claude Sonnet 5.5 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPt4TfBA2c7TP33nWM
-->
