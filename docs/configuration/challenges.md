---
title: Challenges
description: challenges.yml.
sidebar:
  order: 3
---

`challenges.yml` has three pools: `daily`, `weekly` and `season`. Each player gets random daily and weekly challenges from their pools (how many is set in `config.yml`). Season challenges are the same for everyone and last the whole season.

```yaml
daily:
  lumberjack:
    type: BREAK_BLOCK
    targets: ["*_LOG", "*_STEM"]
    amount: 64
    xp: 400
    weight: 10
    name: "<#b5835a>Lumberjack"
    icon: IRON_AXE
    description:
      - "<gray>Chop {amount} logs."
```

| Key | What it does |
|---|---|
| `type` | What counts, see below |
| `targets` | Material or entity names that count. `*` matches any text. Leave out to count anything |
| `amount` | How many to reach |
| `xp` | Battle pass XP for finishing it |
| `weight` | How often it is picked (0 = never). Not used for season challenges |
| `permission` | Only players with this permission get it |
| `premium` | `true` = only premium pass holders get it |
| `worlds` | Only count progress in these worlds |
| `rewards` | An extra reward, same keys as tier rewards |

## Types

`BREAK_BLOCK`, `PLACE_BLOCK`, `KILL_MOB`, `KILL_PLAYER`, `FISH`, `CRAFT`, `SMELT`, `ENCHANT`, `BREED`, `TAME`, `SHEAR`, `CONSUME`, `HARVEST` (ripe crops), `TRADE` (villagers), `WALK` (blocks), `PLAY_TIME` (minutes, not while AFK), `GAIN_XP` (vanilla XP points) and `CUSTOM`.

`CUSTOM` challenges are only moved by `/bp admin progress <player> custom <target> <amount>` or the API, so other plugins can feed them. The target is any name you pick, like `koth_win`.

## Swapping challenges

With `challenges.reroll.enabled`, players right-click an unfinished daily challenge to swap it for another one, `per-day` times a day, for `price` money.
