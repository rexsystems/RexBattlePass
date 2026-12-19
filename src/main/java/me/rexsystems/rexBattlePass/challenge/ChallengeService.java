package me.rexsystems.rexBattlePass.challenge;

import me.rexsystems.rexBattlePass.RexBattlePass;
import me.rexsystems.rexBattlePass.api.XpCause;
import me.rexsystems.rexBattlePass.api.event.BattlePassChallengeCompleteEvent;
import me.rexsystems.rexBattlePass.config.ChallengeCatalog;
import me.rexsystems.rexBattlePass.config.Settings;
import me.rexsystems.rexBattlePass.player.PassData;
import me.rexsystems.rexBattlePass.season.Season;
import me.rexsystems.rexBattlePass.util.MessageService;
import me.rexsystems.rexBattlePass.util.SchedulerUtils;
import me.rexsystems.rexBattlePass.util.VaultHook;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Daily, weekly and season challenges: handing them out, counting progress, finishing and swapping them.
 * Every method runs on the player's thread.
 */
public final class ChallengeService {

    private final RexBattlePass plugin;

    public ChallengeService(RexBattlePass plugin) {
        this.plugin = plugin;
    }

    private Settings settings() {
        return plugin.settings();
    }

    private ChallengeCatalog catalog() {
        return plugin.configs().challenges();
    }

    public boolean allowed(Player player, PassData data, ChallengeDefinition def) {
        if (def.permission() != null && !player.hasPermission(def.permission())) {
            return false;
        }
        return !def.premiumOnly() || plugin.service().premium(player, data);
    }

    public int wanted(Player player, PassData data, ChallengePeriod period) {
        Settings.Challenges config = settings().challenges();
        return switch (period) {
            case DAILY -> config.dailyAmount() + (plugin.service().premium(player, data)
                    ? settings().premium().extraDailyChallenges() : 0);
            case WEEKLY -> config.weeklyAmount();
            case SEASON -> Integer.MAX_VALUE;
        };
    }

    /**
     * Hands out new challenges when a period has started over, and tops up sets that are short (for example after
     * a player got premium and its extra daily slot).
     */
    public void refresh(Player player, PassData data, Instant now, boolean announce) {
        Season season = plugin.season();
        if (season == null) {
            return;
        }
        for (ChallengePeriod period : ChallengePeriod.values()) {
            String key = period == ChallengePeriod.SEASON ? season.id()
                    : settings().challenges().schedule().periodKey(period, now);
            ChallengeSet set = data.challenges(period);
            if (!key.equals(set.key())) {
                List<ActiveChallenge> fresh = new ArrayList<>();
                for (ChallengeDefinition def : pick(player, data, period, wanted(player, data, period), Set.of())) {
                    fresh.add(new ActiveChallenge(def.id(), 0, false));
                }
                boolean hadOld = !set.key().isEmpty();
                data.replaceChallenges(period, new ChallengeSet(key, fresh));
                if (announce && hadOld && !fresh.isEmpty() && period != ChallengePeriod.SEASON) {
                    MessageService.send(player, settings().prefixed(period == ChallengePeriod.DAILY ? "new-daily" : "new-weekly"));
                }
                continue;
            }
            int missing = wanted(player, data, period) - set.size();
            if (missing <= 0) {
                continue;
            }
            Set<String> have = new HashSet<>();
            for (ActiveChallenge challenge : set.challenges()) {
                have.add(challenge.id());
            }
            List<ChallengeDefinition> extra = pick(player, data, period, missing, have);
            boolean added = false;
            for (ChallengeDefinition def : extra) {
                if (!have.contains(def.id())) {
                    set.challenges().add(new ActiveChallenge(def.id(), 0, false));
                    added = true;
                }
            }
            if (added) {
                data.markChallengesDirty(period);
            }
        }
    }

    private List<ChallengeDefinition> pick(Player player, PassData data, ChallengePeriod period, int count, Set<String> avoid) {
        List<ChallengeDefinition> candidates = new ArrayList<>();
        for (ChallengeDefinition def : catalog().all(period)) {
            if (allowed(player, data, def)) {
                candidates.add(def);
            }
        }
        if (period == ChallengePeriod.SEASON) {
            List<ChallengeDefinition> out = new ArrayList<>();
            for (ChallengeDefinition def : candidates) {
                if (!avoid.contains(def.id())) {
                    out.add(def);
                }
            }
            return out;
        }
        // Ids the player already has are never picked again in the same set.
        List<ChallengeDefinition> fresh = new ArrayList<>();
        for (ChallengeDefinition def : candidates) {
            if (!avoid.contains(def.id())) {
                fresh.add(def);
            }
        }
        return WeightedPicker.pick(fresh, count, Set.of(), ThreadLocalRandom.current());
    }

    /**
     * Counts an action for every open challenge it fits.
     */
    public void progress(Player player, ChallengeType type, String target, long amount) {
        PassData data = plugin.service().data(player);
        Season season = plugin.season();
        if (data == null || season == null || amount <= 0) {
            return;
        }
        String world = player.getWorld().getName();
        for (ChallengePeriod period : ChallengePeriod.values()) {
            ChallengeSet set = data.challenges(period);
            boolean changed = false;
            for (ActiveChallenge active : set.challenges()) {
                if (active.completed()) {
                    continue;
                }
                ChallengeDefinition def = catalog().get(period, active.id());
                if (def == null || !def.counts(type, target, world) || !allowed(player, data, def)) {
                    continue;
                }
                boolean finished = active.add(amount, def.amount());
                changed = true;
                if (finished) {
                    finish(player, period, def);
                } else if (settings().challenges().progressActionbar()) {
                    MessageService.actionBar(player, settings().message("challenge-progress"), Map.of(
                            "name", def.name(),
                            "progress", settings().number(active.progress()),
                            "goal", settings().number(def.amount())));
                }
            }
            if (changed) {
                data.markChallengesDirty(period);
            }
        }
    }

