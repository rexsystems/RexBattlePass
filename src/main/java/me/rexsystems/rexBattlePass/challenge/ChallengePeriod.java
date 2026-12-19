package me.rexsystems.rexBattlePass.challenge;

import java.util.Locale;

public enum ChallengePeriod {
    DAILY,
    WEEKLY,
    /** Fixed challenges every player gets for the whole season. */
    SEASON;

    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static ChallengePeriod parse(String raw) {
        if (raw == null) {
            return null;
        }
        return switch (raw.trim().toLowerCase(Locale.ROOT)) {
            case "daily", "day" -> DAILY;
            case "weekly", "week" -> WEEKLY;
            case "season", "seasonal" -> SEASON;
            default -> null;
        };
    }
}
