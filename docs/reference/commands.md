---
title: Commands
description: Every RexBattlePass command.
sidebar:
  order: 1
---

Aliases: `/battlepass`, `/bp`, `/pass`, `/rbp`.

| Command | Description |
|---|---|
| `/bp` | Open the battle pass |
| `/bp help` | Show help |
| `/bp challenges` | Open your challenges |
| `/bp claim` | Claim every reward you reached, and bonus rewards |
| `/bp premium` | Premium pass and tier skips |
| `/bp skip [tiers]` | Buy tier skips |
| `/bp top` | Top players this season |
| `/bp stash` | Items that didn't fit in your inventory |
| `/bp info` | Your progress in chat |
| `/bp reload` | Reload the config files |

## Admin

Commands marked offline also work for players who are offline or on another server. `<player>` can also be a UUID.

| Command | Description |
|---|---|
| `/bp admin xp <give\|take\|set> <player> <amount>` | Change XP (offline) |
| `/bp admin tier <set\|add> <player> <tier>` | Change tier (offline) |
| `/bp admin premium <give\|take> <player>` | Premium pass for the running season (offline) |
| `/bp admin progress <player> <type> <target\|*> <amount>` | Move challenges of a type |
| `/bp admin complete <player> <challenge>` | Finish an open challenge |
| `/bp admin reroll <player>` | New daily and weekly challenges |
| `/bp admin unclaim <player> <tier> <free\|premium>` | Let a reward be claimed again (offline) |
| `/bp admin reset <player>` | Wipe a player's progress in the running season (offline) |
| `/bp admin booster start <multiplier> <time>` | Server-wide XP booster, like `2 1d` |
| `/bp admin booster <stop\|info>` | Stop or show the booster |
| `/bp admin season` | Running season, players and the next season |
