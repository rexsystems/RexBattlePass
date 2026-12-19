package me.rexsystems.rexBattlePass.xp;

import me.rexsystems.rexBattlePass.RexBattlePass;
import me.rexsystems.rexBattlePass.util.MessageService;
import me.rexsystems.rexBattlePass.util.Numbers;
import me.rexsystems.rexBattlePass.util.TimeFormat;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;

/**
 * The server-wide XP booster. Kept in booster.yml so a restart doesn't end a double XP weekend.
 */
public final class Boosters {

    private final RexBattlePass plugin;
    private final File file;
    private volatile Booster current;

    public Boosters(RexBattlePass plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "booster.yml");
    }

    public void load() {
        if (!file.exists()) {
            return;
        }
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        double multiplier = yaml.getDouble("multiplier", 0.0D);
        long ends = yaml.getLong("ends-at", 0L);
        if (multiplier > 0 && ends > System.currentTimeMillis()) {
            current = new Booster(multiplier, Instant.ofEpochMilli(ends), yaml.getString("started-by", "?"));
        }
    }

    /**
     * @return the running booster, or null.
     */
    public Booster active() {
        Booster booster = current;
        return booster != null && booster.active(Instant.now()) ? booster : null;
    }

    public double multiplier() {
        Booster booster = active();
        return booster == null ? 1.0D : booster.multiplier();
    }

    public void start(double multiplier, Duration duration, String by) {
        current = new Booster(multiplier, Instant.now().plus(duration), by);
        save();
        if (plugin.settings().announceBoosters()) {
            broadcast("booster-started", Map.of("multiplier", Numbers.multiplier(multiplier),
                    "time", TimeFormat.format(duration)));
        }
    }

    public void stop() {
        boolean was = active() != null;
        current = null;
        save();
        if (was && plugin.settings().announceBoosters()) {
            broadcast("booster-ended", Map.of());
        }
    }

    /**
     * Ends a booster whose time ran out. Runs every minute.
     */
    public void tick() {
        Booster booster = current;
        if (booster != null && !booster.active(Instant.now())) {
            current = null;
            save();
            if (plugin.settings().announceBoosters()) {
                broadcast("booster-ended", Map.of());
            }
        }
    }

    private void broadcast(String key, Map<String, String> values) {
        String message = plugin.settings().prefixed(key);
        Bukkit.getOnlinePlayers().forEach(player -> MessageService.send(player, message, values));
        MessageService.send(Bukkit.getConsoleSender(), message, values);
    }

    private void save() {
        Booster booster = current;
        YamlConfiguration yaml = new YamlConfiguration();
        if (booster != null) {
            yaml.set("multiplier", booster.multiplier());
            yaml.set("ends-at", booster.endsAt().toEpochMilli());
            yaml.set("started-by", booster.startedBy());
        }
        try {
            yaml.save(file);
        } catch (IOException ex) {
            plugin.getLogger().warning("Could not save booster.yml: " + ex.getMessage());
        }
    }
}
