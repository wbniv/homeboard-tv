# Watch together: the same show, with friends, over the internet

17 December 2026 · Homeboard TV · design for review, nothing built

Will, 2026‑12‑17: "i want to be able to watch a tv show with friend(s) on a regular schedule and/or ad-hoc. for first implementation, host will already have the video to share with the group (we'll add integration with netflix/etc and youtube later). consider group mechanics, invitations, keeping track of tv shows show/season", then "this would be about watching same show/video with multiple people OVER THE INTERNET".

Everyone is in their own home, on their own connection and their own screen. This is a different problem from [adding a screen](../plans/2026-12-17-add-screen-while-streaming.md), which sends one video to several screens in one home.

## Short answer

- **A group** has people, a show, and optionally a regular time. Will sends one link to the chat the friends already use. They open it, type a name, and Will lets them in. They need no app and no account.
- **The video** is sent once from Will's side to temporary online storage, and everyone plays it from there. Watching can start while it is still being sent, if Will's connection is faster than the video. The copy deletes itself afterwards.
- **Friends watch** in a web browser, or on a TV that runs Homeboard.
- **One shared clock** keeps everyone at the same moment. Anyone can pause, and it pauses for everyone.
- **The group remembers its place**: show, season, episode, and the minute if you stopped halfway. It also knows who missed an episode.

Homeboard already has a player whose speed can be changed while it plays, resume points, and pairing by approval. What is missing is a small online service, because nothing in Homeboard works outside the home network today.

## Questions for Will

1. **May a temporary copy of the video sit in your Cloudflare account?** I recommend yes. The alternative is sending it live from your home to each friend. That stores nothing, but your connection carries one full copy per friend, and if your phone drops out, everyone stops. The comparison is under [Getting the video to everyone](#getting-the-video-to-everyone).
2. **What will your friends watch on, and does anyone need subtitles?** I assumed laptops, phones and some TVs, with no subtitles. Homeboard's player [can't draw subtitles today](2026-12-10-video-subtitles.md), and nobody knows why yet. If a friend needs them on a TV, that has to be solved first. A browser can show them if we have them as a separate text file.
3. **Is this only for your own groups at first?** I recommend yes. If every Homeboard user could host, you would be storing strangers' videos, paying for them, and answering complaints about them. Others could run their own copy of the service instead.

I chose the rest, and it is easy to change: anyone can pause but only the host can jump, nothing starts by itself, and a copy is kept for up to 14 days.

## What people see

[![Invitation, group page, and getting the video ready](2026-12-17-watch-together/group.png)](2026-12-17-watch-together/group.html)

[![The lobby on a TV, a shared pause, and a phone beside a laptop](2026-12-17-watch-together/watch-night.png)](2026-12-17-watch-together/watch-night.html)

## The group

### People

| Role | Can do |
| --- | --- |
| **Owner** | Let people in, remove them, change the show and the time, hand the group to someone else |
| **Host** | Everything on the night: bring the video, start, jump, change episode, end |
| **Member** | Answer Going or Can't make it, pause and carry on, react, watch a missed episode |

The host belongs to a **watch**, not to the group, because the host is whoever has the video. In the first version that is always the owner. Letting a friend host later then changes a permission, not the design.

A person can have several devices, such as a laptop for the picture and a phone for reactions. Several people can also share one screen: "Who's here with you?" ticks their names, so the episode counts for them too.

### Invitations

**One link per group, and the owner lets each person in.** It is the same idea as pairing a phone with the TV: the link only lets you ask.

```mermaid
sequenceDiagram
  participant W as Will
  participant C as Their usual chat
  participant A as Ana
  participant S as Watch service
  W->>S: create the group
  S-->>W: one link
  W->>C: paste the link
  A->>C: opens it, types "Ana"
  A->>S: ask to join
  S-->>W: Ana wants to join
  W->>S: Let in
  S-->>A: this device now belongs to Ana
```

