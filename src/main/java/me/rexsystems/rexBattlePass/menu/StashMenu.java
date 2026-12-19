package me.rexsystems.rexBattlePass.menu;

import me.rexsystems.rexBattlePass.RexBattlePass;
import me.rexsystems.rexBattlePass.reward.ItemFactory;
import me.rexsystems.rexBattlePass.storage.StashEntry;
import me.rexsystems.rexBattlePass.util.MessageService;
import me.rexsystems.rexBattlePass.util.SchedulerUtils;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Reward items that didn't fit in the inventory. Each item is taken out of the database before it is handed over,
 * so it can't be taken twice.
 */
public final class StashMenu extends Menu {

    private List<StashEntry> entries = null;
    private final Set<Long> taking = new HashSet<>();

    public StashMenu(RexBattlePass plugin, Player player) {
        super(plugin, player, "stash");
        create(config.integer("rows", 6), config.string("title", "<dark_gray>Reward stash"), Map.of());
        load();
    }

    private int capacity() {
        return Math.max(9, size() - 9);
    }

    private void load() {
        UUID uuid = player.getUniqueId();
        int limit = capacity();
        plugin.database().read(storage -> storage.stash(uuid, limit)).whenComplete((list, failure) -> {
            if (failure != null) {
                plugin.database().log("reading the stash of " + player.getName(), failure);
                return;
            }
            SchedulerUtils.runForPlayer(plugin, player, () -> {
                entries = list;
                if (player.getOpenInventory().getTopInventory().getHolder(false) == this) {
                    render();
                }
            });
        });
    }

    @Override
    public void render() {
        clear();
        MenuConfig.Button back = config.button("back");
        if (back.shown()) {
            set(back.slot(), back.item(player, Map.of()), click -> later(() -> plugin.menus().openPass(player)));
        }
        if (entries == null) {
            return;
        }
        if (entries.isEmpty()) {
            MessageService.send(player, plugin.settings().prefixed("stash-empty"));
            return;
        }
        int slot = 0;
        for (StashEntry entry : entries) {
            if (slot >= capacity()) {
                break;
            }
            ItemStack item;
            try {
                item = ItemStack.deserializeBytes(entry.item());
            } catch (Exception ex) {
                plugin.getLogger().warning("A stashed item of " + player.getName() + " could not be read and was skipped.");
                continue;
            }
            ItemStack shown = item.clone();
            ItemMeta meta = shown.getItemMeta();
            if (meta != null) {
                List<Component> lore = meta.lore() == null ? new ArrayList<>() : new ArrayList<>(meta.lore());
                for (String line : config.lines("hint")) {
                    lore.add(ItemFactory.text(line, player, Map.of()));
                }
                meta.lore(lore);
                shown.setItemMeta(meta);
            }
            set(slot++, shown, click -> take(entry, item));
        }
    }

    private void take(StashEntry entry, ItemStack item) {
        if (taking.contains(entry.id())) {
            return;
        }
        if (player.getInventory().firstEmpty() < 0) {
            MessageService.send(player, plugin.settings().prefixed("stash-full-inventory"));
            plugin.service().sound(player, "error");
            return;
        }
        taking.add(entry.id());
        UUID uuid = player.getUniqueId();
        plugin.database().write(storage -> storage.takeStash(entry.id(), uuid)).whenComplete((taken, failure) ->
                SchedulerUtils.runForPlayerOrElse(plugin, player, () -> {
                    taking.remove(entry.id());
                    if (failure != null) {
                        plugin.database().log("taking a stashed item for " + player.getName(), failure);
                        return;
                    }
                    if (Boolean.TRUE.equals(taken)) {
                        plugin.rewards().overflow(player, player.getInventory().addItem(item).values());
                        plugin.service().sound(player, "claim");
                    }
                    entries = null;
                    load();
                }, () -> {
                    // The player left before getting the item: put it back.
                    if (failure == null && Boolean.TRUE.equals(taken)) {
                        plugin.database().execute(storage -> storage.addStash(uuid, List.of(entry.item()), entry.created()));
                    }
                }));
    }
}
