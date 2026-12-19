package me.rexsystems.rexBattlePass.xp;

import java.time.Duration;
import java.time.Instant;

/**
 * A server-wide XP boost, like a double XP weekend.
 */
public record Booster(double multiplier, Instant endsAt, String startedBy) {

    public boolean active(Instant now) {
        return multiplier > 0 && endsAt != null && now.isBefore(endsAt);
    }

    public Duration remaining(Instant now) {
        return endsAt == null || now.isAfter(endsAt) ? Duration.ZERO : Duration.between(now, endsAt);
    }
}
