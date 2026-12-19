package me.rexsystems.rexBattlePass.util;

import me.clip.placeholderapi.PlaceholderAPI;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

/**
 * Fills PlaceholderAPI placeholders in config text when PlaceholderAPI is installed. Kept in its own class so the
 * plugin loads fine without it.
 */
public final class PapiBridge {

    private static Boolean present;

    private PapiBridge() {
    }

    public static boolean present() {
        if (present == null) {
            present = Bukkit.getPluginManager().getPlugin("PlaceholderAPI") != null;
        }
        return present;
    }

    public static void reset() {
        present = null;
    }

    public static String apply(Player player, String text) {
        if (text == null || player == null || !present() || text.indexOf('%') < 0) {
            return text;
        }
        try {
            return Inner.apply(player, text);
        } catch (Throwable ignored) {
            return text;
        }
    }

    private static final class Inner {
        static String apply(Player player, String text) {
            return PlaceholderAPI.setPlaceholders(player, text);
        }
    }
}
