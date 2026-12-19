package me.rexsystems.rexBattlePass.season;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * How much XP each tier costs. Tier 0 is the start; reaching tier {@code n} needs {@link #xpForTier(int)} total XP.
 * The cumulative table is built once, so every lookup is a binary search.
 */
public final class XpCurve {

    public enum Type {
        /** Every tier costs the same. */
        LINEAR,
        /** Each tier costs {@code increment} more than the one before, up to {@code max}. */
        STEPPED,
        /** Costs listed per tier; the last value repeats for the tiers after it. */
        CUSTOM;

        public static Type parse(String raw) {
            if (raw == null || raw.isBlank()) {
                return LINEAR;
            }
            return switch (raw.trim().toUpperCase(Locale.ROOT)) {
                case "STEPPED", "INCREASING", "SCALING" -> STEPPED;
                case "CUSTOM", "LIST" -> CUSTOM;
                default -> LINEAR;
            };
        }
    }

    private final Type type;
    private final int maxTier;
    private final long[] cumulative;

    private XpCurve(Type type, int maxTier, long[] cumulative) {
        this.type = type;
        this.maxTier = maxTier;
        this.cumulative = cumulative;
    }

    public static XpCurve linear(int maxTier, long perTier) {
        return build(Type.LINEAR, maxTier, tier -> Math.max(1L, perTier));
    }

    public static XpCurve stepped(int maxTier, long base, long increment, long max) {
        long cap = max <= 0 ? Long.MAX_VALUE : max;
        return build(Type.STEPPED, maxTier, tier -> {
            long cost = base + increment * (tier - 1L);
            return Math.max(1L, Math.min(cap, cost));
        });
    }

    public static XpCurve custom(int maxTier, List<Long> costs) {
        List<Long> list = costs == null || costs.isEmpty() ? List.of(1000L) : new ArrayList<>(costs);
        return build(Type.CUSTOM, maxTier, tier -> {
            long cost = list.get(Math.min(tier - 1, list.size() - 1));
            return Math.max(1L, cost);
        });
    }

    private interface Cost {
        long of(int tier);
    }

    private static XpCurve build(Type type, int maxTier, Cost cost) {
        int max = Math.max(1, maxTier);
        long[] table = new long[max + 1];
        for (int tier = 1; tier <= max; tier++) {
            long add = cost.of(tier);
            table[tier] = table[tier - 1] > Long.MAX_VALUE - add ? Long.MAX_VALUE : table[tier - 1] + add;
        }
        return new XpCurve(type, max, table);
    }

    public Type type() {
        return type;
    }

    public int maxTier() {
        return maxTier;
    }

    /**
     * @return total XP needed to reach {@code tier}, clamped to 0 and the last tier.
     */
    public long xpForTier(int tier) {
        if (tier <= 0) {
            return 0L;
        }
        return cumulative[Math.min(tier, maxTier)];
    }

    /**
     * @return what the given tier costs on its own (the XP between the tier before it and this one).
     */
    public long costOf(int tier) {
        if (tier <= 0 || tier > maxTier) {
            return 0L;
        }
        return cumulative[tier] - cumulative[tier - 1];
    }

    /**
     * @return the highest tier reached with {@code xp} total XP.
     */
    public int tierFor(long xp) {
        if (xp <= 0) {
            return 0;
        }
        int low = 0;
        int high = maxTier;
        while (low < high) {
            int mid = (low + high + 1) >>> 1;
            if (cumulative[mid] <= xp) {
                low = mid;
            } else {
                high = mid - 1;
            }
        }
        return low;
    }

    /**
     * @return XP earned inside the current tier, toward the next one. At the last tier this is XP past the end.
     */
    public long progressInTier(long xp) {
        int tier = tierFor(xp);
        return Math.max(0L, xp - cumulative[tier]);
    }

    /**
     * @return XP the next tier costs, or 0 at the last tier.
     */
    public long nextTierCost(long xp) {
        int tier = tierFor(xp);
        return tier >= maxTier ? 0L : costOf(tier + 1);
    }

    public boolean maxed(long xp) {
        return tierFor(xp) >= maxTier;
    }
}
