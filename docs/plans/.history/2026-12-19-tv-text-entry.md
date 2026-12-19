| Date | Change |
|------|--------|
| [2026-12-20](https://github.com/wbniv/homeboard-tv/commit/6f92b64) | Text entry: arrows reach every field, and open 4K screens keep their focus and size |
| [2026-12-19](https://github.com/wbniv/homeboard-tv/commit/9127edd) | Text fields: the remote gets Android's keyboard on a 4K TV too (0.1.380) |

<!--history-meta v1
6f92b64	author	Will Norris
6f92b64	added	68
6f92b64	deleted	2
6f92b64	files	1
6f92b64	body	Found with the remote on Cast1 (0.1.380), each now with a test that failed there.\n\n- Every TV: Android looks for the next control from a field's cursor, so Down\n  went past the podcast search, feed address, Find episode and widget colour.\n  A field now counts as its whole box, and Up and Down leave it at once.\n- 4K: a redraw took the focus out of an open screen. Nothing below the top\n  embedded dialog can take the focus or be read out any more.\n- 4K: fields, check boxes and other theme-sized controls were half size. The\n  activity's theme now has the same scale as its resources.\n- 4K: Android's own prompts were double size. They get ordinary measurements.\n- 4K: a failed preview left nothing highlighted. Only touch clears the focus.\n\nVersion 0.1.381.\n\nCo-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPCHYwUTRPwvKp8Taj
9127edd	author	Will Norris
9127edd	added	272
9127edd	deleted	0
9127edd	files	1
9127edd	body	On a 4K TV the dashboard is drawn in an embedded surface whose window never\nhas focus, so Android refused its keyboard for every field in it. All text\nfields now come from TextEntry.field. On the embedded surface OK opens an\nordinary window with the real field and Android's keyboard, and the text comes\nback once. In an ordinary window the keyboard opens on the field as before, and\nEnter from a remote counts as OK. Touch devices keep a plain EditText.\n\nAn embedded dialog no longer loses its focus to the dashboard behind it when\nanother window closes. A guard test fails the build on a field made any other\nway. TextEntryProbeActivity (debug builds only) forces the embedded path on a\n1080p TV, with its own layout and widget host.\n\nPlan: docs/plans/2026-12-19-tv-text-entry.md\n\nCo-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPCHYwUTRPwvKp8Taj
-->
