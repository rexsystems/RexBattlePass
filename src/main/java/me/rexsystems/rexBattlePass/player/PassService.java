package me.rexsystems.rexBattlePass.player;

import me.rexsystems.rexBattlePass.RexBattlePass;
import me.rexsystems.rexBattlePass.api.XpCause;
import me.rexsystems.rexBattlePass.api.event.BattlePassPremiumEvent;
import me.rexsystems.rexBattlePass.api.event.BattlePassRewardClaimEvent;
import me.rexsystems.rexBattlePass.api.event.BattlePassTierUpEvent;
import me.rexsystems.rexBattlePass.api.event.BattlePassXpGainEvent;
import me.rexsystems.rexBattlePass.challenge.ChallengePeriod;
import me.rexsystems.rexBattlePass.challenge.ChallengeSet;
import me.rexsystems.rexBattlePass.config.Settings;
import me.rexsystems.rexBattlePass.config.SoundSpec;
import me.rexsystems.rexBattlePass.reward.Reward;
import me.rexsystems.rexBattlePass.season.Season;
import me.rexsystems.rexBattlePass.season.SeasonContent;
import me.rexsystems.rexBattlePass.season.Track;
import me.rexsystems.rexBattlePass.season.XpCurve;
import me.rexsystems.rexBattlePass.storage.StoredProgress;
import me.rexsystems.rexBattlePass.util.MessageService;
import me.rexsystems.rexBattlePass.util.Numbers;
import me.rexsystems.rexBattlePass.util.ProgressBar;
import me.rexsystems.rexBattlePass.util.SchedulerUtils;
import me.rexsystems.rexBattlePass.util.TimeFormat;
import me.rexsystems.rexBattlePass.util.VaultHook;
import me.rexsystems.rexBattlePass.xp.Booster;
import me.rexsystems.rexBattlePass.xp.XpMath;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * XP, tiers, claims, premium and tier skips. Methods that take a {@link Player} run on that player's thread.
 */
public final class PassService {

    private final RexBattlePass plugin;
    private final Map<UUID, BossBar> bossBars = new ConcurrentHashMap<>();
    private final Map<UUID, Long> bossBarShown = new ConcurrentHashMap<>();

    public PassService(RexBattlePass plugin) {
        this.plugin = plugin;
    }

    private Settings settings() {
        return plugin.settings();
    }

    public PassData data(Player player) {
        return plugin.passes().get(player.getUniqueId());
    }

    public boolean premium(Player player, PassData data) {
        if (data != null && data.storedPremium()) {
            return true;
        }
        String permission = settings().premium().permission();
        return permission != null && !permission.isBlank() && player.hasPermission(permission);
    }

    public int tier(Season season, PassData data) {
        return season.content().curve().tierFor(data.xp());
    }

    // ------------------------------------------------------------------ joining

    /**
     * Runs once a player's data has loaded.
     */
    public void onLoaded(Player player, PassData data) {
        Season season = plugin.season();
        if (season == null) {
            return;
        }
        plugin.challenges().refresh(player, data, Instant.now(), false);
        if (settings().deliverLeftovers()) {
            deliverLeftovers(player, season);
        }
        if (settings().autoClaim()) {
            claimAll(player, true);
        } else if (settings().remindOnJoin()) {
            int waiting = claimableCount(player, data, season);
            if (waiting > 0) {
                MessageService.send(player, settings().prefixed("unclaimed-reminder"), Map.of("count", String.valueOf(waiting)));
            }
        }
        if (settings().remindOnJoin()) {
            UUID uuid = player.getUniqueId();
            plugin.database().read(storage -> storage.stashCount(uuid)).whenComplete((count, failure) -> {
                if (failure == null && count != null && count > 0) {
                    SchedulerUtils.runForPlayer(plugin, player, () -> MessageService.send(player,
                            settings().prefixed("stash-reminder"), Map.of("count", String.valueOf(count))));
                }
            });
        }
    }

