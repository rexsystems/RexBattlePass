package me.rexsystems.rexBattlePass.reward;

import java.math.BigDecimal;
import java.util.List;

/**
 * What a tier, a challenge or a bonus gives.
 *
 * @param items    items put in the inventory; what doesn't fit goes to the player's reward stash
 * @param commands console commands; {player}, {uuid}, {tier}, {season} work here
 * @param money    Vault money
 * @param messages lines sent to the player when they get the reward
 * @param display  lines shown in menus; when empty the plugin describes the reward itself
 * @param icon     item shown in the pass menu; when null the first item, or a chest, is used
 */
public record Reward(
        List<ItemSpec> items,
        List<String> commands,
        BigDecimal money,
        List<String> messages,
        List<String> display,
        ItemSpec icon
) {

    public static final Reward NONE = new Reward(List.of(), List.of(), BigDecimal.ZERO, List.of(), List.of(), null);

    public Reward {
        items = items == null ? List.of() : List.copyOf(items);
        commands = commands == null ? List.of() : List.copyOf(commands);
        money = money == null || money.signum() < 0 ? BigDecimal.ZERO : money;
        messages = messages == null ? List.of() : List.copyOf(messages);
        display = display == null ? List.of() : List.copyOf(display);
    }

    /**
     * @return true when claiming this gives nothing at all.
     */
    public boolean empty() {
        return items.isEmpty() && commands.isEmpty() && money.signum() == 0 && messages.isEmpty();
    }
}
