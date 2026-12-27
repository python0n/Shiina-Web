# Shiina-Web - taksiegra

![GitHub last commit](https://img.shields.io/github/last-commit/python0n/Shiina-Web/dev?label=Last%20commit&color=1783a3)
![GitHub License](https://img.shields.io/github/license/python0n/Shiina-Web?label=License&color=1783a3)
![Based on](https://img.shields.io/badge/based%20on-osu--NoLimits%2FShiina--Web-1783a3)

Web frontend of the [taksiegra](https://osu.taksiegra.ovh) osu! private server, based on
[Shiina-Web](https://github.com/osu-NoLimits/Shiina-Web) by osu!NoLimits. It started as a fork and is now
developed on its own. It runs next to our [bancho.py-ex](https://github.com/python0n/bancho.py-ex) and reads the same database.

Setup and theming work like in the original, so the [original wiki](https://osu-nolimits.github.io/wiki/)
still applies. This page lists what we changed and the extra settings it needs.

## What we added

### Players and scores
- Pinned scores on profiles, with drag and drop ordering.
- Badges (`user_badges`): uploaded in the admin panel, shown on profiles with the event name and date.
- Profile links by id or nick: `/u/<id>`, `/u/<nick>`, `/users/<id>`, `/users/@<nick>`.
- In score based modes the #1, placements, personal bests and first places go by the highest score,
  the same rule bancho uses; Relax and Autopilot go by pp.
- Score comments.
- IRC key shown on the account settings page, created when missing.
- Active sessions list in the settings, with logging out of single sessions. The page only gets a hash
  of each session, never the session token.
- Discord linked with one click: the bot gives a link, the player confirms it here.
- Password reset by e-mail (sent through the Brevo API): one-time links that expire after 30 minutes and
  are stored only as hashes. After a reset every other session is logged out, also in the game, on IRC
  and in the website chat (through bancho), and the IRC key is replaced.
- Userpage editor in the osu-web style with a preview; BBCode is turned into HTML by fixed rules
  (`bbcode.xml`), links only `http(s)`, colours and sizes only from a fixed list.

### Replays
- Replay submission: players upload `.osr` files, admins review them in the admin panel. An accepted
  replay is saved by bancho (`/v1/approve_replay`) like a score sent from the game: Relax and Autopilot
  modes, pp, best score rules, the time it was played and the player's stats and rank.
- Replay analyzer (`/analyzer`) for osu!, taiko, catch and mania, with mode tabs like the beatmaps page.
  Each mode is judged by its own stable rules: osu! notes are placed like in the game (stacking, HR)
  and slider heads are reported apart from misses; taiko judges don and kat separately (wrong colour
  is a miss); mania uses real-time windows, MAX/300/200/100/50 and hold notes judged from press and
  release (head and tail apart with ScoreV2); catch builds fruits, droplets, tiny droplets and
  hyperdashes like lazer (also HR and converts) and checks where each one lands on the catcher.
  Relax replays have no key presses, so the analyzer clicks
  where Relax would. Charts: timing per note on the song's time axis, hit error distribution, UR across
  the map, aim relative to the movement, stats per pattern or column, and map recommendations.
- Replay player in the browser, on the analyzer and on score pages ("Watch replay"): osu! (also
  Relax and Autopilot) with sliders, cursor trail, keys and Hidden; taiko with the drum; mania with
  falling notes and pressed columns; catch with the catcher, dash and hyperdash. It plays the map's music and shows its background: the `.osz` is
  downloaded once from the mirror and only the audio and background are kept (`data/analyzer-media`,
  the last 300 sets).

### Videos of replays
- `/videos`: a list of videos recorded from replays, with a search and a tab of your own. A video is made from an uploaded
  `.osr` or with a button next to a score, in osu!, taiko, catch and mania, and stays for 30 days.
- `/videos/settings`: resolution, sounds, background, cursor, counters and more, with a skin of your own. A player of
  [TSG Lazer](https://github.com/python0n/osu) can send the skin and settings of the game with one button instead.
  The same settings are used by the Discord bot, when the accounts are linked.
- A play which has been recorded already is not recorded again without asking. The owner can do it with new settings, which replaces the old video.
- Links to videos can be watched right on Discord. A video can be taken off the list or deleted by its owner.
- The website only talks to the recorder, which is a service of its own and is not a part of this repository.
  Without its address the pages say that videos are off.

### TSG Lazer
- Seasons of TSG!cheat and TSG!tilt: `/seasons/cheat` and `/seasons/tilt` show the one which is on and all of the past ones. bancho begins a new
  one every quarter, and what a player did in the past ones is also on their profile.
- TSG!cheat: Cheat and Cheat + Relax next to Relax and AutoPilot on `/leaderboard` and on profiles, for plays with
  the cheats of our lazer client (bancho modes 12-18). They are not in the normal modes or the public API.
- Scores from lazer are marked on their page, with the mods as lazer sent them (e.g. `NC 1.25x`). The replay
  player and the analyzer use the speed set by the player.
- `/ap/lazer`: errors of the client (the same error is one entry with a counter, reopened when it comes back
  in another version) and reports of players and comments.
- `/ss/<file>`: screenshots uploaded from the game, saved by bancho.
- The documents describe the client, TSG!tilt and the training center in English and Polish (`docs/`).
- Everything about TSG Lazer stays hidden from players until `LAZER_PUBLIC=true`.

### Training center
- `/training-center`: how a player hits jumps and streams, counted from their replays, compared with the rest of the
  server and with their own past, with tips what to train. Only the player sees it.
- Plays from other servers can be added by TSG Lazer from the replays on the player's computer (numbers only).

### TSG!tilt
- Duels of TSG Lazer on profiles: a switch above the statistics shows the place, title, last duels and nerves. The rules are
  in `docs/tilt.md`.

### Phones
- Pages fit on a phone: account, bell and chat in the top bar, tables as lists.
- Notifications for our Android app through Firebase, off without a key. The app is not on GitHub.

### Beatmaps
- Interface for bancho.py-ex's beatmap submission (BSS): maps can be uploaded straight from the editor.
- One tile per mapset on the beatmap list, newest first.
- Map statuses follow bancho (Pending, Update available, Ranked, Approved, Qualified, Loved),
  with osu-web like colours.

### Chat
- `/chat`: the in-game chat in the browser, laid out like the osu-web chat. Channels, private messages
  with history, BanchoBot and `!mp` rooms (the match tab opens after `!mp make` and closes after
  `!mp close`). It talks to bancho's `/ws/chat` (IRC over WebSocket) after getting a one-time ticket
  from `/api/v1/chat/ticket`, so the IRC key never reaches the browser.
- Unread private messages are counted on the chat icon in the navbar.

### Notifications
- A bell in the navbar like on osu-web: replay accepted or rejected (the admin can give a reason),
  someone took your #1, your BSS map changed status, someone commented on your BSS map, your account
  deletion request was rejected. Stored in the `notifications` table (created by bancho), texts in
  `lang/*.properties` (`notif.*`).

### Multiplayer
- Match list (`/matches`) and match view (`/matches/<id>`, `/mp<id>`) with the full event log.
- Accuracy, grade and mods of match scores computed from hit counts.
- Admins can hide single matches.

### PP reworks
- `/reworks`: the server's scores recalculated with other pp formulas, from the pp-lab service.
- `/hypo`: pp of a score under earlier ranking eras.

### Server pages
- Documents written in Markdown (`docs/`, Polish and English versions): rules, how to connect,
  about the server, API reference.
- PP Lab menu with the pp calculator and the reworks.
- Link previews (Open Graph) for players, maps, scores, matches and clans when a link is pasted
  into Discord or another messenger.
- Discord bot command list.
- English and Polish interface (`lang/en.properties`, `lang/pl.properties`), switched with `/lang/<code>`.
  The text files can be edited on the server without rebuilding.

### Accounts and moderation
- Restricted players are hidden from everyone except staff: profile, scores, rankings, first places,
  comments and the public API. They cannot change their profile.
- Nick and password rules are the same as in bancho (`safe_name` must be unique, `_` and space
  cannot be mixed, blocked names and passwords from `.env`), with hints on the registration form.
- A warning before creating a second account, when the browser or the network already belongs
  to a player. Ignoring it is logged for the multi-account detection.
- Account deletion is a request that an admin accepts or rejects (`/ap/deletions`). Records of staff
  actions (`logs`, `sh_audit`) stay after an account is deleted; a deleted account that had a restriction
  keeps its hardware hashes for a year.
- Clan changes reach the game at once (Redis event to bancho).
- Staff accounts and staff privileges are managed only by developers, also their own.
- Admin panel actions sent to bancho (restrictions, privileges, supporter, map statuses) wait for
  bancho's answer: the panel shows the real result or the reason bancho refused, and only actions
  bancho confirmed go to the audit log.
- Map statuses from the panel: only the statuses the panel offers, only maps of the chosen set,
  written by bancho alone.
- Badges: links only `http(s)`, images must be real PNG files.
- The admin panel can ask for a code from the phone (TOTP). Secrets are encrypted with `TWO_FACTOR_KEY`.

### Security
- HTML auto-escaping in every FreeMarker template (2.3.34); intended HTML is marked with `?no_esc`.
  Names are also escaped in score tiles built by JavaScript.
- Requests that change something (`/api/v1/*`, `/ap/*`, settings forms) are refused when the browser
  marks them as coming from another site. Admin panel actions, following, clan actions and pinning
  are POST only.
- Only local redirects after logging in.
- Session cookies are `HttpOnly`, `Secure` and `SameSite=Lax`; passwords are stored as
  `bcrypt(md5(password))`, matching what the osu! client sends (older accounts are converted on
  their next login).
- Wrong password limit on the website, counted per account and address.
- Behind a local reverse proxy the visitor's address comes from `X-Real-IP` and the country from
  `X-Country-Code` (both trusted only from the proxy itself). There are no lookups at external
  geolocation services.
- The session cache file is read with a class allow list instead of unrestricted Java deserialization.
- Size and count limits in the replay and beatmap parsers; parameters sent to bancho's API are encoded.
- Restricted players are hidden on match pages, in replay comments, rank history and play count graphs.
- No scripts or fonts from public CDNs: Font Awesome, highlight.js and the chart zoom plugin are served
  from `static/`. Only the Turnstile captcha is loaded from Cloudflare.
- Upstream security fixes are backported (upstream 2.2, [#26](https://github.com/osu-NoLimits/Shiina-Web/pull/26)).

### Performance
- Static files and avatars carry a version in their address (`?v=`), so they can be cached for a long time.
- Chart.js, and select2 with jQuery 3.7, load only on the pages that use them.
- Connection leaks in the background jobs fixed (try-with-resources, also in the rank cache).

## Extra settings (`.config/.env`)

| Setting | What it does |
| --- | --- |
| `BANCHO_DATA_DIR` | bancho's `.data` folder (replays, `.osu` files) |
| `LAZER_CLIENTS` | optional text file with a line `version md5` (of `osu.Game.dll`) for every published build of your lazer client; scores from other builds are pointed out to the staff |
| `INTERNAL_API_KEY` | same value as in bancho's `.env`; lets Shiina see restricted players through the API and save accepted replays |
| `DISALLOWED_NAMES`, `DISALLOWED_PASSWORDS` | comma separated, checked on registration and nick changes |
| `LAZER_URL` | address of the lazer gateway, where the list of map tags comes from (default `https://lazer.taksiegra.ovh`) |
| `LAZER_PUBLIC` | `true` shows the TSG Lazer pages to everybody; otherwise only developers see them |
| `RENDER_URL`, `RENDER_KEY` | address and key of the service which records videos of replays; empty = off |
| `CRON_THREADS` | threads for the background jobs (default 3) |
| `CHAT_WS_URL` | address of bancho's chat WebSocket, e.g. `wss://api.taksiegra.ovh/ws/chat`; empty = `/ws/chat` on the site's own host |
| `BREVO_API_KEY`, `MAIL_FROM`, `MAIL_FROM_NAME` | sending password reset e-mails through the Brevo API; without them the reset form only says that e-mail reset is unavailable |
| `TWO_FACTOR_KEY` | any long random text; turns on codes from the phone before the admin panel, empty = off |
| `FIREBASE_KEY_FILE`, `STATUS_NOW_URL` | key file of a Firebase service account for notifications in the phone app, and the address of the status data for news about outages; empty = off |
| `ANALYZER_OSZ_URL` | where the replay player downloads a beatmap set for its music and background, with `{id}` for the set id; default is the server's own `/d/{id}` mirror proxy |

Everything else is described in `.config/.env.example`.

## Changelog

[taksiegra.ovh/changelog](https://taksiegra.ovh/changelog/)

## License and credits

MIT, see [LICENSE](/LICENSE). The original work is copyright osu!NoLimits (2024-2025); this
version keeps their notice and the same licence.

Built on [Shiina-Web](https://github.com/osu-NoLimits/Shiina-Web) by osu!NoLimits and its contributors:

<a href="https://github.com/osu-NoLimits/Shiina-Web/graphs/contributors">
  <img src="https://contrib.rocks/image?repo=osu-NoLimits/Shiina-Web" alt="Shiina-Web contributors" />
</a>

Maintained by [python0n](https://github.com/python0n).
