---
title: Seasons and rewards
description: seasons.yml.
sidebar:
  order: 2
---

```yaml
seasons:
  main:
    name: "Season {cycle}"
    start: "2026-12-01 00:00"
    repeat: true
    length: 30d
    tiers: 50
    xp-curve:
      type: stepped
      base: 1000
      increment: 30
      max: 2500
    bonus:
      xp: 5000
      reward:
        money: 2500
    rewards:
      1:
        free:
          money: 500
        premium:
          items:
            - material: DIAMOND
              amount: 3
```

## Picking the running season

The season whose dates include now is running. When two overlap, the one that started last wins, so a one-off event season can sit on top of a repeating one and the repeating one comes back when the event ends.

A repeating season starts a fresh copy every `length` (`30d`, `4w`, `14d`). Copies have ids like `main-1`, `main-2`, each with its own progress, and `{cycle}` in the name shows the copy number. A one-off season needs an `end` instead.

When a season ends, everyone online is told, and the next one starts at once if one is planned.

## XP curves

| type | Keys | Cost of tier n |
|---|---|---|
| `linear` | `base` | `base` |
| `stepped` | `base`, `increment`, `max` | `base + increment x (n - 1)`, at most `max` |
| `custom` | `costs: [800, 900, 1000]` | from the list; the last value repeats |

## Rewards

| Key | What it does |
|---|---|
| `money` | Vault money |
| `items` | `material`, `amount`, `name`, `lore`, `enchantments` (`sharpness: 5`), `custom-model-data`, `unbreakable`, `glow`, `flags`, `texture` (base64 head skin) |
| `commands` | Console commands. `{player}`, `{uuid}`, `{tier}`, `{season}` work here |
| `messages` | Lines sent to the player |
| `display` | Lines shown in the menu. Leave out and the items and money are listed |
| `icon` | Item shown in the menu, same keys as an item |

Tiers without a reward simply show an empty slot.

## Bonus rewards

After the last tier, every `bonus.xp` XP earns `bonus.reward` again. Players claim them with the claim-all button or `/bp claim`.
