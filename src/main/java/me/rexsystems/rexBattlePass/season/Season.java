package me.rexsystems.rexBattlePass.season;

import java.time.Duration;
import java.time.Instant;

/**
 * One running copy of a season. For repeating templates the id carries the copy number, like {@code summer-3}, so
 * every copy keeps its own progress.
 */
public record Season(String id, String name, Instant start, Instant end, int cycle, SeasonTemplate template) {

    public SeasonContent content() {
        return template.content();
    }

    public boolean running(Instant now) {
        return !now.isBefore(start) && now.isBefore(end);
    }

    public Duration remaining(Instant now) {
        return now.isAfter(end) ? Duration.ZERO : Duration.between(now, end);
    }

    /**
     * @return how much of the season has passed, from 0 to 1.
     */
    public double elapsedFraction(Instant now) {
        long total = Duration.between(start, end).toMillis();
        if (total <= 0) {
            return 1.0D;
        }
        long passed = Duration.between(start, now).toMillis();
        return Math.max(0.0D, Math.min(1.0D, passed / (double) total));
    }
}
