package me.rexsystems.rexBattlePass.player;

import me.rexsystems.rexBattlePass.challenge.ActiveChallenge;
import me.rexsystems.rexBattlePass.challenge.ChallengePeriod;
import me.rexsystems.rexBattlePass.challenge.ChallengeSet;
import me.rexsystems.rexBattlePass.season.SeasonContent;
import me.rexsystems.rexBattlePass.season.Track;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * One player's progress in one season. Methods are synchronized because Folia may touch the same player from the
 * player's region thread and the save task.
 */
public final class PassData {

    private final UUID uuid;
    private final String season;
    private String name;

    private long xp;
    private long pendingXp;
    private boolean storedPremium;
    private boolean premiumDirty;
    private int bonusClaimed;
    private long dailyXp;
    private String dailyKey;
    private int rerolls;
    private String rerollKey;
    private boolean progressDirty;

    private final Set<String> claimed = new HashSet<>();
    private final Set<String> claiming = new HashSet<>();
    private final Map<ChallengePeriod, ChallengeSet> challenges = new EnumMap<>(ChallengePeriod.class);
    private final Set<ChallengePeriod> challengesDirty = EnumSet.noneOf(ChallengePeriod.class);

    private final Map<String, long[]> activity = new HashMap<>();
    private final double[] xpCarry = new double[1];
    private double walkCarry;

    public PassData(UUID uuid, String name, String season) {
        this.uuid = uuid;
        this.name = name == null ? "?" : name;
        this.season = season;
        this.dailyKey = "";
        this.rerollKey = "";
        for (ChallengePeriod period : ChallengePeriod.values()) {
            challenges.put(period, ChallengeSet.empty());
        }
    }

    /**
     * Fills in what was stored, without marking anything as changed.
     */
    public synchronized void restore(long xp, boolean premium, int bonusClaimed, long dailyXp, String dailyKey,
                                     int rerolls, String rerollKey, Set<String> claims) {
        this.xp = Math.max(0L, xp);
        this.storedPremium = premium;
        this.bonusClaimed = Math.max(0, bonusClaimed);
        this.dailyXp = Math.max(0L, dailyXp);
        this.dailyKey = dailyKey == null ? "" : dailyKey;
        this.rerolls = Math.max(0, rerolls);
        this.rerollKey = rerollKey == null ? "" : rerollKey;
        this.claimed.clear();
        if (claims != null) {
            this.claimed.addAll(claims);
        }
    }

    public synchronized void restoreChallenges(ChallengePeriod period, ChallengeSet set) {
        challenges.put(period, set == null ? ChallengeSet.empty() : set);
    }

    public UUID uuid() {
        return uuid;
    }

    public String season() {
        return season;
    }

    public synchronized String name() {
        return name;
    }

    public synchronized void name(String newName) {
        if (newName != null && !newName.isBlank() && !newName.equals(name)) {
            name = newName;
            progressDirty = true;
        }
    }

    public synchronized long xp() {
        return xp;
    }

    public double[] xpCarry() {
        return xpCarry;
    }

    /**
     * Adds XP (or takes it away with a negative amount) and returns the new total. Never drops below 0.
     */
    public synchronized long addXp(long amount) {
        long before = xp;
        long after = amount >= 0
                ? (before > Long.MAX_VALUE - amount ? Long.MAX_VALUE : before + amount)
                : Math.max(0L, before + amount);
        pendingXp += after - before;
        xp = after;
        if (after != before) {
            progressDirty = true;
        }
        return after;
    }

    /**
     * Applies XP that another server or an offline command added to the database, without saving it again.
     */
    public synchronized void syncXp(long storedTotal) {
        xp = Math.max(0L, storedTotal + pendingXp);
    }

    public synchronized boolean storedPremium() {
        return storedPremium;
    }

    public synchronized void premium(boolean value) {
        if (storedPremium != value) {
            storedPremium = value;
            premiumDirty = true;
        }
    }

    /**
     * Sets premium as read from the database, without saving it again.
     */
    public synchronized void restorePremium(boolean value) {
        if (!premiumDirty) {
            storedPremium = value;
        }
    }

    public synchronized int bonusClaimed() {
        return bonusClaimed;
    }

    public synchronized void addBonusClaimed(int amount) {
        if (amount > 0) {
            bonusClaimed += amount;
            progressDirty = true;
        }
    }

    public synchronized long dailyXp(String todayKey) {
        return todayKey.equals(dailyKey) ? dailyXp : 0L;
    }

    public synchronized void addDailyXp(String todayKey, long amount) {
        if (!todayKey.equals(dailyKey)) {
            dailyKey = todayKey;
            dailyXp = 0L;
        }
        dailyXp += Math.max(0L, amount);
        progressDirty = true;
    }

