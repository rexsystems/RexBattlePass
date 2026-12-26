<p align="center">
  <img src=".github/icon.png" width="128" alt="RexBattlePass">
</p>

# RexBattlePass

A seasonal battle pass for Paper, Purpur and Folia. Players earn XP from challenges and everyday play, climb tiers, and claim free and premium rewards in a clean menu. Seasons start and end on their own, so the pass keeps running without you.

<p>
  <img src="https://img.shields.io/badge/Minecraft-1.21%2B-62B47A?style=for-the-badge" alt="Minecraft 1.21+">
  <img src="https://img.shields.io/badge/Java-21-blue?style=for-the-badge&logo=openjdk&logoColor=white" alt="Java 21">
  <img src="https://img.shields.io/badge/Folia-supported-8A2BE2?style=for-the-badge" alt="Folia">
</p>

## Features

**Seasons**
- Seasons by date in your time zone, with a countdown everywhere
- Repeating seasons (for example every 30 days) so a new one always starts on time, plus one-off event seasons on top
- Linear, stepped or custom XP curves, any number of tiers
- Bonus rewards after the last tier, so top players keep earning
- Rewards a player reached but never claimed are handed out when the season ends; nothing earned is lost

**Free and premium tracks**
- Items (names, lore, enchantments, custom model data, head textures), Vault money, console commands and messages
- Premium by permission (ranks, LuckPerms), bought in game with Vault, or given by a web store command
- Premium unlocks every premium reward already reached
- Tier skips for money, with a confirmation screen

**XP**
- Daily, weekly and season challenges with 18 types, wildcard targets, permissions, worlds and premium-only challenges
- XP from everyday activity: play time, mining, farming, mobs, fishing, trading and more
- Rank multipliers, a premium multiplier, server-wide boosters (double XP weekends) and catch-up XP for players who fall behind
- Optional daily cap on activity XP
- Anti-abuse: placed blocks don't count, ripe crops only, optional spawner mob filter, player kill cooldown, AFK players earn no play time, creative mode ignored

**Built to be trusted**
- Every claim is a unique database row, so a reward can never be claimed twice, not even across servers
- XP is saved as amounts to add, so store commands for offline players and other servers never overwrite progress
- Items that don't fit go to a reward stash (`/bp stash`) instead of the floor
- SQLite out of the box, MySQL or MariaDB for networks, all queries off the main thread
- Folia safe

**For players and admins**
- Menus for the pass, challenges, season challenges, premium and tier skips, top players and the stash, all configurable
- Tier-up titles, a progress bar at the top of the screen, milestone broadcasts
- PlaceholderAPI placeholders, a Java API and events
- Admin commands work for offline players, for web stores and other plugins

## Requirements

- Java 21
- Paper, Purpur or Folia 1.21 or newer
- Vault and an economy plugin, for money rewards and in-game purchases (optional)
- PlaceholderAPI, for placeholders (optional)

## Install

1. Put the jar in `plugins/`
2. Restart the server
3. Edit `config.yml`, `seasons.yml` and `challenges.yml` in `plugins/RexBattlePass/`
4. Run `/bp reload`

A season is running from the first start: the default `seasons.yml` has a 50-tier season that repeats every 30 days.

## Commands

| Command | What it does |
|---|---|
| `/bp` | Open the battle pass |
| `/bp challenges` | Daily, weekly and season challenges |
| `/bp claim` | Claim every reward you reached |
| `/bp premium` | Premium pass and tier skips |
| `/bp skip [tiers]` | Buy tier skips |
| `/bp top` | Top players this season |
| `/bp stash` | Reward items that didn't fit |
| `/bp info` | Your progress in chat |
| `/bp admin ...` | XP, tiers, premium, challenges, boosters, resets |
| `/bp reload` | Reload the config files |

Aliases: `/battlepass`, `/pass`, `/rbp`. See [docs/reference/commands.md](docs/reference/commands.md) for every admin command.

## Selling premium in a web store

Turn off `premium.purchase.enabled` and have your store run:

```
bp admin premium give {player}
```

It works whether the player is online or not.

If you sell premium for real money, keep the rewards within Mojang's Minecraft Usage Guidelines, which limit what a server may sell. Cosmetic rewards are the safe choice.

## Linking RexQuests and other plugins

Any plugin that runs console commands can give battle pass XP:

```
bp admin xp give {player} 250
```

For RexQuests, add that line to a quest's `rewards.commands`. Plugins can also use the API in `me.rexsystems.rexBattlePass.api`.

## Documentation

The pages in [docs/](docs/index.md) drop into a Starlight site at `src/content/docs/rexbattlepass/`. Paste `docs/sidebar.mjs` into the site sidebar.

## Build

```
mvn clean package
```

## License

Licensed under the [GNU Affero General Public License v3.0](LICENSE).
