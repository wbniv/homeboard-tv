| Date | Change |
|------|--------|
| [2026-12-19](https://github.com/wbniv/homeboard-tv/commit/a6d3294) | Dolby audio plan: decided, Will said yes to Media3 Transformer |
| [2026-12-19](https://github.com/wbniv/homeboard-tv/commit/65a1730) | Plan: MKVs with Dolby audio play with sound on Cast screens |

<!--history-meta v1
a6d3294	author	Will Norris
a6d3294	added	3
a6d3294	deleted	1
a6d3294	files	1
a6d3294	body	Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPCHYwUTRPwvKp8Taj
65a1730	author	Will Norris
65a1730	added	275
65a1730	deleted	0
65a1730	files	1
65a1730	body	The Pixel 8 Pro has its own AC-3 and E-AC-3 decoders (c2.dolby.eac3.decoder,\nread with the coordinator's platform-facts on 2026-12-19) and no DTS decoder,\nso the plan converts the audio to stereo AAC with them through Media3\nTransformer, and names the reason when a file cannot be prepared. Options\nranked by obligations; one decision for Will: add Transformer or build the\nsame pipeline by hand. Mockups in English and Thai; TODO item and index row.\n\nCo-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPCHYwUTRPwvKp8Taj
-->
