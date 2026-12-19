package me.rexsystems.rexBattlePass.menu;

import me.rexsystems.rexBattlePass.RexBattlePass;
import me.rexsystems.rexBattlePass.util.MessageService;
import me.rexsystems.rexBattlePass.util.SchedulerUtils;
import org.bukkit.entity.Player;

/**
 * Opens menus and updates open ones.
 */
public final class Menus {

    private final RexBattlePass plugin;

    public Menus(RexBattlePass plugin) {
        this.plugin = plugin;
    }

    private boolean ready(Player player) {
        if (plugin.season() == null) {
            plugin.commands().noSeason(player);
            return false;
        }
        if (plugin.service().data(player) == null) {
            MessageService.send(player, plugin.settings().prefixed("loading"));
            return false;
        }
        return true;
    }

    public void openPass(Player player) {
        openPass(player, -1);
    }

    public void openPass(Player player, int page) {
        if (ready(player)) {
            new PassMenu(plugin, player, page).open();
            plugin.service().sound(player, "open");
        }
    }

    public void openChallenges(Player player) {
        if (ready(player)) {
            new ChallengesMenu(plugin, player).open();
        }
    }

    public void openSeasonChallenges(Player player, int page) {
        if (ready(player)) {
            new SeasonChallengesMenu(plugin, player, page).open();
        }
    }

    public void openPremium(Player player) {
        if (ready(player)) {
            new PremiumMenu(plugin, player).open();
        }
    }

    public void openTop(Player player) {
        if (ready(player)) {
            new TopMenu(plugin, player).open();
        }
    }

    public void openStash(Player player) {
        new StashMenu(plugin, player).open();
    }

    /**
     * Redraws the player's open menu, if it is one of ours.
     */
    public void refresh(Player player) {
        if (player.getOpenInventory().getTopInventory().getHolder(false) instanceof Menu menu && menu.viewer() == player) {
            menu.render();
        }
    }

    public void later(Player player, Runnable task) {
        SchedulerUtils.runForPlayerLater(plugin, player, task, 1L);
    }
}
