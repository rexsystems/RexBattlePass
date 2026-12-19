package me.rexsystems.rexBattlePass.player;

import me.rexsystems.rexBattlePass.RexBattlePass;
import me.rexsystems.rexBattlePass.challenge.ActiveChallenge;
import me.rexsystems.rexBattlePass.challenge.ChallengePeriod;
import me.rexsystems.rexBattlePass.challenge.ChallengeSet;
import me.rexsystems.rexBattlePass.season.Season;
import me.rexsystems.rexBattlePass.storage.StoredProgress;
import me.rexsystems.rexBattlePass.util.SchedulerUtils;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Keeps online players' progress in memory, loads it when they join and saves what changed.
 */
public final class PassManager {

    private record Loaded(StoredProgress progress, Set<String> claims,
                          Map<ChallengePeriod, PassSnapshot.ChallengeRows> challenges) {
    }

    private final RexBattlePass plugin;
    private final Map<UUID, PassData> cache = new ConcurrentHashMap<>();
    private final Map<UUID, Long> loading = new ConcurrentHashMap<>();
    private final AtomicLong tokens = new AtomicLong();

    public PassManager(RexBattlePass plugin) {
        this.plugin = plugin;
    }

    public PassData get(UUID uuid) {
        return cache.get(uuid);
    }

    public Collection<PassData> loaded() {
        return cache.values();
    }

    /**
     * Loads the player's progress in the running season, then hands it to the pass service on their thread.
     */
    public void load(Player player, long delayTicks) {
        Season season = plugin.season();
        if (season == null) {
            return;
        }
        UUID uuid = player.getUniqueId();
        long token = tokens.incrementAndGet();
        loading.put(uuid, token);
        Runnable start = () -> plugin.database().read(storage -> new Loaded(
                        storage.loadProgress(uuid, season.id()),
                        storage.loadClaims(uuid, season.id()),
                        storage.loadChallenges(uuid, season.id())))
                .whenComplete((loaded, failure) -> {
                    if (failure != null) {
                        plugin.database().log("loading " + player.getName(), failure);
                        loading.remove(uuid, token);
                        return;
                    }
                    SchedulerUtils.runForPlayer(plugin, player, () -> {
                        Season now = plugin.season();
                        if (!player.isOnline() || !Long.valueOf(token).equals(loading.get(uuid))
                                || now == null || !now.id().equals(season.id())) {
                            return;
                        }
                        loading.remove(uuid, token);
                        PassData data = build(player, season, loaded);
                        cache.put(uuid, data);
                        plugin.service().onLoaded(player, data);
                    });
                });
        if (delayTicks > 0) {
            SchedulerUtils.runForPlayerLater(plugin, player, start, delayTicks);
        } else {
            start.run();
        }
    }

    private PassData build(Player player, Season season, Loaded loaded) {
        PassData data = new PassData(player.getUniqueId(), player.getName(), season.id());
        StoredProgress p = loaded.progress();
        data.restore(p.xp(), p.premium(), p.bonusClaimed(), p.dailyXp(), p.dailyKey(), p.rerolls(), p.rerollKey(),
                loaded.claims());
        for (Map.Entry<ChallengePeriod, PassSnapshot.ChallengeRows> entry : loaded.challenges().entrySet()) {
            List<ActiveChallenge> list = new ArrayList<>();
            for (PassSnapshot.Row row : entry.getValue().rows()) {
                list.add(new ActiveChallenge(row.id(), row.progress(), row.completed()));
            }
            data.restoreChallenges(entry.getKey(), new ChallengeSet(entry.getValue().periodKey(), list));
        }
        if (p.name() == null || !p.name().equals(player.getName())) {
            data.name(player.getName());
        }
        return data;
    }

    /**
     * Saves and forgets a player who left.
     */
    public void unload(UUID uuid) {
        loading.remove(uuid);
        PassData data = cache.remove(uuid);
        if (data != null) {
            save(data);
        }
    }

    /**
     * Drops a player's data without saving it, for resets.
     */
    public PassData discard(UUID uuid) {
        loading.remove(uuid);
        return cache.remove(uuid);
    }

    public void save(PassData data) {
        if (!data.dirty()) {
            return;
        }
        PassSnapshot snapshot = data.takeSnapshot();
        plugin.database().execute(storage -> storage.save(snapshot, System.currentTimeMillis()))
                .whenComplete((ok, failure) -> {
                    if (failure != null) {
                        plugin.database().log("saving " + snapshot.name(), failure);
                        data.restoreAfterFailure(snapshot);
                    }
                });
    }

    public void saveAll() {
        for (PassData data : cache.values()) {
            save(data);
        }
    }

    /**
     * Reads XP and premium back from the database for everyone online, so changes from other servers and from
     * offline store commands show up. Only useful with MySQL.
     */
    public void sync() {
        for (PassData data : cache.values()) {
            UUID uuid = data.uuid();
            String season = data.season();
            plugin.database().read(storage -> storage.loadProgress(uuid, season)).whenComplete((stored, failure) -> {
                if (failure != null || stored == null) {
                    return;
                }
                Player player = Bukkit.getPlayer(uuid);
                if (player == null) {
                    return;
                }
                SchedulerUtils.runForPlayer(plugin, player, () -> {
                    if (cache.get(uuid) != data) {
                        return;
                    }
                    plugin.service().applySync(player, data, stored);
                });
            });
        }
    }

    /**
     * Saves everyone and starts over in a new season (or none).
     */
    public void switchSeason() {
        saveAll();
        cache.clear();
        loading.clear();
        for (Player player : Bukkit.getOnlinePlayers()) {
            load(player, 1L);
        }
    }

    /**
     * Queues a final save for everyone. The database waits for these writes before it closes.
     */
    public void shutdown() {
        saveAll();
        cache.clear();
        loading.clear();
    }
}
