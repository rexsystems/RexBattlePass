---
title: Settings
description: The main settings in config.yml.
sidebar:
  order: 1
---

Every key in `config.yml` has a comment. These are the ones most servers change.

## settings

| Key | Default | What it does |
|---|---|---|
| `timezone` | server's | Time zone for season dates and challenge resets, like `Europe/Bucharest` |
| `auto-claim` | `false` | Give rewards the moment a tier is reached |
| `full-inventory` | `stash` | Items that don't fit go to `/bp stash`, or `drop` at the player's feet |
| `deliver-unclaimed-after-season` | `true` | Rewards reached but not claimed in an ended season are handed out on the next join |
| `disabled-worlds` | `[]` | Worlds where nothing counts |

## premium and tier-skip

| Key | What it does |
|---|---|
| `premium.permission` | Players with it have premium in every season |
| `premium.purchase.enabled` / `price` | Buy premium in `/bp premium` with Vault money |
| `premium.store-link` | Shown when in-game buying is off |
| `premium.extra-daily-challenges` | Extra daily challenges for premium players |
| `premium.xp-multiplier` | XP multiplier for premium players |
| `premium.unlock-commands` | Console commands run when a player gets premium |
| `tier-skip.price-per-tier` | Price of one tier |
| `tier-skip.max-tier` | Players can't skip past this tier |

## xp

- `daily-activity-cap`: most XP a player can earn per day from activity. Challenges and commands are never capped.
- `multipliers`: permission multipliers. A player gets the highest one they have.
- `catch-up`: players more than `grace-tiers` behind the season's pace earn `multiplier` times XP.
- `sources`: XP for everyday activity. `xp` XP is given for every `every` units, for example 1 XP every 30 blocks mined. `targets` narrows what counts. Remove a source to turn it off.

Multipliers stack: rank multiplier x premium multiplier x booster x catch-up. They apply to activity and challenge XP, not to XP from commands.

## anti-abuse

Placed blocks don't count when broken, only ripe crops count, spawner mobs can be left out, killing the same player again within `player-kill-cooldown-seconds` doesn't count, walking only counts on foot, and AFK players earn no play time after `afk-minutes`.

## challenges

`daily.amount`, `weekly.amount`, reset times and the weekly reset day. `reroll` lets players swap a daily challenge (right-click it) for money, a number of times per day.

## menus, sounds, messages

Every menu's title, slots, items and text can be changed. Lines that are only a placeholder, like `{booster_line}`, are left out when they are empty.
