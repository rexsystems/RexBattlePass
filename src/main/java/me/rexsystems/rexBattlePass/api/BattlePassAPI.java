package me.rexsystems.rexBattlePass.api;

import me.rexsystems.rexBattlePass.RexBattlePass;
import me.rexsystems.rexBattlePass.challenge.ChallengeType;
import me.rexsystems.rexBattlePass.player.PassData;
import me.rexsystems.rexBattlePass.season.Season;
import org.bukkit.entity.Player;

/**
 * For other plugins. Call these from the player's own thread (the main thread on Paper, the player's region on Folia).
 * Events live in {@code me.rexsystems.rexBattlePass.api.event}.
 */
public final class BattlePassAPI {

    private static RexBattlePass plugin;

    private BattlePassAPI() {
    }

    public static void init(RexBattlePass instance) {
        plugin = instance;
    }

    /**
     * @return true when a season is running and the player's progress is loaded.
     */
    public static boolean ready(Player player) {
        return plugin != null && plugin.season() != null && plugin.passes().get(player.getUniqueId()) != null;
    }

    /**
     * @return the running season's id, or null between seasons.
     */
    public static String seasonId() {
        Season season = plugin == null ? null : plugin.season();
        return season == null ? null : season.id();
    }

    public static long xp(Player player) {
        PassData data = ready(player) ? plugin.passes().get(player.getUniqueId()) : null;
        return data == null ? 0L : data.xp();
    }

    public static int tier(Player player) {
        PassData data = ready(player) ? plugin.passes().get(player.getUniqueId()) : null;
        return data == null ? 0 : plugin.service().tier(plugin.season(), data);
    }

    public static boolean premium(Player player) {
        PassData data = ready(player) ? plugin.passes().get(player.getUniqueId()) : null;
        return data != null && plugin.service().premium(player, data);
    }

    /**
     * Gives XP without multipliers or the daily cap.
     *
     * @return the XP given (0 when the player isn't loaded or a listener cancelled it)
     */
    public static long giveXp(Player player, long amount) {
        return ready(player) ? plugin.service().giveXp(player, amount, XpCause.API, "api") : 0L;
    }

    /**
     * Moves challenges of the given type, like the plugin's own listeners do. Use {@link ChallengeType#CUSTOM} with
     * your own target name for challenges about your plugin.
     */
    public static void progress(Player player, ChallengeType type, String target, long amount) {
        if (ready(player)) {
            plugin.challenges().progress(player, type, target, amount);
        }
    }
}
