package me.rexsystems.rexBattlePass.api;

/**
 * Why a player gained battle pass XP.
 */
public enum XpCause {
    /** Everyday activity from the xp.sources list. Multipliers and the daily cap apply. */
    ACTIVITY,
    /** A finished challenge. Multipliers apply, the daily cap doesn't. */
    CHALLENGE,
    /** A command, usually from another plugin, a quest reward or a web store. No multipliers, no cap. */
    COMMAND,
    /** Another plugin through {@link BattlePassAPI}. No multipliers, no cap. */
    API,
    /** Tiers bought with money. */
    TIER_SKIP
}
