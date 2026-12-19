# Homeboard TV contributor instructions

Homeboard TV is an independent dashboard project based on CleanYourTV. Read README.md,
docs/plans/2026-11-15-project-foundation.md and docs/upstream/README.md first.

- Keep serial work on a clean `main`. Extra worktrees belong to specific unfinished
  tasks; preserve useful loose files/evidence, then remove each checkout and merged
  branch after integration. Keep remaining acceptance in the plan/TODO and clear stale
  session ownership. See [worktree recovery](docs/how-to/worktrees.md).

- Preserve the Java launcher and prefer small native integrations with minimal setup.
  AirBKK is fetched directly; dashboard systems and a custom bridge are optional future choices.
  Kotlin is a language, not a dashboard product. Do not embed household credentials.
- Preserve upstream licenses and track changes against the pinned import.
- No legacy compatibility layers without a concrete requirement.
- User-facing sharing and listing flows support magnet links, not direct torrent-file
  support. A source adapter may convert torrent metadata to a magnet. See
  [the magnet sharing plan](docs/plans/2026-12-10-magnet-sharing.md).
- All compilation, tests, lint and packaging run in containers. Follow
  [the build how-to](docs/how-to/build.md) and the workspace standard at
  `/home/will/docs/howtos/containerized-build-environment.md`.
- Use `task build-image`, `task check`, `task build` and `task bundle`. Never install
  Java/Android tooling on the host or run Gradle there. Never install via Gradle or raw ADB.
- Shared device sessions must follow [the Chromecast how-to](docs/how-to/chromecast.md):
  devices, queue, complete submitted job, watch, evidence. No direct-device fallback.
  Personal use and reservations are not blanket operation bans. Read the shared
  [command policy matrix](../chromecast-coordinator/docs/plans/2026-11-16-nondisruptive-work-during-personal-use-command-matrix.md)
  for each operation and its parameters. Submit authorized install-only and passive
  jobs independently of foreground tests; the coordinator owns admission. Old
  plans, conversation summaries and failed-job receipts do not override that policy.
- The native widget Home, All Apps and public Bangkok air-quality card are implemented.
  Wallpaper-provider v1 hosting and independent UI opacity are implemented; consult
  [the wallpaper how-to](docs/how-to/projectivy-wallpapers.md) and testing record for
  verified behavior and remaining compatibility limits.
  Other network integrations, scheduled scenes and Play release signing remain future work.
- Apply the shared [Alan Cooper design filter](/home/will/docs/howtos/alan-cooper-design-filter.md) to every new or revised UI design. Record its application in the relevant project plan; reuse the shared guidance instead of reconstructing it.
- Keep mockups and the workflow diagram current before implementing a new UI workflow.
- Make every text field with `TextEntry.field`, never `new EditText`: on a 4K TV the dashboard
  has no window focus, so Android opens no keyboard for an ordinary field. A test enforces it;
  see [the text entry plan](docs/plans/2026-12-19-tv-text-entry.md).
- Every current and future widget type must provide a full-screen presentation with
  more data and/or more detailed data, opened from the widget with click/short OK.
  Back and a visible Restore dashboard action must restore the original Home page,
  widget focus and saved size. New widget plans must specify this richer content and
  its acceptance checks; see [the full-screen widget plan](docs/plans/2026-11-17-widget-full-screen.md).
- Upstream contributions need their own narrowly scoped patch and upstream requirements review.
  Do not send issues, PRs or messages unless authorized.
- If AI attribution is required for a contribution, obtain actual tool/model/effort metadata;
  never guess versions. This independent project does not require guessed attribution trailers.

## Will's iterative TV testing

**Test fleet (Will, 2026‑11‑21):** one of each device type. The general list is Cast1
(`chromecast-test-01`), the Pixel 8 Pro, the Lenovo tablet
(`tablet-lenovo-tab-p11-pro-19a57145`) and the kitchen Nest Hub Max
(`nest-14cbd06f-a0d2-a5e5-b826-0acf6c04a1e4`). Cast2 (`chromecast-test-02`) is off the
general list; use it only for a check that specifically needs a second Chromecast.
Coordinator support on 2026‑11‑21: the Nest Hub Max's `install` is unsupported (Cast
status, media and app only), so it cannot take an APK, and it is fenced after a
certificate change. The tablet's `install` is ready again. `task deploy` therefore
defaults to Cast1, the Pixel and the tablet (Will, 2026‑11‑21).

**Low battery never blocks a test (Will, 2026‑11‑21: "don't wait on battery").** When a job
for the tablet or the Pixel is held for a low battery, do not wait for charging: submit
`task chromecast:battery-run-anyway JOB=<id>`. It is an audited override for that job
only; personal-use, ownership and recovery gates still apply.

Cast1 remains the default for routine foreground testing. Will's November 17
Cast2 availability is temporary and permits checks that specifically need Cast2;
it does not change that testing default. Installation targets and foreground
testing targets are separate choices.

Deploy every working build to Cast1 (`chromecast-test-01`) the Pixel (`phone-pixel-8-pro`) and the tablet with `task deploy`; pass
`DEVICE=<id>,<id>` to add another target (for example Cast2 when a check needs it), and
every target then gets the identical frozen APK/version.
Use Cast1 for routine foreground acceptance; let the coordinator defer foreground
work on either TV during Personal use. Install each working APK through the shared
coordinator and preserve app data and settings. Submit requested installs after
the devices/queue checks even when a personal-use marker is present: the
coordinator owns admission and supports background installs during personal use.
Let it defer any foreground launcher verification. Do not add an agent-side
reservation gate or change the default Home app merely to install a build.

Every new deployment must advance the Android APK version code. Use `task deploy`
for the bump/check/build/freeze/coordinator workflow; `task bump` increments the
integer in `version.properties` through the build container. The APK version name
and About dialog must use `major.minor.version_code`. Never reuse an earlier
deployment number, including after a failed attempt. See the Chromecast how-to.
Additional target devices in the same deployment use the identical frozen APK
and version; a new build or source revision requires a new number.

Parallel worktrees replace the same installed application. Merge the intended
features before a combined build and use one deployment owner; compare version
codes across all participating worktrees. See the parallel-worktree and
background-install sections in the Chromecast how-to. A higher About version
does not establish that another branch's features were included.