    public int claimableCount(Player player, PassData data, Season season) {
        boolean premium = premium(player, data);
        SeasonContent content = season.content();
        return data.claimable(content, Track.FREE, premium).size()
                + data.claimable(content, Track.PREMIUM, premium).size()
                + data.bonusAvailable(content);
    }

    /**
     * Hands out rewards that were reached but not claimed in seasons that have ended, so nothing earned is lost.
     */
    private void deliverLeftovers(Player player, Season current) {
        UUID uuid = player.getUniqueId();
        String name = player.getName();
        boolean hasPermission = player.hasPermission(settings().premium().permission());
        Instant now = Instant.now();
        plugin.database().read(storage -> storage.unfinished(uuid, current.id())).whenComplete((list, failure) -> {
            if (failure != null) {
                plugin.database().log("checking old seasons for " + name, failure);
                return;
            }
            for (StoredProgress old : list) {
                Season season = plugin.configs().seasons().byId(old.season());
                if (season == null || !now.isAfter(season.end())) {
                    continue;
                }
                plugin.database().write(storage -> {
                    if (!storage.finalizeSeason(uuid, old.season())) {
                        return List.<Runnable>of();
                    }
                    SeasonContent content = season.content();
                    int tier = content.curve().tierFor(old.xp());
                    boolean premium = old.premium() || hasPermission;
                    List<Runnable> gifts = new ArrayList<>();
                    for (int t = 1; t <= tier; t++) {
                        for (Track track : Track.values()) {
                            if (track == Track.PREMIUM && !premium) {
                                continue;
                            }
                            Reward reward = content.reward(t, track);
                            if (reward.empty()) {
                                continue;
                            }
                            if (storage.insertClaim(uuid, old.season(), t, track.key(), System.currentTimeMillis())) {
                                Map<String, String> values = rewardValues(season, t, track);
                                gifts.add(() -> plugin.rewards().giveOffline(uuid, name, reward, values));
                            }
                        }
                    }
                    int bonus = Math.max(0, content.bonusEarned(old.xp()) - old.bonusClaimed());
                    for (int i = 0; i < bonus; i++) {
                        Map<String, String> values = rewardValues(season, content.maxTier(), Track.FREE);
                        gifts.add(() -> plugin.rewards().giveOffline(uuid, name, content.bonusReward(), values));
                    }
                    return gifts;
                }).whenComplete((gifts, error) -> {
                    if (error != null) {
                        plugin.database().log("handing out old season rewards for " + name, error);
                        return;
                    }
                    if (gifts.isEmpty()) {
                        return;
                    }
                    gifts.forEach(Runnable::run);
                    SchedulerUtils.runForPlayer(plugin, player, () -> MessageService.send(player,
                            settings().prefixed("season-leftovers"),
                            Map.of("season", season.name(), "count", String.valueOf(gifts.size()))));
                });
            }
        });
    }

    /**
     * Applies XP and premium read back from the database (MySQL networks).
     */
    public void applySync(Player player, PassData data, StoredProgress stored) {
        Season season = plugin.season();
        if (season == null || !season.id().equals(data.season())) {
            return;
        }
        int before = tier(season, data);
        data.syncXp(stored.xp());
        if (stored.premium() && !data.storedPremium()) {
            data.restorePremium(true);
        }
        int after = tier(season, data);
        if (after > before) {
            tierUp(player, data, season, before, after);
        }
    }

    // ------------------------------------------------------------------ XP

    public double multiplier(Player player, PassData data, Season season, Instant now) {
        double best = 1.0D;
        for (Settings.Multiplier multiplier : settings().xp().multipliers()) {
            if (multiplier.value() > best && player.hasPermission(multiplier.permission())) {
                best = multiplier.value();
            }
        }
        double total = best;
        if (premium(player, data) && settings().premium().xpMultiplier() > 0) {
            total *= settings().premium().xpMultiplier();
        }
        total *= plugin.boosters().multiplier();
        Settings.Xp xp = settings().xp();
        if (xp.catchUp()) {
            total *= XpMath.catchUp(tier(season, data), season.content().maxTier(), season.elapsedFraction(now),
                    xp.catchUpGrace(), xp.catchUpMultiplier());
        }
        return total;
    }

