package me.rexsystems.rexBattlePass.config;

import me.rexsystems.rexBattlePass.RexBattlePass;
import me.rexsystems.rexBattlePass.challenge.ChallengeDefinition;
import me.rexsystems.rexBattlePass.challenge.ChallengePeriod;
import me.rexsystems.rexBattlePass.challenge.ChallengeType;
import me.rexsystems.rexBattlePass.challenge.ResetSchedule;
import me.rexsystems.rexBattlePass.challenge.Targets;
import me.rexsystems.rexBattlePass.reward.Reward;
import me.rexsystems.rexBattlePass.season.SeasonClock;
import me.rexsystems.rexBattlePass.season.SeasonContent;
import me.rexsystems.rexBattlePass.season.SeasonTemplate;
import me.rexsystems.rexBattlePass.season.XpCurve;
import me.rexsystems.rexBattlePass.util.DurationParser;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.math.BigDecimal;
import java.time.DateTimeException;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Loads config.yml, seasons.yml and challenges.yml. Mistakes are logged and skipped, never fatal.
 */
public final class ConfigManager {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final RexBattlePass plugin;
    private Settings settings;
    private SeasonClock seasons = new SeasonClock(List.of(), ZoneId.systemDefault());
    private ChallengeCatalog challenges = ChallengeCatalog.empty();
    private int warnings;

    public ConfigManager(RexBattlePass plugin) {
        this.plugin = plugin;
    }

    public void load() {
        warnings = 0;
        plugin.saveDefaultConfig();
        saveIfMissing("seasons.yml");
        saveIfMissing("challenges.yml");
        plugin.reloadConfig();
        new ConfigAutoUpdater(plugin).update();
        plugin.reloadConfig();
        this.settings = readSettings(plugin.getConfig());
        this.seasons = new SeasonClock(readSeasons(load("seasons.yml")), settings.zone());
        this.challenges = new ChallengeCatalog(readChallenges(load("challenges.yml")));
    }

    public Settings settings() {
        return settings;
    }

    public SeasonClock seasons() {
        return seasons;
    }

    public ChallengeCatalog challenges() {
        return challenges;
    }

    public int warnings() {
        return warnings;
    }

    private void warn(String message) {
        warnings++;
        plugin.getLogger().warning(message);
    }

    private void saveIfMissing(String name) {
        if (!new File(plugin.getDataFolder(), name).exists()) {
            plugin.saveResource(name, false);
        }
    }

