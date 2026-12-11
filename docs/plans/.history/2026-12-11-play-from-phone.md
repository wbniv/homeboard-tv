| Date | Change |
|------|--------|
| [2026-12-11](https://github.com/wbniv/homeboard-tv/commit/7b33809) | Play from a phone: correct the record (the link was not tried; the first send failure is unexplained) |
| [2026-12-11](https://github.com/wbniv/homeboard-tv/commit/d56d8af) | Play from a phone: first real Pixel run (pairing, upload, play pass), 'disconnected after playing once' finding, new TODO |
| [2026-12-11](https://github.com/wbniv/homeboard-tv/commit/382c345) | Play from a phone: Phase 2 evidence on Cast1, Decision 9 (128 MiB reserve) |
| [2026-12-11](https://github.com/wbniv/homeboard-tv/commit/da9bc84) | Play from a phone: record what was built, mockups to match, Phase 2 runbook |
| [2026-12-11](https://github.com/wbniv/homeboard-tv/commit/593b0f0) | Play from a phone: record Will's decisions (all as recommended) |
| [2026-12-11](https://github.com/wbniv/homeboard-tv/commit/c1ab0f6) | Plan: play a video from a phone (paired-phone upload, Android Share) |

<!--history-meta v1
7b33809	author	Will Norris
7b33809	added	2
7b33809	deleted	3
7b33809	files	1
7b33809	body	Co-Authored-By: Claude Sonnet 5.5 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPt4TfBA2c7TP33nWM
d56d8af	author	Will Norris
d56d8af	added	25
d56d8af	deleted	0
d56d8af	files	1
d56d8af	body	Co-Authored-By: Claude Sonnet 5.5 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPt4TfBA2c7TP33nWM
382c345	author	Will Norris
382c345	added	113
382c345	deleted	2
382c345	files	1
382c345	body	Raw results of the on-device probe on Cast1: link step PASS, the TV side\nof sending a file PASS on 0.1.268 (too big, receiving label, 409 resume,\nkept re-send, play of a Thai-named file: URI to the end), storage FAIL\nwith the 1 GiB reserve and fixed by Will's 128 MiB decision (724 MB fits\nnow). Records the seven apps Will removed on purpose during the run and\nthe Pixel steps that need him.\n\nCo-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPt4TfBA2c7TP33nWM
da9bc84	author	Will Norris
da9bc84	added	73
da9bc84	deleted	17
da9bc84	files	1
da9bc84	body	- Plan: the upload protocol as built (/api/video-upload/space added, one\n  /api/video-play for links and uploads, the reply-then-play hook), the\n  stable sent-videos/<hash>/<name> path that replaces the resume-key extra\n  for layer 1, the receiving label under the phone dot, the player extras\n  and log redaction moved to Phase 4, a status line, and a Phase 2\n  hardware runbook (prepared, not run).\n- Mockups follow the built page: no Share hint until layer 2 exists, no\n  duration, no link card while sending, the TV's receiving label.\n\nCo-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPt4TfBA2c7TP33nWM
593b0f0	author	Will Norris
593b0f0	added	24
593b0f0	deleted	8
593b0f0	files	1
593b0f0	body	Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPt4TfBA2c7TP33nWM
c1ab0f6	author	Will Norris
c1ab0f6	added	589
c1ab0f6	deleted	0
c1ab0f6	files	1
c1ab0f6	body	Plan for the TODO item "Video: play from a phone (generic, Pixel first)".\nLayer 1 extends the phone editor's listener with a resumable, sliced\nupload and plays the file through VideoPlayerActivity; layer 2 adds a\nShare target whose foreground service serves one file with Range under\na 256-bit, TV-pinned, expiring token, and tells the TV to play it with a\nvideo.play verb on the control interface's listener. Includes mockups\n(phone page, Share sheet, TV states) with a Playwright check, four\nMermaid diagrams, the test plan and open questions. No code.\n\nCo-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPt4TfBA2c7TP33nWM
-->