    /**
     * Gives XP to an online player whose data is loaded.
     *
     * @return the XP actually given, after multipliers, the daily cap and other plugins
     */
    public long giveXp(Player player, long base, XpCause cause, String detail) {
        Season season = plugin.season();
        PassData data = data(player);
        if (season == null || data == null || base <= 0) {
            return 0L;
        }
        Instant now = Instant.now();
        long amount = base;
        if (cause == XpCause.ACTIVITY || cause == XpCause.CHALLENGE) {
            amount = XpMath.scale(base, multiplier(player, data, season, now), data.xpCarry());
        }
        String today = settings().challenges().schedule().periodKey(ChallengePeriod.DAILY, now);
        long cap = settings().xp().dailyCap();
        if (cause == XpCause.ACTIVITY && cap > 0) {
            amount = XpMath.capped(amount, data.dailyXp(today), cap);
        }
        if (amount <= 0) {
            return 0L;
        }
        BattlePassXpGainEvent event = new BattlePassXpGainEvent(player, cause, detail, amount);
        Bukkit.getPluginManager().callEvent(event);
        if (event.isCancelled() || event.getAmount() <= 0) {
            return 0L;
        }
        amount = event.getAmount();
        if (cause == XpCause.ACTIVITY && cap > 0) {
            data.addDailyXp(today, amount);
        }
        applyXp(player, data, season, amount, true);
        return amount;
    }

    /**
     * Changes XP directly, without multipliers or events. Negative amounts take XP away.
     */
    public void applyXp(Player player, PassData data, Season season, long delta, boolean showGain) {
        int before = tier(season, data);
        data.addXp(delta);
        int after = tier(season, data);
        if (showGain && delta > 0) {
            showGain(player, data, season, delta);
        }
        if (after > before) {
            tierUp(player, data, season, before, after);
        }
    }

    private void tierUp(Player player, PassData data, Season season, int before, int after) {
        Bukkit.getPluginManager().callEvent(new BattlePassTierUpEvent(player, season.id(), before, after));
        Map<String, String> values = values(player, data, season);
        values.put("tier", String.valueOf(after));
        if (settings().tierUpTitle()) {
            player.showTitle(Title.title(
                    MessageService.parse(settings().message("tier-up-title"), values),
                    MessageService.parse(settings().message("tier-up-subtitle"), values),
                    Title.Times.times(Duration.ofMillis(250), Duration.ofMillis(2200), Duration.ofMillis(600))));
        }
        sound(player, "tier-up");
        MessageService.send(player, settings().prefixed(settings().autoClaim() ? "tier-up-auto" : "tier-up"), values);
        for (int tier = before + 1; tier <= after; tier++) {
            if (settings().broadcastTiers().contains(tier)) {
                Map<String, String> broadcast = new HashMap<>(values);
                broadcast.put("tier", String.valueOf(tier));
                String message = settings().prefixed("tier-broadcast");
                for (Player online : Bukkit.getOnlinePlayers()) {
                    MessageService.send(online, message, broadcast);
                }
            }
        }
        if (after >= season.content().maxTier() && before < season.content().maxTier()) {
            MessageService.send(player, settings().prefixed("max-tier"), values);
        }
        if (settings().autoClaim()) {
            claimAll(player, true);
        }
    }

