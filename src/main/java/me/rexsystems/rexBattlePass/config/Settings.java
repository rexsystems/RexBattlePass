package me.rexsystems.rexBattlePass.config;

import me.rexsystems.rexBattlePass.challenge.ChallengeType;
import me.rexsystems.rexBattlePass.challenge.ResetSchedule;
import me.rexsystems.rexBattlePass.challenge.Targets;
import me.rexsystems.rexBattlePass.util.Money;
import me.rexsystems.rexBattlePass.util.Numbers;
import me.rexsystems.rexBattlePass.util.ProgressBar;
import org.bukkit.configuration.ConfigurationSection;

import java.math.BigDecimal;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Everything read from config.yml, apart from the menus, which read their own section when opened.
 */
public record Settings(
        ZoneId zone,
        boolean compactNumbers,
        String currencyFormat,
        List<String> disabledWorlds,
        boolean ignoreCreative,
        int saveIntervalMinutes,
        boolean autoClaim,
        boolean stashOverflow,
        boolean deliverLeftovers,
        boolean remindOnJoin,
        Storage storage,
        Premium premium,
        Skip skip,
        Xp xp,
        AntiAbuse antiAbuse,
        Challenges challenges,
        boolean announceBoosters,
        boolean tierUpTitle,
        Set<Integer> broadcastTiers,
        int leaderboardSize,
        int leaderboardRefreshMinutes,
        Bar bar,
        ConfigurationSection menus,
        Map<String, SoundSpec> sounds,
        Map<String, String> messages,
        Map<String, List<String>> messageLists
) {

    public record Storage(String type, String tablePrefix, String host, int port, String database, String username,
                          String password, int poolSize, Map<String, String> properties, int syncSeconds,
                          int joinDelayTicks) {
        public boolean mysql() {
            return type.equalsIgnoreCase("mysql") || type.equalsIgnoreCase("mariadb");
        }
    }

    public record Premium(String permission, boolean purchaseEnabled, BigDecimal price, String storeLink,
                          int extraDailyChallenges, double xpMultiplier, List<String> unlockCommands,
                          boolean broadcastPurchase) {
    }

    public record Skip(boolean enabled, BigDecimal pricePerTier, int maxTier) {
    }

    public record Multiplier(String permission, double value) {
    }

    public record XpSource(long xp, long every, Targets targets) {
    }

    public record Xp(boolean actionbar, boolean bossbar, int bossbarSeconds, String bossbarColor, long dailyCap,
                     List<Multiplier> multipliers, boolean catchUp, int catchUpGrace, double catchUpMultiplier,
                     Map<ChallengeType, XpSource> sources) {
    }

    public record AntiAbuse(boolean ignorePlacedBlocks, int placedMemoryMinutes, boolean countSpawnerMobs,
                            int playerKillCooldownSeconds, boolean walkOnFootOnly, int afkMinutes) {
    }

    public record Challenges(int dailyAmount, int weeklyAmount, ResetSchedule schedule, boolean rerollEnabled,
                             int rerollsPerDay, BigDecimal rerollPrice, boolean progressActionbar) {
    }

    public record Bar(int length, String symbol, String doneColor, String leftColor) {
    }

    public String message(String key) {
        return messages.getOrDefault(key, "");
    }

    public String prefixed(String key) {
        return message(key).replace("<prefix>", message("prefix"));
    }

    public List<String> lines(String key) {
        List<String> lines = messageLists.get(key);
        if (lines == null) {
            String single = messages.get(key);
            return single == null ? List.of() : List.of(single);
        }
        return lines;
    }

    public SoundSpec sound(String key) {
        return sounds.get(key.toLowerCase(Locale.ROOT));
    }

    public String money(BigDecimal amount) {
        return currencyFormat.replace("{amount}", Money.format(amount, compactNumbers));
    }

    public String number(long value) {
        return Numbers.format(value, compactNumbers);
    }

    public String bar(long progress, long goal) {
        return ProgressBar.render(progress, goal, bar.length(), bar.symbol(), bar.doneColor(), bar.leftColor());
    }

    public boolean worldDisabled(String world) {
        for (String name : disabledWorlds) {
            if (name.equalsIgnoreCase(world)) {
                return true;
            }
        }
        return false;
    }
}
