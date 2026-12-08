# Sound controls

**Hardware validation is incomplete:** tablet 0.1.226 showed playback failure on
both test attempts. Slider/Bypass UI worked, but audible EQ and Save/Cancel/Undo
are not yet accepted. [Test results](../testing/2026-12-08-shared-audio-eq.md).

Open a Spectrum analyzer widget, then **Sound controls**. Play a Homeboard
podcast to hear the changes. Ten sliders adjust linked left/right EQ bands in
0.5 dB steps. Touch drags a slider; the remote selects it with Up/Down and adjusts
with Left/Right. Bands outside the current audio rate's usable range are disabled.

Choose a sound preset or adjust individual bands. **Bypass EQ** retains the gains
for comparison. **Flat** is the zero-gain preset. Automatic headroom reduces
level when boosting; sample peak protection keeps digital samples in range.
These controls never change Android's volume.

Changes are a live preview for all Homeboard playback. **Save sound** persists
them; **Cancel**, Back or leaving the editor restores the saved settings.
**Undo last saved sound change** restores the previous save during this app run.
Rotation cancels an unsaved preview. Saved EQ keeps working when the analyzer is
hidden or removed, and is restored for each new audible player.

The full-screen analyzer's **Before EQ / After EQ** control changes the shared
analysis tap, including visible oscilloscopes. It does not change the sound.
After EQ is before Android volume and downstream effects; it is not a speaker
measurement. Freeze only freezes the picture.

Captured playback from other apps cannot be processed: Sound controls and tap
selection are disabled for System playback. Processing currently supports the
Homeboard players' decoded mono/stereo PCM. Unsupported formats pass through
and show an unavailable state in Sound controls.

Custom named presets, paired-phone EQ editing and retaining unsaved drafts
through rotation remain future work. Physical listening and accessibility
acceptance are tracked in the [spectrum plan](../plans/2026-12-08-spectrum-analyzer.md).

Podcasts and timer alarms share the audio factory and saved EQ profile. Wallpaper videos remain muted. Future audible players must use this factory. With concurrent players, the analyzer receives individual decoded frames, not a calibrated final Android mix.
