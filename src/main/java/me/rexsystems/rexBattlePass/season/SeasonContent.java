package me.rexsystems.rexBattlePass.season;

import me.rexsystems.rexBattlePass.reward.Reward;

import java.util.Map;
import java.util.TreeMap;

/**
 * Tiers, XP costs and rewards of a season. Tiers without an entry simply have no reward.
 *
 * @param bonusXp     XP for each bonus reward after the last tier; 0 turns bonus rewards off
 * @param bonusReward what each bonus gives
 */
public record SeasonContent(XpCurve curve, Map<Integer, TierRewards> tiers, long bonusXp, Reward bonusReward) {

    public SeasonContent {
        tiers = tiers == null ? Map.of() : Map.copyOf(new TreeMap<>(tiers));
        bonusXp = Math.max(0L, bonusXp);
        bonusReward = bonusReward == null ? Reward.NONE : bonusReward;
    }

    public int maxTier() {
        return curve.maxTier();
    }

    public TierRewards tier(int tier) {
        return tiers.getOrDefault(tier, TierRewards.EMPTY);
    }

    public Reward reward(int tier, Track track) {
        TierRewards rewards = tier(tier);
        return track == Track.PREMIUM ? rewards.premium() : rewards.free();
    }

    public boolean bonusEnabled() {
        return bonusXp > 0 && !bonusReward.empty();
    }

    /**
     * @return how many bonus rewards {@code xp} has earned in total.
     */
    public int bonusEarned(long xp) {
        if (!bonusEnabled()) {
            return 0;
        }
        long past = xp - curve.xpForTier(curve.maxTier());
        if (past <= 0) {
            return 0;
        }
        return (int) Math.min(Integer.MAX_VALUE, past / bonusXp);
    }

    public record TierRewards(Reward free, Reward premium) {
        public static final TierRewards EMPTY = new TierRewards(Reward.NONE, Reward.NONE);

        public TierRewards {
            free = free == null ? Reward.NONE : free;
            premium = premium == null ? Reward.NONE : premium;
        }
    }
}
