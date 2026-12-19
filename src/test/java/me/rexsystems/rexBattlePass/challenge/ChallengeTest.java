package me.rexsystems.rexBattlePass.challenge;

import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChallengeTest {

    @Test
    void progressStopsAtGoal() {
        ActiveChallenge challenge = new ActiveChallenge("x", 0, false);
        assertFalse(challenge.add(5, 10));
        assertTrue(challenge.add(50, 10));
        assertEquals(10, challenge.progress());
        assertFalse(challenge.add(1, 10));
    }

    @Test
    void countsOnlyMatchingEvents() {
        ChallengeDefinition def = new ChallengeDefinition("logs", ChallengePeriod.DAILY, ChallengeType.BREAK_BLOCK,
                new Targets(List.of("*_LOG")), 64, 200, null, "Logs", List.of(), "OAK_LOG", 10, null,
                List.of("world"), false);
        assertTrue(def.counts(ChallengeType.BREAK_BLOCK, "OAK_LOG", "world"));
        assertFalse(def.counts(ChallengeType.BREAK_BLOCK, "OAK_LOG", "world_nether"));
        assertFalse(def.counts(ChallengeType.PLACE_BLOCK, "OAK_LOG", "world"));
        assertFalse(def.counts(ChallengeType.BREAK_BLOCK, "STONE", "world"));
    }

    @Test
    void parsesAliases() {
        assertEquals(ChallengeType.BREAK_BLOCK, ChallengeType.parse("mine"));
        assertEquals(ChallengeType.KILL_PLAYER, ChallengeType.parse("pvp"));
        assertEquals(ChallengeType.HARVEST, ChallengeType.parse("farm"));
        assertNull(ChallengeType.parse("dance"));
        assertEquals(ChallengePeriod.SEASON, ChallengePeriod.parse("Seasonal"));
    }

    @Test
    void resetKeys() {
        ResetSchedule schedule = new ResetSchedule(ZoneOffset.UTC, LocalTime.of(6, 0), DayOfWeek.MONDAY, LocalTime.MIDNIGHT);
        Instant early = Instant.parse("2026-12-19T05:00:00Z");
        Instant late = Instant.parse("2026-12-19T07:00:00Z");
        assertEquals("2026-12-18", schedule.periodKey(ChallengePeriod.DAILY, early));
        assertEquals("2026-12-19", schedule.periodKey(ChallengePeriod.DAILY, late));
        assertEquals("2026-12-14", schedule.periodKey(ChallengePeriod.WEEKLY, late));
        assertEquals(Instant.parse("2026-12-21T00:00:00Z"), schedule.nextReset(ChallengePeriod.WEEKLY, late).toInstant());
    }
}
