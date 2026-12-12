| Date | Change |
|------|--------|
| [2026-12-12](https://github.com/wbniv/homeboard-tv/commit/4024273) | Live sync Phase 1 (TV side): operations, event log with long poll, per-device undo |
| [2026-12-12](https://github.com/wbniv/homeboard-tv/commit/f92b755) | Plan: live sync, shared undo and several devices on one TV (Will's request) |

<!--history-meta v1
4024273	author	Will Norris
4024273	added	43
4024273	deleted	5
4024273	files	1
4024273	body	Will, 2026-12-12: changes from the editor and the TV should reach every device live,\nwith an undo system instead of an Update button, and several devices at once.\nPhoneOps applies set/remove operations to the draft shape and returns inverses that\ncarry expect fields, so an undo never wipes another device's later change.\nPhoneChangeLog holds 200 events and answers a held /api/events request the moment a\nchange is appended (snapshot when events are missing). PhoneUndoHistory is per\ndevice, 20 entries, merges a drag within 5 s, persisted. New routes: /api/ops,\n/api/live-undo, /api/live-redo, /api/live-history, /api/events (not activity for the\nidle rule). TV-remote edits become events. Plan updated: per-device undo and the\nWorldFoundry editor prior art (Yrs not adopted). The phone page is unchanged until\nPhase 3. All Phone* JVM tests pass.\n\nCo-Authored-By: Claude Sonnet 5.5 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPt4TfBA2c7TP33nWM
f92b755	author	Will Norris
f92b755	added	209
f92b755	deleted	0
f92b755	files	1
f92b755	body	Replaces the draft-and-Update phone editor with live operations, a long-poll event\nchannel, one shared undo history built from inverse operations, and up to five\ndevices each approved on its own. Four mockups, four Mermaid diagrams, phased\nbuild plan with verification steps and risks. Not built.\n\nCo-Authored-By: Claude Sonnet 5.5 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPt4TfBA2c7TP33nWM
-->
