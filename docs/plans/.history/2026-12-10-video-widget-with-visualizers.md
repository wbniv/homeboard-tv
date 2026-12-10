| Date | Change |
|------|--------|
| [2026-12-10](https://github.com/wbniv/homeboard-tv/commit/8020ae8) | Video widget plan, audio-tap spike, library seeding, 27 new fixtures, focus fix |

<!--history-meta v1
8020ae8	author	Will Norris
8020ae8	added	249
8020ae8	deleted	0
8020ae8	files	1
8020ae8	body	Plan: a dashboard video tile with sound beside the Spectrum analyzer and\nOscilloscope; fork libvlc if needed, upstream first (libvlc 3.7.2 exports the\nnative audio-callback API, upstream libvlcjni has no wrapper). Debug-only spike\nactivity and a hub probe report what system capture and the Visualizer hear;\nFixtureInstallActivity seeds MediaStore with every fixture. The generator adds\noracle (known tones), layout, sync, seek and stress files, verified on the host.\nThe player moves focus itself (Down no longer swallowed by touch mode) and gains\nplain/bare/late diagnostic extras for the gray-picture bisect.\n\nCo-Authored-By: Claude Sonnet 5.5 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPt4TfBA2c7TP33nWM
-->
