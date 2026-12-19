package me.rexsystems.rexBattlePass.config;

import me.rexsystems.rexBattlePass.reward.ItemSpec;
import me.rexsystems.rexBattlePass.reward.Reward;
import org.bukkit.configuration.ConfigurationSection;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Reads rewards and items from the YAML files. Problems are reported through {@code warn} and the bad part is skipped,
 * so one typo doesn't take a whole season down.
 */
public final class RewardReader {

    private RewardReader() {
    }

    public static Reward read(ConfigurationSection section, String path, Consumer<String> warn) {
        if (section == null) {
            return Reward.NONE;
        }
        BigDecimal money = BigDecimal.ZERO;
        Object raw = section.get("money");
        if (raw != null) {
            try {
                money = new BigDecimal(raw.toString().trim());
            } catch (NumberFormatException ex) {
                warn.accept(path + ".money '" + raw + "' is not a number.");
            }
        }
        List<ItemSpec> items = new ArrayList<>();
        List<?> rawItems = section.getList("items");
        if (rawItems != null) {
            int index = 0;
            for (Object entry : rawItems) {
                ItemSpec spec = item(toMap(entry), path + ".items[" + index + "]", warn);
                if (spec != null) {
                    items.add(spec);
                }
                index++;
            }
        }
        ItemSpec icon = null;
        if (section.isConfigurationSection("icon")) {
            icon = item(toMap(section.getConfigurationSection("icon")), path + ".icon", warn);
        } else if (section.isString("icon")) {
            icon = ItemSpec.of(section.getString("icon"), 1);
        }
        return new Reward(items, section.getStringList("commands"), money, section.getStringList("messages"),
                section.getStringList("display"), icon);
    }

    public static ItemSpec item(Map<String, Object> map, String path, Consumer<String> warn) {
        if (map == null || map.isEmpty()) {
            return null;
        }
        Object material = map.get("material");
        if (material == null || material.toString().isBlank()) {
            warn.accept(path + " has no material.");
            return null;
        }
        Map<String, Integer> enchantments = new LinkedHashMap<>();
        Map<String, Object> rawEnchants = toMap(map.get("enchantments"));
        for (Map.Entry<String, Object> entry : rawEnchants.entrySet()) {
            Integer level = intValue(entry.getValue());
            if (level == null) {
                warn.accept(path + ".enchantments." + entry.getKey() + " needs a level number.");
                continue;
            }
            enchantments.put(entry.getKey().toLowerCase(Locale.ROOT), level);
        }
        return new ItemSpec(
                material.toString(),
                orDefault(intValue(map.get("amount")), 1),
                string(map.get("name")),
                strings(map.get("lore")),
                enchantments,
                intValue(map.get("custom-model-data")),
                bool(map.get("unbreakable")),
                bool(map.get("glow")),
                strings(map.get("flags")),
                string(map.get("texture")));
    }

    /**
     * Turns a YAML node (a map or a config section) into a plain map with nested sections turned into maps too.
     */
    public static Map<String, Object> toMap(Object node) {
        Map<String, Object> out = new LinkedHashMap<>();
        if (node instanceof ConfigurationSection section) {
            for (String key : section.getKeys(false)) {
                Object value = section.get(key);
                out.put(key, value instanceof ConfigurationSection child ? toMap(child) : value);
            }
        } else if (node instanceof Map<?, ?> map) {
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                Object value = entry.getValue();
                out.put(String.valueOf(entry.getKey()),
                        value instanceof Map<?, ?> || value instanceof ConfigurationSection ? toMap(value) : value);
            }
        }
        return out;
    }

    private static int orDefault(Integer value, int fallback) {
        return value == null ? fallback : value;
    }

    private static Integer intValue(Object value) {
        if (value instanceof Number number) {
            return number.intValue();
        }
        if (value != null) {
            try {
                return Integer.parseInt(value.toString().trim());
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    private static boolean bool(Object value) {
        return value instanceof Boolean b ? b : value != null && Boolean.parseBoolean(value.toString());
    }

    private static String string(Object value) {
        return value == null ? null : value.toString();
    }

    private static List<String> strings(Object value) {
        List<String> out = new ArrayList<>();
        if (value instanceof List<?> list) {
            for (Object line : list) {
                out.add(String.valueOf(line));
            }
        } else if (value != null) {
            out.add(value.toString());
        }
        return out;
    }
}
