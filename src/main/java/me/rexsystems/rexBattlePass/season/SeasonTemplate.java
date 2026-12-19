package me.rexsystems.rexBattlePass.season;

import java.time.Duration;
import java.time.LocalDateTime;

/**
 * A season as written in seasons.yml. A repeating template starts a fresh copy every {@code length}, so a server
 * never ends up without a running season.
 *
 * @param end    when a one-off season ends; ignored when {@code repeat} is on
 * @param length how long each copy of a repeating season runs
 */
public record SeasonTemplate(
        String id,
        String name,
        LocalDateTime start,
        LocalDateTime end,
        boolean repeat,
        Duration length,
        SeasonContent content
) {

    public SeasonTemplate {
        if (repeat && (length == null || length.isZero() || length.isNegative())) {
            length = Duration.ofDays(30);
        }
    }
}
