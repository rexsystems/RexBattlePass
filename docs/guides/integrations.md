---
title: Other plugins
description: RexQuests, events and anything that runs commands.
sidebar:
  order: 3
---

## Commands

Any plugin that runs console commands can give XP or move challenges:

```
bp admin xp give {player} 250
bp admin progress {player} custom koth_win 1
```

## RexQuests

Add the XP command to a quest's rewards in `quests.yml`:

```yaml
rewards:
  money: 500
  commands:
    - "bp admin xp give {player} 300"
  display:
    - "<gold>$500"
    - "<yellow>300 Battle Pass XP"
```

## RexKoth, RexDuels, RexBounty

Use their reward commands the same way, or `CUSTOM` challenges with `/bp admin progress`.