    private void showGain(Player player, PassData data, Season season, long gained) {
        Settings.Xp xp = settings().xp();
        if (!xp.actionbar() && !xp.bossbar()) {
            return;
        }
        Map<String, String> values = values(player, data, season);
        values.put("xp", settings().number(gained));
        if (xp.actionbar()) {
            MessageService.actionBar(player, settings().message("xp-gain-actionbar"), values);
        }
        sound(player, "xp");
        if (!xp.bossbar()) {
            return;
        }
        XpCurve curve = season.content().curve();
        long cost = curve.nextTierCost(data.xp());
        float progress = cost <= 0 ? 1.0F : Math.max(0.0F, Math.min(1.0F, curve.progressInTier(data.xp()) / (float) cost));
        Component title = MessageService.parse(settings().message(cost <= 0 ? "bossbar-max" : "bossbar"), values);
        UUID uuid = player.getUniqueId();
        BossBar bar = bossBars.computeIfAbsent(uuid, id -> BossBar.bossBar(title, progress, color(xp.bossbarColor()),
                BossBar.Overlay.PROGRESS));
        bar.name(title);
        bar.progress(progress);
        player.showBossBar(bar);
        long shownAt = System.currentTimeMillis();
        bossBarShown.put(uuid, shownAt);
        SchedulerUtils.runForPlayerLater(plugin, player, () -> {
            Long last = bossBarShown.get(uuid);
            if (last != null && last == shownAt) {
                player.hideBossBar(bar);
            }
        }, xp.bossbarSeconds() * 20L);
    }

    public void forget(Player player) {
        BossBar bar = bossBars.remove(player.getUniqueId());
        bossBarShown.remove(player.getUniqueId());
        if (bar != null) {
            player.hideBossBar(bar);
        }
    }

