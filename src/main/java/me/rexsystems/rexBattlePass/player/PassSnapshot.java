package me.rexsystems.rexBattlePass.player;

import me.rexsystems.rexBattlePass.challenge.ChallengePeriod;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * What changed in a player's data since the last save, copied so it can be written on another thread.
 *
 * @param xpDelta    XP earned since the last save; added to the stored value, never written over it
 * @param premium    new premium flag, or null when it didn't change
 * @param challenges only the periods that changed
 */
public record PassSnapshot(
        UUID uuid,
        String name,
        String season,
        long xpDelta,
        Boolean premium,
        int bonusClaimed,
        long dailyXp,
        String dailyKey,
        int rerolls,
        String rerollKey,
        Map<ChallengePeriod, ChallengeRows> challenges
) {

    public record Row(String id, long progress, boolean completed) {
    }

    public record ChallengeRows(String periodKey, List<Row> rows) {
    }
}
