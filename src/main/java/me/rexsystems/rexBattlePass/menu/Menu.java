package me.rexsystems.rexBattlePass.menu;

import me.rexsystems.rexBattlePass.RexBattlePass;
import me.rexsystems.rexBattlePass.reward.ItemFactory;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

/**
 * A chest menu for one player. Each slot can carry a click action; {@link #render()} fills the slots and can run
 * again to update the open menu in place.
 */
public abstract class Menu implements InventoryHolder {

    protected final RexBattlePass plugin;
    protected final Player player;
    protected final MenuConfig config;
    private final Map<Integer, Consumer<ClickType>> actions = new HashMap<>();
    private Inventory inventory;

    protected Menu(RexBattlePass plugin, Player player, String section) {
        this.plugin = plugin;
        this.player = player;
        this.config = new MenuConfig(plugin.settings().menus(), section);
    }

    protected void create(int rows, String title, Map<String, String> values) {
        int size = Math.max(1, Math.min(6, rows)) * 9;
        inventory = Bukkit.createInventory(this, size, ItemFactory.text(title, player, values));
    }

    public abstract void render();

    protected void clear() {
        actions.clear();
        inventory.clear();
        ItemStack filler = config.filler(player);
        if (filler != null) {
            for (int slot = 0; slot < inventory.getSize(); slot++) {
                inventory.setItem(slot, filler);
            }
        }
    }

    protected void set(int slot, ItemStack item, Consumer<ClickType> action) {
        if (slot < 0 || slot >= inventory.getSize() || item == null) {
            return;
        }
        inventory.setItem(slot, item);
        if (action != null) {
            actions.put(slot, action);
        } else {
            actions.remove(slot);
        }
    }

    protected int size() {
        return inventory.getSize();
    }

    public Player viewer() {
        return player;
    }

    public void click(int slot, ClickType type) {
        Consumer<ClickType> action = actions.get(slot);
        if (action != null) {
            action.accept(type);
        }
    }

    public void open() {
        render();
        player.openInventory(inventory);
    }

    /**
     * Runs on the player's next tick: opening or closing a window inside a click event isn't safe.
     */
    protected void later(Runnable task) {
        plugin.menus().later(player, task);
    }

    @Override
    public @NotNull Inventory getInventory() {
        return inventory;
    }
}
