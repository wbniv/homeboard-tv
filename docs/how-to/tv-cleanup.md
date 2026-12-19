# TV cleanup

**Home settings → More → TV cleanup** is where Homeboard will switch off the TV apps you don't use, and switch them
back on whenever you like, with the remote, on the TV itself. No computer and no other device are needed.

## Today

It isn't ready yet. The screen says so, and nothing on the TV is changed by opening it. Back returns to Home
settings. The same screen is in Thai when Homeboard's language is Thai.

## What is coming

The [plan](../plans/2026-12-19-tv-cleanup-on-the-tv.md) describes it:

- Once, Homeboard opens Android's Developer options and asks you to turn on **Wireless debugging** and choose
  **Pair device with pairing code**; you type the 6‑digit code with the remote on a keypad Homeboard shows. After that
  it needs nothing more from you.
- It looks at the TV first and changes nothing. It offers apps to switch off only for a TV model and software version
  that has been reviewed; on any other TV it only reports.
- Before switching anything off it saves a restore point, and **Turn apps back on** returns every app it changed to
  exactly how it was. Settings → Apps → the app → **Enable** also turns any of them back on, without Homeboard.

## For developers

The computer companion (`task cleanup:serve`, `task cleanup:standalone`) is a developer and test tool, documented in
[Cleanup companion](../testing/cleanup-companion.md).
