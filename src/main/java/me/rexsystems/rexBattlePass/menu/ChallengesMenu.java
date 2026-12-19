package me.rexsystems.rexBattlePass.menu;

import me.rexsystems.rexBattlePass.RexBattlePass;
import me.rexsystems.rexBattlePass.challenge.ActiveChallenge;
import me.rexsystems.rexBattlePass.challenge.ChallengeDefinition;
import me.rexsystems.rexBattlePass.challenge.ChallengePeriod;
import me.rexsystems.rexBattlePass.challenge.ChallengeSet;
import me.rexsystems.rexBattlePass.player.PassData;
import me.rexsystems.rexBattlePass.util.TimeFormat;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Daily and weekly challenges, with a button for the season challenges.
 */
public final class ChallengesMenu extends Menu {

    public ChallengesMenu(RexBattlePass plugin, Player player) {
        super(plugin, player, "challenges");
        create(config.integer("rows", 6), config.string("title", "<dark_gray>Challenges"), Map.of("player", player.getName()));
    }

    @Override
    public void render() {
        PassData data = plugin.service().data(player);
        if (plugin.season() == null || data == null) {
            later(player::closeInventory);
            return;
        }
        plugin.challenges().refresh(player, data, Instant.now(), true);
        clear();
        Instant now = Instant.now();
        header("buttons.daily-header", ChallengePeriod.DAILY, data, now);
        header("buttons.weekly-header", ChallengePeriod.WEEKLY, data, now);
        place(ChallengePeriod.DAILY, config.slots("daily-slots", size()), data);
        place(ChallengePeriod.WEEKLY, config.slots("weekly-slots", size()), data);

        ChallengeSet season = data.challenges(ChallengePeriod.SEASON);
        MenuConfig.Button seasonButton = config.button("buttons.season");
        if (seasonButton.shown() && season.size() > 0) {
            Map<String, String> values = Map.of("done", String.valueOf(season.completed()), "total", String.valueOf(season.size()));
            set(seasonButton.slot(), seasonButton.item(player, values),
                    click -> later(() -> plugin.menus().openSeasonChallenges(player, 0)));
        }
        MenuConfig.Button back = config.button("buttons.back");
        if (back.shown()) {
            set(back.slot(), back.item(player, Map.of()), click -> later(() -> plugin.menus().openPass(player)));
        }
    }

    private void header(String path, ChallengePeriod period, PassData data, Instant now) {
        MenuConfig.Button button = config.button(path);
        if (!button.shown()) {
            return;
        }
        ChallengeSet set = data.challenges(period);
        Duration left = Duration.between(now, plugin.settings().challenges().schedule().nextReset(period, now).toInstant());
        Map<String, String> values = new HashMap<>();
        values.put("done", String.valueOf(set.completed()));
        values.put("total", String.valueOf(set.size()));
        values.put("reset", TimeFormat.format(left));
        set(button.slot(), button.item(player, values), null);
    }

    private void place(ChallengePeriod period, List<Integer> slots, PassData data) {
        List<ActiveChallenge> shown = new ArrayList<>();
        for (ActiveChallenge active : data.challenges(period).challenges()) {
            if (plugin.configs().challenges().get(period, active.id()) != null) {
                shown.add(active);
            }
        }
        int count = Math.min(shown.size(), slots.size());
        int offset = (slots.size() - count) / 2;
        for (int i = 0; i < count; i++) {
            ActiveChallenge active = shown.get(i);
            ChallengeDefinition def = plugin.configs().challenges().get(period, active.id());
            set(slots.get(offset + i), ChallengeItems.build(plugin, player, data, period, def, active), click -> {
                if (period == ChallengePeriod.DAILY && click == ClickType.RIGHT && !active.completed()) {
                    plugin.challenges().reroll(player, active.id());
                }
            });
        }
    }
}
