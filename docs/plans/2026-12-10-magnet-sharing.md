# Magnet-link sharing

Will's decision, 2026-12-10: support magnet links in user-facing sharing and
listing flows. Do not provide direct torrent-file support or download links.
A future source adapter may convert torrent metadata to a magnet when a source
does not provide one. Such metadata can also be used internally by a seeding
client; it is not a user-facing format.

The fixture listing generator creates magnets from local files and publishes
only those links. Its content hashes track input changes. Existing internal
metadata supports the current test seeders. Internet peer discovery and
reachability are not yet verified.

Before implementing a Homeboard seeder or a source adapter, specify its user
workflow, apply the shared Alan Cooper design filter, update mockups and the
workflow diagram, and define the required richer full-screen widget presentation
if the design includes a widget. Verify magnet creation and opening, correct
content after input changes, seeding and peer discovery on the target network,
and honest behavior when no peer is reachable. For an adapter, verify correct
magnet generation from valid source metadata and useful handling of invalid input.
