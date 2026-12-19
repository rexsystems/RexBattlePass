package me.rexsystems.rexBattlePass.challenge;

import java.util.Locale;

/**
 * What a challenge or an XP source counts. Targeted types compare against a material or entity type name.
 */
public enum ChallengeType {
    BREAK_BLOCK(true),
    PLACE_BLOCK(true),
    KILL_MOB(true),
    KILL_PLAYER(false),
    FISH(true),
    CRAFT(true),
    SMELT(true),
    ENCHANT(true),
    BREED(true),
    TAME(true),
    SHEAR(true),
    CONSUME(true),
    HARVEST(true),
    TRADE(true),
    WALK(false),
    PLAY_TIME(false),
    GAIN_XP(false),
    /** Only moved by {@code /bp admin progress}, for hooks from other plugins. */
    CUSTOM(true);

    private final boolean targeted;

    ChallengeType(boolean targeted) {
        this.targeted = targeted;
    }

    public boolean targeted() {
        return targeted;
    }

    public String key() {
        return name().toLowerCase(Locale.ROOT).replace('_', '-');
    }

    public static ChallengeType parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String key = raw.trim().toUpperCase(Locale.ROOT).replace('-', '_').replace(' ', '_');
        return switch (key) {
            case "BREAK", "MINE", "BREAK_BLOCKS", "MINE_BLOCK" -> BREAK_BLOCK;
            case "PLACE", "PLACE_BLOCKS", "BUILD" -> PLACE_BLOCK;
            case "KILL", "KILL_MOBS", "KILL_ENTITY" -> KILL_MOB;
            case "KILL_PLAYERS", "PVP" -> KILL_PLAYER;
            case "FISHING", "CATCH_FISH" -> FISH;
            case "SMELT_ITEM", "COOK" -> SMELT;
            case "ENCHANT_ITEM" -> ENCHANT;
            case "BREED_ANIMAL", "BREED_ANIMALS" -> BREED;
            case "TAME_ANIMAL" -> TAME;
            case "SHEAR_SHEEP" -> SHEAR;
            case "EAT", "DRINK" -> CONSUME;
            case "FARM", "HARVEST_CROP", "HARVEST_CROPS" -> HARVEST;
            case "VILLAGER_TRADE", "TRADE_VILLAGER" -> TRADE;
            case "DISTANCE", "TRAVEL", "MOVE" -> WALK;
            case "PLAYTIME", "PLAY", "ONLINE_TIME" -> PLAY_TIME;
            case "XP", "EXPERIENCE", "GAIN_EXPERIENCE" -> GAIN_XP;
            default -> {
                try {
                    yield ChallengeType.valueOf(key);
                } catch (IllegalArgumentException ex) {
                    yield null;
                }
            }
        };
    }
}
