package me.rexsystems.rexBattlePass.menu;

import me.rexsystems.rexBattlePass.reward.ItemFactory;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Reads one menu's section of config.yml.
 */
public final class MenuConfig {

    public record Button(int slot, Material material, String name, List<String> lore) {
        public boolean shown() {
            return slot >= 0 && material != null;
        }

        public ItemStack item(Player viewer, Map<String, String> values) {
            return ItemFactory.button(material, name, MenuConfig.expand(lore, Map.of(), values), viewer, values);
        }
    }

    private final ConfigurationSection section;

    public MenuConfig(ConfigurationSection menus, String name) {
        ConfigurationSection found = menus == null ? null : menus.getConfigurationSection(name);
        this.section = found == null ? new YamlConfiguration() : found;
    }

    public String string(String path, String fallback) {
        return section.getString(path, fallback);
    }

    public List<String> lines(String path) {
        return section.getStringList(path);
    }

    public int integer(String path, int fallback) {
        return section.getInt(path, fallback);
    }

    public boolean bool(String path, boolean fallback) {
        return section.getBoolean(path, fallback);
    }

    public List<Integer> slots(String path, int size) {
        List<Integer> out = new ArrayList<>();
        for (Integer slot : section.getIntegerList(path)) {
            if (slot != null && slot >= 0 && slot < size && !out.contains(slot)) {
                out.add(slot);
            }
        }
        return out;
    }

    public Material material(String path, String fallback) {
        String raw = section.getString(path, fallback);
        return raw == null || raw.isBlank() ? null : ItemFactory.material(raw);
    }

    public Button button(String path) {
        if (!section.isConfigurationSection(path)) {
            return new Button(-1, null, "", List.of());
        }
        return new Button(
                section.getInt(path + ".slot", -1),
                material(path + ".material", "STONE"),
                section.getString(path + ".name", " "),
                section.getStringList(path + ".lore"));
    }

    public ItemStack filler(Player viewer) {
        Material material = material("filler", "");
        return material == null ? null : ItemFactory.button(material, " ", List.of(), viewer, Map.of());
    }

    /**
     * Fills a lore template. A line that is only {@code {key}} for a key in {@code multi} becomes those lines; a line
     * that is only a placeholder and comes out empty is left out, so optional lines leave no gaps.
     */
    public static List<String> expand(List<String> template, Map<String, List<String>> multi, Map<String, String> values) {
        List<String> out = new ArrayList<>();
        for (String line : template) {
            String trimmed = line.trim();
            boolean single = trimmed.startsWith("{") && trimmed.endsWith("}") && trimmed.indexOf('}') == trimmed.length() - 1;
            if (single) {
                String key = trimmed.substring(1, trimmed.length() - 1);
                List<String> many = multi.get(key);
                if (many != null) {
                    for (String part : many) {
                        out.add(me.rexsystems.rexBattlePass.util.TextParser.applyRaw(part, values));
                    }
                    continue;
                }
                String filled = me.rexsystems.rexBattlePass.util.TextParser.applyRaw(line, values);
                if (filled.isBlank()) {
                    continue;
                }
                out.add(filled);
                continue;
            }
            out.add(line);
        }
        return out;
    }
}
