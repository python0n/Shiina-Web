placeholder
icon:fa-solid fa-user-shield
route:privacy
krz  :Privacy
title:Privacy
navbar:false
footer:true
behindLogin:false

What taksiegra saves about you, why, who can see it and how to delete it.

> [!NOTE]
> This document applies from 23.12.2026. Before that it was a part of the [rules](/docs/rules).

## What the server stores

The server only collects what it needs to run and to enforce the [rules](/docs/rules). Data is never sold or passed on to anyone.

| What | Why |
|---|---|
| Username, e-mail, country, registration date | Your account. Your e-mail is never shown publicly. |
| Password | Logging in. Stored only in encrypted form, the admin can't see it. |
| Scores, replays, statistics, favourite maps, map ratings | Rankings and your profile |
| Numbers counted from your replays: how your jumps and streams land (visible only to you). Replays on your computer are counted by TSG Lazer when you start it yourself, and only the numbers are sent, not the replays. Also your playcount from bancho if you type it in | Training center |
| TSG!tilt duels: who you played with, on which maps and with what result | History of duels and progress with tsgsama |
| Avatar, banner, profile page, Discord name (if you add it) | Your profile |
| Which Discord account belongs to which player, if you link them with the bot's button | Bot commands without typing a username and pings for a taken #1. `=unlink` in the bot removes it. |
| Replays you send to the website or the Discord bot to get a video, your video settings and skins you add | Recording the video. The replay is kept with the video, so that you can record it again, and both are deleted after 30 days or when you delete the video. The video is on the [list on the website](/videos), unless you turn that off in the settings of videos, then only those with the link can see it. A skin stays until you remove it and everybody can use it. |
| Skin and settings of the game (dim, volume, cursor and so on), only when you press the button in the settings of TSG Lazer | So that your videos look like your game. Nobody else can use this skin. |
| Comments and private messages | Comments on the website, delivering messages, conversation history in the website chat |
| Latest messages of public channels (7 days) | Channel history in the website chat |
| Chat of multiplayer matches | Match history, visible only to the staff |
| Notes of tsgsama: single sentences from open channels and from messages to her | So that she remembers what you talked about. Details below. |
| Tags you give to maps in TSG Lazer | Describing maps in the game. Others see the number of votes, not names. |
| Screenshots uploaded from the game | A link to show to others. Anyone who knows the address can see it. |
| Checksum of the game and the speed of the play measured on the server, for scores from TSG Lazer | Security and detecting abuse |
| Reports of players and comments from TSG Lazer | Reviewed by the staff |
| TSG Lazer errors: description of the error, game version, system, map, mods and the last lines of the game log | Fixing the game. The game sends them on its own when something breaks. The name of your user folder is removed before a report leaves your computer. |
| Notifications (e.g. an accepted replay or a lost #1) | The bell on the website |
| Identifier of your phone given by Google, if you log in in the TSG app for Android | Notifications on the phone. It disappears when you log out there, delete your account or the phone stops receiving them. |
| IP address and client version when you log in from the game (last 90 days) | Security and abuse detection |
| Hashes of hardware identifiers sent by the osu! client (network adapter, disk, installation) | Detecting undeclared second accounts. The server only receives hashes, never the raw values. |
| IP address, browser and approximate country when you log in on the website | The active sessions list in your account settings |

Server and website logs that contain IP addresses are deleted within 30 days.

## Chat and messages

- Private messages are stored on the server with no time limit: this way they reach players who are offline, and the chat on the website shows the history of your conversations. Only the people in a conversation can see its history.
- The latest messages of public channels (e.g. #osu) are visible in the chat on the website for 7 days.
- The chat of multiplayer matches (from the game, TSG Lazer, the website and IRC, also in rooms with a password) is saved with the match history. Only the server staff can see it, for example when checking reports.

## What tsgsama remembers

tsgsama is a bot. To make talking with her feel normal, she remembers single sentences about plans and interests, for example "i have a tournament tomorrow".

- They come from channels open to everyone (in the game and on our Discord) and from messages you send her yourself. She doesn't see your conversations with others or the chat in multiplayer rooms.
- She brings them up only in private messages. What was written on an open channel she may repeat there to others. What you wrote to her privately, she reminds only you about.
- A filter drops sentences about health, relationships, money, religion and politics, as well as passwords, addresses and numbers. It can miss something, so please don't write her such things.
- Sentences from channels disappear after 30 days, from private messages after 90. She remembers at most 15 about one person. Deleting a message on Discord deletes the note too.
- Everything stays on our server and isn't sent to any outside AI service.

Write "what do you remember about me?" to see it, "forget me" to delete it, or "don't remember me" to stop her from saving anything about you. If your game and Discord accounts aren't linked, write it in both places.

## Cookies

The website uses only three cookies, all needed for it to work:

- `shiina` keeps you logged in. It expires after 1 day without visiting the site, or after 30 days without a visit with "Remember me".
- `lang` remembers the language you picked. It expires after a year.
- `tsg_known` remembers which account was last used in this browser, also after logging out, so the site can remind you about the one-account rule before you register again. It expires after 2 years.

There are no advertising or tracking cookies, which is why there is no cookie banner.

## Third-party services

- **Cloudflare**: part of the website traffic goes through their servers, and their Turnstile check protects forms from bots.
- **catboy.best and osu.direct**: the sources of beatmaps downloaded in game and on the website. Downloads go through the taksiegra server, so they see the server's address, not yours.
- **DB-IP**: the server looks up your country from your IP address in their database, which is stored on the taksiegra server, so your address isn't sent anywhere. Database: [IP Geolocation by DB-IP](https://db-ip.com), licensed under CC BY 4.0.
- **Brevo**: sends the password reset and password changed e-mails. It receives your e-mail address, username and the e-mail itself.
- **osu! (ppy.sh)**: map covers and music previews on the website and in TSG Lazer load straight from the osu! servers, so they see your IP address.
- **Google (Firebase)**: only in the TSG app for Android. Their servers pass a signal to the phone that there is something new. The signal holds only the kind of notification, and the app takes the text straight from taksiegra.
- **YouTube**: videos that players put on their profile pages load from YouTube's servers (youtube-nocookie.com). When you view such a profile, YouTube sees your IP address.

## Your data

- You can download a copy of your data in your account settings, in the data section.
- You can ask for your account to be deleted in the settings or by writing to the admin. The admin reviews the request and then deletes the account together with its scores, statistics and messages. After that it can't be undone, but you can cancel the request until it is reviewed.
- Records of staff actions (restrictions, privilege changes, wiped scores, admin panel actions) stay after an account is deleted, linked to the account's number. They are needed to check who did what and why.
- If a deleted account had a restriction, its username and hardware hashes are kept for one year, so the restriction can't be dodged with a new account. They are removed automatically after that. Nothing is kept for accounts without a restriction.
- The server makes a backup every day and keeps the last 7. Deleted data is gone from the backups after 7 days at most.

## Contact

For anything about your data, message the admin (Python-) in game or write to **python@taksiegra.ovh**. People without an account, such as a player's parent or guardian, can write there too.
