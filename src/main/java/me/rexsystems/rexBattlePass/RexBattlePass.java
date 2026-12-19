package me.rexsystems.rexBattlePass;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import me.rexsystems.rexBattlePass.api.BattlePassAPI;
import me.rexsystems.rexBattlePass.challenge.ChallengeService;
import me.rexsystems.rexBattlePass.command.BattlePassCommand;
import me.rexsystems.rexBattlePass.config.ConfigManager;
import me.rexsystems.rexBattlePass.config.Settings;
import me.rexsystems.rexBattlePass.listener.ActivityListener;
import me.rexsystems.rexBattlePass.menu.MenuListener;
import me.rexsystems.rexBattlePass.menu.Menus;
import me.rexsystems.rexBattlePass.papi.BattlePassExpansion;
import me.rexsystems.rexBattlePass.player.Leaderboard;
import me.rexsystems.rexBattlePass.player.PassData;
import me.rexsystems.rexBattlePass.player.PassManager;
import me.rexsystems.rexBattlePass.player.PassService;
import me.rexsystems.rexBattlePass.reward.ItemFactory;
import me.rexsystems.rexBattlePass.reward.RewardService;
import me.rexsystems.rexBattlePass.season.Season;
import me.rexsystems.rexBattlePass.storage.Database;
import me.rexsystems.rexBattlePass.util.MessageService;
import me.rexsystems.rexBattlePass.util.PapiBridge;
import me.rexsystems.rexBattlePass.util.SchedulerUtils;
import me.rexsystems.rexBattlePass.util.VaultHook;
import me.rexsystems.rexBattlePass.xp.Boosters;
import org.bstats.bukkit.Metrics;
import org.bstats.charts.SimplePie;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public final class RexBattlePass extends JavaPlugin {

    /**
     * bStats plugin id. Create the plugin on bstats.org and put its id here; 0 keeps metrics off.
     */
    private static final int BSTATS_PLUGIN_ID = 36148;
    private static final long MINUTE_TICKS = 20L * 60L;

    private ConfigManager configManager;
    private Database database;
    private PassManager passes;
    private PassService service;
    private ChallengeService challenges;
    private RewardService rewards;
    private Boosters boosters;
    private Leaderboard leaderboard;
    private Menus menus;
    private ActivityListener activity;
    private BattlePassCommand commands;
    private volatile Season season;
    private final List<ScheduledTask> tasks = new ArrayList<>();

    @Override
    public void onEnable() {
        ItemFactory.logger(getLogger());
        this.configManager = new ConfigManager(this);
        configManager.load();

        try {
            this.database = Database.open(settings().storage(), getDataFolder(), getLogger());
        } catch (Exception ex) {
            getLogger().severe("Could not open the " + settings().storage().type() + " database: " + ex.getMessage());
            getLogger().severe("Check the storage section of config.yml. RexBattlePass is turned off until then.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        this.rewards = new RewardService(this);
        this.passes = new PassManager(this);
        this.service = new PassService(this);
        this.challenges = new ChallengeService(this);
        this.boosters = new Boosters(this);
        boosters.load();
        this.leaderboard = new Leaderboard(this);
        this.menus = new Menus(this);
        this.activity = new ActivityListener(this);
        this.commands = new BattlePassCommand(this);
        BattlePassAPI.init(this);

        getServer().getPluginManager().registerEvents(activity, this);
        getServer().getPluginManager().registerEvents(new MenuListener(), this);
        PluginCommand command = getCommand("battlepass");
        if (command != null) {
            command.setExecutor(commands);
            command.setTabCompleter(commands);
        }
        if (getServer().getPluginManager().getPlugin("PlaceholderAPI") != null) {
            new BattlePassExpansion(this).register();
        }

        this.season = configManager.seasons().active(Instant.now());
        if (season == null) {
            getLogger().warning("No season is running right now. Check the dates in seasons.yml.");
        }
        // Players already online after a reload need their data too.
        for (Player player : getServer().getOnlinePlayers()) {
            passes.load(player, 1L);
        }
        leaderboard.refresh();
        startTasks();
        startMetrics();

        SchedulerUtils.runSyncLater(this, () -> {
            if (!VaultHook.available()) {
                getLogger().info("No Vault economy found. Money rewards, premium purchases and tier skips need one.");
            }
        }, 20L);

        getLogger().info("RexBattlePass enabled with " + settings().storage().type() + " storage, "
                + configManager.seasons().templates().size() + " season(s) and "
                + configManager.challenges().count() + " challenge(s)."
                + (season == null ? "" : " Running: " + season.id() + "."));
    }

    private void startTasks() {
        tasks.add(SchedulerUtils.runSyncRepeating(this, () -> {
            checkSeason();
            boosters.tick();
            activity.playMinute();
            Instant now = Instant.now();
            for (Player player : getServer().getOnlinePlayers()) {
                SchedulerUtils.runForPlayer(this, player, () -> {
                    PassData data = passes.get(player.getUniqueId());
                    if (data != null) {
                        challenges.refresh(player, data, now, true);
                    }
                });
            }
        }, MINUTE_TICKS, MINUTE_TICKS));

        long save = MINUTE_TICKS * settings().saveIntervalMinutes();
        tasks.add(SchedulerUtils.runSyncRepeating(this, passes::saveAll, save, save));
        tasks.add(SchedulerUtils.runSyncRepeating(this, activity::cleanup, MINUTE_TICKS * 5, MINUTE_TICKS * 5));
        long board = MINUTE_TICKS * settings().leaderboardRefreshMinutes();
        tasks.add(SchedulerUtils.runSyncRepeating(this, leaderboard::refresh, board, board));
        if (settings().storage().mysql() && settings().storage().syncSeconds() > 0) {
            long sync = 20L * settings().storage().syncSeconds();
            tasks.add(SchedulerUtils.runSyncRepeating(this, passes::sync, sync, sync));
        }
    }

    private void stopTasks() {
        for (ScheduledTask task : tasks) {
            if (task != null) {
                task.cancel();
            }
        }
        tasks.clear();
    }

    private void startMetrics() {
        if (BSTATS_PLUGIN_ID <= 0) {
            return;
        }
        Metrics metrics = new Metrics(this, BSTATS_PLUGIN_ID);
        metrics.addCustomChart(new SimplePie("storage", () -> settings().storage().mysql() ? "MySQL" : "SQLite"));
        metrics.addCustomChart(new SimplePie("premium_purchase", () -> settings().premium().purchaseEnabled() ? "In game" : "Store"));
        metrics.addCustomChart(new SimplePie("repeating_season", () -> {
            Season current = season;
            return current == null ? "None" : current.template().repeat() ? "Repeating" : "One-off";
        }));
        metrics.addCustomChart(new SimplePie("auto_claim", () -> settings().autoClaim() ? "On" : "Off"));
    }

    /**
     * Switches to the next season when the running one ends or a new one starts.
     */
    private void checkSeason() {
        Season next = configManager.seasons().active(Instant.now());
        Season current = season;
        String before = current == null ? null : current.id();
        String after = next == null ? null : next.id();
        if (Objects.equals(before, after)) {
            if (next != null) {
                season = next;
            }
            return;
        }
        season = next;
        if (current != null) {
            broadcast("season-ended", Map.of("season", current.name()));
        }
        if (next != null) {
            broadcast("season-started", Map.of("season", next.name()));
        }
        getLogger().info("Season changed from " + before + " to " + after + ".");
        passes.switchSeason();
        leaderboard.refresh();
    }

    private void broadcast(String key, Map<String, String> values) {
        String message = settings().prefixed(key);
        for (Player player : Bukkit.getOnlinePlayers()) {
            MessageService.send(player, message, values);
        }
    }

    @Override
    public void onDisable() {
        stopTasks();
        if (passes != null) {
            passes.shutdown();
        }
        if (database != null) {
            database.close();
        }
        getLogger().info("RexBattlePass disabled.");
    }

    public void reloadPlugin() {
        passes.saveAll();
        configManager.load();
        PapiBridge.reset();
        stopTasks();
        startTasks();
        checkSeason();
        Instant now = Instant.now();
        for (Player player : getServer().getOnlinePlayers()) {
            SchedulerUtils.runForPlayer(this, player, () -> {
                PassData data = passes.get(player.getUniqueId());
                if (data != null) {
                    challenges.refresh(player, data, now, false);
                }
            });
        }
    }

    public ConfigManager configs() {
        return configManager;
    }

    public Settings settings() {
        return configManager.settings();
    }

    public Database database() {
        return database;
    }

    public PassManager passes() {
        return passes;
    }

    public PassService service() {
        return service;
    }

    public ChallengeService challenges() {
        return challenges;
    }

    public RewardService rewards() {
        return rewards;
    }

    public Boosters boosters() {
        return boosters;
    }

    public Leaderboard leaderboard() {
        return leaderboard;
    }

    public Menus menus() {
        return menus;
    }

    public ActivityListener activity() {
        return activity;
    }

    public BattlePassCommand commands() {
        return commands;
    }

    /**
     * @return the running season, or null between seasons.
     */
    public Season season() {
        return season;
    }
}
