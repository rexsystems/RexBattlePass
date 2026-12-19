package me.rexsystems.rexBattlePass.xp;

/**
 * XP arithmetic kept apart from the server so it can be tested.
 */
public final class XpMath {

    private XpMath() {
    }

    /**
     * Applies a multiplier and rounds to whole XP. Leftover fractions carry over through {@code carry}, so 1 XP with a
     * 1.5x boost gives 1, 2, 1, 2 instead of always rounding the same way.
     *
     * @param carry one-element array holding the fraction left from earlier gains; updated in place
     */
    public static long scale(long base, double multiplier, double[] carry) {
        if (base <= 0 || multiplier <= 0) {
            return 0L;
        }
        double exact = base * multiplier + (carry == null ? 0.0D : carry[0]);
        long whole = (long) Math.floor(exact);
        if (carry != null) {
            carry[0] = exact - whole;
        }
        return Math.max(0L, whole);
    }

    /**
     * Multiplier for a player who is behind schedule. The expected tier grows evenly through the season; a player
     * more than {@code graceTiers} behind it earns {@code multiplier} times XP until they catch up.
     */
    public static double catchUp(int tier, int maxTier, double elapsedFraction, int graceTiers, double multiplier) {
        if (multiplier <= 1.0D || maxTier <= 0) {
            return 1.0D;
        }
        double expected = Math.floor(maxTier * Math.max(0.0D, Math.min(1.0D, elapsedFraction)));
        return tier + Math.max(0, graceTiers) < expected ? multiplier : 1.0D;
    }

    /**
     * Cuts a gain down to what is left of a daily limit. A limit of 0 or less means no limit.
     */
    public static long capped(long gain, long earnedToday, long dailyCap) {
        if (dailyCap <= 0) {
            return Math.max(0L, gain);
        }
        long left = dailyCap - earnedToday;
        return Math.max(0L, Math.min(gain, left));
    }

    /**
     * Turns raw activity into XP: {@code xp} for every {@code every} units. Leftover units carry over in
     * {@code counter}, so 1 XP per 20 blocks also works when blocks come one at a time.
     *
     * @param counter one-element array of units not turned into XP yet; updated in place
     */
    public static long fromActivity(long units, long every, long xp, long[] counter) {
        if (units <= 0 || xp <= 0) {
            return 0L;
        }
        long step = Math.max(1L, every);
        long total = units + (counter == null ? 0L : counter[0]);
        long times = total / step;
        if (counter != null) {
            counter[0] = total % step;
        }
        return times * xp;
    }
}
