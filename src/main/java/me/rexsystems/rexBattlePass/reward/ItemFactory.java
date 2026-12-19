package me.rexsystems.rexBattlePass.reward;

import com.destroystokyo.paper.profile.PlayerProfile;
import com.destroystokyo.paper.profile.ProfileProperty;
import me.rexsystems.rexBattlePass.util.MessageService;
import me.rexsystems.rexBattlePass.util.PapiBridge;
import me.rexsystems.rexBattlePass.util.TextParser;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Logger;

/**
 * Builds real items from {@link ItemSpec}s and menu buttons.
 */
public final class ItemFactory {

    private static Logger logger;

    private ItemFactory() {
    }

    public static void logger(Logger log) {
        logger = log;
    }

    public static Material material(String name) {
        if (name == null || name.isBlank()) {
            return null;
        }
        Material material = Material.matchMaterial(name.trim());
        return material == null || material.isAir() || !material.isItem() ? null : material;
    }

    /**
     * Builds a reward item. Placeholders in name and lore are filled; returns null for an unknown material.
     */
    public static ItemStack build(ItemSpec spec, Player viewer, Map<String, String> values) {
        Material material = material(spec.material());
        if (material == null) {
            if (logger != null) {
                logger.warning("Unknown item material '" + spec.material() + "' in a reward. It was skipped.");
            }
            return null;
        }
        ItemStack item = new ItemStack(material, spec.amount());
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return item;
        }
        if (spec.name() != null && !spec.name().isBlank()) {
            meta.displayName(text(spec.name(), viewer, values));
        }
        if (!spec.lore().isEmpty()) {
            List<Component> lore = new ArrayList<>();
            for (String line : spec.lore()) {
                lore.add(text(line, viewer, values));
            }
            meta.lore(lore);
        }
        for (Map.Entry<String, Integer> entry : spec.enchantments().entrySet()) {
            Enchantment enchantment = enchantment(entry.getKey());
            if (enchantment == null) {
                if (logger != null) {
                    logger.warning("Unknown enchantment '" + entry.getKey() + "' in a reward item. It was skipped.");
                }
                continue;
            }
            if (meta instanceof EnchantmentStorageMeta book) {
                book.addStoredEnchant(enchantment, entry.getValue(), true);
            } else {
                meta.addEnchant(enchantment, entry.getValue(), true);
            }
        }
        if (spec.customModelData() != null) {
            meta.setCustomModelData(spec.customModelData());
        }
        if (spec.unbreakable()) {
            meta.setUnbreakable(true);
        }
        if (spec.glow()) {
            meta.setEnchantmentGlintOverride(true);
        }
        for (String flag : spec.flags()) {
            try {
                meta.addItemFlags(ItemFlag.valueOf(flag.trim().toUpperCase(Locale.ROOT)));
            } catch (IllegalArgumentException ignored) {
                // Flags differ between versions; unknown ones are skipped.
            }
        }
        if (spec.texture() != null && !spec.texture().isBlank() && meta instanceof SkullMeta skull) {
            applyTexture(skull, spec.texture().trim());
        }
        item.setItemMeta(meta);
        return item;
    }

    /**
     * Builds a menu item: name and lore text, flags hidden, never italic.
     */
    public static ItemStack button(Material material, String name, List<String> lore, Player viewer,
                                   Map<String, String> values) {
        if (material == null) {
            return null;
        }
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(text(name == null ? " " : name, viewer, values));
            List<Component> lines = new ArrayList<>();
            if (lore != null) {
                for (String line : lore) {
                    lines.add(text(line, viewer, values));
                }
            }
            meta.lore(lines);
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ENCHANTS, ItemFlag.HIDE_UNBREAKABLE);
            item.setItemMeta(meta);
        }
        return item;
    }

    /**
     * Turns a reward item into a menu icon with new name and lore, keeping its look (enchant glint, head skin,
     * custom model).
     */
    public static ItemStack relabel(ItemStack base, String name, List<String> lore, Player viewer,
                                    Map<String, String> values) {
        ItemStack item = base.clone();
        item.setAmount(Math.max(1, Math.min(base.getAmount(), item.getMaxStackSize())));
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(text(name, viewer, values));
            List<Component> lines = new ArrayList<>();
            for (String line : lore) {
                lines.add(text(line, viewer, values));
            }
            meta.lore(lines);
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ENCHANTS, ItemFlag.HIDE_UNBREAKABLE);
            item.setItemMeta(meta);
        }
        return item;
    }

    public static void glow(ItemStack item, boolean glow) {
        if (item == null) {
            return;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setEnchantmentGlintOverride(glow ? Boolean.TRUE : null);
            item.setItemMeta(meta);
        }
    }

    public static Component text(String raw, Player viewer, Map<String, String> values) {
        String filled = TextParser.applyRaw(raw == null ? "" : raw, values);
        if (viewer != null) {
            filled = PapiBridge.apply(viewer, filled);
        }
        return MessageService.parse(filled).decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }

    /**
     * @return a readable name for a material, like "Golden Apple".
     */
    public static String pretty(String materialName) {
        String raw = materialName == null ? "" : materialName.trim().toLowerCase(Locale.ROOT);
        int colon = raw.indexOf(':');
        if (colon >= 0) {
            raw = raw.substring(colon + 1);
        }
        StringBuilder out = new StringBuilder();
        for (String word : raw.split("_")) {
            if (word.isEmpty()) {
                continue;
            }
            if (!out.isEmpty()) {
                out.append(' ');
            }
            out.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
        }
        return out.toString();
    }

    private static Enchantment enchantment(String key) {
        String full = key.contains(":") ? key : "minecraft:" + key;
        NamespacedKey namespaced = NamespacedKey.fromString(full.toLowerCase(Locale.ROOT));
        return namespaced == null ? null : Registry.ENCHANTMENT.get(namespaced);
    }

    private static void applyTexture(SkullMeta skull, String texture) {
        try {
            UUID id = UUID.nameUUIDFromBytes(texture.getBytes(StandardCharsets.UTF_8));
            PlayerProfile profile = Bukkit.createProfile(id, "rbp");
            profile.setProperty(new ProfileProperty("textures", texture));
            skull.setPlayerProfile(profile);
        } catch (Exception ex) {
            if (logger != null) {
                logger.warning("Could not apply a head texture: " + ex.getMessage());
            }
        }
    }
}
