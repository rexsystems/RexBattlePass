package me.rexsystems.rexBattlePass.config;

import me.rexsystems.rexBattlePass.challenge.ChallengeDefinition;
import me.rexsystems.rexBattlePass.challenge.ChallengePeriod;
import me.rexsystems.rexBattlePass.challenge.ChallengeType;
import me.rexsystems.rexBattlePass.challenge.Targets;
import me.rexsystems.rexBattlePass.reward.Reward;
import me.rexsystems.rexBattlePass.season.SeasonContent;
import me.rexsystems.rexBattlePass.season.SeasonTemplate;
import me.rexsystems.rexBattlePass.season.XpCurve;
import me.rexsystems.rexBattlePass.util.DurationParser;
import org.bukkit.configuration.ConfigurationSection;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Reads seasons.yml and challenges.yml. Mistakes go to {@code warn} and the bad entry is skipped.
 */
public final class ContentReader {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final Consumer<String> warn;

    public ContentReader(Consumer<String> warn) {
        this.warn = warn;
    }

    private void warn(String message) {
        warn.accept(message);
    }

    // ---------------------------------------------------------------- seasons.yml

    public List<SeasonTemplate> seasons(ConfigurationSection yaml) {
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

    public List<ChallengeDefinition> challenges(ConfigurationSection yaml) {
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
