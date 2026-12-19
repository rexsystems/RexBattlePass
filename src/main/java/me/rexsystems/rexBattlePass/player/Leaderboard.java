package me.rexsystems.rexBattlePass.player;

import me.rexsystems.rexBattlePass.RexBattlePass;
import me.rexsystems.rexBattlePass.season.Season;
import me.rexsystems.rexBattlePass.storage.TopEntry;

import java.util.List;
import java.util.UUID;

/**
 * The season's top players, read from the database every few minutes so menus and placeholders never query it.
 */
public final class Leaderboard {

    private final RexBattlePass plugin;
    private volatile List<TopEntry> top = List.of();
    private volatile int players;
    private volatile String season = "";

    public Leaderboard(RexBattlePass plugin) {
        this.plugin = plugin;
    }

    public void refresh() {
        Season current = plugin.season();
        if (current == null) {
            top = List.of();
            players = 0;
            season = "";
            return;
        }
        String id = current.id();
        int size = plugin.settings().leaderboardSize();
        plugin.database().read(storage -> new Object[]{storage.top(id, size), storage.countPlayers(id)})
                .whenComplete((result, failure) -> {
                    if (failure != null) {
                        plugin.database().log("reading the leaderboard", failure);
                        return;
                    }
                    @SuppressWarnings("unchecked")
                    List<TopEntry> entries = (List<TopEntry>) result[0];
                    top = List.copyOf(entries);
                    players = (Integer) result[1];
                    season = id;
                });
    }

    public List<TopEntry> top() {
        Season current = plugin.season();
        return current != null && current.id().equals(season) ? top : List.of();
    }

    public int players() {
        return players;
    }

    /**
     * @return the 1-based place of a player among the cached top players, or 0 when not in it.
     */
    public int rank(UUID uuid) {
        List<TopEntry> entries = top();
        for (int i = 0; i < entries.size(); i++) {
            if (entries.get(i).uuid().equals(uuid)) {
                return i + 1;
            }
        }
        return 0;
    }
}