- A forwarded link gives nothing away except the group's name, its show and its time. The owner can replace the link at any time, and people already in stay in.
- **Another device:** open "Link this one" on it, and confirm on a device that is already in.
- **A lost device or cleared browser:** ask to join again. The owner sees "Is this Ana?" and can join the two, so Ana's history is kept.
- **Removing someone** stops their video as well as hiding the page.

I rejected one personal link per friend. It saves the Let in step, but Will would have to make and send each one separately, and a forwarded personal link would let a stranger in as Ana.

### A regular time

- The schedule is kept as a local time in a named place: "Thursdays, 20:00, Bangkok". Everyone sees their own time. This matters because clocks change: 20:00 in Bangkok is 14:00 in Madrid on 2026‑12‑31 and 15:00 on 2027‑04‑01. The page tells members when their own time shifts.
- Each week is its own entry, so one can be moved or skipped without touching the others.
- **The lobby opens 15 minutes before.** Nothing plays until the host presses **Start**.
- **If someone can't come,** the host sees it and chooses: watch without them, move it, or skip the week. The group never cancels by itself.
- **If the video isn't there yet,** the host sees "Episode 9 still needed" from the day before.

**Reminders.** Members can subscribe to the group's calendar, which works on every phone without an app. Calendar apps check for changes slowly, reportedly [up to 12 hours](https://knowledge.cheqroom.com/helpcenter/how-often-does-google-update-its-calendar-feeds) for Google's. So for a late change, the page gives the host a ready message to paste into the chat. Notifications can come later. On an iPhone they work only after the page is [added to the Home Screen](https://webkit.org/blog/13878/web-push-for-web-apps-on-ios-and-ipados/).

### Watching now

**Watch now** is the same thing without a date. The host picks a video, the lobby opens at once, and the phone's Share sheet offers the link with a message: "Watching The Traitors US S5 E9 now". Homeboard TVs that show their Home screen display it within about a minute.

It can be the group's next episode, or something else such as a film. Something else doesn't move the group's place in its show.

## Keeping track of shows

**The group has one place in each show:** the next episode, plus the minute if you stopped partway. A group can follow several shows, and each regular time belongs to one of them.

**Each person has a list of episodes they have seen.** That is separate, because people miss nights and watch ahead.

| What happens | The group's place | Each person |
| --- | --- | --- |
| The episode ends | Moves to the next one | Seen, for those who were there for most of it |
| You stop halfway | Stays, and keeps the minute | Not seen yet |
| Nok wasn't there | Moves on | Nok is marked behind, and can watch the copy alone until it is deleted |
| Ana watched ahead alone | Doesn't move | Ana ticks it as seen |
| The season ends | "Season 6, episode 1" when it exists, otherwise asks what's next | |
| A wrong guess | The host taps the right episode | Anyone can correct their own ticks |

**The file name does most of the work.** `The.Traitors.US.S05E09.mp4` gives the show, season 5 and episode 9. Episode names, season lengths and air dates come from [TVmaze](https://www.tvmaze.com/api), which needs no key. Its data is free to use under CC BY-SA if we credit it with a link.

A name alone is not enough: TVmaze lists at least six shows called "The Traitors", and the American one is the one [from Peacock](https://www.tvmaze.com/shows/58177/the-traitors). So the host confirms the show once per group, and later files match by themselves. If nothing matches, the host types a title and everything else still works.

**No spoilers.** Reactions are stored with their moment in the episode. Someone catching up alone sees each one when they reach it, and the page never shows reactions for an episode they haven't seen.

## Watch night

```mermaid
stateDiagram-v2
  [*] --> Planned
  Planned --> Lobby: 15 minutes before, or Watch now
  Planned --> Skipped
  Lobby --> Playing: host presses Start
  Playing --> Paused: anyone
  Paused --> Playing: anyone
  Playing --> Waiting: somebody's video is loading
  Waiting --> Playing: loaded, or carry on without them
  Playing --> Ended: end of episode, or host ends it
  Paused --> Ended: host ends it
  Ended --> Lobby: next episode
  Ended --> [*]: group's place is saved
```

**Talking.** The first version has reactions and short messages. For voice, use the call you already have. Each home's microphone will pick up its own TV, so headphones help. Built-in voice is possible later: the [WorldFoundry editor](../../../WorldFoundry-wbniv/docs/plans/2026-05-26-internet-voice-video-webrtc.md) already has working internet calls, but in C++ for Linux, not for TVs.

[![Six problems and the choice each one offers](2026-12-17-watch-together/when-things-go-wrong.png)](2026-12-17-watch-together/when-things-go-wrong.html)

### Keeping everyone at the same moment

Nobody's player is the leader. The service holds one fact, and every player works out where it should be:

```json
{ "episode": "s5e9", "playing": true, "positionMs": 1351000, "at": 1798723351000, "change": 42, "by": "Ana" }
```

If the video is playing, the right place is `positionMs` plus the time since `at`. Each device first measures how far its own clock is from the service's. A late joiner needs nothing more than this one fact.

| Distance from the right place | What the player does |
| --- | --- |
| Under 0.5 s | Nothing |
| 0.5 to 3 s | Plays 5% faster or slower until it fits. Closing 1 s takes 20 s |
| Over 3 s | Jumps once |

These are starting values, not measurements. [Syncplay](https://github.com/Syncplay/syncplay/blob/master/syncplay/constants.py), an established program for this, also slows down by 5%. By default it starts doing so at 1.5 s and jumps at 4 to 5 s. In separate homes a second hardly matters, except on a call, where you hear a friend laugh early.

```mermaid
sequenceDiagram
  participant A as Ana's laptop
  participant S as Watch service
  participant W as Will's TV
  A->>S: pause at 22:31
  S-->>A: change 42, paused at 22:31
  S-->>W: change 42, paused at 22:31
  Note over W: already at 22:31.4, so it stops and steps back
  W->>S: carry on
  S-->>A: change 43, playing from 22:31, starting in 1 s
  S-->>W: change 43, playing from 22:31, starting in 1 s
```

**When somebody's video stalls,** everyone waits for up to 20 s. Then the host can carry on without them. A person who stalls three times in an episode stops holding up the others, and catches up instead.

**When a person loses the connection,** their player carries on with what it has, then rejoins at the group's place. **When the service can't be reached,** each player plays on alone and says so.

## Getting the video to everyone

| | Send once to online storage | Live from the host's home | Everyone has their own copy |
| --- | --- | --- | --- |
| The host's connection carries | One copy | One copy per friend | Nothing |
| The host's phone can leave | Once it is sent | No | Yes |
| A missed episode | Can be watched later | Only when the host is there | Can be watched later |
| Reaching friends behind strict networks | Ordinary web traffic | Some need a relay server in between | Nothing to reach |
| Stored online | Yes, for a while | No | No |
| **Verdict** | **Recommended** | Possible later | Comes almost free: same clock, no sending |

Three friends watching a 5.2 Mbit/s episode live from Will's home would need 15.6 Mbit/s of upload for the whole hour. Sending it once needs 5.2 Mbit/s, or less with a head start.

**How long sending takes**, worked out for the two episodes in [the casting investigation](2026-12-13-casting-to-multiple-devices.md):

| Upload speed | Survivor, 723 MiB, 1.6 Mbit/s | The Traitors, 2.0 GiB, about 5.2 Mbit/s |
| --- | --- | --- |
| 5 Mbit/s | 20 min | 57 min, just too slow to start at once |
| 10 Mbit/s | 10 min | 29 min |
| 20 Mbit/s | 5 min | 14 min |
| 50 Mbit/s | 2 min | 6 min |

The Traitors figure is an estimate, because that file's length was not recorded. Will's real upload speed has not been measured.

**Starting before it has all arrived.** The file is sent in 8 MiB pieces, each stored separately. The last piece goes first, because MP4 and MKV files often keep their index at the end and a player needs it to begin. Then the pieces go in order. The service knows how far the video has arrived and pauses the group before it runs out. A broken connection resumes at the first missing piece.

**What plays where.** A Homeboard TV plays nearly anything. Browsers are much stricter: MP4 with H.264 picture and AAC sound is the safe choice. The [MKV preparation](../plans/2026-12-14-mkv-conversion.md) on the phone can repackage an MKV with exactly one such picture track and one such sound track. Other files work for Homeboard TVs only, until we add real conversion. The host is told this **while sending**, not when everyone is waiting.

## How it is built

```mermaid
flowchart LR
  subgraph H["Will's home"]
    F["The video file<br/>on a phone or laptop"]
    TV["Will's Homeboard TV"]
  end
  subgraph S["Watch service"]
    R["Room<br/>clock, people, reactions"]
    G["Group<br/>members, schedule, shows"]
    V["Video pieces<br/>deleted after use"]
  end
  subgraph O["Friends' homes"]
    B["Browser"]
    T2["Homeboard TV"]
  end
  F -->|"sent once"| V
  V -->|"plays"| TV
  V -->|"plays"| B
  V -->|"plays"| T2
  R <-->|"clock and pauses"| TV
  R <-->|"clock and pauses"| B
  R <-->|"clock and pauses"| T2
  G --> R
  M["TVmaze<br/>episode names"] --> G
```

### The service

I recommend **Cloudflare**, where the Homeboard download page already lives:

- A **Durable Object** per group is one small program with its own storage that all the group's devices connect to. It can hold the clock, the members and the schedule in one place, and wake itself to open a lobby or delete a copy.
- **R2** stores the video pieces, and [doesn't charge for downloads](https://developers.cloudflare.com/r2/pricing/). The first 10 GB stored are free, which is about four episodes of 2 GiB. After that it costs $0.015 per GB per month.
- The [free plan](https://developers.cloudflare.com/durable-objects/platform/pricing/) allows 100,000 requests a day. One group should use a small fraction of that. At the limit it stops working until 00:00 UTC, and doesn't send a bill.
- Cloudflare's terms [restrict serving video](https://www.cloudflare.com/service-specific-terms-application-services/) through its ordinary web cache, but point to its Developer Platform for that. R2 is part of that platform, so I read this use as allowed.

**This differs from an earlier choice.** The [grocery plan](../plans/2026-11-19-grocery-shopping-sync.md) picked AWS for sync away from home, but nothing has been set up there. AWS could do this too, with more parts to connect, and it charges for downloads beyond a free allowance. Homeboard should have one online service, not two, so if this goes ahead, groceries should probably move to it.

### What already exists

| Needed | Already there | Still to build |
| --- | --- | --- |
| Play, pause, jump on a TV | `NowPlaying`, `VideoPlayerActivity` | Commands from the room as well as the phone |
| Run slightly faster or slower | `VideoEngine.setRate` | The part that decides when |
| Start at a given minute | `VideoEngine`'s start time | Nothing |
| Remember the minute | `VideoStore`, on one TV | The group's copy, in the service |
| Read a file in pieces | `StreamFileServer.Source` | Sending the pieces out |
| Make a file browsers can play | `MkvPreparation`, limited | More formats |
| Ask and approve | TV pairing | The same idea, online |
| Server, web page, accounts | Nothing | All of it |

The room speaks only about position, playing or paused, and speed. It never asks what kind of screen it is talking to. [Adding a screen](../plans/2026-12-17-add-screen-while-streaming.md) refactors the phone's streaming in the same spirit, but neither feature has to wait for the other: here a TV fetches the video itself.

### Privacy and copyright

- Every video address is tied to one member and stops working when they are removed or the copy is deleted. Nothing is listed publicly or searchable.
- A copy is deleted when everyone has seen the episode, or after 14 days. The host can delete it at once.
- The service stores names, answers, ticks and reactions. It asks for no email address or phone number.
- The copies are not encrypted against Cloudflare or against whoever runs the service.
- **Sending friends a copy of a TV episode can infringe copyright,** even privately and for free, and the rules differ by country. Small, private, temporary groups lower the exposure but don't settle the question. This is not legal advice. It is the main reason to keep the service to Will's own groups.

## Later: YouTube, Netflix and others

The group, schedule, show tracking and clock stay the same. Only where the picture comes from changes, so each source states what it can do:

| Source | Everyone needs | How well it can keep step |
| --- | --- | --- |
| The host's file | Nothing | Fully |
| **YouTube** | Nothing | Well in a browser. Its [player](https://developers.google.com/youtube/iframe_api_reference) reports its position, jumps and changes speed. It must keep YouTube's [own look and controls](https://developers.google.com/youtube/terms/developer-policies), and adverts may hit people at different times. On Homeboard TVs it depends on the [link resolver](2026-12-10-video-youtube-resolvers.md) |
| **Netflix and similar** | Their own subscription | On a computer, through a browser extension, as [Teleparty](https://test1.teleparty.com/support) does. Its support page says it works only on laptops and desktops |
| Anything else, or Netflix on a TV | Their own access | A shared countdown: "3, 2, 1, press play". Pauses are announced, and people follow by hand |

The countdown is worth building early. It is small, works with every service, and keeps the schedule and episode tracking useful.

## What could go wrong

| Risk | What to do |
| --- | --- |
| The TV's player may dislike files served in pieces, or jump badly over the internet | Test first, on Cast1 |
| Constant small speed changes may be audible | Test first, by ear |
| Will's upload may be too slow to start at once | Measure it. Scheduled nights can send the file hours before |
| Friends' files or browsers don't match | Check while sending. Ask for MP4 in the first version |
| A phone browser stops sending when the screen locks | Say so, and resume. Sending from the Homeboard app solves it |
| Other group-watch tools are [reported to become unreliable](https://forum.jellyfin.org/t-syncplay-issues) with more people | Keep one shared fact instead of commands between players, and test with six |

## Build order

1. **Measure.** One fixed video, a bare room, two browsers on different networks, and Cast1. Find out how far apart they really are, whether the speed changes are audible, and Will's upload speed. Stop here if the TV can't hold step.
2. **Watch now, in browsers.** One group, the link, Let in, sending a file from a web page, the lobby, shared pause, and waiting for a stalled friend. This is already usable with friends.
3. **Homeboard TV joins in.** Scan a code on the TV to make it one of your devices. Lobby, playing, names and reactions on the TV.
4. **Regular nights and shows.** Schedule, answers, calendar, TVmaze, the group's place, who is behind, and watching a missed episode.
5. **Host from the Homeboard phone app.** Sends with the screen locked, and prepares MKV files.
6. **Countdown, then YouTube, then the rest.**

Steps 2 and 4 could swap, but a schedule is no use until the watching works.

## Design check

Checked against the [shared design filter](/home/will/docs/howtos/alan-cooper-design-filter.md). Result: **conditional**, until the three questions are answered and step 1 is measured.

- **Who and why:** Will wants an evening with friends who are far away. The friends want to turn up and watch. That they won't install anything is my assumption.
- **Work removed:** no accounts or app for friends, no time-zone sums, no typing episode numbers, no "ready? 3, 2, 1".
- **Kept under control:** nothing starts by itself, every pause shows who did it, and only the host can jump, so a stray tap can't spoil the evening.
- **Recovery:** six problem cases are drawn above. Each offers one likely choice and a way to change it.
- **Still to check:** Thai text, screen readers, TV remote focus order, and a real evening with friends.

## Sources

Checked 2026‑12‑17. The calendar delay and the Jellyfin reports come from third parties. Everything about Homeboard comes from reading its code and documents at `58e8584`. Nothing was run on a device.

| Source | Code |
| --- | --- |
| [Cheqroom: Google Calendar feed updates](https://knowledge.cheqroom.com/helpcenter/how-often-does-google-update-its-calendar-feeds) | <a href="https://knowledge.cheqroom.com/helpcenter/how-often-does-google-update-its-calendar-feeds"><img src="2026-12-17-watch-together-qr/01.svg" width="60" alt="QR code: Cheqroom: Google Calendar feed updates"></a> |
| [WebKit: web notifications on iPhone](https://webkit.org/blog/13878/web-push-for-web-apps-on-ios-and-ipados/) | <a href="https://webkit.org/blog/13878/web-push-for-web-apps-on-ios-and-ipados/"><img src="2026-12-17-watch-together-qr/02.svg" width="60" alt="QR code: WebKit: web notifications on iPhone"></a> |
| [TVmaze API and licence](https://www.tvmaze.com/api) | <a href="https://www.tvmaze.com/api"><img src="2026-12-17-watch-together-qr/03.svg" width="60" alt="QR code: TVmaze API and licence"></a> |
| [TVmaze: The Traitors (Peacock)](https://www.tvmaze.com/shows/58177/the-traitors) | <a href="https://www.tvmaze.com/shows/58177/the-traitors"><img src="2026-12-17-watch-together-qr/04.svg" width="60" alt="QR code: TVmaze: The Traitors (Peacock)"></a> |
| [Syncplay: its timing values](https://github.com/Syncplay/syncplay/blob/master/syncplay/constants.py) | <a href="https://github.com/Syncplay/syncplay/blob/master/syncplay/constants.py"><img src="2026-12-17-watch-together-qr/05.svg" width="60" alt="QR code: Syncplay: its timing values"></a> |
| [Cloudflare R2 prices](https://developers.cloudflare.com/r2/pricing/) | <a href="https://developers.cloudflare.com/r2/pricing/"><img src="2026-12-17-watch-together-qr/06.svg" width="60" alt="QR code: Cloudflare R2 prices"></a> |
| [Cloudflare Durable Objects prices](https://developers.cloudflare.com/durable-objects/platform/pricing/) | <a href="https://developers.cloudflare.com/durable-objects/platform/pricing/"><img src="2026-12-17-watch-together-qr/07.svg" width="60" alt="QR code: Cloudflare Durable Objects prices"></a> |
| [Cloudflare terms on video](https://www.cloudflare.com/service-specific-terms-application-services/) | <a href="https://www.cloudflare.com/service-specific-terms-application-services/"><img src="2026-12-17-watch-together-qr/08.svg" width="60" alt="QR code: Cloudflare terms on video"></a> |
| [YouTube player reference](https://developers.google.com/youtube/iframe_api_reference) | <a href="https://developers.google.com/youtube/iframe_api_reference"><img src="2026-12-17-watch-together-qr/09.svg" width="60" alt="QR code: YouTube player reference"></a> |
| [YouTube developer policies](https://developers.google.com/youtube/terms/developer-policies) | <a href="https://developers.google.com/youtube/terms/developer-policies"><img src="2026-12-17-watch-together-qr/10.svg" width="60" alt="QR code: YouTube developer policies"></a> |
| [Teleparty support](https://test1.teleparty.com/support) | <a href="https://test1.teleparty.com/support"><img src="2026-12-17-watch-together-qr/11.svg" width="60" alt="QR code: Teleparty support"></a> |
| [Jellyfin forum: SyncPlay issues](https://forum.jellyfin.org/t-syncplay-issues) | <a href="https://forum.jellyfin.org/t-syncplay-issues"><img src="2026-12-17-watch-together-qr/12.svg" width="60" alt="QR code: Jellyfin forum: SyncPlay issues"></a> |
