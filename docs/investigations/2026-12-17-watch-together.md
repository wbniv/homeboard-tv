# Watch together: the same show, with friends, over the internet

17 December 2026 · Homeboard TV · design for review, nothing built

Will, 2026‑12‑17: "i want to be able to watch a tv show with friend(s) on a regular schedule and/or ad-hoc. for first implementation, host will already have the video to share with the group (we'll add integration with netflix/etc and youtube later). consider group mechanics, invitations, keeping track of tv shows show/season", then "this would be about watching same show/video with multiple people OVER THE INTERNET".

Everyone is in their own home, on their own connection and their own screen. This is a different problem from [adding a screen](../plans/2026-12-17-add-screen-while-streaming.md), which sends one video to several screens in one home.

## Short answer

- **A group** has people, a show, and optionally a regular time. Will sends one link to the chat the friends already use. They open it, type a name, and Will lets them in. They need no app and no account.
- **The video** is sent once from the host to a small online service, and everyone plays it from there. Watching can start while it is still being sent, if the host's connection is faster than the video.
- **Whoever hosts runs the service**, and connects it in Homeboard's settings. Nothing of Will's is built in. Storage is optional: with it, friends can watch a missed episode later. Without it, the service passes the video through and keeps nothing.
- **It should cost nothing** for a weekly show with three friends, and about $0.24 a month for heavy use. One limit could make it $5 a month, see [What it costs](#what-it-costs).
- **Friends watch** in a web browser, or on a TV that runs Homeboard.
- **One shared clock** keeps everyone at the same moment. Anyone can pause, and it pauses for everyone.
- **The group remembers its place**: show, season, episode, and the minute if you stopped halfway. It also knows who missed an episode.

Homeboard already has a player whose speed can be changed while it plays, resume points, and pairing by approval. What is missing is a small online service, because nothing in Homeboard works outside the home network today.

## Decided and open

**Decided, Will, 2026‑12‑17:** the service is a setting, "not hard-code my r2 setup/credentials. then other people can also connect and host if they want to". See [The watch service is a setting](#the-watch-service-is-a-setting).

**Still open:**

1. **Should your own service store copies?** I recommend yes, for up to 14 days. It costs nothing at your scale, your phone can leave once the file is sent, and a friend who misses a night can catch up. Without storage everything else still works. The catch is that a copy of the episode sits online for a while.
2. **What will your friends watch on, and does anyone need subtitles?** I assumed laptops, phones and some TVs, with no subtitles. Homeboard's player [can't draw subtitles today](2026-12-10-video-subtitles.md), and nobody knows why yet. If a friend needs them on a TV, that has to be solved first. A browser can show them if we have them as a separate text file.

I chose the rest, and it is easy to change: anyone can pause but only the host can jump, and nothing starts by itself.

## What people see

[![Invitation, group page, and getting the video ready](2026-12-17-watch-together/group.png)](2026-12-17-watch-together/group.html)

[![Watch service settings: none, with storage, without storage](2026-12-17-watch-together/watch-service.png)](2026-12-17-watch-together/watch-service.html)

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

The video always travels the same way: the host sends it in pieces to the service, and each player asks the service for the pieces it needs. The only question is how long the service keeps them.

| | With storage | Without storage | Everyone has their own copy |
| --- | --- | --- | --- |
| The service keeps | The whole file, until it is deleted | The last minute or two, in memory | Nothing |
| The host's connection carries | One copy, at any time before | One copy, while you watch | Nothing |
| The host's phone can leave | Once it is sent | No. If it goes, everyone waits | Yes |
| The host's connection must be | Any speed, if sent early | Faster than the video | Any speed |
| A missed episode | Can be watched later | No | Can be watched later |
| Jumping back | At once | The service asks the host for those pieces again | At once |
| **Use it** | **Recommended** | **When no storage is set up** | Offered in both |

So the answer to "what are we doing if no r2 hosting?" is the middle column. Friends get the same link, the same page and the same shared clock, and the host gives up the three things in the table. Homeboard says so before the evening, not during it.

**"Everyone has their own copy"** needs only the shared clock. Each person picks their own file, and the lengths are compared so that nobody has a different cut.

I also looked at sending **directly from the host to each friend**, with no service in the middle. I rejected it: the host's connection would carry a full copy per friend. Three friends on a 5.2 Mbit/s episode need 15.6 Mbit/s instead of 5.2. Some networks also block direct connections, so a relay would be needed anyway.

**How long sending takes**, worked out for the two episodes in [the casting investigation](2026-12-13-casting-to-multiple-devices.md):

| Upload speed | Survivor, 723 MiB, 1.6 Mbit/s | The Traitors, 2.0 GiB, about 5.2 Mbit/s |
| --- | --- | --- |
| 5 Mbit/s | 20 min | 57 min, just too slow to start at once |
| 10 Mbit/s | 10 min | 29 min |
| 20 Mbit/s | 5 min | 14 min |
| 50 Mbit/s | 2 min | 6 min |

The Traitors figure is an estimate, because that file's length was not recorded. Will's real upload speed has not been measured.

**Starting before it has all arrived.** The file is sent in 8 MiB pieces. The last piece goes first, because MP4 and MKV files often keep their index at the end and a player needs it to begin. Then the pieces go in order. The service knows how far the video has arrived and pauses the group before it runs out. A broken connection resumes at the first missing piece.

**What plays where.** A Homeboard TV plays nearly anything. Browsers are much stricter: MP4 with H.264 picture and AAC sound is the safe choice. The [MKV preparation](../plans/2026-12-14-mkv-conversion.md) on the phone can repackage an MKV with exactly one such picture track and one such sound track. Other files work for Homeboard TVs only, until we add real conversion. The host is told this **while sending**, not when everyone is waiting.

## What it costs

Worked out for The Traitors at 2.0 GiB an episode, counting the host's own TV as a viewer, with copies kept for 14 days:

| | Ordinary month | Heavy month |
| --- | --- | --- |
| Watching | 1 episode a week, 3 friends | 6 episodes a week, 5 friends |
| Stored, on average | 4.3 GB | 26 GB |
| Sent to viewers | 37 GB | 335 GB |

| Where the video is stored | Ordinary | Heavy | Remarks |
| --- | --- | --- | --- |
| **No storage, passed through** | **$0** | **$0** | Nothing kept, see above |
| **Cloudflare R2** | **$0** | **$0.24** | [10 GB free](https://developers.cloudflare.com/r2/pricing/), then $0.015 per GB. Sending to viewers is free |
| Backblaze B2, through Cloudflare | $0 | $0.11 | [10 GB free](https://www.backblaze.com/cloud-storage/pricing), then $0.00695 per GB. A second account to look after |
| Backblaze B2, directly | $0.24 | $2.68 | Free up to three times what is stored, then $0.01 per GB |
| bunny.net | $1.00 to $1.16 | $3.61 to $10.31 | [$1 minimum](https://bunny.net/pricing/cdn/). The higher figure is for viewers in Asia |
| Hetzner | €6.49 | €6.49 | [Flat price](https://www.hetzner.com/storage/object-storage/) before VAT, with 1 TB of storage and 1 TB of sending |
| Cloudflare Stream | $5.95 | $13.58 | [Charged by the minute](https://developers.cloudflare.com/stream/pricing/). It converts files, so browsers could play more of them |
| Amazon S3 | $0.10 | $21.75 | 100 GB of sending free, then [about $0.09 per GB](https://bex.co/blog/2026/08/17/r2-b2-egress-price-war-self-hosted-object-storage) |
| A computer at home | $0 | $0 | Storage is free, but the home connection carries one copy per viewer |

**Cheaper than R2:** for an ordinary month nothing can be, because it is $0. For heavy use, B2 behind Cloudflare saves about $0.13 a month, which isn't worth a second account. Deleting copies after 3 days instead of 14 does better: 26 GB falls to 5.6 GB, and R2 is free again.

**What could change these figures:**

- **The free 10 GB is for the whole Cloudflare account.** Will's account already has a storage bucket for biohack.net downloads. If that uses it all, the ordinary month costs $0.07.
- **The service itself** fits the free plan on requests and time. The doubtful part is processor time: the free plan allows [10 ms per request](https://developers.cloudflare.com/workers/platform/limits/), and one request can carry a long stretch of video. If that isn't enough, the paid plan is [$5 a month](https://developers.cloudflare.com/workers/platform/pricing/). Build step 1 finds out.
- **More friends cost nothing extra** with R2, because sending is free. More episodes, and keeping them longer, do.
- **A limit is built in.** The host sets the most it may store, 10 GB by default, and the service refuses a file that would go over. A mistake can't become a bill. The heavy month above needs a higher limit, or copies deleted after 3 days.
- Domain names, taxes and each person's own internet are not included.

## How it is built

```mermaid
flowchart LR
  subgraph H["The host's home"]
    F["The video file<br/>on a phone or laptop"]
    TV["The host's<br/>Homeboard TV"]
  end
  subgraph S["Watch service, run by the host"]
    R["Room<br/>clock, people, reactions"]
    G["Group<br/>members, schedule, shows"]
    V["Video pieces<br/>stored, or passed through"]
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

### The watch service is a setting

Homeboard ships with **no** service address, no storage and no keys. Whoever wants to host sets up their own service once and connects it.

| Who | Needs |
| --- | --- |
| A friend in a browser | The link. The service's address is in it |
| A friend with a Homeboard TV | The same link or a code. Nothing to set up, and one TV can be in groups on several people's services |
| A host | A watch service of their own, or permission on someone else's |

**With nothing connected,** joining works and hosting explains what it needs. I don't propose a public service for everyone: Will would be running it for strangers.

```mermaid
flowchart TD
  Q1{"Hosting or joining?"} -->|"joining"| J["Open the link<br/>nothing to set up"]
  Q1 -->|"hosting"| Q2{"A watch service<br/>connected?"}
  Q2 -->|"no"| N["Set one up, or ask someone<br/>to let you host on theirs"]
  Q2 -->|"yes"| Q3{"Does it have<br/>storage?"}
  Q3 -->|"yes"| S["Send any time before<br/>missed episodes can be watched"]
  Q3 -->|"no"| P["Send while you watch<br/>nothing is kept"]
```

**Setting one up** is one command, such as `task watch:deploy`. It ends with a QR code that connects the phone. These settings belong to the service and never reach Homeboard or the repository:

| Setting | Values |
| --- | --- |
| Where it runs | Cloudflare first. A container on any computer second |
| Storage | None, an R2 bucket, any storage that speaks Amazon's S3 format (B2, Hetzner and others), or a folder when it runs as a container |
| Storage keys | Kept as the service's secrets. R2 needs none, because the service is connected to the bucket directly |
| Limits | Most to store, days to keep |

Homeboard holds only the service's address and a host key, which the service can cancel. It never sees the storage keys. The phone asks the service where to send each piece, so changing the storage changes nothing in the app.

**Running it on Cloudflare** is my first choice, because the Homeboard download page already lives there:

- A **Durable Object** per group is one small program with its own storage that all the group's devices connect to. It can hold the clock, the members and the schedule in one place, and wake itself to open a lobby or delete a copy. Without storage, it also holds the last few pieces of video in its memory.
- The [free plan](https://developers.cloudflare.com/durable-objects/platform/pricing/) stops working at its daily limit until 00:00 UTC, and doesn't send a bill. R2 is different: it has to be [added with a checkout](https://developers.cloudflare.com/r2/get-started/), and use beyond the free part is billed. That is another reason to let a host do without it.
- Cloudflare's terms [restrict serving video](https://www.cloudflare.com/service-specific-terms-application-services/) through its ordinary web cache, but point to its Developer Platform for that. This service would run on that platform, so I read the use as allowed.

**Running it as a container** suits someone with a computer that is always on. They also need an address that friends can reach, and a connection that can carry one copy per viewer.

**This differs from an earlier choice.** The [grocery plan](../plans/2026-11-19-grocery-shopping-sync.md) picked AWS for sync away from home, but nothing has been set up there. Homeboard should have one kind of online service, not two, so if this goes ahead, groceries should probably move to it.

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
- With storage, a copy is deleted when everyone has seen the episode, or after 14 days. The host can delete it at once. Without storage, no copy is kept.
- The service stores names, answers, ticks and reactions. It asks for no email address or phone number.
- The copies are not encrypted against Cloudflare or against whoever runs the service.
- **Sending friends a copy of a TV episode can infringe copyright,** even privately and for free, and the rules differ by country. Small, private, temporary groups lower the exposure but don't settle the question. This is not legal advice. Each host is responsible for what their own service carries, which is a good reason not to run one for everybody.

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
| Will's upload may be too slow to start at once | Measure it. With storage, scheduled nights can send the file hours before |
| Passing the video through may need more memory or time than the free plan allows | Test first, with four viewers |
| Supporting many kinds of storage | Test R2 and one other. The rest are "should work" |
| Friends' files or browsers don't match | Check while sending. Ask for MP4 in the first version |
| A phone browser stops sending when the screen locks | Say so, and resume. Sending from the Homeboard app solves it |
| Other group-watch tools are [reported to become unreliable](https://forum.jellyfin.org/t-syncplay-issues) with more people | Keep one shared fact instead of commands between players, and test with six |

## Build order

1. **Measure.** One fixed video, a bare room, two browsers on different networks, and Cast1. Try it with R2 and with no storage. Find out how far apart they really are, whether the speed changes are audible, Will's upload speed, and whether the free plan is enough. Stop here if the TV can't hold step.
2. **Watch now, in browsers.** The service with its settings, with and without R2. One group, the link, Let in, sending a file from a web page, the lobby, shared pause, and waiting for a stalled friend. This is already usable with friends.
3. **Homeboard TV joins in.** Scan a code on the TV to make it one of your devices. Lobby, playing, names and reactions on the TV.
4. **Regular nights and shows.** Schedule, answers, calendar, TVmaze, the group's place, who is behind, and watching a missed episode.
5. **Host from the Homeboard phone app.** Sends with the screen locked, and prepares MKV files.
6. **More ways to run it:** other S3-style storage, and the container.
7. **Countdown, then YouTube, then the rest.**

Steps 2 and 4 could swap, but a schedule is no use until the watching works.

## Design check

Checked against the [shared design filter](/home/will/docs/howtos/alan-cooper-design-filter.md). Result: **conditional**, until the two open questions are answered and step 1 is measured.

- **Who and why:** Will wants an evening with friends who are far away. The friends want to turn up and watch. That they won't install anything is my assumption.
- **Work removed:** no accounts or app for friends, no time-zone sums, no typing episode numbers, no "ready? 3, 2, 1".
- **Kept under control:** nothing starts by itself, every pause shows who did it, and only the host can jump, so a stray tap can't spoil the evening.
- **Recovery:** six problem cases are drawn above. Each offers one likely choice and a way to change it.
- **Still to check:** Thai text, screen readers, TV remote focus order, and a real evening with friends.

## Sources

Checked 2026‑12‑17. The calendar delay, the Jellyfin reports and Amazon's prices come from third parties. All other prices are from the providers' own pages. Everything about Homeboard comes from reading its code and documents at `58e8584`. Nothing was run on a device.

| Source | Code |
| --- | --- |
| [Cheqroom: Google Calendar feed updates](https://knowledge.cheqroom.com/helpcenter/how-often-does-google-update-its-calendar-feeds) | <a href="https://knowledge.cheqroom.com/helpcenter/how-often-does-google-update-its-calendar-feeds"><img src="2026-12-17-watch-together-qr/01.svg" width="60" alt="QR code: Cheqroom: Google Calendar feed updates"></a> |
| [WebKit: web notifications on iPhone](https://webkit.org/blog/13878/web-push-for-web-apps-on-ios-and-ipados/) | <a href="https://webkit.org/blog/13878/web-push-for-web-apps-on-ios-and-ipados/"><img src="2026-12-17-watch-together-qr/02.svg" width="60" alt="QR code: WebKit: web notifications on iPhone"></a> |
| [TVmaze API and licence](https://www.tvmaze.com/api) | <a href="https://www.tvmaze.com/api"><img src="2026-12-17-watch-together-qr/03.svg" width="60" alt="QR code: TVmaze API and licence"></a> |
| [TVmaze: The Traitors (Peacock)](https://www.tvmaze.com/shows/58177/the-traitors) | <a href="https://www.tvmaze.com/shows/58177/the-traitors"><img src="2026-12-17-watch-together-qr/04.svg" width="60" alt="QR code: TVmaze: The Traitors (Peacock)"></a> |
| [Syncplay: its timing values](https://github.com/Syncplay/syncplay/blob/master/syncplay/constants.py) | <a href="https://github.com/Syncplay/syncplay/blob/master/syncplay/constants.py"><img src="2026-12-17-watch-together-qr/05.svg" width="60" alt="QR code: Syncplay: its timing values"></a> |
| [Cloudflare R2 prices](https://developers.cloudflare.com/r2/pricing/) | <a href="https://developers.cloudflare.com/r2/pricing/"><img src="2026-12-17-watch-together-qr/06.svg" width="60" alt="QR code: Cloudflare R2 prices"></a> |
| [Backblaze B2 prices](https://www.backblaze.com/cloud-storage/pricing) | <a href="https://www.backblaze.com/cloud-storage/pricing"><img src="2026-12-17-watch-together-qr/07.svg" width="60" alt="QR code: Backblaze B2 prices"></a> |
| [bunny.net prices](https://bunny.net/pricing/cdn/) | <a href="https://bunny.net/pricing/cdn/"><img src="2026-12-17-watch-together-qr/08.svg" width="60" alt="QR code: bunny.net prices"></a> |
| [Hetzner storage prices](https://www.hetzner.com/storage/object-storage/) | <a href="https://www.hetzner.com/storage/object-storage/"><img src="2026-12-17-watch-together-qr/09.svg" width="60" alt="QR code: Hetzner storage prices"></a> |
| [Cloudflare Stream prices](https://developers.cloudflare.com/stream/pricing/) | <a href="https://developers.cloudflare.com/stream/pricing/"><img src="2026-12-17-watch-together-qr/10.svg" width="60" alt="QR code: Cloudflare Stream prices"></a> |
| [bex.co: storage price comparison](https://bex.co/blog/2026/08/17/r2-b2-egress-price-war-self-hosted-object-storage) | <a href="https://bex.co/blog/2026/08/17/r2-b2-egress-price-war-self-hosted-object-storage"><img src="2026-12-17-watch-together-qr/11.svg" width="60" alt="QR code: bex.co: storage price comparison"></a> |
| [Cloudflare Workers limits](https://developers.cloudflare.com/workers/platform/limits/) | <a href="https://developers.cloudflare.com/workers/platform/limits/"><img src="2026-12-17-watch-together-qr/12.svg" width="60" alt="QR code: Cloudflare Workers limits"></a> |
| [Cloudflare Workers prices](https://developers.cloudflare.com/workers/platform/pricing/) | <a href="https://developers.cloudflare.com/workers/platform/pricing/"><img src="2026-12-17-watch-together-qr/13.svg" width="60" alt="QR code: Cloudflare Workers prices"></a> |
| [Cloudflare Durable Objects prices](https://developers.cloudflare.com/durable-objects/platform/pricing/) | <a href="https://developers.cloudflare.com/durable-objects/platform/pricing/"><img src="2026-12-17-watch-together-qr/14.svg" width="60" alt="QR code: Cloudflare Durable Objects prices"></a> |
| [Cloudflare R2: adding it to an account](https://developers.cloudflare.com/r2/get-started/) | <a href="https://developers.cloudflare.com/r2/get-started/"><img src="2026-12-17-watch-together-qr/15.svg" width="60" alt="QR code: Cloudflare R2: adding it to an account"></a> |
| [Cloudflare terms on video](https://www.cloudflare.com/service-specific-terms-application-services/) | <a href="https://www.cloudflare.com/service-specific-terms-application-services/"><img src="2026-12-17-watch-together-qr/16.svg" width="60" alt="QR code: Cloudflare terms on video"></a> |
| [YouTube player reference](https://developers.google.com/youtube/iframe_api_reference) | <a href="https://developers.google.com/youtube/iframe_api_reference"><img src="2026-12-17-watch-together-qr/17.svg" width="60" alt="QR code: YouTube player reference"></a> |
| [YouTube developer policies](https://developers.google.com/youtube/terms/developer-policies) | <a href="https://developers.google.com/youtube/terms/developer-policies"><img src="2026-12-17-watch-together-qr/18.svg" width="60" alt="QR code: YouTube developer policies"></a> |
| [Teleparty support](https://test1.teleparty.com/support) | <a href="https://test1.teleparty.com/support"><img src="2026-12-17-watch-together-qr/19.svg" width="60" alt="QR code: Teleparty support"></a> |
| [Jellyfin forum: SyncPlay issues](https://forum.jellyfin.org/t-syncplay-issues) | <a href="https://forum.jellyfin.org/t-syncplay-issues"><img src="2026-12-17-watch-together-qr/20.svg" width="60" alt="QR code: Jellyfin forum: SyncPlay issues"></a> |
