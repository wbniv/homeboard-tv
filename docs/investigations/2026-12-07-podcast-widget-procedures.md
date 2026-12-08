# Archived experiment: external podcast widgets

The implemented replacement is the [native podcast widget](../plans/2026-12-07-native-podcast-widget.md),
including retirement of experiment-created tiles/setup state. The procedures
below are retained as a historical record, not the current listening setup path.

**Exploration stopped, 7 December 2026.** This guide preserves tested setup and
limits; it is not a recommendation for Homeboard's TV dashboard. Will chose to
stop pursuing embedded podcast controllers because adapting individual providers
is an unsuitable integration strategy, even if their controls could be reliable.
Hosted playback remains unverified. Will subsequently requested full retirement, including uninstalling both test apps and deleting their saved data/configuration. See the [retirement record](../testing/2026-12-07-retire-podcast-apps.md).

The experiment used Android widgets from separately installed podcast apps.
Subscriptions and episode selection lived in those apps; Homeboard hosted their
widgets without maintaining a second podcast library.

## Add and use AntennaPod

1. Install AntennaPod on the same device as Homeboard and configure a podcast in
   AntennaPod. The tested artifact was signed F-Droid **3.13.0**, not the Play binary.
2. Open Homeboard's **Home settings → Widgets / Restore → Add widget → Android
   app widgets → AntennaPod**. Complete Android consent if offered. Shared test
   devices must use the coordinator for any required permission setup; see the
   [Android widget guide](../how-to/android-app-widgets.md).
3. Choose the provider's options, scroll to **Create widget**, then review and
   choose **Add to Home**. On Cast1, eight Down presses reached Create widget from
   the initial configuration focus. This is a tested observation, not a fixed
   instruction for other app versions or screen sizes.
4. Short OK/tapping the host title opens the larger widget with provider/version and saved-size
   details. **Interact with widget** enters its controls. Back leaves controls;
   Back again or **Restore dashboard** returns to the original Home page and
   selected widget. Provider control support depends on touch/remote capability.
5. Hold OK/long press for Resize or Remove. AntennaPod's tested minimum was
   **3×2**; **4×2** also rendered. Interrupted provider setup offers Retry/Cancel
   when Homeboard returns.

## Verified limits

Cast1 passed provider discovery, configuration, adding the genuine empty widget,
full-screen expansion, Interact entry, Back/Restore, resize and binding retention
across relaunch. The empty widget said **No media playing**. This does not establish
playback through its controls. Public NPR News Now subscription and play/pause
passed in the tablet's AntennaPod app, separately from widget hosting. Will also
confirmed audible speaker playback in the attended test; automatic pause passed.

Populated hosted-widget playback, skip, updates, offline recovery and tablet
controls remain unverified. Tablet consent/configuration and populated rendering
passed with attended setup. Some tested TV D-pad paths opened
an episode or closed the feed screen rather than subscribing; a successful
TV subscription and populated widget were not obtained.

Pocket Casts mobile **8.26.3** is installed on Cast1 after the coordinator upload
limit increased to 64 MiB. Its **Podcast Controls & Up Next Queue** widget passed
discovery, adding at **4×3**, empty-state rendering, expansion, Open and Back.
Its queued tablet installation was canceled when the investigation stopped; playback and
queue control have not passed. Its smaller TV APK declares no widget providers
and is not a substitute. See the
[compatibility plan](../plans/2026-12-07-podcast-widget-compatibility.md) and
[device evidence](../testing/2026-12-07-podcast-widgets.md).

See the [actual tablet setup-recovery prompt](../testing/2026-12-07-podcast-widgets/tablet-setup-interrupted.png)
for Retry/Cancel after interrupted setup. It is distinct from Android's widget
binding-consent dialog.

[AntennaPod's tablet Widget settings screen](../testing/2026-12-07-podcast-widgets/tablet-antennapod-widget-settings.png)
shows optional controls and **Create widget**. The default capture has those
options unchecked; enable Rewind/Fast-forward/Skip episode if you want those
controls on the widget before creating it.

## Choose a different podcast

Open AntennaPod. For an existing subscription, open **Subscriptions**, choose the
show and play an episode. For a new show, use **More (…) → + Add Podcast**, search
or paste its RSS address, subscribe and choose an episode. See the
[official subscription guide](https://antennapod.org/documentation/getting-started/subscribe).
The widget reflects the provider's current episode; it has no separate channel
selector. Selecting a new episode in the app does not require adding the widget
again. This is distinct from fixing the dashboard's interception of control taps.

For Pocket Casts, open **Discover → Search podcasts or add RSS URL**, enter the
show name or RSS address, open the result, choose **Follow** and select an
episode. [Pocket Casts' search guide](https://support.pocketcasts.com/knowledge-base/podcast-search/)
documents feed-URL search. Homeboard uses that app's current playback/Up Next
state; its widget is not a second subscription selector. The public NPR share
link opened the correct show on Cast1, but the tested remote sequences did not
activate Follow. Complete and verify this setup on the tablet before counting
Pocket Casts populated playback as working.
