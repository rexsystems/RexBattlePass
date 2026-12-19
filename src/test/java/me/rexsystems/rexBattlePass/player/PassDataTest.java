package me.rexsystems.rexBattlePass.player;

import me.rexsystems.rexBattlePass.challenge.ActiveChallenge;
import me.rexsystems.rexBattlePass.challenge.ChallengePeriod;
import me.rexsystems.rexBattlePass.challenge.ChallengeSet;
import me.rexsystems.rexBattlePass.reward.Reward;
import me.rexsystems.rexBattlePass.season.SeasonContent;
import me.rexsystems.rexBattlePass.season.Track;
import me.rexsystems.rexBattlePass.season.XpCurve;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PassDataTest {

    private static final Reward SOME = new Reward(List.of(), List.of("give {player} diamond"), BigDecimal.ZERO,
            List.of(), List.of(), null);

    private static SeasonContent content() {
        return new SeasonContent(XpCurve.linear(5, 100), Map.of(
                1, new SeasonContent.TierRewards(SOME, SOME),
                2, new SeasonContent.TierRewards(Reward.NONE, SOME),
                3, new SeasonContent.TierRewards(SOME, Reward.NONE)), 0, Reward.NONE);
    }

    @Test
    void xpIsSavedAsDelta() {
        PassData data = new PassData(UUID.randomUUID(), "Alex", "s1");
        data.restore(500, false, 0, 0, "", 0, "", Set.of());
        data.addXp(120);
        data.addXp(-20);
        PassSnapshot snapshot = data.takeSnapshot();
        assertEquals(100, snapshot.xpDelta());
        assertNull(snapshot.premium());
        assertFalse(data.dirty());
        assertEquals(600, data.xp());
        data.restoreAfterFailure(snapshot);
        assertTrue(data.dirty());
        assertEquals(100, data.takeSnapshot().xpDelta());
    }

    @Test
    void xpNeverNegative() {
        PassData data = new PassData(UUID.randomUUID(), "Alex", "s1");
        data.restore(50, false, 0, 0, "", 0, "", Set.of());
        assertEquals(0, data.addXp(-500));
        assertEquals(-50, data.takeSnapshot().xpDelta());
    }

    @Test
    void syncKeepsUnsavedXp() {
        PassData data = new PassData(UUID.randomUUID(), "Alex", "s1");
        data.restore(100, false, 0, 0, "", 0, "", Set.of());
        data.addXp(10);
        data.syncXp(400);
        assertEquals(410, data.xp());
    }

    @Test
    void claimableListsOnlyRealRewards() {
        PassData data = new PassData(UUID.randomUUID(), "Alex", "s1");
        data.restore(350, false, 0, 0, "", 0, "", Set.of("1:free"));
        assertEquals(List.of(3), data.claimable(content(), Track.FREE, false));
        assertEquals(List.of(), data.claimable(content(), Track.PREMIUM, false));
        assertEquals(List.of(1, 2), data.claimable(content(), Track.PREMIUM, true));
    }

    @Test
    void claimCannotRunTwice() {
        PassData data = new PassData(UUID.randomUUID(), "Alex", "s1");
        assertTrue(data.beginClaim(1, Track.FREE));
        assertFalse(data.beginClaim(1, Track.FREE));
        data.finishClaim(1, Track.FREE, false);
        assertTrue(data.beginClaim(1, Track.FREE));
        data.finishClaim(1, Track.FREE, true);
        assertFalse(data.beginClaim(1, Track.FREE));
        assertTrue(data.claimed(1, Track.FREE));
    }

    @Test
    void dailyCountersResetByKey() {
        PassData data = new PassData(UUID.randomUUID(), "Alex", "s1");
        data.addDailyXp("2026-12-19", 40);
        data.addDailyXp("2026-12-19", 10);
        assertEquals(50, data.dailyXp("2026-12-19"));
        assertEquals(0, data.dailyXp("2026-12-20"));
        data.addReroll("2026-12-19");
        assertEquals(1, data.rerolls("2026-12-19"));
        assertEquals(0, data.rerolls("2026-12-20"));
    }

    @Test
    void snapshotCarriesChangedChallengesOnly() {
        PassData data = new PassData(UUID.randomUUID(), "Alex", "s1");
        data.replaceChallenges(ChallengePeriod.DAILY, new ChallengeSet("2026-12-19",
                List.of(new ActiveChallenge("logs", 3, false))));
        PassSnapshot snapshot = data.takeSnapshot();
        assertEquals(Set.of(ChallengePeriod.DAILY), snapshot.challenges().keySet());
        assertEquals(3, snapshot.challenges().get(ChallengePeriod.DAILY).rows().get(0).progress());
        assertTrue(data.takeSnapshot().challenges().isEmpty());
    }

    @Test
    void premiumOnlySavedWhenChanged() {
        PassData data = new PassData(UUID.randomUUID(), "Alex", "s1");
        data.premium(false);
        assertNull(data.takeSnapshot().premium());
        data.premium(true);
        assertEquals(Boolean.TRUE, data.takeSnapshot().premium());
    }
}
