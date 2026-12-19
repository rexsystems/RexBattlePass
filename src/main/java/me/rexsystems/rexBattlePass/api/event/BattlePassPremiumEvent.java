package me.rexsystems.rexBattlePass.api.event;

import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;
import org.jetbrains.annotations.NotNull;

/**
 * Fired when an online player gets the premium pass, by buying it or from an admin command.
 */
public final class BattlePassPremiumEvent extends PlayerEvent {

    private static final HandlerList HANDLERS = new HandlerList();

    private final String season;
    private final boolean purchased;

    public BattlePassPremiumEvent(@NotNull Player player, String season, boolean purchased) {
        super(player);
        this.season = season;
        this.purchased = purchased;
    }

    public String getSeason() {
        return season;
    }

    public boolean isPurchased() {
        return purchased;
    }

    @Override
    public @NotNull HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
