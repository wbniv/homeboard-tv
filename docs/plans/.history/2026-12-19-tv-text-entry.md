| Date | Change |
|------|--------|
| [2026-12-19](https://github.com/wbniv/homeboard-tv/commit/9127edd) | Text fields: the remote gets Android's keyboard on a 4K TV too (0.1.380) |

<!--history-meta v1
9127edd	author	Will Norris
9127edd	added	272
9127edd	deleted	0
9127edd	files	1
9127edd	body	On a 4K TV the dashboard is drawn in an embedded surface whose window never\nhas focus, so Android refused its keyboard for every field in it. All text\nfields now come from TextEntry.field. On the embedded surface OK opens an\nordinary window with the real field and Android's keyboard, and the text comes\nback once. In an ordinary window the keyboard opens on the field as before, and\nEnter from a remote counts as OK. Touch devices keep a plain EditText.\n\nAn embedded dialog no longer loses its focus to the dashboard behind it when\nanother window closes. A guard test fails the build on a field made any other\nway. TextEntryProbeActivity (debug builds only) forces the embedded path on a\n1080p TV, with its own layout and widget host.\n\nPlan: docs/plans/2026-12-19-tv-text-entry.md\n\nCo-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPCHYwUTRPwvKp8Taj
-->
