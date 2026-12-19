| Date | Change |
|------|--------|
| [2026-12-19](https://github.com/wbniv/homeboard-tv/commit/a3b5653) | Pairing plan: checks and step 9 on Cast1 recorded; Pixel steps left |
| [2026-12-19](https://github.com/wbniv/homeboard-tv/commit/a491d55) | Devices panel: no cut labels; step 9 passes on Cast1 |
| [2026-12-19](https://github.com/wbniv/homeboard-tv/commit/20c428a) | Pairing: device steps move to Cast1, step 14 is a unit test |
| [2026-12-19](https://github.com/wbniv/homeboard-tv/commit/a6cfc83) | Pairing: unit results in the plan, the pending Pixel recipe, a pair-only e2e mode |
| [2026-12-19](https://github.com/wbniv/homeboard-tv/commit/7ad49b7) | Pair a phone with a TV once; a paired TV plays in Homeboard |
| [2026-12-19](https://github.com/wbniv/homeboard-tv/commit/c16d39e) | Plan: prefer Homeboard over Cast on a paired TV (pair a phone once) |

<!--history-meta v1
a3b5653	author	Will Norris
a3b5653	added	42
a3b5653	deleted	10
a3b5653	files	1
a3b5653	body	Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPCHYwUTRPwvKp8Taj
a491d55	author	Will Norris
a491d55	added	22
a491d55	deleted	2
a491d55	files	1
a491d55	body	Four equal buttons a row cut "Remove all paired phones" and "Disconnect\nphones · new code". Buttons now wrap at their own width, as in the mockup.\nThe e2e finds focus in the frames and reads the code inside the panel only.\n\nCo-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPCHYwUTRPwvKp8Taj
20c428a	author	Will Norris
20c428a	added	49
20c428a	deleted	34
20c428a	files	1
20c428a	body	Cast1 announces Cast again since its restart, and Cast2 is in personal use.\nNo TV here is without Cast any more, so ScreenFinderTest covers that state.\n\nCo-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPCHYwUTRPwvKp8Taj
a6cfc83	author	Will Norris
a6cfc83	added	112
a6cfc83	deleted	0
a6cfc83	files	1
a6cfc83	body	E2E_STEPS=pair runs step 1 of dev/paired-stream-e2e.cjs alone and checks\nthat the TV's Keystore key is EC P-256, then forgets the test pairing.\n\nCo-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPCHYwUTRPwvKp8Taj
7ad49b7	author	Will Norris
7ad49b7	added	16
7ad49b7	deleted	0
7ad49b7	files	1
7ad49b7	body	A scan from the Homeboard app pairs the phone with that TV: a P-256 key per\nTV in the phone's Android Keystore, its public half kept by the TV. The phone\nrenews its short session silently with a signed challenge, so a paired TV\nstays usable until it is removed on the TV or forgotten on the phone (Will,\n2026-12-19). ScreenFinder.merge follows the plan's table: a paired TV being\nchecked is a Homeboard row with its Cast screen behind it; not open, removed,\nnever paired and a different TV leave the Cast row with the reason.\n\nTV: PairedPhones, /api/pair-phone, /api/paired-session, /api/paired-forget,\nthe Devices panel with Remove and Remove all. Phone: PairingKeys,\nScreenApprovals renewal with backoff and moved-TV search, mid-stream renewal,\nthe row menu with Edit this TV's dashboard and Forget this TV, and the\neditor page's #session hand-off. English and Thai.\n\nPlan: docs/plans/2026-12-19-prefer-homeboard-pairing.md\n\nCo-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPCHYwUTRPwvKp8Taj
c16d39e	author	Will Norris
c16d39e	added	357
c16d39e	deleted	0
c16d39e	files	1
c16d39e	body	Will decided 2026-12-19 that a TV should not expire after 15 minutes. A\nscan from the Homeboard app pairs the phone with that TV by a Keystore\nkey pair, until removed on the TV or forgotten on the phone; the phone\nrenews its short session itself with a signed challenge, so a paired TV\nplays in Homeboard whenever Homeboard is in front, else through Cast\nwith the reason on the row. The same pairing opens the editor from the\napp. Records where the 15 minutes came from (the phone widget editor's\nsession rule), the threat model, and mockups in English and Thai.\nTODO item now T3, ready to build.\n\nCo-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPCHYwUTRPwvKp8Taj
-->
