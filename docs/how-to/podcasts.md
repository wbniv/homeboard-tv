# Native podcasts

Add **Podcasts** from Home settings → Widgets & restore → Add widget. Open the
card to see the library. NPR News Now is added once on first use; opening the
library never starts audio. Choose an episode and press **Play / Resume**.

Use the visible Play/Pause, −15 seconds, +30 seconds and speed controls. A roomy
card provides direct Play/Pause; its title opens the library. Small cards open
the richer view instead of squeezing the controls. **Restore dashboard** and Back
return through the standard widget expansion flow. Listening continues when you
return to Home or open another app; Android media controls also control the player.

For another show, paste its public HTTPS RSS or Atom feed address, choose
**Preview feed**, inspect its name and sample episodes, then **Subscribe**. This
is feed-address entry, not a directory search. No account or other podcast app
is required. Plain HTTP and private authenticated feeds are unsupported.

Choose a subscribed show to browse without changing playback. **Add to queue**
keeps the current episode playing; the next queued episode starts after it ends.
Remove an upcoming episode from the queue without unsubscribing. Unsubscribe
removes the show from the library, keeps current playback/history, and offers Undo.
NPR stays removed after unsubscribe, even if the library becomes empty.

Metadata and playback positions are local to this device and shared by its podcast
cards. Pause saves progress; a running player checkpoints every five seconds.
Process recreation restores the last checkpoint paused. Failed feed requests keep
cached episodes and the entered address. Refresh or retry explicitly; streaming
requires a working connection. There are no background episode downloads, cloud
sync or directory discovery in this version. Feed entry through the paired-phone
browser is a follow-up; native touch, keyboard and remote entry are available.

Implementation and device verification are tracked in the
[native podcast plan](../plans/2026-12-07-native-podcast-widget.md). Audible tablet
acceptance must be recorded separately from successful build/tests.
