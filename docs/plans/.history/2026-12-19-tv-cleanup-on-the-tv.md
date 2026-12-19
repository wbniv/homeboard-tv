| Date | Change |
|------|--------|
| [2026-12-19](https://github.com/wbniv/homeboard-tv/commit/791b848) | TV cleanup plan: the release holds no rehearsal app or cleanup debug screen |
| [2026-12-19](https://github.com/wbniv/homeboard-tv/commit/0483cb8) | TV cleanup plan: checklist and what is not verified |
| [2026-12-19](https://github.com/wbniv/homeboard-tv/commit/b99aa28) | TV cleanup plan: first-time setup passes on Cast1 |
| [2026-12-19](https://github.com/wbniv/homeboard-tv/commit/dba7807) | TV cleanup: offers only apps that Android's Settings can switch back on |
| [2026-12-19](https://github.com/wbniv/homeboard-tv/commit/83dfb78) | TV cleanup: switches an app off and back on, on a real TV |
| [2026-12-19](https://github.com/wbniv/homeboard-tv/commit/a3522de) | TV cleanup plan: today's unit run recorded |
| [2026-12-19](https://github.com/wbniv/homeboard-tv/commit/986653b) | TV cleanup: a finished command is never taken for a failed one |
| [2026-12-19](https://github.com/wbniv/homeboard-tv/commit/326faf1) | TV cleanup on the TV itself: pairing, screens, policy and journal |
| [2026-12-19](https://github.com/wbniv/homeboard-tv/commit/51709b4) | Licence: the APK is distributed under GPL-3.0-or-later terms (libvlc includes x264) |
| [2026-12-19](https://github.com/wbniv/homeboard-tv/commit/b6a86e7) | Plan: TV cleanup on the TV itself, no computer and no coordinator |

<!--history-meta v1
791b848	author	Will Norris
791b848	added	4
791b848	deleted	0
791b848	files	1
791b848	body	Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPCHYwUTRPwvKp8Taj
0483cb8	author	Will Norris
0483cb8	added	22
0483cb8	deleted	9
0483cb8	files	1
0483cb8	body	Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPCHYwUTRPwvKp8Taj
b99aa28	author	Will Norris
b99aa28	added	15
b99aa28	deleted	0
b99aa28	files	1
b99aa28	body	Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPCHYwUTRPwvKp8Taj
dba7807	author	Will Norris
dba7807	added	101
dba7807	deleted	5
dba7807	files	1
dba7807	body	An app is offered only if it came with the TV, is not signed with the maker's\nsystem key and is not one Android calls essential. Homeboard reads that on the\nTV, again at the time of the change, and a profile that breaks the rule fails\n`task cleanup:check`. Debug builds except one rehearsal app by name.\n\nAlso: pairing again no longer asks for a helper Homeboard turns on itself, a\nTV without a list says so as a normal outcome, the cleanup test screens cannot\ntouch a TV's real Android widgets, and the Wireless debugging rehearsal passes\non Cast1. The plan holds the review of a Chromecast's own apps for Will.\n\nCo-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPCHYwUTRPwvKp8Taj
83dfb78	author	Will Norris
83dfb78	added	41
83dfb78	deleted	1
83dfb78	files	1
83dfb78	body	The interim screen is gone: every build opens the real TV cleanup.\nFound on Cast1 and fixed, each with a test: the package named\n"android" was refused, every change looked stale because the clock was\nread once before inspections that take seconds, Down from the app list\nlanded on Back, and the report said nothing was changed right after the\nlast app was switched off.\n\nThe rehearsal passes on Cast1 for off and on, and for a connection cut\nbefore and after the change. Settings shows Enable only for apps that\ncame with the TV; that is now a rule for reviewed profiles.\n\nCo-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPCHYwUTRPwvKp8Taj
a3522de	author	Will Norris
a3522de	added	8
a3522de	deleted	0
a3522de	files	1
a3522de	body	Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPCHYwUTRPwvKp8Taj
986653b	author	Will Norris
986653b	added	15
986653b	deleted	0
986653b	files	1
986653b	body	On Cast1 (0.1.367) Homeboard paired, then said it couldn't connect although\nthe TV had run its command. libadb-android 3.1.1 told the two apart by timing,\ndropped unread output, and took a lost connection for the end of the output.\nvendor/patches fixes it; AdbStreamEndTest runs a small adbd on a real socket.\n\nAlso: Set up works again after Home on the keypad, a wrong code no longer\nclaims Android shows a new one, the next step is explained before Android's\nscreen covers it, a stopped check no longer says Connecting, and the log\nnames the cause.\n\nCo-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPCHYwUTRPwvKp8Taj
326faf1	author	Will Norris
326faf1	added	140
326faf1	deleted	11
326faf1	files	1
326faf1	body	Steps 2 to 6 of docs/plans/2026-12-19-tv-cleanup-on-the-tv.md. Homeboard pairs with its own\nTV's Wireless debugging through a keypad for the remote, inspects read-only, and switches\noff only apps of a reviewed profile for this exact model and build, one at a time, with a\nrestore point saved twice and checked first. A lost reply ends in Check what happened.\nDebug builds open the real screens; release builds keep the interim one until the\nrehearsal (step 7) and step 8. No profile ships yet.\n\nCleanupCommands builds every command and is the only class that sends one (a test scans\nthe sources). The Python companion shares its policy and fixtures; both now read only the\nPackages section of dumpsys and leave running processes out of the state digest, without\nwhich a real TV would refuse nearly every change.\n\nA release's source archive now holds the vendored libraries and the profiles.\n\nCo-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPCHYwUTRPwvKp8Taj
51709b4	author	Will Norris
51709b4	added	4
51709b4	deleted	1
51709b4	files	1
51709b4	body	Will, 2026-12-19: accepted, as long as the APK stays GPL because of libvlc.\nlibvlc-all 3.7.2's POM says LGPL-2.1, but its libvlc.so contains x264 and\ndeclares GPL-2.0-or-later. README and THIRD_PARTY_NOTICES say how the APK is\nlicensed and where its source is; the About screen says so in English and\nThai; the video player plan's LGPL-2.1 is struck through and corrected. If\nlibvlc is ever rebuilt without its GPL parts, revisit the ADB client.\n\nCo-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPCHYwUTRPwvKp8Taj
b6a86e7	author	Will Norris
b6a86e7	added	294
b6a86e7	deleted	0
b6a86e7	files	1
b6a86e7	body	Homeboard pairs once with the TV's own Wireless debugging (the code\ntyped with the remote on a keypad its Home button helper draws over\nSettings, which keeps the code valid) and inspects, applies reviewed\nprofiles and restores over local ADB. Interim wording ships first;\na probe on Cast1 gates the rest. Mockups in English and Thai.\n\nCo-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPCHYwUTRPwvKp8Taj
-->