    private YamlConfiguration load(String name) {
        File file = new File(plugin.getDataFolder(), name);
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.load(file);
        } catch (Exception ex) {
            warn(name + " could not be read: " + ex.getMessage() + ". Fix the file and run /bp reload.");
        }
        return yaml;
    }

    // ---------------------------------------------------------------- config.yml

    private Settings readSettings(FileConfiguration c) {
        Map<String, String> messages = new HashMap<>();
        Map<String, List<String>> lists = new HashMap<>();
        ConfigurationSection messageSection = c.getConfigurationSection("messages");
        if (messageSection != null) {
            for (String key : messageSection.getKeys(false)) {
                if (messageSection.isList(key)) {
                    lists.put(key, messageSection.getStringList(key));
                } else if (messageSection.isString(key)) {
                    messages.put(key, messageSection.getString(key, ""));
                }
            }
        }
        messages.putIfAbsent("prefix", "<gray>[<gold>Battle Pass</gold>]</gray> ");

        ZoneId zone = zone(c.getString("settings.timezone", ""));

        Settings.Storage storage = new Settings.Storage(
                c.getString("storage.type", "sqlite").trim().toLowerCase(Locale.ROOT),
                c.getString("storage.table-prefix", "bp_"),
                c.getString("storage.mysql.host", "localhost"),
                c.getInt("storage.mysql.port", 3306),
                c.getString("storage.mysql.database", "minecraft"),
                c.getString("storage.mysql.username", "root"),
                c.getString("storage.mysql.password", ""),
                Math.max(2, c.getInt("storage.mysql.pool-size", 6)),
                stringMap(c.getConfigurationSection("storage.mysql.properties")),
                Math.max(0, c.getInt("storage.sync-seconds", 60)),
                Math.max(0, c.getInt("storage.join-load-delay-ticks", 20)));

        Settings.Premium premium = new Settings.Premium(
                c.getString("premium.permission", "rexbattlepass.premium"),
                c.getBoolean("premium.purchase.enabled", true),
                money(c, "premium.purchase.price", "50000"),
                c.getString("premium.store-link", ""),
                Math.max(0, c.getInt("premium.extra-daily-challenges", 1)),
                Math.max(0.0D, c.getDouble("premium.xp-multiplier", 1.0D)),
                c.getStringList("premium.unlock-commands"),
                c.getBoolean("premium.broadcast-purchase", true));

        Settings.Skip skip = new Settings.Skip(
                c.getBoolean("tier-skip.enabled", true),
                money(c, "tier-skip.price-per-tier", "7500"),
                Math.max(0, c.getInt("tier-skip.max-tier", 0)));

        List<Settings.Multiplier> multipliers = new ArrayList<>();
        ConfigurationSection multSection = c.getConfigurationSection("xp.multipliers");
        if (multSection != null) {
            for (String key : multSection.getKeys(false)) {
                String permission = multSection.getString(key + ".permission");
                double value = multSection.getDouble(key + ".value", 1.0D);
                if (permission == null || permission.isBlank() || value <= 0) {
                    warn("xp.multipliers." + key + " needs a permission and a value above 0.");
                    continue;
                }
                multipliers.add(new Settings.Multiplier(permission, value));
            }
        }
        Map<ChallengeType, Settings.XpSource> sources = new EnumMap<>(ChallengeType.class);
        ConfigurationSection sourceSection = c.getConfigurationSection("xp.sources");
        if (sourceSection != null) {
            for (String key : sourceSection.getKeys(false)) {
                ChallengeType type = ChallengeType.parse(key);
                if (type == null || type == ChallengeType.CUSTOM) {
                    warn("xp.sources." + key + " is not a known activity.");
                    continue;
                }
                if (!sourceSection.getBoolean(key + ".enabled", true)) {
                    continue;
                }
                long xp = sourceSection.getLong(key + ".xp", 0L);
                if (xp <= 0) {
                    continue;
                }
                sources.put(type, new Settings.XpSource(xp, Math.max(1L, sourceSection.getLong(key + ".every", 1L)),
                        new Targets(sourceSection.getStringList(key + ".targets"))));
            }
        }
        Settings.Xp xp = new Settings.Xp(
                c.getBoolean("xp.actionbar", true),
                c.getBoolean("xp.bossbar.enabled", true),
                Math.max(1, c.getInt("xp.bossbar.seconds", 4)),
                c.getString("xp.bossbar.color", "YELLOW"),
                Math.max(0L, c.getLong("xp.daily-activity-cap", 0L)),
                List.copyOf(multipliers),
                c.getBoolean("xp.catch-up.enabled", true),
                Math.max(0, c.getInt("xp.catch-up.grace-tiers", 5)),
                Math.max(1.0D, c.getDouble("xp.catch-up.multiplier", 1.5D)),
                Map.copyOf(sources));

        Settings.AntiAbuse antiAbuse = new Settings.AntiAbuse(
                c.getBoolean("anti-abuse.ignore-placed-blocks", true),
                Math.max(1, c.getInt("anti-abuse.placed-block-memory-minutes", 180)),
                c.getBoolean("anti-abuse.count-spawner-mobs", false),
                Math.max(0, c.getInt("anti-abuse.player-kill-cooldown-seconds", 300)),
                c.getBoolean("anti-abuse.walk-on-foot-only", true),
                Math.max(0, c.getInt("anti-abuse.afk-minutes", 5)));

        ResetSchedule schedule = new ResetSchedule(zone,
                time(c.getString("challenges.daily.reset-time", "00:00"), "challenges.daily.reset-time"),
                day(c.getString("challenges.weekly.reset-day", "MONDAY")),
                time(c.getString("challenges.weekly.reset-time", "00:00"), "challenges.weekly.reset-time"));
        Settings.Challenges challengeSettings = new Settings.Challenges(
                Math.max(0, c.getInt("challenges.daily.amount", 3)),
                Math.max(0, c.getInt("challenges.weekly.amount", 4)),
                schedule,
                c.getBoolean("challenges.reroll.enabled", true),
                Math.max(0, c.getInt("challenges.reroll.per-day", 1)),
                money(c, "challenges.reroll.price", "0"),
                c.getBoolean("challenges.progress-actionbar", true));

        Set<Integer> broadcastTiers = new HashSet<>(c.getIntegerList("notifications.broadcast-tiers"));

        String overflow = c.getString("settings.full-inventory", "stash");
        return new Settings(
                zone,
                !"full".equalsIgnoreCase(c.getString("settings.number-format", "short")),
                c.getString("settings.currency-format", "${amount}"),
                c.getStringList("settings.disabled-worlds"),
                c.getBoolean("settings.ignore-creative", true),
                Math.max(1, c.getInt("settings.save-interval-minutes", 3)),
                c.getBoolean("settings.auto-claim", false),
                !"drop".equalsIgnoreCase(overflow == null ? "" : overflow.trim()),
                c.getBoolean("settings.deliver-unclaimed-after-season", true),
                c.getBoolean("settings.remind-unclaimed-on-join", true),
                storage,
                premium,
                skip,
                xp,
                antiAbuse,
                challengeSettings,
                c.getBoolean("boosters.announce", true),
                c.getBoolean("notifications.tier-up-title", true),
                Set.copyOf(broadcastTiers),
                Math.max(1, Math.min(45, c.getInt("leaderboard.size", 10))),
                Math.max(1, c.getInt("leaderboard.refresh-minutes", 5)),
                new Settings.Bar(
                        Math.max(1, c.getInt("progress-bar.length", 20)),
                        c.getString("progress-bar.symbol", "|"),
                        c.getString("progress-bar.done-color", "<gold>"),
                        c.getString("progress-bar.left-color", "<dark_gray>")),
                c.getConfigurationSection("menus") == null ? new YamlConfiguration() : c.getConfigurationSection("menus"),
                readSounds(c),
                Map.copyOf(messages),
                Map.copyOf(lists));
    }

    private BigDecimal money(FileConfiguration c, String path, String fallback) {
        Object raw = c.get(path, fallback);
        try {
            BigDecimal value = new BigDecimal(String.valueOf(raw).trim());
            return value.signum() < 0 ? BigDecimal.ZERO : value;
        } catch (NumberFormatException ex) {
            warn(path + " '" + raw + "' is not a number. Using " + fallback + ".");
            return new BigDecimal(fallback);
        }
    }

    private static Map<String, String> stringMap(ConfigurationSection section) {
        Map<String, String> out = new LinkedHashMap<>();
        if (section != null) {
            for (String key : section.getKeys(false)) {
                out.put(key, String.valueOf(section.get(key)));
            }
        }
        return out;
    }

    private Map<String, SoundSpec> readSounds(FileConfiguration config) {
        Map<String, SoundSpec> sounds = new LinkedHashMap<>();
        ConfigurationSection section = config.getConfigurationSection("sounds");
        if (section == null) {
            return sounds;
        }
        for (String key : section.getKeys(false)) {
            ConfigurationSection child = section.getConfigurationSection(key);
            if (child == null) {
                continue;
            }
            sounds.put(key.toLowerCase(Locale.ROOT), new SoundSpec(
                    child.getBoolean("enabled", false),
                    child.getString("sound", "ui.button.click"),
                    (float) child.getDouble("volume", 1.0),
                    (float) child.getDouble("pitch", 1.0)));
        }
        return Map.copyOf(sounds);
    }

    private ZoneId zone(String raw) {
        if (raw == null || raw.isBlank()) {
            return ZoneId.systemDefault();
        }
        try {
            return ZoneId.of(raw.trim());
        } catch (DateTimeException ex) {
            warn("Unknown settings.timezone '" + raw + "'. Using the server's time zone.");
            return ZoneId.systemDefault();
        }
    }

    private LocalTime time(String raw, String path) {
        try {
            return LocalTime.parse(raw == null ? "00:00" : raw.trim());
        } catch (DateTimeParseException ex) {
            warn(path + " '" + raw + "' is not a time like 06:30. Using 00:00.");
            return LocalTime.MIDNIGHT;
        }
    }

    private DayOfWeek day(String raw) {
        try {
            return DayOfWeek.valueOf(raw == null ? "MONDAY" : raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            warn("challenges.weekly.reset-day '" + raw + "' is not a day like MONDAY. Using MONDAY.");
            return DayOfWeek.MONDAY;
        }
    }

    // ---------------------------------------------------------------- seasons.yml

    private List<SeasonTemplate> readSeasons(YamlConfiguration yaml) {
        List<SeasonTemplate> out = new ArrayList<>();
        ConfigurationSection root = yaml.getConfigurationSection("seasons");
        if (root == null) {
            warn("seasons.yml has no seasons section, so no season will run.");
            return out;
        }
        for (String id : root.getKeys(false)) {
            ConfigurationSection s = root.getConfigurationSection(id);
            if (s == null) {
                continue;
            }
            String path = "seasons." + id;
            if (!id.matches("[A-Za-z0-9_\\-]{1,40}")) {
                warn(path + ": season ids may only use letters, numbers, - and _ (40 at most). Skipped.");
                continue;
            }
            LocalDateTime start = date(s.getString("start"), path + ".start");
            if (start == null) {
                warn(path + " has no valid start date like \"2027-01-01 00:00\". Skipped.");
                continue;
            }
            boolean repeat = s.getBoolean("repeat", false);
            Duration length = null;
            LocalDateTime end = null;
            if (repeat) {
                length = DurationParser.parse(s.getString("length", "30d"));
                if (length == null || length.toHours() < 1) {
                    warn(path + ".length should be a time like 30d or 4w. Using 30d.");
                    length = Duration.ofDays(30);
                }
            } else {
                end = date(s.getString("end"), path + ".end");
                if (end == null || !end.isAfter(start)) {
                    warn(path + " needs an end date after its start, or repeat: true. Skipped.");
                    continue;
                }
            }
            int tiers = Math.max(1, Math.min(1000, s.getInt("tiers", 50)));
            XpCurve curve = curve(s.getConfigurationSection("xp-curve"), tiers, path);
            Map<Integer, SeasonContent.TierRewards> rewards = new HashMap<>();
            ConfigurationSection rewardRoot = s.getConfigurationSection("rewards");
            if (rewardRoot != null) {
                for (String key : rewardRoot.getKeys(false)) {
                    int tier;
                    try {
                        tier = Integer.parseInt(key.trim());
                    } catch (NumberFormatException ex) {
                        warn(path + ".rewards." + key + " is not a tier number.");
                        continue;
                    }
                    if (tier < 1 || tier > tiers) {
                        warn(path + ".rewards." + key + " is outside tiers 1-" + tiers + ".");
                        continue;
                    }
                    ConfigurationSection t = rewardRoot.getConfigurationSection(key);
                    if (t == null) {
                        continue;
                    }
                    String tierPath = path + ".rewards." + key;
                    rewards.put(tier, new SeasonContent.TierRewards(
                            RewardReader.read(t.getConfigurationSection("free"), tierPath + ".free", this::warn),
                            RewardReader.read(t.getConfigurationSection("premium"), tierPath + ".premium", this::warn)));
                }
            }
            long bonusXp = s.getLong("bonus.xp", 0L);
            Reward bonus = RewardReader.read(s.getConfigurationSection("bonus.reward"), path + ".bonus.reward", this::warn);
            SeasonContent content = new SeasonContent(curve, rewards, bonusXp, bonus);
            out.add(new SeasonTemplate(id, s.getString("name", id), start, end, repeat, length, content));
        }
        return out;
    }

    private XpCurve curve(ConfigurationSection section, int tiers, String path) {
        if (section == null) {
            return XpCurve.linear(tiers, 1000);
        }
        XpCurve.Type type = XpCurve.Type.parse(section.getString("type", "linear"));
        long base = Math.max(1L, section.getLong("base", 1000L));
        return switch (type) {
            case LINEAR -> XpCurve.linear(tiers, base);
            case STEPPED -> XpCurve.stepped(tiers, base, section.getLong("increment", 0L), section.getLong("max", 0L));
            case CUSTOM -> {
                List<Long> costs = section.getLongList("costs");
                if (costs.isEmpty()) {
                    warn(path + ".xp-curve.costs is empty. Using " + base + " per tier.");
                    yield XpCurve.linear(tiers, base);
                }
                yield XpCurve.custom(tiers, costs);
            }
        };
    }

    private LocalDateTime date(String raw, String path) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String text = raw.trim().replace('T', ' ');
        if (text.length() == 10) {
            text = text + " 00:00";
        }
        try {
            return LocalDateTime.parse(text, DATE);
        } catch (DateTimeParseException ex) {
            warn(path + " '" + raw + "' is not a date like 2027-01-01 00:00.");
            return null;
        }
    }

    // ---------------------------------------------------------------- challenges.yml

    private List<ChallengeDefinition> readChallenges(YamlConfiguration yaml) {
        List<ChallengeDefinition> out = new ArrayList<>();
        for (ChallengePeriod period : ChallengePeriod.values()) {
            ConfigurationSection root = yaml.getConfigurationSection(period.key());
            if (root == null) {
                continue;
            }
            for (String id : root.getKeys(false)) {
                ConfigurationSection s = root.getConfigurationSection(id);
                String path = period.key() + "." + id;
                if (s == null) {
                    continue;
                }
                if (!id.matches("[A-Za-z0-9_\\-]{1,60}")) {
                    warn("challenges.yml " + path + ": ids may only use letters, numbers, - and _. Skipped.");
                    continue;
                }
                ChallengeType type = ChallengeType.parse(s.getString("type"));
                if (type == null) {
                    warn("challenges.yml " + path + " has an unknown type '" + s.getString("type") + "'. Skipped.");
                    continue;
                }
                long amount = Math.max(1L, s.getLong("amount", 1L));
                List<String> description = new ArrayList<>();
                for (String line : s.getStringList("description")) {
                    description.add(line.replace("{amount}", String.valueOf(amount)));
                }
                out.add(new ChallengeDefinition(
                        id,
                        period,
                        type,
                        new Targets(s.getStringList("targets")),
                        amount,
                        Math.max(0L, s.getLong("xp", 0L)),
                        RewardReader.read(s.getConfigurationSection("rewards"), "challenges.yml " + path + ".rewards", this::warn),
                        s.getString("name", id),
                        description,
                        s.getString("icon", "PAPER"),
                        period == ChallengePeriod.SEASON ? 1 : Math.max(0, s.getInt("weight", 10)),
                        blankToNull(s.getString("permission")),
                        s.getStringList("worlds"),
                        s.getBoolean("premium", false)));
            }
        }
        return out;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
