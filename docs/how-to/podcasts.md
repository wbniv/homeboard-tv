# Native podcasts

Add **Podcasts** from Home settings → Widgets & restore → Add widget. Open the
card to see the library. NPR News Now is added once on first use; opening the
library never starts audio. Choose an episode and press **Play / Resume**.

Use the visible Play/Pause, −15 seconds, +30 seconds and speed controls. Cards add Play/Pause, progress, seek controls, episode notes and the next queued
episode as space permits; the title opens the library. Small cards open
the richer view instead of squeezing the controls. **Restore dashboard** and Back
return through the standard widget expansion flow. Listening continues when you
return to Home or open another app; Android media controls also control the player.

For another show, paste its public HTTPS RSS or Atom feed address, choose
**Preview feed**, inspect its name and sample episodes, then **Subscribe**. Or enter a show name/topic and press **Search**. Search via Apple Podcasts sends
your query to Apple; select **Preview feed** on a result to inspect the publisher's feed before subscribing. Searching and subscribing never start playback. No account or other podcast app
is required. Plain HTTP and private authenticated feeds are unsupported.

Choose a subscribed show to browse without changing playback. Each card remembers
its last browsed show across reopening/restarts, independently of the playing show. **Add to queue**
keeps the current episode playing; the next queued episode starts after it ends.
Remove an upcoming episode from the queue without unsubscribing. Unsubscribe
removes the show from the library, keeps current playback/history, and offers Undo.
NPR stays removed after unsubscribe, even if the library becomes empty.

Metadata and playback positions are local to this device and shared by its podcast
cards. Pause saves progress; a running player checkpoints every five seconds.
Process recreation restores the last checkpoint paused. Failed feed requests keep
cached episodes and the entered address. Refresh or retry explicitly; streaming
requires a working connection. There are no background episode downloads, cloud
sync in this version.

For easier typing, use **Configure from phone**, pair with the displayed device,
and open a Podcasts card in the phone editor. Paste a feed address or search by
name/topic, preview, then **Subscribe on [device name]**. Subscriptions change
immediately on that device and are independent of layout Apply/Undo. A failed
response keeps the preview so Subscribe can be retried safely; after preview or
pairing expiry, preview again/reconnect. Native touch, keyboard and remote entry
remain available.

Implementation and device verification are tracked in the
[native podcast plan](../plans/2026-12-07-native-podcast-widget.md) and
[polish plan](../plans/2026-12-08-native-podcast-polish.md). Audible tablet
acceptance must be recorded separately from successful build/tests.
