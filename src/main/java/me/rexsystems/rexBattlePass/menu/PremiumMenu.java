package me.rexsystems.rexBattlePass.menu;

import me.rexsystems.rexBattlePass.RexBattlePass;
import me.rexsystems.rexBattlePass.config.Settings;
import me.rexsystems.rexBattlePass.player.PassData;
import me.rexsystems.rexBattlePass.season.Season;
import org.bukkit.entity.Player;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;

/**
 * Buy the premium pass or skip tiers. Every purchase asks for confirmation first.
 */
public final class PremiumMenu extends Menu {

    public PremiumMenu(RexBattlePass plugin, Player player) {
        super(plugin, player, "premium");
        create(config.integer("rows", 3), config.string("title", "<dark_gray>Premium pass"), Map.of());
    }

    @Override
    public void render() {
        Season season = plugin.season();
        PassData data = plugin.service().data(player);
        if (season == null || data == null) {
            later(player::closeInventory);
            return;
        }
        clear();
        Settings settings = plugin.settings();
        Settings.Premium premium = settings.premium();
        Map<String, String> values = new HashMap<>(plugin.service().values(player, data, season));
        values.put("price", settings.money(premium.price()));
        values.put("store", premium.storeLink());
        values.put("extra_daily", String.valueOf(premium.extraDailyChallenges()));
        values.put("buy_status", "<yellow>Click to buy");

        if (plugin.service().premium(player, data)) {
            place("buttons.owned", values, null);
        } else if (premium.purchaseEnabled() && player.hasPermission("rexbattlepass.buy")) {
            place("buttons.buy", values, () -> confirm(values.get("price"), "Premium pass",
                    () -> plugin.service().buyPremium(player)));
        } else {
            place("buttons.store", values, () -> plugin.service().message(player, "premium-store",
                    Map.of("store", premium.storeLink())));
        }

        if (settings.skip().enabled() && player.hasPermission("rexbattlepass.skip")) {
            skipButton("buttons.skip-one", 1, data, season, values);
            skipButton("buttons.skip-five", 5, data, season, values);
        }
        place("buttons.back", values, () -> later(() -> plugin.menus().openPass(player)));
    }

    private void skipButton(String path, int wanted, PassData data, Season season, Map<String, String> base) {
        int count = plugin.service().skippable(data, season, wanted);
        if (count <= 0) {
            return;
        }
        BigDecimal price = plugin.service().skipPrice(count);
        Map<String, String> values = new HashMap<>(base);
        values.put("price", plugin.settings().money(price));
        values.put("count", String.valueOf(count));
        place(path, values, () -> confirm(values.get("price"), count + " tier(s)",
                () -> plugin.service().skipTiers(player, count)));
    }

    private void place(String path, Map<String, String> values, Runnable action) {
        MenuConfig.Button button = config.button(path);
        if (button.shown()) {
            set(button.slot(), button.item(player, values), action == null ? null : click -> action.run());
        }
    }

    private void confirm(String price, String what, Runnable action) {
        later(() -> new ConfirmMenu(plugin, player, what, price, () -> {
            action.run();
            later(() -> plugin.menus().openPremium(player));
        }, () -> plugin.menus().openPremium(player)).open());
    }
}
