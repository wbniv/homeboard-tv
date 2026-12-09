# Coordinator request: reference-aware cleanup of staged APKs

9 December 2026 · Homeboard TV · request, not implemented

Will retired the external AntennaPod and Pocket Casts test apps and asked for
their apps, data and cruft to be removed. Every device, registration and local
file is done. The one thing left is the coordinator's staged copies of their APKs.
Provide a supported, reference-aware way to delete a staged APK, so that this
and any later retirement can finish without anyone editing the coordinator's
SQLite database or blob store by hand.

## Evidence

The coordinator is 0.1.382 (a58064f1). Its owner's reconciliation, recorded in
[coordinator-retirement.json](../testing/2026-12-07-retire-podcast-apps/coordinator-retirement.json),
found no supported GC API for staged APKs and made zero database or blob
deletions. Re-registration is already refused for both retired packages
([receipt](../testing/2026-12-07-retire-podcast-apps/coordinator-registration-refusal.json)),
so nothing new can point at them. These staged blobs remain, named by SHA-256:

| Package alias | Staged APK SHA-256 | Size |
|---|---|---|
| podcast-antennapod | `61ebc5e7fba80c671e227363dd43b62ee0a1b572a5dcb66593877a9131765b95` | 16,592,245 B |
| podcast-pocketcasts | `a0159a347ba3a7411b36e08e4869f1c2b9374c07a2f9b8b62a45ec04a705e97a` | 41,664,267 B |
| podcast-pocketcasts (TV variant, uninstalled) | `4e56f8f06b62c57c6de3b0948f0cdbff8a2fcc23074a47401772c3350241c352` | 21,268,234 B |

Whether the TV variant was ever staged is not recorded; list it only if present.
The three local copies in this repository were already removed (79,524,746 B).
The staged blobs are unreferenced by any live registration but may still be
referenced by old job, evidence and recovery records, which must not be deleted.

## Requested behaviour

- A preview that, for a staged APK (by SHA-256 or retired app alias), lists every
  registration, job, evidence and recovery record that references it, and says
  whether the blob is safe to delete.
- A confirmed delete that removes only blobs with no live reference, or that
  removes the blob while keeping the historical records and marking their
  artifact as "removed on request" so they still read correctly.
- Refusal while any job is queued or running, or any registration or recovery
  plan still needs the blob. Say which one.
- A receipt with the bytes freed and the records left untouched, and a dry-run
  mode that changes nothing.
- Respect ownership and personal-use rules; this touches no device.

## Acceptance

Run the preview on the three hashes above and check that it names the historical
jobs that reference them. Delete only through the supported confirmation. Then
confirm: the blobs are gone; old job and evidence records still open; a
registration attempt for either retired package is still refused; an unrelated
staged APK (for example the current Homeboard build) is untouched; and no direct
database or filesystem edit was used. Record the receipt in
`docs/testing/2026-12-07-retire-podcast-apps.md` and close the remaining checkbox
there and the TODO item.
