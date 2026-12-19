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
   themselves. A TV running Homeboard appears after you scan its code, and stays
   in the list after the app closes, as "Approval expired" until you scan it again.
   A Cast screen on a Homeboard TV has the TV's name, its Cast name after
   "Cast · Available".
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

## While it plays

- **Pause, skip and the scrubber** act on every screen.
- **Go to a time:** tap the time under the scrubber and type it. Digits fill in
  from the right, as on a microwave: 3, 1, 0, 7 is 31:07, and 1, 3, 1, 0, 7 is
  1:31:07. **Go** moves every screen there. A time past the end says how long
  the video is.
- **Each screen has its own volume and mute.** The phone's volume keys turn every
  screen up or down that has its sound on. A screen keeps the volume you left it at:
  the next video on it starts there, and muted if you muted it, even after the app
  was closed. A Cast screen starts each video at full volume by itself, so the phone
  sets the volume before the video plays.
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
| Approval expired | Scan the QR code on that TV's top row again |
| Something else is playing there now | Somebody used the screen. Their video is left alone |
