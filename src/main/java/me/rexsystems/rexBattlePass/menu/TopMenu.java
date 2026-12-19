package me.rexsystems.rexBattlePass.menu;

import me.rexsystems.rexBattlePass.RexBattlePass;
import me.rexsystems.rexBattlePass.reward.ItemFactory;
import me.rexsystems.rexBattlePass.season.Season;
import me.rexsystems.rexBattlePass.storage.TopEntry;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The season's top players, from the leaderboard cache.
 */
public final class TopMenu extends Menu {

    public TopMenu(RexBattlePass plugin, Player player) {
        super(plugin, player, "top");
        Season season = plugin.season();
        create(config.integer("rows", 4), config.string("title", "<dark_gray>Top players"),
                Map.of("season", season == null ? "" : season.name()));
    }

    @Override
    public void render() {
        Season season = plugin.season();
        if (season == null) {
            later(player::closeInventory);
            return;
        }
        clear();
        List<Integer> slots = config.slots("slots", size());
        List<TopEntry> top = plugin.leaderboard().top();
        for (int i = 0; i < Math.min(slots.size(), top.size()); i++) {
            TopEntry entry = top.get(i);
            Map<String, String> values = new HashMap<>();
            values.put("rank", String.valueOf(i + 1));
            values.put("player", entry.name() == null ? "?" : entry.name());
            values.put("xp", plugin.settings().number(entry.xp()));
            values.put("tier", String.valueOf(season.content().curve().tierFor(entry.xp())));
            ItemStack head = ItemFactory.button(Material.PLAYER_HEAD, config.string("entry.name", "#{rank} {player}"),
                    MenuConfig.expand(config.lines("entry.lore"), Map.of(), values), player, values);
            if (head != null && head.getItemMeta() instanceof SkullMeta skull) {
                skull.setOwningPlayer(Bukkit.getOfflinePlayer(entry.uuid()));
                head.setItemMeta(skull);
            }
            set(slots.get(i), head, null);
        }
        MenuConfig.Button back = config.button("back");
        if (back.shown()) {
            set(back.slot(), back.item(player, Map.of()), click -> later(() -> plugin.menus().openPass(player)));
        }
    }
}
