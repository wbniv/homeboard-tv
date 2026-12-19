| Date | Change |
|------|--------|
| [2026-12-19](https://github.com/wbniv/homeboard-tv/commit/c3e2635) | Dolby audio plan: commits and cleanup recorded |
| [2026-12-19](https://github.com/wbniv/homeboard-tv/commit/8b28651) | MKVs with Dolby audio play with sound on Cast screens |
| [2026-12-19](https://github.com/wbniv/homeboard-tv/commit/a6d3294) | Dolby audio plan: decided, Will said yes to Media3 Transformer |
| [2026-12-19](https://github.com/wbniv/homeboard-tv/commit/65a1730) | Plan: MKVs with Dolby audio play with sound on Cast screens |

<!--history-meta v1
c3e2635	author	Will Norris
c3e2635	added	2
c3e2635	deleted	2
c3e2635	files	1
c3e2635	body	Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPCHYwUTRPwvKp8Taj
8b28651	author	Will Norris
8b28651	added	137
8b28651	deleted	11
8b28651	files	1
8b28651	body	The phone's own Dolby decoder, through Media3 Transformer 1.4.1, converts\nAC-3 and E-AC-3 to stereo AAC at 192 kb/s with the H.264 copied, for every\nCast screen in the stream; a Homeboard TV still gets the original file.\n\n- MkvPlan: remux, convert or refuse, from the Matroska declarations and\n  MediaCodecList, no longer from Android's extractor. Refusals name their\n  first reason (DTS audio, subtitles, 2 audio tracks, H.265 video, HDR, or\n  "This phone can't convert Dolby audio"), in the folder list and on each\n  Cast screen in the screen list, which is then not offered.\n- DolbyAudioPreparation and StereoDownmix (ITU-R BS.775, LFE dropped,\n  cannot clip); cancel stops Transformer and deletes the partial file.\n- Progress: a bar and "Converting the Dolby audio to stereo · 37 % · about\n  3 min left" on the card, "Preparing video · 37 %" on the row, English and\n  Thai; remux progress from bytes read.\n- Fixtures: h264_dts.mkv, and a 22-minute E-AC-3 clip in --long.\n\nPlan: docs/plans/2026-12-19-mkv-dolby-audio.md (steps 1-3 pass; 4 and 5\npending deploy).\n\nCo-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPCHYwUTRPwvKp8Taj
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
