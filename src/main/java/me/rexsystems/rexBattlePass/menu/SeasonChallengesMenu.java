package me.rexsystems.rexBattlePass.menu;

import me.rexsystems.rexBattlePass.RexBattlePass;
import me.rexsystems.rexBattlePass.challenge.ActiveChallenge;
import me.rexsystems.rexBattlePass.challenge.ChallengeDefinition;
import me.rexsystems.rexBattlePass.challenge.ChallengePeriod;
import me.rexsystems.rexBattlePass.player.PassData;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Challenges that last the whole season, a page at a time.
 */
public final class SeasonChallengesMenu extends Menu {

    private int page;

    public SeasonChallengesMenu(RexBattlePass plugin, Player player, int page) {
        super(plugin, player, "season-challenges");
        this.page = Math.max(0, page);
        create(config.integer("rows", 6), config.string("title", "<dark_gray>Season challenges"), Map.of());
    }

    @Override
    public void render() {
        PassData data = plugin.service().data(player);
        if (plugin.season() == null || data == null) {
            later(player::closeInventory);
            return;
        }
        clear();
        List<Integer> slots = config.slots("slots", size());
        List<ActiveChallenge> shown = new ArrayList<>();
        for (ActiveChallenge active : data.challenges(ChallengePeriod.SEASON).challenges()) {
            if (plugin.configs().challenges().get(ChallengePeriod.SEASON, active.id()) != null) {
                shown.add(active);
            }
        }
        int perPage = Math.max(1, slots.size());
        int pages = Math.max(1, (shown.size() + perPage - 1) / perPage);
        page = Math.min(page, pages - 1);
        for (int i = 0; i < perPage; i++) {
            int index = page * perPage + i;
            if (index >= shown.size()) {
                break;
            }
            ActiveChallenge active = shown.get(index);
            ChallengeDefinition def = plugin.configs().challenges().get(ChallengePeriod.SEASON, active.id());
            set(slots.get(i), ChallengeItems.build(plugin, player, data, ChallengePeriod.SEASON, def, active), null);
        }
        if (page > 0) {
            MenuConfig.Button previous = config.button("buttons.previous");
            if (previous.shown()) {
                set(previous.slot(), previous.item(player, Map.of()), click -> {
                    page--;
                    render();
                });
            }
        }
        if (page < pages - 1) {
            MenuConfig.Button next = config.button("buttons.next");
            if (next.shown()) {
                set(next.slot(), next.item(player, Map.of()), click -> {
                    page++;
                    render();
                });
            }
        }
        MenuConfig.Button back = config.button("buttons.back");
        if (back.shown()) {
            set(back.slot(), back.item(player, Map.of()), click -> later(() -> plugin.menus().openChallenges(player)));
        }
    }
}
