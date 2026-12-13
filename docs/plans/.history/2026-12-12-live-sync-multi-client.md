| Date | Change |
|------|--------|
| [2026-12-13](https://github.com/wbniv/homeboard-tv/commit/b42c822) | Live sync: a held request no longer answers snapshot for a change one append away |
| [2026-12-12](https://github.com/wbniv/homeboard-tv/commit/bb36c13) | Plan: what Will's own Pixel showed on Cast1 |
| [2026-12-12](https://github.com/wbniv/homeboard-tv/commit/ab47d60) | Live sync Phase 5: fixes found running on Cast1, and the verification record |
| [2026-12-12](https://github.com/wbniv/homeboard-tv/commit/00c5335) | Live sync Phase 4: TV Undo history shows who and offers Redo; TV edits reach phones at once |
| [2026-12-12](https://github.com/wbniv/homeboard-tv/commit/7ed151e) | Live sync Phase 3: the phone page saves as you go, follows every device and the TV, with Undo and History |
| [2026-12-12](https://github.com/wbniv/homeboard-tv/commit/80cd14b) | Live sync Phase 2: up to five devices on one TV, each approved on its own |
| [2026-12-12](https://github.com/wbniv/homeboard-tv/commit/4024273) | Live sync Phase 1 (TV side): operations, event log with long poll, per-device undo |
| [2026-12-12](https://github.com/wbniv/homeboard-tv/commit/f92b755) | Plan: live sync, shared undo and several devices on one TV (Will's request) |

<!--history-meta v1
b42c822	author	Will Norris
b42c822	added	6
b42c822	deleted	0
b42c822	files	1
b42c822	body	The TV moves its revision, then appends the event. A long poll re-armed between the two saw the TV ahead with nothing newer in the log\nand told the phone to reload everything (12 of 20000 in a barrier stress test, no delays). A device that holds the newest event now keeps\nwaiting, and the append wakes it. An empty log still answers snapshot at once. PhoneChangeLogStressTest guards it.\n\nCo-Authored-By: Claude Sonnet 5.5 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPt4TfBA2c7TP33nWM
bb36c13	author	Will Norris
bb36c13	added	14
bb36c13	deleted	0
bb36c13	files	1
ab47d60	author	Will Norris
ab47d60	added	134
ab47d60	deleted	0
ab47d60	files	1
ab47d60	body	Server workers 4 to 32 (each device holds a request open), widgets a change does not touch are\nno longer reloaded, Undo retries while the TV is busy, Done on one phone leaves the others,\nnumbered Disconnect buttons, a refused device is told why. Adds dev/phone-live-device-check.cjs,\nwhich drives two to five simulated devices against a real TV, and its TV frames.\n\nCo-Authored-By: Claude Sonnet 5.5 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPt4TfBA2c7TP33nWM
00c5335	author	Will Norris
00c5335	added	9
00c5335	deleted	0
00c5335	files	1
00c5335	body	Co-Authored-By: Claude Sonnet 5.5 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPt4TfBA2c7TP33nWM
7ed151e	author	Will Norris
7ed151e	added	16
7ed151e	deleted	0
7ed151e	files	1
7ed151e	body	Removes Update, Review, Preview, Refresh, conflict cards and the kept draft. Each edit is sent as path\noperations; list records (grocery items, notice messages, clock places) are addressed by id so two\ndevices editing different records both keep their changes. Adds dev/phone-live-check.cjs and a fake\nlive TV, and converts the older browser and model checks to it.\n\nCo-Authored-By: Claude Sonnet 5.5 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPt4TfBA2c7TP33nWM
80cd14b	author	Will Norris
80cd14b	added	11
80cd14b	deleted	0
80cd14b	files	1
80cd14b	body	Will, 2026-12-12: allow more than one phone, tablet or other device to connect to\nthe same TV at once. PhoneEditorSession now holds up to 5 devices, each with its own\ntoken, unique name and 15 minute idle clock; up to 3 requests wait, each with its own\ncode; the QR stays valid (the code and Allow press are the gate); the link stays open\nwhile any device is active. The TV asks about waiting devices one at a time and has a\nDevices list with Disconnect. The change author comes from the approved device, never\nfrom the request. Strings in English and Thai. PhoneClientsTest added; the old\nreplace-the-previous-phone test is rewritten.\n\nCo-Authored-By: Claude Sonnet 5.5 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPt4TfBA2c7TP33nWM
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
