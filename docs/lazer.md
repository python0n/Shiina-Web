placeholder
icon:fa-solid fa-gamepad
route:lazer
krz  :TSG Lazer
title:TSG Lazer
navbar:true
footer:true
behindLogin:false

TSG Lazer is taksiegra's own client, based on osu!lazer. You play on it with the same account as in stable, and your scores go to the same rankings. It also has the [TSG!cheat](/leaderboard?mode=12) mode.

## Download

| System | File |
|---|---|
| Windows 10 and 11 (64-bit) | [TsgLazer-win-Setup.exe](https://taksiegra.ovh/downloads/lazer/TsgLazer-win-Setup.exe) |
| Linux (64-bit) | [TsgLazer.AppImage](https://taksiegra.ovh/downloads/lazer/TsgLazer.AppImage) |

Each file is about 190 MB. There is no version for macOS or phones for now.

**Windows:** run the file. The game installs itself without administrator rights and adds a **TSG Lazer** shortcut to the desktop and the Start Menu. Windows may show "Windows protected your PC", because the installer has no paid signature. Click "More info" and then "Run anyway".

**Linux:** make the file executable and run it:

```bash
chmod +x TsgLazer.AppImage
./TsgLazer.AppImage
```

If you get an error about FUSE, run it like this: `APPIMAGE_EXTRACT_AND_RUN=1 ./TsgLazer.AppImage`.

### Updates

The game checks for a new version by itself and downloads it in the background. After that click the notification or just start the game again. Usually only what changed is downloaded.

### Separate from other osu!

TSG Lazer has its own folder for maps, skins and settings. It does not touch normal osu! or the official osu!lazer, and you can have all of them at once. On the first start a wizard offers to import maps and skins from osu! (stable).

### Tablet

If you use your own OpenTabletDriver, turn the tablet off in the settings of the game (Settings, Input, Tablet). Otherwise two drivers work at once and the cursor can be late or jump. On Linux also turn on "High precision mouse" in the mouse settings.

## What is shared with stable

- **Account and password**: the same as on the website and in stable. You create a new account [on the website](/register).
- **Scores, pp and rankings**: score is counted with the formula of stable, so scores from both clients are on one list. Relax and Autopilot switch rankings and the profile like in stable.
- **Replays**: you can watch scores from lazer on the website, and scores from stable in lazer.
- **Friends, blocks, favourites, comments and clans.**
- **The list of online players**: players of both clients see each other.
- **Maps from the server**, also the ones uploaded by players (BSS). You can upload your own map straight from the editor, like in stable.
- **Chat**: the same channels and private messages as in stable and on the website.
- **Spectating**: both ways. From stable you can't watch only plays with mods stable does not know, such as your own speed.
- **Score, accuracy, grade and pp during a play**: counted the same way as in the rankings. The local leaderboard is an exception, its score, accuracy and grade are those of lazer.
- **Discord status**: shows what you are playing. You can turn it off in the settings of the game, in the Online section.

## Mods

A score is saved with every lazer mod. Mods from stable, Classic and the ones the official server counts are ranked, and so are **Daycore** and **any speed** in DT, NC, HT and DC: NC at 1.25x gives pp counted for 1.25x. Other mods (such as changed difficulty or Magnetised) are saved on your profile without pp and without a place on the leaderboard.

## Multiplayer

Choose Multi in the menu. When you make a room, **Who can join** decides whether it is for **Stable and lazer** or **Only TSG Lazer**. A new room is for both at first: players of both games see it, play in it and talk in one chat, and `!mp` commands work. Such a room has up to 16 places, one map at a time and the mods of stable, and it is played for the score (Head To Head or Team VS). When you choose something that only lazer has, such as an own speed, another mod, freestyle or a shared playlist, the room is only for TSG Lazer and the game says why. A room like that is marked on the list, stable does not see it, and when you invite somebody who plays on stable, BanchoBot tells you both why they can't join. It has everything lazer can do, also more players, countdowns and watching the whole match. In a room that is already shared only the mods of stable can be chosen. Rooms made in stable are on the same list, except for Tag and other win conditions, which only stable can play. Scores from rooms are saved like any other, and the matches are on the website in [Multiplayer matches](/matches). There are no TSG!cheat mods in multiplayer.

## Training center

Choose Play in the menu, then Training center. The game counts from your replays how you hit jumps and streams and suggests what to train. You can add the replays of osu!stable on your computer: only the numbers are sent, the replays stay with you.

- **Plan for today**: exercises with maps of your level. In each of them you can take easier, harder or other maps.
- **Practise what you want**: choose a skill, such as jumps, streams, tech or reading, and mods.

Only you can see your numbers, also [on the website](/training-center).

## Videos of replays

Any replay can become a video, in osu!, taiko, catch and mania: with the button next to a score, by sending an .osr on the [Videos](/videos) page, or with the Discord bot (`=render` records your last play). Videos stay for 30 days.

To make them look like your game, choose **Use this look in replay videos** in the settings of TSG Lazer, in the Skin section. It sends your skin and settings such as dim, volume, cursor and the scroll speed of osu!mania. After changes in the game press it again. Everything can also be set on the website, in the [settings of videos](/videos/settings), and you can add a skin there as an .osk file without TSG Lazer. The bot uses the same skin and settings only when your Discord is linked to your TSG account.

When a play has been recorded already, you are asked whether you want that video or a new one, for example after changing the settings.

## TSG!tilt

A duel over three covered maps, with a player or with tsgsama. Whoever loses their temper first, loses. The rules, cards and ghosts are described [here](/docs/tilt).

## TSG!cheat

You turn cheats on in mod select. They have a group of their own and work in every mode, each with its own set.

osu!:

- **Aim Assist**: helps the cursor hit the notes, in a few kinds, and stay on sliders. It adds only what is missing, so you still have to follow a slider yourself.
- **Relax Cheat**: the game taps for you. It is not the Relax mod: pp is counted as usual.
- **Timewarp**: the speed you play at, from 0.5x to 2.0x. It does not change pp.
- **AR Changer**: your own AR.
- **Hidden Remover and Flashlight Remover**: the mod counts, but you see everything.

Timewarp, Hidden Remover and Flashlight Remover are in the other modes too. Besides them:

- **osu!taiko**: Relax Cheat and **Scroll Speed Changer** (your own speed of the notes).
- **osu!catch**: **Auto Dash** (the game dashes for you), **Catch Assist** (helps to catch: a brake, a magnet or a wider plate) and AR Changer. The magnet knows where to stand to catch even a whole wall of fruit and helps you to stay there, but you have to go there yourself. AR does not matter to it. **Catch Guide** shows with arrows where to go next: when an arrow falls to the line above the plate, it is time for the movement. It never moves the plate, so it is good for learning maps.
- **osu!mania**: Relax Cheat, every key is the right one. You can choose whether one key hits a whole chord.

pp is counted as if there were no cheats. These scores have [rankings](/leaderboard?mode=12) and profile tabs of their own, next to Relax and AutoPilot: **Cheat** and **Cheat + Relax** (cheats together with the normal Relax mod). They never go to the normal modes or medals. Every three months, with the quarter, a new season begins and these rankings start from zero, while the old ones stay on [the page of seasons](/seasons/cheat). The rules are [here](/docs/rules#tsgcheat).

## What is not there yet

- Rooms shared with stable do not have the mods and settings that only lazer knows.
- Playlists, daily challenge, quick play and ranked play are hidden, because taksiegra does not have them.

## Something is broken?

Errors of the game are sent by themselves and reach the admin. [Privacy](/docs/privacy#what-the-server-stores) says what exactly is in a report. If you want to add something, message Python- or write to **python@taksiegra.ovh**.

- **A score was not saved**: the reason is in a notification in the game. Most often the map on your disk is another version than the one on the server: download it again.
- **Linux: Wayland or XWayland** - the settings say it, in Graphics, under the renderer. XWayland can add latency. To run the game directly on Wayland, start it with `SDL_VIDEO_DRIVER=wayland`.
- **"Incorrect credentials"**: use your taksiegra account, not the one from official osu!.

---

TSG Lazer is based on [osu!](https://github.com/ppy/osu) by ppy and the community, under the MIT licence. It is not an official osu! client, so please don't report its bugs to ppy.
