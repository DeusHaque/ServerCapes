# Server Capes

A Forge 1.18.2 mod for capes that the server owns: staff add and grant them, players choose which one to wear.

## Install and uninstall

Install: put the same jar in the server's `mods` folder and in the pack. A player without the mod, or with an incompatible version, can still join and sees no custom capes.

Uninstall: remove the jar. You can keep `config/servercapes/` or delete it.

## Making a cape

- A PNG of exactly 64x32 pixels, at most 64 KiB.
- The cape is at the left, the elytra wings are at the right (x 22 to 45, y 0 to 21). If the whole wing area is empty (fully transparent), the player gets the default elytra.
- Transparent pixels are holes. A pixel is never half-transparent.
- The file name is the cape ID plus `.png`, using only `a-z 0-9 _ -`. Example: `bingo_2027.png`.
- At most 256 capes and 2 MiB of files together.

## Adding, replacing and removing capes

Upload, replace or delete files in `config/servercapes/capes/` on the server, then run `/cape reload`. No restart or pack update is needed.

- One bad file stops the whole reload. The old capes stay, and the answer names the problems. (At server start, bad files are skipped instead.)
- Replacing a file under the same name keeps who has it and who wears it.
- Removing a file takes the cape off everyone wearing it. Grants stay and work again when the file is back, but nobody wears the cape again by itself. To change an image, overwrite the file; do not remove it first.

## Commands

A moderator is OP level 2 or the console. OP alone gives no cape.

| Command | Who | What it does |
|---|---|---|
| `/cape list` | Players | Shows your capes and the one you wear |
| `/cape equip <cape_id>` | Players | Wears one of your capes |
| `/cape unequip` | Players | Takes it off; your Mojang cape shows again, if you have one |
| `/cape reload` | Moderators | Reads the cape files again |
| `/cape grant <targets> <cape_id>` | Moderators | Gives a cape for good |
| `/cape revoke <targets> <cape_id>` | Moderators | Takes that grant away; a rank can still give the cape |
| `/cape listall` | Moderators | Lists all capes on the server |
| `/cape info <player>` | Moderators | Shows a player's grants, rank capes and worn cape |
| `/cape set <player> <cape_id>` | Moderators | Puts a cape on an online player who already has it |

- `<targets>` is a player name or a selector such as `@a[team=event]`. Selectors reach online players only; names also work for offline players who have joined before.
- A new cape is announced to the player in chat, and put on if they wear none.
- Players can `equip` or `unequip` once per second.

## Ranks

With FTB Ranks, a rank can give a cape:

```
/ftbranks create bingo_winner
/ftbranks node add bingo_winner servercapes.use.bingo_2027 true
/ftbranks add Alice bingo_winner
/ftbranks remove Alice bingo_winner
```

**Warning:** never set plain `servercapes` or `servercapes.use` on a rank. FTB Ranks falls back to parent nodes, so it grants every cape.

## players.json

`config/servercapes/players.json` holds the grants and what each player wears.

Edit it only while the server is stopped or capes are locked. Otherwise the next save overwrites your edit.

Capes are **locked** when the server cannot read this file. The log says why. Nothing is written, nobody wears a custom cape, and only `/cape reload` and `/cape listall` work. Fix the file, then run `/cape reload`.

Restore the backup: if capes are locked, copy `players.json.bak` over `players.json`, then run `/cape reload`. If capes are not locked, stop the server, copy the file, then start the server. The backup is one save older, so check for missing changes.

## New season

- Stop the server first. Then copy `config/servercapes/` to keep capes and grants, or delete `players.json` to start fresh. A running server writes the old data back at its next save.
- Rank data is in `<world>/serverconfig/ftbranks/`. A new world resets rank capes unless you copy those files too.
- Keep `usernamecache.json` in the server folder. Without it, offline names work only after the player joins again.

## Limits

- No grants for players who have never joined.
- No custom capes for players without the mod or with an incompatible version.
- A rank change that depends on a condition (such as being OP) can take 30 seconds.
- Vault Hunters hides capes while its wings are shown and with the Frozen Throne chestplate. It also hides Mojang capes with any other Vault chestplate; custom capes show there.

## Building

Needs Java 17.

| | |
|---|---|
| Build the jar | `.\gradlew.bat build` (the jar is in `build/libs`) |
| Unit tests | `.\gradlew.bat test` |
| Start-up check | `.\gradlew.bat runGameTestServer` starts a dedicated server, runs the game tests and exits |
