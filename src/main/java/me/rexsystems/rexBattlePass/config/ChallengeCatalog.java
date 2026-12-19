package me.rexsystems.rexBattlePass.config;

import me.rexsystems.rexBattlePass.challenge.ChallengeDefinition;
import me.rexsystems.rexBattlePass.challenge.ChallengePeriod;

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * All challenges from challenges.yml, by period and id.
 */
public final class ChallengeCatalog {

    private final Map<ChallengePeriod, Map<String, ChallengeDefinition>> byPeriod = new EnumMap<>(ChallengePeriod.class);

    public ChallengeCatalog(List<ChallengeDefinition> definitions) {
        for (ChallengePeriod period : ChallengePeriod.values()) {
            byPeriod.put(period, new LinkedHashMap<>());
        }
        for (ChallengeDefinition def : definitions) {
            byPeriod.get(def.period()).put(def.id().toLowerCase(Locale.ROOT), def);
        }
    }

    public static ChallengeCatalog empty() {
        return new ChallengeCatalog(List.of());
    }

    public ChallengeDefinition get(ChallengePeriod period, String id) {
        return id == null ? null : byPeriod.get(period).get(id.toLowerCase(Locale.ROOT));
    }

    public Collection<ChallengeDefinition> all(ChallengePeriod period) {
        return byPeriod.get(period).values();
    }

    public List<ChallengeDefinition> all() {
        List<ChallengeDefinition> out = new ArrayList<>();
        for (Map<String, ChallengeDefinition> map : byPeriod.values()) {
            out.addAll(map.values());
        }
        return out;
    }

    public int count() {
        int total = 0;
        for (Map<String, ChallengeDefinition> map : byPeriod.values()) {
            total += map.size();
        }
        return total;
    }
}
