| Date | Change |
|------|--------|
| [2026-12-13](https://github.com/wbniv/homeboard-tv/commit/1145d94) | Deploy: quick checks, install, the feature's e2e, then the full suite in the background |

<!--history-meta v1
1145d94	author	Will Norris
1145d94	added	48
1145d94	deleted	0
1145d94	files	1
1145d94	body	task deploy no longer runs about 1000 unit tests and lint before installing. deploy:full keeps the old behaviour. e2e runs a\ndev/<feature>-e2e.cjs against the device. check:background runs the full suite detached as shards, one container run each, so a deploy\nthat starts meanwhile waits one shard and not the suite (the Gradle cache lock is shared and there is no disk for a second cache).\n\nCo-Authored-By: Claude Sonnet 5.5 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_01YEenqPt4TfBA2c7TP33nWM
-->
