package me.rexsystems.rexBattlePass.api.event;

import me.rexsystems.rexBattlePass.api.XpCause;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;
import org.jetbrains.annotations.NotNull;

/**
 * Fired before a player gains battle pass XP, after multipliers. Change the amount or cancel it.
 */
public final class BattlePassXpGainEvent extends PlayerEvent implements Cancellable {

    private static final HandlerList HANDLERS = new HandlerList();

    private final XpCause cause;
    private final String detail;
    private long amount;
    private boolean cancelled;

    public BattlePassXpGainEvent(@NotNull Player player, XpCause cause, String detail, long amount) {
        super(player);
        this.cause = cause;
        this.detail = detail;
        this.amount = amount;
    }

    public XpCause getCause() {
        return cause;
    }

    /**
     * @return what caused it, like a challenge id or an activity name. May be null.
     */
    public String getDetail() {
        return detail;
    }

    public long getAmount() {
        return amount;
    }

    public void setAmount(long amount) {
        this.amount = Math.max(0L, amount);
    }

    @Override
    public boolean isCancelled() {
        return cancelled;
    }

    @Override
    public void setCancelled(boolean cancel) {
        this.cancelled = cancel;
    }

    @Override
    public @NotNull HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
