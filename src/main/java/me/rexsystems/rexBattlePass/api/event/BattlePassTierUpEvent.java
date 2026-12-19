package me.rexsystems.rexBattlePass.api.event;

import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;
import org.jetbrains.annotations.NotNull;

/**
 * Fired after a player reaches one or more new tiers.
 */
public final class BattlePassTierUpEvent extends PlayerEvent {

    private static final HandlerList HANDLERS = new HandlerList();

    private final String season;
    private final int oldTier;
    private final int newTier;

    public BattlePassTierUpEvent(@NotNull Player player, String season, int oldTier, int newTier) {
        super(player);
        this.season = season;
        this.oldTier = oldTier;
        this.newTier = newTier;
    }

    public String getSeason() {
        return season;
    }

    public int getOldTier() {
        return oldTier;
    }

    public int getNewTier() {
        return newTier;
    }

    @Override
    public @NotNull HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