    private static BossBar.Color color(String raw) {
        try {
            return BossBar.Color.valueOf(raw == null ? "YELLOW" : raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return BossBar.Color.YELLOW;
        }
    }

    // ------------------------------------------------------------------ claims

    public interface ClaimCallback {
        void done(boolean given);
    }

    /**
     * Claims one tier reward. The claim is written to the database first and the reward is only given when that
     * write created a new row, so a reward can't be given twice, not even across servers.
     */
    public void claim(Player player, int tier, Track track, boolean quiet, ClaimCallback callback) {
        Season season = plugin.season();
        PassData data = data(player);
        ClaimCallback done = callback == null ? given -> { } : callback;
        if (season == null) {
            if (!quiet) {
                MessageService.send(player, settings().prefixed("no-season"));
            }
            done.done(false);
            return;
        }
        if (data == null) {
            if (!quiet) {
                MessageService.send(player, settings().prefixed("loading"));
            }
            done.done(false);
            return;
        }
        SeasonContent content = season.content();
        Reward reward = content.reward(tier, track);
        Map<String, String> tierValues = Map.of("tier", String.valueOf(tier));
        if (reward.empty()) {
            done.done(false);
            return;
        }
        if (tier(season, data) < tier) {
            if (!quiet) {
                MessageService.send(player, settings().prefixed("tier-locked"), tierValues);
                sound(player, "error");
            }
            done.done(false);
            return;
        }
        if (track == Track.PREMIUM && !premium(player, data)) {
            if (!quiet) {
                MessageService.send(player, settings().prefixed("premium-needed"));
                sound(player, "error");
            }
            done.done(false);
            return;
        }
        if (!data.beginClaim(tier, track)) {
            if (!quiet) {
                MessageService.send(player, settings().prefixed("already-claimed"));
            }
            done.done(false);
            return;
        }
        UUID uuid = player.getUniqueId();
        String name = player.getName();
        Map<String, String> values = rewardValues(season, tier, track);
        plugin.database().write(storage -> storage.insertClaim(uuid, season.id(), tier, track.key(), System.currentTimeMillis()))
                .whenComplete((stored, failure) -> SchedulerUtils.runForPlayerOrElse(plugin, player, () -> {
                    if (failure != null) {
                        plugin.database().log("saving a claim for " + name, failure);
                        data.finishClaim(tier, track, false);
                        if (!quiet) {
                            MessageService.send(player, settings().prefixed("claim-failed"));
                        }
                        done.done(false);
                        return;
                    }
                    data.finishClaim(tier, track, true);
                    if (!Boolean.TRUE.equals(stored)) {
                        if (!quiet) {
                            MessageService.send(player, settings().prefixed("already-claimed"));
                        }
                        done.done(false);
                        return;
                    }
                    plugin.rewards().give(player, reward, values);
                    Bukkit.getPluginManager().callEvent(new BattlePassRewardClaimEvent(player, season.id(), tier, track));
                    if (!quiet) {
                        MessageService.send(player, settings().prefixed("claimed"), values);
                        sound(player, "claim");
                    }
                    done.done(true);
                }, () -> {
                    if (failure == null && Boolean.TRUE.equals(stored)) {
                        plugin.rewards().giveOffline(uuid, name, reward, values);
                    }
                }));
    }

    /**
     * Claims every reward the player has reached, plus bonus rewards.
     */
    public void claimAll(Player player, boolean quietWhenNothing) {
        Season season = plugin.season();
        PassData data = data(player);
        if (season == null || data == null) {
            if (!quietWhenNothing) {
                MessageService.send(player, settings().prefixed(season == null ? "no-season" : "loading"));
            }
            return;
        }
        boolean premium = premium(player, data);
        SeasonContent content = season.content();
        List<int[]> todo = new ArrayList<>();
        for (int tier : data.claimable(content, Track.FREE, premium)) {
            todo.add(new int[]{tier, 0});
        }
        for (int tier : data.claimable(content, Track.PREMIUM, premium)) {
            todo.add(new int[]{tier, 1});
        }
        int bonus = claimBonus(player, data, season);
        if (todo.isEmpty()) {
            if (bonus == 0 && !quietWhenNothing) {
                MessageService.send(player, settings().prefixed("nothing-to-claim"));
            }
            return;
        }
        AtomicInteger left = new AtomicInteger(todo.size());
        AtomicInteger given = new AtomicInteger();
        for (int[] entry : todo) {
            claim(player, entry[0], entry[1] == 0 ? Track.FREE : Track.PREMIUM, true, ok -> {
                if (ok) {
                    given.incrementAndGet();
                }
                if (left.decrementAndGet() == 0 && given.get() > 0) {
                    MessageService.send(player, settings().prefixed("claimed-many"),
                            Map.of("count", String.valueOf(given.get())));
                    sound(player, "claim");
                    plugin.menus().refresh(player);
                }
            });
        }
    }

    /**
     * Gives every bonus reward earned past the last tier.
     *
     * @return how many were given
     */
    public int claimBonus(Player player, PassData data, Season season) {
        SeasonContent content = season.content();
        int available = data.bonusAvailable(content);
        if (available <= 0) {
            return 0;
        }
        data.addBonusClaimed(available);
        Map<String, String> values = rewardValues(season, content.maxTier(), Track.FREE);
        for (int i = 0; i < available; i++) {
            plugin.rewards().give(player, content.bonusReward(), values);
        }
        plugin.passes().save(data);
        MessageService.send(player, settings().prefixed("claimed-bonus"), Map.of("count", String.valueOf(available)));
        sound(player, "claim");
        return available;
    }

    public Map<String, String> rewardValues(Season season, int tier, Track track) {
        Map<String, String> values = new HashMap<>();
        values.put("tier", String.valueOf(tier));
        values.put("season", season.name());
        values.put("season_id", season.id());
        values.put("track", settings().message(track == Track.PREMIUM ? "track-premium" : "track-free"));
        return values;
    }

    // ------------------------------------------------------------------ premium and tier skips

    public void buyPremium(Player player) {
        Season season = plugin.season();
        PassData data = data(player);
        if (season == null || data == null) {
            MessageService.send(player, settings().prefixed(season == null ? "no-season" : "loading"));
            return;
        }
        if (premium(player, data)) {
            MessageService.send(player, settings().prefixed("premium-owned"));
            return;
        }
        Settings.Premium premium = settings().premium();
        if (!premium.purchaseEnabled()) {
            MessageService.send(player, settings().prefixed("premium-store"), Map.of("store", premium.storeLink()));
            return;
        }
        charge(player, premium.price(), () -> {
            PassData current = data(player);
            Season now = plugin.season();
            if (current == null || now == null || !now.id().equals(season.id())) {
                // The season changed while paying: give the money back.
                SchedulerUtils.runSync(plugin, () -> VaultHook.deposit(player, premium.price()));
                MessageService.send(player, settings().prefixed("no-season"));
                return;
            }
            unlockPremium(player, current, now, true);
        });
    }

    /**
     * Turns premium on for an online player whose data is loaded and saves it right away.
     */
    public void unlockPremium(Player player, PassData data, Season season, boolean purchased) {
        data.premium(true);
        plugin.passes().save(data);
        Map<String, String> values = Map.of("player", player.getName(), "uuid", player.getUniqueId().toString(),
                "season", season.name());
        plugin.rewards().runCommands(settings().premium().unlockCommands(), values);
        Bukkit.getPluginManager().callEvent(new BattlePassPremiumEvent(player, season.id(), purchased));
        MessageService.send(player, settings().prefixed(purchased ? "premium-bought" : "premium-given"), values);
        sound(player, "purchase");
        if (purchased && settings().premium().broadcastPurchase()) {
            String message = settings().prefixed("premium-broadcast");
            for (Player online : Bukkit.getOnlinePlayers()) {
                MessageService.send(online, message, values);
            }
        }
        // Challenges for premium players (and the extra daily slots) become available at once.
        plugin.challenges().refresh(player, data, Instant.now(), false);
        if (settings().autoClaim()) {
            claimAll(player, true);
        } else {
            int waiting = data.claimable(season.content(), Track.PREMIUM, true).size();
            if (waiting > 0) {
                MessageService.send(player, settings().prefixed("unclaimed-reminder"), Map.of("count", String.valueOf(waiting)));
            }
        }
    }

    public int skipCap(Season season) {
        int max = season.content().maxTier();
        int cap = settings().skip().maxTier();
        return cap <= 0 ? max : Math.min(cap, max);
    }

    public BigDecimal skipPrice(int tiers) {
        return settings().skip().pricePerTier().multiply(BigDecimal.valueOf(Math.max(0, tiers)));
    }

    /**
     * @return how many tiers the player could skip right now, at most {@code wanted}.
     */
    public int skippable(PassData data, Season season, int wanted) {
        return Math.max(0, Math.min(wanted, skipCap(season) - tier(season, data)));
    }

    public void skipTiers(Player player, int wanted) {
        Season season = plugin.season();
        PassData data = data(player);
        if (season == null || data == null) {
            MessageService.send(player, settings().prefixed(season == null ? "no-season" : "loading"));
            return;
        }
        if (!settings().skip().enabled()) {
            MessageService.send(player, settings().prefixed("skip-disabled"));
            return;
        }
        int count = skippable(data, season, wanted);
        if (count <= 0) {
            MessageService.send(player, settings().prefixed("skip-max"));
            return;
        }
        BigDecimal price = skipPrice(count);
        charge(player, price, () -> {
            PassData current = data(player);
            Season now = plugin.season();
            if (current == null || now == null || !now.id().equals(season.id())) {
                SchedulerUtils.runSync(plugin, () -> VaultHook.deposit(player, price));
                return;
            }
            int target = Math.min(skipCap(now), tier(now, current) + count);
            long needed = now.content().curve().xpForTier(target) - current.xp();
            if (needed > 0) {
                applyXp(player, current, now, needed, false);
            }
            plugin.passes().save(current);
            sound(player, "purchase");
            MessageService.send(player, settings().prefixed("skip-bought"),
                    Map.of("count", String.valueOf(count), "tier", String.valueOf(tier(now, current))));
        });
    }

    /**
     * Takes money on the global thread (economy plugins expect that), then runs {@code then} on the player's thread.
     */
    private void charge(Player player, BigDecimal price, Runnable then) {
        if (price.signum() <= 0) {
            then.run();
            return;
        }
        String formatted = settings().money(price);
        SchedulerUtils.runSync(plugin, () -> {
            if (!VaultHook.available()) {
                SchedulerUtils.runForPlayer(plugin, player, () -> MessageService.send(player, settings().prefixed("no-economy")));
                return;
            }
            if (!VaultHook.withdraw(player, price)) {
                SchedulerUtils.runForPlayer(plugin, player, () -> {
                    MessageService.send(player, settings().prefixed("not-enough-money"), Map.of("price", formatted));
                    sound(player, "error");
                });
                return;
            }
            SchedulerUtils.runForPlayerOrElse(plugin, player, then,
                    () -> SchedulerUtils.runSync(plugin, () -> VaultHook.deposit(player, price)));
        });
    }

    // ------------------------------------------------------------------ placeholders and sounds

    /**
     * The placeholders most menus and messages share.
     */
    public Map<String, String> values(Player player, PassData data, Season season) {
        Map<String, String> values = new HashMap<>();
        Instant now = Instant.now();
        XpCurve curve = season.content().curve();
        long xp = data.xp();
        int tier = curve.tierFor(xp);
        long cost = curve.nextTierCost(xp);
        long inTier = curve.progressInTier(xp);
        boolean premium = premium(player, data);
        values.put("player", player.getName());
        values.put("season", season.name());
        values.put("season_id", season.id());
        values.put("season_ends", TimeFormat.format(season.remaining(now)));
        values.put("tier", String.valueOf(tier));
        values.put("max_tier", String.valueOf(curve.maxTier()));
        values.put("next_tier", String.valueOf(Math.min(curve.maxTier(), tier + 1)));
        values.put("xp", settings().number(xp));
        values.put("xp_in_tier", settings().number(cost <= 0 ? inTier : Math.min(inTier, cost)));
        values.put("xp_next", cost <= 0 ? "-" : settings().number(cost));
        values.put("xp_left", settings().number(Math.max(0L, cost - inTier)));
        values.put("percent", String.valueOf(cost <= 0 ? 100 : ProgressBar.percent(inTier, cost)));
        values.put("bar", cost <= 0 ? settings().bar(1, 1) : settings().bar(inTier, cost));
        values.put("premium_status", settings().message(premium ? "premium-active" : "premium-inactive"));
        values.put("premium", settings().message(premium ? "yes" : "no"));
        values.put("multiplier", Numbers.multiplier(multiplier(player, data, season, now)));
        Booster booster = plugin.boosters().active();
        values.put("booster_line", booster == null ? "" : MessageService.fill(settings().message("booster-line"),
                Map.of("multiplier", Numbers.multiplier(booster.multiplier()), "time", TimeFormat.format(booster.remaining(now)))));
        int bonus = data.bonusAvailable(season.content());
        values.put("bonus_line", bonus > 0 ? MessageService.fill(settings().message("bonus-line"),
                Map.of("bonus", String.valueOf(bonus))) : "");
        values.put("claimable", String.valueOf(claimableCount(player, data, season)));
        for (ChallengePeriod period : ChallengePeriod.values()) {
            ChallengeSet set = data.challenges(period);
            values.put(period.key() + "_done", String.valueOf(set.completed()));
            values.put(period.key() + "_total", String.valueOf(set.size()));
        }
        return values;
    }

    public void sound(Player player, String key) {
        SoundSpec spec = settings().sound(key);
        if (spec != null) {
            spec.play(player);
        }
    }

    public void message(CommandSender sender, String key, Map<String, String> values) {
        MessageService.send(sender, settings().prefixed(key), values);
    }
}
