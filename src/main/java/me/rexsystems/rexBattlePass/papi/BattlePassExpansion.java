package me.rexsystems.rexBattlePass.papi;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import me.rexsystems.rexBattlePass.RexBattlePass;
import me.rexsystems.rexBattlePass.challenge.ChallengePeriod;
import me.rexsystems.rexBattlePass.player.PassData;
import me.rexsystems.rexBattlePass.season.Season;
import me.rexsystems.rexBattlePass.season.XpCurve;
import me.rexsystems.rexBattlePass.storage.TopEntry;
import me.rexsystems.rexBattlePass.util.Numbers;
import me.rexsystems.rexBattlePass.util.ProgressBar;
import me.rexsystems.rexBattlePass.util.TimeFormat;
import me.rexsystems.rexBattlePass.xp.Booster;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;

/**
 * %rexbattlepass_...% placeholders. Every value comes from memory, so they are cheap to use in scoreboards.
 */
public final class BattlePassExpansion extends PlaceholderExpansion {

    private final RexBattlePass plugin;

    public BattlePassExpansion(RexBattlePass plugin) {
        this.plugin = plugin;
    }

    @Override
    public @NotNull String getIdentifier() {
        return "rexbattlepass";
    }

    @Override
    public @NotNull String getAuthor() {
        return "RexSystems";
    }

    @Override
    public @NotNull String getVersion() {
        return plugin.getPluginMeta().getVersion();
    }

    @Override
    public boolean persist() {
        return true;
    }

    @Override
    public String onRequest(OfflinePlayer offline, @NotNull String raw) {
        String key = raw.toLowerCase(Locale.ROOT);
        Season season = plugin.season();
        Instant now = Instant.now();
        switch (key) {
            case "season" -> {
                return season == null ? "" : season.name();
            }
            case "season_id" -> {
                return season == null ? "" : season.id();
            }
            case "season_ends" -> {
                return season == null ? "" : TimeFormat.format(season.remaining(now));
            }
            case "season_ends_seconds" -> {
                return season == null ? "0" : String.valueOf(season.remaining(now).getSeconds());
            }
            case "max_tier" -> {
                return season == null ? "0" : String.valueOf(season.content().maxTier());
            }
            case "booster" -> {
                Booster booster = plugin.boosters().active();
                return booster == null ? "" : Numbers.multiplier(booster.multiplier());
            }
            case "booster_time" -> {
                Booster booster = plugin.boosters().active();
                return booster == null ? "" : TimeFormat.format(booster.remaining(now));
            }
            case "players" -> {
                return String.valueOf(plugin.leaderboard().players());
            }
            default -> {
                // Per-player and leaderboard placeholders below.
            }
        }
        if (key.startsWith("top_")) {
            return top(key, season);
        }
        if (season == null || offline == null || !(offline instanceof Player) && offline.getPlayer() == null) {
            return "";
        }
        Player player = offline.getPlayer();
        PassData data = plugin.passes().get(player.getUniqueId());
        if (data == null) {
            return "";
        }
        XpCurve curve = season.content().curve();
        long xp = data.xp();
        int tier = curve.tierFor(xp);
        long cost = curve.nextTierCost(xp);
        long inTier = curve.progressInTier(xp);
        return switch (key) {
            case "tier" -> String.valueOf(tier);
            case "next_tier" -> String.valueOf(Math.min(curve.maxTier(), tier + 1));
            case "xp" -> String.valueOf(xp);
            case "xp_formatted" -> plugin.settings().number(xp);
            case "xp_in_tier" -> String.valueOf(cost <= 0 ? inTier : Math.min(inTier, cost));
            case "xp_next" -> String.valueOf(cost);
            case "xp_left" -> String.valueOf(Math.max(0L, cost - inTier));
            case "percent" -> String.valueOf(cost <= 0 ? 100 : ProgressBar.percent(inTier, cost));
            case "bar" -> cost <= 0 ? plugin.settings().bar(1, 1) : plugin.settings().bar(inTier, cost);
            case "premium" -> plugin.service().premium(player, data) ? "true" : "false";
            case "premium_status" -> plugin.settings().message(plugin.service().premium(player, data) ? "yes" : "no");
            case "claimable" -> String.valueOf(plugin.service().claimableCount(player, data, season));
            case "multiplier" -> Numbers.multiplier(plugin.service().multiplier(player, data, season, now));
            case "rank" -> {
                int rank = plugin.leaderboard().rank(player.getUniqueId());
                yield rank == 0 ? "-" : String.valueOf(rank);
            }
            case "daily_done" -> String.valueOf(data.challenges(ChallengePeriod.DAILY).completed());
            case "daily_total" -> String.valueOf(data.challenges(ChallengePeriod.DAILY).size());
            case "weekly_done" -> String.valueOf(data.challenges(ChallengePeriod.WEEKLY).completed());
            case "weekly_total" -> String.valueOf(data.challenges(ChallengePeriod.WEEKLY).size());
            case "season_done" -> String.valueOf(data.challenges(ChallengePeriod.SEASON).completed());
            case "season_total" -> String.valueOf(data.challenges(ChallengePeriod.SEASON).size());
            case "daily_reset" -> TimeFormat.format(Duration.between(now,
                    plugin.settings().challenges().schedule().nextReset(ChallengePeriod.DAILY, now).toInstant()));
            case "weekly_reset" -> TimeFormat.format(Duration.between(now,
                    plugin.settings().challenges().schedule().nextReset(ChallengePeriod.WEEKLY, now).toInstant()));
            default -> null;
        };
    }

    /**
     * top_1_name, top_1_xp, top_1_tier ...
     */
    private String top(String key, Season season) {
        String[] parts = key.split("_");
        if (parts.length != 3) {
            return null;
        }
        Integer place = Numbers.parseInt(parts[1]);
        if (place == null || place < 1) {
            return null;
        }
        List<TopEntry> top = plugin.leaderboard().top();
        if (place > top.size() || season == null) {
            return parts[2].equals("name") ? "-" : "0";
        }
        TopEntry entry = top.get(place - 1);
        return switch (parts[2]) {
            case "name" -> entry.name() == null ? "?" : entry.name();
            case "xp" -> plugin.settings().number(entry.xp());
            case "tier" -> String.valueOf(season.content().curve().tierFor(entry.xp()));
            default -> null;
        };
    }
}
