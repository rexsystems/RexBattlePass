package me.rexsystems.rexBattlePass.challenge;

import me.rexsystems.rexBattlePass.reward.Reward;

import java.util.List;

/**
 * A challenge from challenges.yml.
 *
 * @param xp          battle pass XP for finishing it
 * @param reward      optional extra reward on top of the XP
 * @param premiumOnly only premium pass holders get it
 */
public record ChallengeDefinition(
        String id,
        ChallengePeriod period,
        ChallengeType type,
        Targets targets,
        long amount,
        long xp,
        Reward reward,
        String name,
        List<String> description,
        String icon,
        int weight,
        String permission,
        List<String> worlds,
        boolean premiumOnly
) {

    public ChallengeDefinition {
        targets = targets == null ? Targets.any() : targets;
        amount = Math.max(1L, amount);
        xp = Math.max(0L, xp);
        reward = reward == null ? Reward.NONE : reward;
        name = name == null || name.isBlank() ? id : name;
        description = description == null ? List.of() : List.copyOf(description);
        icon = icon == null || icon.isBlank() ? "PAPER" : icon;
        weight = Math.max(0, weight);
        worlds = worlds == null ? List.of() : List.copyOf(worlds);
    }

    public boolean counts(ChallengeType eventType, String target, String world) {
        if (eventType != type) {
            return false;
        }
        if (!worlds.isEmpty() && (world == null || worlds.stream().noneMatch(w -> w.equalsIgnoreCase(world)))) {
            return false;
        }
        return !type.targeted() || targets.matches(target);
    }
}
