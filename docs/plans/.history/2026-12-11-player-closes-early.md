| Date | Change |
|------|--------|
| [2026-12-11](https://github.com/wbniv/homeboard-tv/commit/fc893e3) | Player: from_start extra, HB_PLAYER log, a forced demuxer must decode to count |

<!--history-meta v1
fc893e3	author	Will Norris
fc893e3	added	71
fc893e3	deleted	0
fc893e3	files	1
fc893e3	body	The real player "closing itself" 25 s into real_MFUa0ZCAS50.mp4 on Cast1 was\nresume: an earlier run had left a saved place at about 33 s, so the scripted\ncheck started there and the player closed at the end of the clip as designed.\nReproduced on 0.1.260 (seed Back at 42 s, then open start=43153, ended at\n64633, close: end of media). Scripted checks now pass from_start (VLC for\nAndroid's extra name) so every run starts at 0; dev/player-probe.py does too.\n\nThe new HB_PLAYER log then showed mangled_ts_junk_prefix.ts closing as "end of\nmedia": forced ps ran the clock to 1.8 s decoding nothing and the clock counted\nas output. A moved clock now counts only with the file's own demuxer.\n\nPlan: docs/plans/2026-12-11-player-closes-early.md. Tests in\nVideoPlayerActivityTest (from_start on first open and on a replacing intent,\nresumed clip closes at its end, clock-only forced demuxer is not playback).\n\nCo-Authored-By: Claude Sonnet 5.5 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPt4TfBA2c7TP33nWM
-->
