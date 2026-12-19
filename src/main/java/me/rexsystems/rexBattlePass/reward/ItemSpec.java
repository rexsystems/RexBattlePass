package me.rexsystems.rexBattlePass.reward;

import java.util.List;
import java.util.Map;

/**
 * An item as written in the config. Turned into a real item by {@code ItemFactory} on the server.
 *
 * @param texture base64 skin texture for PLAYER_HEAD items, as found on head sites
 */
public record ItemSpec(
        String material,
        int amount,
        String name,
        List<String> lore,
        Map<String, Integer> enchantments,
        Integer customModelData,
        boolean unbreakable,
        boolean glow,
        List<String> flags,
        String texture
) {

    public ItemSpec {
        material = material == null || material.isBlank() ? "STONE" : material.trim();
        amount = Math.max(1, Math.min(99, amount));
        lore = lore == null ? List.of() : List.copyOf(lore);
        enchantments = enchantments == null ? Map.of() : Map.copyOf(enchantments);
        flags = flags == null ? List.of() : List.copyOf(flags);
    }

    public static ItemSpec of(String material, int amount) {
        return new ItemSpec(material, amount, null, List.of(), Map.of(), null, false, false, List.of(), null);
    }

    public ItemSpec withAmount(int newAmount) {
        return new ItemSpec(material, newAmount, name, lore, enchantments, customModelData, unbreakable, glow, flags, texture);
    }
}
