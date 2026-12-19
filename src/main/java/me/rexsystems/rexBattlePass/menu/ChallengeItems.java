package me.rexsystems.rexBattlePass.menu;

import me.rexsystems.rexBattlePass.RexBattlePass;
import me.rexsystems.rexBattlePass.challenge.ActiveChallenge;
import me.rexsystems.rexBattlePass.challenge.ChallengeDefinition;
import me.rexsystems.rexBattlePass.challenge.ChallengePeriod;
import me.rexsystems.rexBattlePass.player.PassData;
import me.rexsystems.rexBattlePass.reward.ItemFactory;
import me.rexsystems.rexBattlePass.util.TextParser;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * How a challenge looks in the challenge menus. Uses the {@code menus.challenges.challenge} section.
 */
final class ChallengeItems {

    private ChallengeItems() {
    }

    static ItemStack build(RexBattlePass plugin, Player player, PassData data, ChallengePeriod period,
                           ChallengeDefinition def, ActiveChallenge active) {
        MenuConfig config = new MenuConfig(plugin.settings().menus(), "challenges");
        boolean allowed = plugin.challenges().allowed(player, data, def);
        String state = active.completed() ? "done" : allowed ? "open" : "locked";
        Map<String, String> values = new HashMap<>();
        values.put("name", def.name());
        values.put("progress", plugin.settings().number(active.progress()));
        values.put("goal", plugin.settings().number(def.amount()));
        values.put("percent", String.valueOf(me.rexsystems.rexBattlePass.util.ProgressBar.percent(active.progress(), def.amount())));
        values.put("bar", plugin.settings().bar(active.progress(), def.amount()));
        values.put("xp", plugin.settings().number(def.xp()));
        values.put("reroll_price", plugin.challenges().rerollPrice());
        List<String> status = new ArrayList<>();
        status.add(TextParser.applyRaw(config.string("challenge.status-" + state, ""), values));
        if (period == ChallengePeriod.DAILY && "open".equals(state) && plugin.challenges().canReroll(player, data)) {
            status.add(TextParser.applyRaw(config.string("challenge.status-open-reroll", ""), values));
        }
        List<String> extra = def.reward().empty() ? List.of() : plugin.rewards().describe(def.reward());
        List<String> lore = MenuConfig.expand(config.lines("challenge.lore"),
                Map.of("description", def.description(), "extra", extra, "status", status), values);
        Material material = ItemFactory.material(def.icon());
        if (active.completed()) {
            Material done = config.material("challenge.done-material", "");
            if (done != null) {
                material = done;
            }
        }
        ItemStack item = ItemFactory.button(material == null ? Material.PAPER : material,
                config.string("challenge.name", "{name}"), lore, player, values);
        if (item != null && active.completed() && config.bool("challenge.glow-done", true)) {
            ItemFactory.glow(item, true);
        }
        return item;
    }
}
