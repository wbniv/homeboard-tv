# TV cleanup

**Home settings → More → TV cleanup** switches off TV apps you don't use, and switches them back on whenever you like,
with the remote, on the TV itself. No computer and no other device are needed.

Homeboard switches apps off only on a TV model and software version that has been reviewed, app by app. **No TV has been
reviewed yet**, so today it looks at your TV, says there are no apps to switch off, and changes nothing.

## Set it up, once

Choose **Set up**. Homeboard opens each Android screen and shows a line saying what to choose there; its own screen ticks
off what is done.

1. **Developer options**, only if it is off: turn on **Enable developer options** at the top. If that switch isn't there,
   choose **Set up** again: Homeboard opens **About**, where you press OK on **Android TV OS build** seven times.
2. **Homeboard's Home button helper**, only if it is off: turn on **Home button** in Accessibility and choose **OK**.
   Android warns that it could collect what you type. Homeboard uses it only for the remote's buttons and the pairing
   keypad, and turns it off again after pairing if it was off before.
3. **Wireless debugging**: choose **Enabled**, tick **Always allow on this network**, choose **Allow**, then choose
   **Pair device with pairing code**.
4. **The code**: Android shows 6 digits and Homeboard shows a keypad under them. Left and Right choose a digit, OK types
   it. After the last digit Homeboard comes back by itself.

You do this once. Android forgets the pairing after 7 days without use, or when you choose **Forget** under Wireless
debugging → Paired devices → Homeboard; then only steps 3 and 4 are needed.

## Switch apps off, and back on

- Homeboard looks first and changes nothing. **Choose apps** lists what the reviewed list allows, each with what it does.
  Casting, streaming apps, the remote, updates, inputs and Homeboard are always kept.
- Before it switches anything off, it saves a restore point twice and checks it. It then changes one app at a time and
  checks each.
- **Turn apps back on** returns every app Homeboard changed to exactly how it was. **Settings → Apps → the app →
  Enable** turns it on without Homeboard. Where Android would not offer that, for an app you installed yourself or one
  signed with the TV maker's system key, Homeboard leaves the app alone and says so.
- Turn the apps back on before you uninstall Homeboard: the restore points go with it.

## If something goes wrong

| The screen says | What it means | What to do |
|---|---|---|
| **The connection was lost** | It dropped during a change, so Homeboard doesn't know whether it happened | **Check what happened**. Homeboard looks, tells you, and never repeats the change blindly |
| **Homeboard stopped. Nothing more was changed.** | A check did not match what Homeboard saw before | **Check again** |
| **Wireless debugging is off** | The TV is on a network it hasn't allowed yet, or Developer options is off | **Open Wireless debugging**, then **Enabled** and **Allow**. No new code is needed |
| **Homeboard couldn't connect to this TV** | Android didn't answer | **Check again**. Apps Homeboard switched off are listed, each with a button that opens its page in Settings |
| **This TV can't be cleaned up from Homeboard** | Android 10 or older, or the maker removed Wireless debugging | Settings → Apps → the app → **Disable**, by hand |

## What Homeboard leaves behind

- Wireless debugging goes off again when you leave if it was off when you came, and stays on if it was on. There is no
  connection while TV cleanup is closed.
- Homeboard never turns Developer options on, and never touches other devices' pairings.
- The key it pairs with is made on the TV, stays there, and is not in any backup.

How it works and why: the [plan](../plans/2026-12-19-tv-cleanup-on-the-tv.md).

## For developers

The computer companion (`task cleanup:serve`, `task cleanup:standalone`) is a developer and test tool, documented in
[Cleanup companion](../testing/cleanup-companion.md).
