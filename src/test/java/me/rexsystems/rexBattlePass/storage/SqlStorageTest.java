package me.rexsystems.rexBattlePass.storage;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import me.rexsystems.rexBattlePass.challenge.ChallengePeriod;
import me.rexsystems.rexBattlePass.player.PassSnapshot;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SqlStorageTest {

    @TempDir
    Path dir;
    private HikariDataSource pool;
    private SqlStorage storage;
    private final UUID alex = UUID.randomUUID();

    @BeforeEach
    void open() throws Exception {
        HikariConfig config = new HikariConfig();
        config.setJdbcUrl("jdbc:sqlite:" + dir.resolve("data.db"));
        config.setMaximumPoolSize(1);
        pool = new HikariDataSource(config);
        storage = new SqlStorage(pool, Dialect.SQLITE, "bp_");
        storage.createTables();
        storage.createTables();
    }

    @AfterEach
    void close() {
        pool.close();
    }

    private PassSnapshot snapshot(long delta, Boolean premium) {
        return new PassSnapshot(alex, "Alex", "s1", delta, premium, 0, 5, "2026-12-19", 1, "2026-12-19", Map.of());
    }

    @Test
    void xpAddsUpAcrossSaves() throws Exception {
        storage.save(snapshot(100, null), 1);
        storage.save(snapshot(50, null), 2);
        storage.addXp(alex, "Alex", "s1", 25, 3);
        assertEquals(175, storage.loadProgress(alex, "s1").xp());
        storage.save(snapshot(-1000, null), 4);
        assertEquals(0, storage.loadXp(alex, "s1"));
        assertEquals(0, storage.loadProgress(UUID.randomUUID(), "s1").xp());
    }

    @Test
    void premiumOnlyChangesWhenGiven() throws Exception {
        storage.setPremium(alex, "Alex", "s1", true, 1);
        storage.save(snapshot(10, null), 2);
        assertTrue(storage.loadProgress(alex, "s1").premium());
        storage.save(snapshot(0, false), 3);
        assertFalse(storage.loadProgress(alex, "s1").premium());
    }

    @Test
    void claimsAreUnique() throws Exception {
        assertTrue(storage.insertClaim(alex, "s1", 3, "free", 1));
        assertFalse(storage.insertClaim(alex, "s1", 3, "FREE", 2));
        assertTrue(storage.insertClaim(alex, "s1", 3, "premium", 3));
        assertTrue(storage.insertClaim(alex, "s2", 3, "free", 3));
        assertEquals(Set.of("3:free", "3:premium"), storage.loadClaims(alex, "s1"));
        storage.removeClaim(alex, "s1", 3, "free");
        assertEquals(Set.of("3:premium"), storage.loadClaims(alex, "s1"));
    }

    @Test
    void challengesReplacePerPeriod() throws Exception {
        PassSnapshot first = new PassSnapshot(alex, "Alex", "s1", 0, null, 0, 0, "", 0, "", Map.of(
                ChallengePeriod.DAILY, new PassSnapshot.ChallengeRows("d1", List.of(
                        new PassSnapshot.Row("b", 4, false), new PassSnapshot.Row("a", 10, true))),
                ChallengePeriod.WEEKLY, new PassSnapshot.ChallengeRows("w1", List.of(new PassSnapshot.Row("c", 1, false)))));
        storage.save(first, 1);
        PassSnapshot second = new PassSnapshot(alex, "Alex", "s1", 0, null, 0, 0, "", 0, "", Map.of(
                ChallengePeriod.DAILY, new PassSnapshot.ChallengeRows("d2", List.of(new PassSnapshot.Row("z", 0, false)))));
        storage.save(second, 2);
        Map<ChallengePeriod, PassSnapshot.ChallengeRows> loaded = storage.loadChallenges(alex, "s1");
        assertEquals("d2", loaded.get(ChallengePeriod.DAILY).periodKey());
        assertEquals(1, loaded.get(ChallengePeriod.DAILY).rows().size());
        assertEquals("w1", loaded.get(ChallengePeriod.WEEKLY).periodKey());
        storage.save(first, 3);
        assertEquals("b", storage.loadChallenges(alex, "s1").get(ChallengePeriod.DAILY).rows().get(0).id());
    }

    @Test
    void leaderboardAndLookup() throws Exception {
        UUID other = UUID.randomUUID();
        storage.save(snapshot(300, null), 1);
        storage.save(new PassSnapshot(other, "Bob", "s1", 900, null, 0, 0, "", 0, "", Map.of()), 2);
        List<TopEntry> top = storage.top("s1", 10);
        assertEquals("Bob", top.get(0).name());
        assertEquals(300, top.get(1).xp());
        assertEquals(2, storage.countPlayers("s1"));
        assertEquals(alex, storage.findUuid("alex"));
        assertNull(storage.findUuid("nobody"));
    }

    @Test
    void oldSeasonsFinalizeOnce() throws Exception {
        storage.save(new PassSnapshot(alex, "Alex", "old", 500, true, 0, 0, "", 0, "", Map.of()), 1);
        storage.save(snapshot(10, null), 2);
        List<StoredProgress> unfinished = storage.unfinished(alex, "s1");
        assertEquals(1, unfinished.size());
        assertEquals("old", unfinished.get(0).season());
        assertTrue(unfinished.get(0).premium());
        assertTrue(storage.finalizeSeason(alex, "old"));
        assertFalse(storage.finalizeSeason(alex, "old"));
        assertTrue(storage.unfinished(alex, "s1").isEmpty());
    }

    @Test
    void stashItemsTakenOnce() throws Exception {
        storage.addStash(alex, List.of(new byte[]{1, 2}, new byte[]{3}), 1);
        assertEquals(2, storage.stashCount(alex));
        List<StashEntry> items = storage.stash(alex, 10);
        assertArrayEquals(new byte[]{1, 2}, items.get(0).item());
        assertTrue(storage.takeStash(items.get(0).id(), alex));
        assertFalse(storage.takeStash(items.get(0).id(), alex));
        assertFalse(storage.takeStash(items.get(1).id(), UUID.randomUUID()));
        assertEquals(1, storage.stashCount(alex));
    }

    @Test
    void resetClearsOneSeason() throws Exception {
        storage.save(snapshot(100, true), 1);
        storage.insertClaim(alex, "s1", 1, "free", 1);
        storage.save(new PassSnapshot(alex, "Alex", "s2", 7, null, 0, 0, "", 0, "", Map.of()), 1);
        storage.resetPlayer(alex, "s1");
        assertEquals(0, storage.loadProgress(alex, "s1").xp());
        assertTrue(storage.loadClaims(alex, "s1").isEmpty());
        assertEquals(7, storage.loadXp(alex, "s2"));
    }
}
