# Stream a video from your phone to one or more screens

The Homeboard app on an Android phone plays a video that is on the phone on a TV,
a Nest display or a Chromecast. The phone sends the video itself, so nothing is
uploaded first. You can lock the phone or use other apps; keep it on your Wi‑Fi
until the video ends.

## Start

1. Open the video in one of two ways:
   - Share it from any app to **Homeboard**.
   - On a TV running Homeboard, scan the QR code on the top row. On the page that
     opens, find **Stream a video from this phone** and tap **Open Homeboard to choose
     a video**.
2. Tap **Choose a screen** and tick one or more. Cast screens appear by
   themselves. A TV running Homeboard appears after you scan its code once from
   the app, which pairs the phone with it (see [Paired TVs](#paired-tvs)). A Cast
   screen on a Homeboard TV has the TV's name.
   A screen that cannot decode the video says so and can't be ticked, for
   example "Can't play H.265 video" on a Nest Hub Max. It is judged from the
   Cast screen's model and
   [Google's list of what each Cast device plays](https://developers.google.com/cast/docs/media);
   a screen of another model, and every Homeboard TV, is offered as before.
3. Tap **Choose a video** if you haven't already, then **Stream to …**.

If something else is playing on a screen, its row says so. **Replace** takes the
screen over.

### A video you stopped part-way

The phone remembers where each video stopped. That covers **Stop**, a pause you
never came back to, a closed app and a phone that left the Wi‑Fi. Choose the same
video again and the card says **Continues from 1:25:47**. **Stream to …** starts
it there. Tap **Start over** first to play it from the beginning.

A video stopped in its first 30 seconds or its last minute starts from the
beginning. A TV running a Homeboard older than 0.1.342 also starts from the
beginning: update it.

## Paired TVs

Scanning a TV's code from the Homeboard app pairs the phone with that TV, once.
The TV says "Pixel 8 paired" in its corner and lists the phone under **Devices**.
From then on the TV plays in Homeboard's own player, with no scan, until the
phone is removed on the TV or the TV is forgotten on the phone. Nothing expires
by itself. Scanning with a browser only, such as on an iPhone, connects for that
visit and is not remembered.

The TV answers only while Homeboard is in front. When Google TV's home or
another app is in front, or the TV is asleep, its row says **Homeboard isn't open
on this TV** and the video plays through Cast if the TV has it. Open Homeboard
and the row turns back within a minute. A TV whose Home button opens Homeboard
is always ready.

**⋮** on a paired TV's row:

- **Edit this TV's dashboard** opens the dashboard editor in the browser, with no
  scan. When the editor's connection ends, **Reconnect** comes back through the
  app.
- **Forget this TV** deletes the pairing on the phone and tells the TV when it can.

On the TV, **Devices** lists the paired phones with when each was paired and last
used. **Remove** takes effect at once: that phone's connection ends and it must
scan again. **Remove all paired phones** does it for all of them. **Disconnect
phones · new code** ends every connection, and paired phones come back by
themselves. A TV keeps at most 8 paired phones; a ninth is refused until one is
removed. A reset TV, a new phone or a reinstalled app needs one scan again.

The pairing is a key kept in the phone's secure hardware that never leaves it;
the TV keeps only its public half, and nothing secret crosses the Wi‑Fi.

## While it plays

- **Pause, skip and the scrubber** act on every screen.
- **Go to a time:** tap the time under the scrubber and type it. Digits fill in
  from the right, as on a microwave: 3, 1, 0, 7 is 31:07, and 1, 3, 1, 0, 7 is
  1:31:07. **Go** moves every screen there. A time past the end says how long
  the video is.
- **Each screen has its own volume and mute.** The phone's volume keys turn every
  screen up or down that has its sound on.
- **Add a screen** joins it where the video is now. It comes up **muted**, so two
  screens in one room don't echo. Tap **Unmute** on its row. The other screens
  play on.
- Or scan the code of another Homeboard TV, and the phone offers to add it.
- **Remove** stops one screen. **Put it back** is there for 10 seconds.
- **Change screen** moves the video to another screen at the same place, with
  sound. The old screen plays until the new one does.
- **Choose another video** plays it on the same screens.
- **Stop** ends the video everywhere.
- When the video ends, or after **Stop**, a Nest display or Chromecast goes
  straight back to its own display, such as the clock or photos.

The notification and the lock screen have the same keys.

Screens play close together, but not exactly in step.

## If a screen has trouble

| The row says | What it means |
| --- | --- |
| Preparing video | An MKV is being made ready for a Cast screen. The others play on |
| Not answering | The screen has missed several replies. The phone waits two minutes |
| Couldn't play | Tap **Retry**. Cast screens play MP4, WebM and some MKV files |
| This screen couldn't decode this video | The screen tried and could not decode the picture or the sound. Choose another screen |
| This screen doesn't support this video's format | The screen does not play this kind of file. Choose another screen |
| This screen lost the video over the network | Tap **Retry** |
| Couldn't mute this screen | It did not start, so it makes no noise. **Play with sound** starts it anyway |
| Approval expired | A TV that was never paired. Scan the QR code on its top row from the app |
| Homeboard isn't open on this TV | Open Homeboard on the TV, or turn the TV on. With Cast, it plays through Cast meanwhile |
| Removed on the TV | Someone removed this phone under **Devices**. Scan the TV's code to pair again |
| This is a different TV now | The TV was reset or another one has its address. Scan the code on the one you want |
| Something else is playing there now | Somebody used the screen. Their video is left alone |
