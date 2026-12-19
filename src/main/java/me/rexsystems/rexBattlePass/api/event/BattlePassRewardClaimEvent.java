package me.rexsystems.rexBattlePass.api.event;

import me.rexsystems.rexBattlePass.season.Track;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;
import org.jetbrains.annotations.NotNull;

/**
 * Fired after a tier reward was claimed and given.
 */
public final class BattlePassRewardClaimEvent extends PlayerEvent {

    private static final HandlerList HANDLERS = new HandlerList();

    private final String season;
    private final int tier;
    private final Track track;

    public BattlePassRewardClaimEvent(@NotNull Player player, String season, int tier, Track track) {
        super(player);
        this.season = season;
        this.tier = tier;
        this.track = track;
    }

    public String getSeason() {
        return season;
    }

    public int getTier() {
        return tier;
    }

    public Track getTrack() {
        return track;
    }

    @Override
    public @NotNull HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
