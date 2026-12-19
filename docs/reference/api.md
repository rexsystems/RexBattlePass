---
title: Developer API
description: Use RexBattlePass from another plugin.
sidebar:
  order: 4
---

Add RexBattlePass to `softdepend` (or `depend`) in your `plugin.yml`. Call the API from the player's own thread.

```java
import me.rexsystems.rexBattlePass.api.BattlePassAPI;
import me.rexsystems.rexBattlePass.challenge.ChallengeType;

if (BattlePassAPI.ready(player)) {
    int tier = BattlePassAPI.tier(player);
    boolean premium = BattlePassAPI.premium(player);
    BattlePassAPI.giveXp(player, 250);
    BattlePassAPI.progress(player, ChallengeType.CUSTOM, "koth_win", 1);
}
```

## Events

All in `me.rexsystems.rexBattlePass.api.event`.

| Event | When |
|---|---|
| `BattlePassXpGainEvent` | Before XP is given. Cancellable, the amount can be changed |
| `BattlePassTierUpEvent` | After a player reaches a new tier |
| `BattlePassRewardClaimEvent` | After a tier reward is given |
| `BattlePassChallengeCompleteEvent` | After a challenge is finished |
| `BattlePassPremiumEvent` | When an online player gets premium |
