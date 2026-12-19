| Date | Change |
|------|--------|
| [2026-12-18](https://github.com/wbniv/homeboard-tv/commit/b72754b) | MKV conversion test record: host conversions, desktop Chrome, engines |
| [2026-12-14](https://github.com/wbniv/homeboard-tv/commit/a2c06f1) | Protect paired playback ownership |
| [2026-12-14](https://github.com/wbniv/homeboard-tv/commit/6dfdc32) | Keep Cast screen selected after stopping playback |
| [2026-12-14](https://github.com/wbniv/homeboard-tv/commit/ec840c8) | Add folder video browsing and initial MKV preparation |

<!--history-meta v1
b72754b	author	Will Norris
b72754b	added	11
b72754b	deleted	1
b72754b	files	1
b72754b	body	dev/mkv-host-check.py makes the MP4 each fixture needs with ffmpeg as a\nstand-in, checks it (ffprobe, full decode, box order, flash/beep sync)\nand plays it in headless Chrome from a rate-limited range server that\nlogs every request. Remuxing kept sync everywhere; a moov at the end cost\none extra range request (about 0.2 s at 1 MB/s for 22 minutes); AC-3 and\nE-AC-3 play silently and HEVC without picture until converted.\n\ndocs/testing/2026-12-18-nest-mkv-conversion.md records the runs, the\nengine comparison (Media3 Transformer, libvlc, FFmpegKit forks), two\nescalations (libvlc-all ships x264 and declares GPL-2.0+; any converter\ndependency is Will's call) and the ready-to-run Pixel and Nest steps,\nheld until the streaming rewrite is on main. The MKV plan links it.\n\nCo-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqRFvdq3yzaKcvjoQvw
a2c06f1	author	Will Norris
a2c06f1	added	3
a2c06f1	deleted	1
a2c06f1	files	1
6dfdc32	author	Will Norris
6dfdc32	added	4
6dfdc32	deleted	0
6dfdc32	files	1
ec840c8	author	Will Norris
ec840c8	added	118
ec840c8	deleted	0
ec840c8	files	1
-->
