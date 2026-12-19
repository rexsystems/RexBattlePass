package me.rexsystems.rexBattlePass.storage;

/**
 * A row of the progress table.
 */
public record StoredProgress(
        String season,
        String name,
        long xp,
        boolean premium,
        int bonusClaimed,
        long dailyXp,
        String dailyKey,
        int rerolls,
        String rerollKey,
        boolean finalized
) {

    public static StoredProgress empty(String season) {
        return new StoredProgress(season, null, 0L, false, 0, 0L, "", 0, "", false);
    }
}