    public synchronized int rerolls(String todayKey) {
        return todayKey.equals(rerollKey) ? rerolls : 0;
    }

    public synchronized void addReroll(String todayKey) {
        if (!todayKey.equals(rerollKey)) {
            rerollKey = todayKey;
            rerolls = 0;
        }
        rerolls++;
        progressDirty = true;
    }

    public synchronized boolean claimed(int tier, Track track) {
        return claimed.contains(ClaimKey.of(tier, track));
    }

    /**
     * Reserves a reward while its claim is written. Returns false when it is already claimed or being claimed, so a
     * double click can't pay twice.
     */
    public synchronized boolean beginClaim(int tier, Track track) {
        String key = ClaimKey.of(tier, track);
        if (claimed.contains(key) || claiming.contains(key)) {
            return false;
        }
        claiming.add(key);
        return true;
    }

    public synchronized void finishClaim(int tier, Track track, boolean stored) {
        String key = ClaimKey.of(tier, track);
        claiming.remove(key);
        if (stored) {
            claimed.add(key);
        }
    }

    public synchronized void unclaim(int tier, Track track) {
        claimed.remove(ClaimKey.of(tier, track));
    }

    public synchronized Set<String> claimedKeys() {
        return Set.copyOf(claimed);
    }

    /**
     * @return tiers whose reward on {@code track} is reached, not empty and not claimed yet, lowest first.
     */
    public synchronized List<Integer> claimable(SeasonContent content, Track track, boolean premium) {
        List<Integer> out = new ArrayList<>();
        if (track == Track.PREMIUM && !premium) {
            return out;
        }
        int tier = content.curve().tierFor(xp);
        for (int t = 1; t <= tier; t++) {
            String key = ClaimKey.of(t, track);
            if (!content.reward(t, track).empty() && !claimed.contains(key) && !claiming.contains(key)) {
                out.add(t);
            }
        }
        return out;
    }

    public synchronized int bonusAvailable(SeasonContent content) {
        return Math.max(0, content.bonusEarned(xp) - bonusClaimed);
    }

    public synchronized ChallengeSet challenges(ChallengePeriod period) {
        return challenges.get(period);
    }

    public synchronized void replaceChallenges(ChallengePeriod period, ChallengeSet set) {
        challenges.put(period, set == null ? ChallengeSet.empty() : set);
        challengesDirty.add(period);
    }

    public synchronized void markChallengesDirty(ChallengePeriod period) {
        challengesDirty.add(period);
    }

    /**
     * Counts raw activity for an XP source and returns the leftover units array for {@code XpMath.fromActivity}.
     */
    public synchronized long[] activityCounter(String source) {
        return activity.computeIfAbsent(source, key -> new long[1]);
    }

    /**
     * Adds walked distance and returns the whole blocks that are now ready to count.
     */
    public synchronized long addWalk(double distance) {
        walkCarry += Math.max(0.0D, distance);
        long blocks = (long) walkCarry;
        walkCarry -= blocks;
        return blocks;
    }

    public synchronized boolean dirty() {
        return progressDirty || premiumDirty || pendingXp != 0 || !challengesDirty.isEmpty();
    }

    /**
     * Copies what changed and marks it saved. Pass the result back to {@link #restoreAfterFailure} if writing fails.
     */
    public synchronized PassSnapshot takeSnapshot() {
        Map<ChallengePeriod, PassSnapshot.ChallengeRows> changed = new EnumMap<>(ChallengePeriod.class);
        for (ChallengePeriod period : challengesDirty) {
            ChallengeSet set = challenges.get(period);
            List<PassSnapshot.Row> rows = new ArrayList<>();
            for (ActiveChallenge challenge : set.challenges()) {
                rows.add(new PassSnapshot.Row(challenge.id(), challenge.progress(), challenge.completed()));
            }
            changed.put(period, new PassSnapshot.ChallengeRows(set.key(), rows));
        }
        PassSnapshot snapshot = new PassSnapshot(uuid, name, season, pendingXp, premiumDirty ? storedPremium : null,
                bonusClaimed, dailyXp, dailyKey, rerolls, rerollKey, Map.copyOf(changed));
        pendingXp = 0L;
        premiumDirty = false;
        progressDirty = false;
        challengesDirty.clear();
        return snapshot;
    }

    public synchronized void restoreAfterFailure(PassSnapshot snapshot) {
        pendingXp += snapshot.xpDelta();
        if (snapshot.premium() != null) {
            premiumDirty = true;
        }
        progressDirty = true;
        challengesDirty.addAll(snapshot.challenges().keySet());
    }
}
