---
title: Premium and web stores
description: The three ways to give the premium pass.
sidebar:
  order: 1
---

A player has the premium pass when any of these is true:

1. They have the `premium.permission` permission (default `rexbattlepass.premium`). Works for every season, good for ranks.
2. They bought it in `/bp premium` with Vault money (`premium.purchase.enabled`).
3. An admin or a web store gave it with `/bp admin premium give <player>`.

Bought and given premium belongs to one season. Getting premium unlocks every premium reward already reached.

## Web stores (Tebex and others)

Set `premium.purchase.enabled: false`, put your store in `premium.store-link`, and make the package run:

```
bp admin premium give {player}
```

The command works for offline players too. You can also sell tiers or XP:

```
bp admin tier add {player} 10
bp admin xp give {player} 5000
```

`premium.unlock-commands` run whenever a player gets premium, for example to give a tag or a kit.
