package me.rexsystems.rexBattlePass.challenge;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WeightedPickerTest {

    private static ChallengeDefinition def(String id, int weight) {
        return new ChallengeDefinition(id, ChallengePeriod.DAILY, ChallengeType.BREAK_BLOCK, null, 10, 100, null,
                id, List.of(), "STONE", weight, null, List.of(), false);
    }

    @Test
    void noRepeatsAndSkipsZeroWeight() {
        List<ChallengeDefinition> pool = List.of(def("a", 1), def("b", 1), def("c", 0), def("d", 5));
        for (int seed = 0; seed < 50; seed++) {
            List<ChallengeDefinition> picked = WeightedPicker.pick(pool, 5, Set.of(), new Random(seed));
            assertEquals(3, picked.size());
            Set<String> ids = new HashSet<>();
            picked.forEach(p -> ids.add(p.id()));
            assertEquals(3, ids.size());
            assertFalse(ids.contains("c"));
        }
    }

    @Test
    void avoidsGivenIdsWhenPossible() {
        List<ChallengeDefinition> pool = List.of(def("a", 1), def("b", 1), def("c", 1));
        for (int seed = 0; seed < 30; seed++) {
            List<ChallengeDefinition> picked = WeightedPicker.pick(pool, 1, Set.of("a", "b"), new Random(seed));
            assertEquals("c", picked.get(0).id());
        }
        List<ChallengeDefinition> all = WeightedPicker.pick(pool, 3, Set.of("a"), new Random(1));
        assertEquals(3, all.size());
        assertEquals("a", all.get(2).id());
    }

    @Test
    void heavierIsPickedMoreOften() {
        List<ChallengeDefinition> pool = List.of(def("light", 1), def("heavy", 9));
        Random random = new Random(7);
        int heavy = 0;
        for (int i = 0; i < 2000; i++) {
            if (WeightedPicker.pick(pool, 1, Set.of(), random).get(0).id().equals("heavy")) {
                heavy++;
            }
        }
        assertTrue(heavy > 1600, "heavy picked " + heavy);
    }
}
