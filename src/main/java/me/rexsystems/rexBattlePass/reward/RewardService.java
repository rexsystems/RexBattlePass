package me.rexsystems.rexBattlePass.reward;

import me.rexsystems.rexBattlePass.RexBattlePass;
import me.rexsystems.rexBattlePass.config.Settings;
import me.rexsystems.rexBattlePass.util.MessageService;
import me.rexsystems.rexBattlePass.util.SchedulerUtils;
import me.rexsystems.rexBattlePass.util.TextParser;
import me.rexsystems.rexBattlePass.util.VaultHook;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Hands out rewards: items into the inventory (or the stash when full), money, console commands and messages.
 */
public final class RewardService {

    private final RexBattlePass plugin;

    public RewardService(RexBattlePass plugin) {
        this.plugin = plugin;
    }

    private Settings settings() {
        return plugin.settings();
    }

    /**
     * Gives a reward to an online player. Must run on the player's thread.
     */
    public void give(Player player, Reward reward, Map<String, String> values) {
        if (reward == null || reward.empty()) {
            return;
        }
        Map<String, String> filled = withPlayer(values, player.getName(), player.getUniqueId());
        List<ItemStack> items = new ArrayList<>();
        for (ItemSpec spec : reward.items()) {
            ItemStack item = ItemFactory.build(spec, player, filled);
            if (item != null) {
                items.add(item);
            }
        }
        if (!items.isEmpty()) {
            Collection<ItemStack> leftover = player.getInventory().addItem(items.toArray(new ItemStack[0])).values();
            overflow(player, leftover);
        }
        if (reward.money().signum() > 0) {
            BigDecimalDeposit.deposit(plugin, player, reward);
        }
        runCommands(reward.commands(), filled);
        for (String line : reward.messages()) {
            MessageService.send(player, TextParser.applyRaw(line.replace("<prefix>", settings().message("prefix")), filled));
        }
    }

    /**
     * Gives a reward to a player who isn't here: items go to their stash, money and commands run as usual.
     */
    public void giveOffline(UUID uuid, String name, Reward reward, Map<String, String> values) {
        if (reward == null || reward.empty()) {
            return;
        }
        Map<String, String> filled = withPlayer(values, name, uuid);
        List<byte[]> stash = new ArrayList<>();
        for (ItemSpec spec : reward.items()) {
            ItemStack item = ItemFactory.build(spec, null, filled);
            if (item != null) {
                stash.add(item.serializeAsBytes());
            }
        }
        if (!stash.isEmpty()) {
            plugin.database().execute(storage -> storage.addStash(uuid, stash, System.currentTimeMillis()))
                    .exceptionally(failure -> {
                        plugin.database().log("stashing reward items for " + name, failure);
                        return null;
                    });
        }
        if (reward.money().signum() > 0) {
            OfflinePlayer offline = Bukkit.getOfflinePlayer(uuid);
            SchedulerUtils.runSync(plugin, () -> {
                if (!VaultHook.deposit(offline, reward.money())) {
                    plugin.getLogger().warning("Could not pay " + reward.money() + " to " + name + " (no Vault economy?).");
                }
            });
        }
        runCommands(reward.commands(), filled);
    }

    /**
     * Puts items that didn't fit into the stash, or drops them, as config.yml says. Must run on the player's thread.
     */
    public void overflow(Player player, Collection<ItemStack> leftover) {
        if (leftover == null || leftover.isEmpty()) {
            return;
        }
        int count = 0;
        for (ItemStack item : leftover) {
            count += item.getAmount();
        }
        Map<String, String> values = Map.of("count", String.valueOf(count));
        if (settings().stashOverflow()) {
            List<byte[]> bytes = new ArrayList<>();
            for (ItemStack item : leftover) {
                bytes.add(item.serializeAsBytes());
            }
            UUID uuid = player.getUniqueId();
            plugin.database().execute(storage -> storage.addStash(uuid, bytes, System.currentTimeMillis()))
                    .whenComplete((ok, failure) -> {
                        if (failure != null) {
                            plugin.database().log("stashing items for " + player.getName(), failure);
                            // The items must not vanish: drop them instead.
                            SchedulerUtils.runForPlayer(plugin, player, () -> drop(player, leftover));
                        }
                    });
            MessageService.send(player, settings().prefixed("stash-added"), values);
        } else {
            drop(player, leftover);
            MessageService.send(player, settings().prefixed("stash-dropped"), values);
        }
    }

    private void drop(Player player, Collection<ItemStack> items) {
        Location location = player.getLocation();
        for (ItemStack item : items) {
            player.getWorld().dropItemNaturally(location, item);
        }
    }

    public void runCommands(List<String> commands, Map<String, String> values) {
        if (commands == null || commands.isEmpty()) {
            return;
        }
        List<String> filled = new ArrayList<>();
        for (String command : commands) {
            String line = TextParser.applyRaw(command, values).trim();
            if (line.startsWith("/")) {
                line = line.substring(1);
            }
            if (!line.isEmpty()) {
                filled.add(line);
            }
        }
        // Console commands must run on the global thread on Folia.
        SchedulerUtils.runSync(plugin, () -> {
            for (String line : filled) {
                try {
                    Bukkit.dispatchCommand(Bukkit.getConsoleSender(), line);
                } catch (Exception ex) {
                    plugin.getLogger().warning("Reward command failed: /" + line + " (" + ex.getMessage() + ")");
                }
            }
        });
    }

    private static Map<String, String> withPlayer(Map<String, String> values, String name, UUID uuid) {
        Map<String, String> out = new HashMap<>(values == null ? Map.of() : values);
        out.put("player", name == null ? "" : name);
        out.put("uuid", uuid.toString());
        return out;
    }

    /**
     * Vault calls are kept on the global thread, because many economy plugins aren't thread safe.
     */
    private static final class BigDecimalDeposit {
        private BigDecimalDeposit() {
        }

        static void deposit(RexBattlePass plugin, Player player, Reward reward) {
            SchedulerUtils.runSync(plugin, () -> {
                if (!VaultHook.deposit(player, reward.money())) {
                    plugin.getLogger().warning("Could not pay " + reward.money() + " to " + player.getName()
                            + " (no Vault economy?).");
                }
            });
        }
    }

    /**
     * Menu lines describing a reward: its display lines, or its items and money.
     */
    public List<String> describe(Reward reward) {
        if (!reward.display().isEmpty()) {
            return reward.display();
        }
        List<String> lines = new ArrayList<>();
        for (ItemSpec item : reward.items()) {
            String name = item.name() != null && !item.name().isBlank() ? item.name() : "<white>" + ItemFactory.pretty(item.material());
            lines.add("<gray>" + item.amount() + "x " + name);
        }
        if (reward.money().signum() > 0) {
            lines.add("<gold>" + settings().money(reward.money()));
        }
        return lines;
    }
}
