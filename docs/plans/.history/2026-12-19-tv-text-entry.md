| Date | Change |
|------|--------|
| [2026-12-20](https://github.com/wbniv/homeboard-tv/commit/1d61633) | TV text entry: a field as wide as the screen is no longer skipped (0.1.384) |
| [2026-12-20](https://github.com/wbniv/homeboard-tv/commit/0b1f52d) | Dialogs always show where the focus is, and arrows leave a line of text at once |
| [2026-12-20](https://github.com/wbniv/homeboard-tv/commit/6f92b64) | Text entry: arrows reach every field, and open 4K screens keep their focus and size |
| [2026-12-19](https://github.com/wbniv/homeboard-tv/commit/9127edd) | Text fields: the remote gets Android's keyboard on a 4K TV too (0.1.380) |

<!--history-meta v1
1d61633	author	Will Norris
1d61633	added	76
1d61633	deleted	3
1d61633	files	1
1d61633	body	Android prefers the next control whose centre is nearest, so a full-width\nfield lost to a small button beyond it. The field now answers with the part\nof it above or below the focused control. Seen on Cast1 on the test screen;\na new test fails without it, and the way out of every field is checked too.\n\nThe test screen also says who moved a field's selection. The plan records\nthe third Cast1 run.\n\nCo-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPCHYwUTRPwvKp8Taj
0b1f52d	author	Will Norris
0b1f52d	added	30
0b1f52d	deleted	3
0b1f52d	files	1
0b1f52d	body	Found in the second run on Cast1 (0.1.381), each now with a test that failed there.\n\n- Every TV: a screen that replaced its contents lost the highlight, in all four\n  editors and podcasts. At 4K the focus was often on the dialog's frame, where\n  arrows lead nowhere. DashboardDialog now gives it to a control after each\n  layout, for every dialog.\n- 4K: closing a screen above another one left dead arrows. The focus moves\n  before the closed screen is removed.\n- Up and Down leave from a text's first or last line for every device, also for\n  a keyboard or a remote that presents itself as one.\n- The typing window takes over the field's selection, so a number that is\n  selected is replaced.\n\nVersion 0.1.383.\n\nCo-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPCHYwUTRPwvKp8Taj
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
