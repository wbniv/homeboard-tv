# Reviewed cleanup profiles

There are no approved execution profiles yet. The upstream Chromecast files in
`vendor/cleanyourtv-cleanup/examples/` are reference inputs, not active profiles.
Standalone mode loads reviewed profiles from this directory and exposes narrowly
scoped review/apply/restore actions through the existing journaled recovery engine.
Coordinator mode remains read-only until its execution workflow is integrated.
There is no general shell endpoint. Empty profiles mean no real-app candidates.

A future execution profile must match the manufacturer, model, product, board and
full firmware fingerprint, all five exactly; it may also pin one TV by its serial
(`id`), which no profile in this public repository does. It must include an
exact reviewed upstream revision; and contain an explicitly approved small
allowlist with per-package labels, reasons and dependency review. No brand-only
fallback is accepted. New TVs remain scan-only until this review is complete.

List only an app that the TV's own Settings → Apps could switch back on: it came
with the TV, and it is not signed with the TV maker's system key. Copy what the
reviewed TV says of it: `came_with_tv` and `signatures` for each app, and
`platform_signatures` (those of the package `android`) for the profile.
`setup_package` is optional: the app Android names as the TV's setup app, refused as well.
`task cleanup:check` refuses a profile with any other app, and Homeboard checks
the installed app again before it offers it and before it changes it.
