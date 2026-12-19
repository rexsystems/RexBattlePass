package me.rexsystems.rexBattlePass.api.event;

import me.rexsystems.rexBattlePass.challenge.ChallengePeriod;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;
import org.jetbrains.annotations.NotNull;

/**
 * Fired after a player finishes a challenge.
 */
public final class BattlePassChallengeCompleteEvent extends PlayerEvent {

    private static final HandlerList HANDLERS = new HandlerList();

    private final ChallengePeriod period;
    private final String challenge;

    public BattlePassChallengeCompleteEvent(@NotNull Player player, ChallengePeriod period, String challenge) {
        super(player);
        this.period = period;
        this.challenge = challenge;
    }

    public ChallengePeriod getPeriod() {
        return period;
    }

    public String getChallenge() {
        return challenge;
    }

    @Override
    public @NotNull HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
