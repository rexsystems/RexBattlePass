package me.rexsystems.rexBattlePass.util;

import net.kyori.adventure.text.Component;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.Map;

/**
 * Sends config messages. Placeholder values are put in as they are, because every value this plugin fills in comes
 * from the config or is a number or a player name. Escape anything a player typed with {@link TextParser#escapeValue}.
 */
public final class MessageService {

    private MessageService() {
    }

    public static Component parse(String input) {
        return TextParser.parse(input);
    }

    public static Component parse(String input, Map<String, String> placeholders) {
        return TextParser.parse(fill(input, placeholders));
    }

    public static String fill(String input, Map<String, String> placeholders) {
        return TextParser.applyRaw(input, placeholders);
    }

    public static void send(CommandSender sender, String message) {
        if (sender == null || message == null || message.isBlank()) {
            return;
        }
        sender.sendMessage(parse(message));
    }

    public static void send(CommandSender sender, String message, Map<String, String> placeholders) {
        if (sender == null || message == null || message.isBlank()) {
            return;
        }
        String filled = fill(message, placeholders);
        if (sender instanceof Player player) {
            filled = PapiBridge.apply(player, filled);
        }
        sender.sendMessage(TextParser.parse(filled));
    }

    public static void actionBar(Player player, String message, Map<String, String> placeholders) {
        if (player == null || message == null || message.isBlank()) {
            return;
        }
        player.sendActionBar(parse(message, placeholders));
    }
}
