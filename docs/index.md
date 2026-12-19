---
title: RexBattlePass
description: Seasonal battle pass with free and premium tiers for Paper, Purpur, and Folia.
---

RexBattlePass gives your server a battle pass. Players earn XP from challenges and everyday play, climb tiers, and claim free and premium rewards in `/bp`. Seasons start and end on their own, so the pass keeps running without you.

Messages use MiniMessage. Legacy `&` codes, `&#RRGGBB`, and `#RRGGBB` also work. PlaceholderAPI placeholders work in menu text when PlaceholderAPI is installed.

## Files

```
plugins/RexBattlePass/
  config.yml       settings, XP sources, menus, sounds, messages
  seasons.yml      seasons, tiers and rewards
  challenges.yml   daily, weekly and season challenges
  data.db          player progress (SQLite)
  booster.yml      the running XP booster
```

`config.yml` gets new keys added on updates; a backup `config.yml.bak.<timestamp>` is written first. `seasons.yml` and `challenges.yml` are never changed by updates.

## How it fits together

- A **season** runs between two dates. Repeating seasons start a fresh copy every `length`, each with its own progress.
- **XP** comes from finished challenges, from everyday activity, and from commands.
- Each **tier** has a free reward and a premium reward. Players claim them in `/bp`, or they are given at once with `auto-claim`.
- **Premium** comes from a permission, an in-game purchase, or an admin or store command.
