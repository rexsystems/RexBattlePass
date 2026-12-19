package me.rexsystems.rexBattlePass.menu;

import me.rexsystems.rexBattlePass.RexBattlePass;
import me.rexsystems.rexBattlePass.reward.ItemFactory;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Map;

/**
 * Yes or no before money is spent.
 */
public final class ConfirmMenu extends Menu {

    private final Map<String, String> values;
    private final Runnable yes;
    private final Runnable no;
    private boolean answered;

    public ConfirmMenu(RexBattlePass plugin, Player player, String what, String price, Runnable yes, Runnable no) {
        super(plugin, player, "premium");
        this.values = Map.of("what", what, "price", price);
        this.yes = yes;
        this.no = no;
        create(3, config.string("confirm.title", "<dark_gray>Confirm: {what}"), values);
    }

    @Override
    public void render() {
        clear();
        Material yesMaterial = config.material("confirm.yes.material", "LIME_CONCRETE");
        Material noMaterial = config.material("confirm.no.material", "RED_CONCRETE");
        set(11, ItemFactory.button(yesMaterial, config.string("confirm.yes.name", "<green>Buy for {price}"), List.of(),
                player, values), click -> {
            if (answered) {
                return;
            }
            answered = true;
            later(() -> {
                player.closeInventory();
                yes.run();
            });
        });
        set(15, ItemFactory.button(noMaterial, config.string("confirm.no.name", "<red>Cancel"), List.of(), player, values),
                click -> {
                    if (answered) {
                        return;
                    }
                    answered = true;
                    later(no);
                });
    }
}