    private void finish(Player player, ChallengePeriod period, ChallengeDefinition def) {
        long given = plugin.service().giveXp(player, def.xp(), XpCause.CHALLENGE, def.id());
        Season season = plugin.season();
        Map<String, String> values = new HashMap<>();
        values.put("name", def.name());
        values.put("xp", settings().number(given));
        values.put("challenge", def.id());
        values.put("season", season == null ? "" : season.name());
        plugin.rewards().give(player, def.reward(), values);
        MessageService.send(player, settings().prefixed("challenge-complete"), values);
        plugin.service().sound(player, "challenge-complete");
        Bukkit.getPluginManager().callEvent(new BattlePassChallengeCompleteEvent(player, period, def.id()));
    }

    /**
     * Finishes an open challenge right away, for admins and hooks.
     *
     * @return false when the player has no open challenge with that id
     */
    public boolean complete(Player player, String id) {
        PassData data = plugin.service().data(player);
        if (data == null) {
            return false;
        }
        for (ChallengePeriod period : ChallengePeriod.values()) {
            ActiveChallenge active = data.challenges(period).get(id);
            if (active == null || active.completed()) {
                continue;
            }
            ChallengeDefinition def = catalog().get(period, active.id());
            if (def == null) {
                continue;
            }
            active.complete(def.amount());
            data.markChallengesDirty(period);
            finish(player, period, def);
            return true;
        }
        return false;
    }

    /**
     * Gives brand new daily and weekly challenges, for admins.
     */
    public void reset(Player player, PassData data) {
        data.replaceChallenges(ChallengePeriod.DAILY, ChallengeSet.empty());
        data.replaceChallenges(ChallengePeriod.WEEKLY, ChallengeSet.empty());
        refresh(player, data, Instant.now(), false);
    }

    public String rerollPrice() {
        BigDecimal price = settings().challenges().rerollPrice();
        return price.signum() <= 0 ? "free" : settings().money(price);
    }

    public boolean canReroll(Player player, PassData data) {
        Settings.Challenges config = settings().challenges();
        if (!config.rerollEnabled() || !player.hasPermission("rexbattlepass.reroll")) {
            return false;
        }
        String today = config.schedule().periodKey(ChallengePeriod.DAILY, Instant.now());
        return data.rerolls(today) < config.rerollsPerDay();
    }

    /**
     * Swaps an unfinished daily challenge for a different one, after taking the price.
     */
    public void reroll(Player player, String id) {
        PassData data = plugin.service().data(player);
        if (data == null) {
            return;
        }
        Settings.Challenges config = settings().challenges();
        if (!config.rerollEnabled() || !player.hasPermission("rexbattlepass.reroll")) {
            MessageService.send(player, settings().prefixed("reroll-disabled"));
            return;
        }
        if (!canReroll(player, data)) {
            MessageService.send(player, settings().prefixed("reroll-limit"));
            plugin.service().sound(player, "error");
            return;
        }
        ChallengeSet set = data.challenges(ChallengePeriod.DAILY);
        ActiveChallenge old = set.get(id);
        if (old == null || old.completed()) {
            return;
        }
        Set<String> have = new HashSet<>();
        for (ActiveChallenge challenge : set.challenges()) {
            have.add(challenge.id());
        }
        List<ChallengeDefinition> options = pick(player, data, ChallengePeriod.DAILY, 1, have);
        if (options.isEmpty()) {
            MessageService.send(player, settings().prefixed("reroll-none"));
            return;
        }
        ChallengeDefinition replacement = options.get(0);
        BigDecimal price = config.rerollPrice();
        Runnable swap = () -> {
            PassData current = plugin.service().data(player);
            if (current != data) {
                return;
            }
            int index = set.challenges().indexOf(old);
            if (index < 0 || old.completed()) {
                if (price.signum() > 0) {
                    SchedulerUtils.runSync(plugin, () -> VaultHook.deposit(player, price));
                }
                return;
            }
            set.challenges().set(index, new ActiveChallenge(replacement.id(), 0, false));
            data.markChallengesDirty(ChallengePeriod.DAILY);
            data.addReroll(config.schedule().periodKey(ChallengePeriod.DAILY, Instant.now()));
            MessageService.send(player, settings().prefixed("reroll-done"), Map.of("name", replacement.name()));
            plugin.service().sound(player, "purchase");
            plugin.menus().refresh(player);
        };
        if (price.signum() <= 0) {
            swap.run();
            return;
        }
        String formatted = settings().money(price);
        SchedulerUtils.runSync(plugin, () -> {
            if (!VaultHook.available()) {
                SchedulerUtils.runForPlayer(plugin, player, () -> MessageService.send(player, settings().prefixed("no-economy")));
                return;
            }
            if (!VaultHook.withdraw(player, price)) {
                SchedulerUtils.runForPlayer(plugin, player, () -> MessageService.send(player,
                        settings().prefixed("not-enough-money"), Map.of("price", formatted)));
                return;
            }
            SchedulerUtils.runForPlayerOrElse(plugin, player, swap,
                    () -> SchedulerUtils.runSync(plugin, () -> VaultHook.deposit(player, price)));
        });
    }
}
