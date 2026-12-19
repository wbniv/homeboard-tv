| Date | Change |
|------|--------|
| [2026-12-19](https://github.com/wbniv/homeboard-tv/commit/c16d39e) | Plan: prefer Homeboard over Cast on a paired TV (pair a phone once) |

<!--history-meta v1
c16d39e	author	Will Norris
c16d39e	added	357
c16d39e	deleted	0
c16d39e	files	1
c16d39e	body	Will decided 2026-12-19 that a TV should not expire after 15 minutes. A\nscan from the Homeboard app pairs the phone with that TV by a Keystore\nkey pair, until removed on the TV or forgotten on the phone; the phone\nrenews its short session itself with a signed challenge, so a paired TV\nplays in Homeboard whenever Homeboard is in front, else through Cast\nwith the reason on the row. The same pairing opens the editor from the\napp. Records where the 15 minutes came from (the phone widget editor's\nsession rule), the threat model, and mockups in English and Thai.\nTODO item now T3, ready to build.\n\nCo-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPCHYwUTRPwvKp8Taj
-->
