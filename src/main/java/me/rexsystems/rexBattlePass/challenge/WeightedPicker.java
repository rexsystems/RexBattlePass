package me.rexsystems.rexBattlePass.challenge;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * Weighted random picks without repeats.
 */
public final class WeightedPicker {

    private WeightedPicker() {
    }

    /**
     * Picks up to {@code count} different challenges. Weight 10 is picked twice as often as weight 5; weight 0 never.
     * Ids in {@code avoid} are only used when nothing else is left, so a reroll gives something new when it can.
     */
    public static List<ChallengeDefinition> pick(Collection<ChallengeDefinition> candidates, int count,
                                                 Set<String> avoid, Random random) {
        List<ChallengeDefinition> fresh = new ArrayList<>();
        List<ChallengeDefinition> fallback = new ArrayList<>();
        for (ChallengeDefinition def : candidates) {
            if (def == null || def.weight() <= 0) {
                continue;
            }
            if (avoid != null && avoid.contains(def.id())) {
                fallback.add(def);
            } else {
                fresh.add(def);
            }
        }
        List<ChallengeDefinition> picked = new ArrayList<>();
        drain(fresh, picked, count, random);
        drain(fallback, picked, count, random);
        return picked;
    }

    private static void drain(List<ChallengeDefinition> left, List<ChallengeDefinition> picked, int count, Random random) {
        while (picked.size() < count && !left.isEmpty()) {
            long total = 0;
            for (ChallengeDefinition def : left) {
                total += def.weight();
            }
            long roll = (long) (random.nextDouble() * total);
            int index = left.size() - 1;
            long running = 0;
            for (int i = 0; i < left.size(); i++) {
                running += left.get(i).weight();
                if (roll < running) {
                    index = i;
                    break;
                }
            }
            picked.add(left.remove(index));
        }
    }
}
