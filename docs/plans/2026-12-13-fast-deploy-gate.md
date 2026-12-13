# A fast deploy gate: device check first, full suite after

**Status: built, 2026‑12‑13.** Evidence for the first background run is at the foot.

## Why

Will, 2026‑12‑13: "full test suite is taking too long and hindering development", and "write robust e2e-style tests to do a basic validation then deploy to get the release to the user to test as quickly as possible then start the background full suite to ensure correctness". `task deploy` ran the calendar and cleanup checks, a deploy‑script test, about 1 080 unit tests and lint before it built and installed: 6 to 8 minutes before the user could look at anything.

## What changes

```mermaid
flowchart LR
  subgraph Before
    B1["bump"] --> B2["every check<br/>(6 to 8 min)"] --> B3["build"] --> B4["install"]
  end
  subgraph Now
    N1["bump"] --> N2["quick checks<br/>(seconds)"] --> N3["build"] --> N4["install"]
    N4 --> N5["feature e2e<br/>on the device"]
    N5 --> N6["full suite<br/>in the background"]
  end
```

| Task | What it does |
| --- | --- |
| `task deploy E2E=top-row` | bump, `check:fast`, build, install, then `dev/top-row-e2e.cjs` on the device, then the full suite starts in the background. Without `E2E` it says the release went out on the quick checks alone. |
| `task deploy:full` | the old behaviour, for a release that must pass everything before it is installed. |
| `task e2e FEATURE=x` | runs `dev/x-e2e.cjs` against the device. |
| `task check:fast` | the checks that take seconds: calendar, cleanup, the deploy script's own test. |
| `task check:background` | the full unit tests and lint, detached, results in `artifacts/background-check/`. |
| `task check:status` | the latest result: running, passed (with the version and commit) or failed (with the failing tests). |

**Per feature, from now on:** the usual unit tests, plus an e2e script that drives the installed app and judges what it shows, named in the plan's verification. Each waits on frames or events, never on a guessed delay. [`dev/top-row-e2e.cjs`](../../dev/top-row-e2e.cjs) is the first.

**How the background suite avoids blocking the next deploy.** The Gradle cache is shared and a container run holds its lock, so one long suite would make the next deploy wait for all of it, and there is no disk for a second cache (the root filesystem is at 100 %). The suite runs as 8 shards, one container run each, then lint. A deploy that starts meanwhile waits for one shard (about a minute), not the suite.

**What this gives up:** a deploy can now install a build whose full suite has not run. A failure that shows up later is reported with the version and commit it belongs to, and is fixed the same day; a release that must not risk that uses `deploy:full`.

## Verification

### Checklist

- [x] `task --list` shows the new tasks, and `dev/background-check.sh --help` prints its usage
- [x] `task check:background` runs all shards and lint to a result in `artifacts/background-check/latest.json` — first run: version 292, commit `b42c822`, 8 shards and lint, **passed** with no failures, while two other container runs (my targeted tests and a deploy build) took their turns between shards
- [ ] A `task deploy E2E=top-row` runs install, the e2e script and the background start, in that order
- [ ] A deploy started while the background suite runs waits one shard, not the whole suite
- [ ] Docs updated (`AGENTS.md` still says deploy runs every check: it is uncommitted by others, so left alone and noted here)

**Not verified:** a deploy started through `task deploy E2E=…` end to end, and the wait‑one‑shard claim as a measurement (the first run interleaved with other runs without blocking them for more than a shard, but its timing was not recorded).
