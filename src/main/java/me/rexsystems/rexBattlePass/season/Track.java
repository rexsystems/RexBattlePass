package me.rexsystems.rexBattlePass.season;

import java.util.Locale;

/**
 * The two reward rows of a pass.
 */
public enum Track {
    FREE,
    PREMIUM;

    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static Track parse(String raw) {
        if (raw == null) {
            return null;
        }
        return switch (raw.trim().toLowerCase(Locale.ROOT)) {
            case "free", "f" -> FREE;
            case "premium", "paid", "p", "vip" -> PREMIUM;
            default -> null;
        };
    }
}
