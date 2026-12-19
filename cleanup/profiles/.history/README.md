| Date | Change |
|------|--------|
| [2026-12-19](https://github.com/wbniv/homeboard-tv/commit/326faf1) | TV cleanup on the TV itself: pairing, screens, policy and journal |
| [2026-11-19](https://github.com/wbniv/homeboard-tv/commit/6b13054) | Add reviewed cleanup execution and seed YouTube favorites |
| [2026-11-18](https://github.com/wbniv/homeboard-tv/commit/0a7ba57) | Add read-only TV cleanup inspection and recovery foundation |

<!--history-meta v1
326faf1	author	Will Norris
326faf1	added	3
326faf1	deleted	2
326faf1	files	1
326faf1	body	Steps 2 to 6 of docs/plans/2026-12-19-tv-cleanup-on-the-tv.md. Homeboard pairs with its own\nTV's Wireless debugging through a keypad for the remote, inspects read-only, and switches\noff only apps of a reviewed profile for this exact model and build, one at a time, with a\nrestore point saved twice and checked first. A lost reply ends in Check what happened.\nDebug builds open the real screens; release builds keep the interim one until the\nrehearsal (step 7) and step 8. No profile ships yet.\n\nCleanupCommands builds every command and is the only class that sends one (a test scans\nthe sources). The Python companion shares its policy and fixtures; both now read only the\nPackages section of dumpsys and leave running processes out of the state digest, without\nwhich a real TV would refuse nearly every change.\n\nA release's source archive now holds the vendored libraries and the profiles.\n\nCo-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPCHYwUTRPwvKp8Taj
6b13054	author	Will Norris
6b13054	added	4
6b13054	deleted	2
6b13054	files	1
0a7ba57	author	Will Norris
0a7ba57	added	12
0a7ba57	deleted	0
0a7ba57	files	1
-->
