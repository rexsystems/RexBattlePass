package me.rexsystems.rexBattlePass.menu;

import me.rexsystems.rexBattlePass.RexBattlePass;
import me.rexsystems.rexBattlePass.player.PassData;
import me.rexsystems.rexBattlePass.reward.ItemFactory;
import me.rexsystems.rexBattlePass.reward.ItemSpec;
import me.rexsystems.rexBattlePass.reward.Reward;
import me.rexsystems.rexBattlePass.season.Season;
import me.rexsystems.rexBattlePass.season.SeasonContent;
import me.rexsystems.rexBattlePass.season.Track;
import me.rexsystems.rexBattlePass.season.XpCurve;
import me.rexsystems.rexBattlePass.util.SchedulerUtils;
import me.rexsystems.rexBattlePass.util.TextParser;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.entity.Player;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The battle pass: a row of free rewards, a row of tier markers and a row of premium rewards, a page at a time.
 */
public final class PassMenu extends Menu {

    private int page;
    private volatile int stash = -1;

    public PassMenu(RexBattlePass plugin, Player player, int page) {
        super(plugin, player, "pass");
        this.page = page;
        Season season = plugin.season();
        PassData data = plugin.service().data(player);
        Map<String, String> values = plugin.service().values(player, data, season);
        create(6, config.string("title", "<dark_gray>{season}"), values);
        if (this.page < 0) {
            int tier = plugin.service().tier(season, data);
            int focus = Math.min(season.content().maxTier(), Math.max(1, firstClaimable(data, season, tier)));
            this.page = (focus - 1) / Math.max(1, columns());
        }
        java.util.UUID uuid = player.getUniqueId();
        plugin.database().read(storage -> storage.stashCount(uuid)).whenComplete((count, failure) -> {
            if (failure == null && count != null) {
                stash = count;
                SchedulerUtils.runForPlayer(plugin, player, () -> plugin.menus().refresh(player));
            }
        });
    }

    /**
     * Opens on the lowest reward waiting to be claimed, or else on the next tier to reach.
     */
    private int firstClaimable(PassData data, Season season, int tier) {
        boolean premium = plugin.service().premium(player, data);
        List<Integer> free = data.claimable(season.content(), Track.FREE, premium);
        List<Integer> paid = data.claimable(season.content(), Track.PREMIUM, premium);
        int best = tier + 1;
        if (!free.isEmpty()) {
            best = Math.min(best, free.get(0));
        }
        if (!paid.isEmpty()) {
            best = Math.min(best, paid.get(0));
        }
        return best;
    }

    private int columns() {
        int size = 54;
        return Math.min(config.slots("free-slots", size).size(),
                Math.min(config.slots("marker-slots", size).size(), config.slots("premium-slots", size).size()));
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
        SeasonContent content = season.content();
        int columns = Math.max(1, columns());
        int pages = (content.maxTier() + columns - 1) / columns;
        page = Math.max(0, Math.min(page, pages - 1));
        Map<String, String> values = plugin.service().values(player, data, season);
        values.put("stash", stash < 0 ? "..." : String.valueOf(stash));
        values.put("page", String.valueOf(page + 1));
        values.put("pages", String.valueOf(pages));
        boolean premium = plugin.service().premium(player, data);
        int tier = content.curve().tierFor(data.xp());

        List<Integer> free = config.slots("free-slots", size());
        List<Integer> markers = config.slots("marker-slots", size());
        List<Integer> paid = config.slots("premium-slots", size());
        int start = page * columns + 1;
        for (int i = 0; i < columns; i++) {
            int t = start + i;
            if (t > content.maxTier()) {
                break;
            }
            placeReward(free.get(i), t, Track.FREE, content, data, tier, premium);
            placeMarker(markers.get(i), t, content.curve(), data.xp(), tier);
            placeReward(paid.get(i), t, Track.PREMIUM, content, data, tier, premium);
        }

        button("free-label", values, null);
        button("premium-label", values, click -> later(() -> plugin.menus().openPremium(player)));
        button("info", values, null);
        button("challenges", values, click -> later(() -> plugin.menus().openChallenges(player)));
        button("claim-all", values, click -> plugin.service().claimAll(player, false));
        button("stash", values, click -> later(() -> plugin.menus().openStash(player)));
        button("premium", values, click -> later(() -> plugin.menus().openPremium(player)));
        button("top", values, click -> later(() -> plugin.menus().openTop(player)));
        button("close", values, click -> later(player::closeInventory));
        if (page > 0) {
            button("previous", values, click -> {
                page--;
                render();
            });
        }
        if (page < pages - 1) {
            button("next", values, click -> {
                page++;
                render();
            });
        }
        MenuConfig.Button progress = config.button("buttons.progress");
        if (progress.shown()) {
            ItemStack head = progress.item(player, values);
            if (head != null && head.getItemMeta() instanceof SkullMeta skull) {
                skull.setOwningPlayer(player);
                head.setItemMeta(skull);
            }
            set(progress.slot(), head, null);
        }
    }

    private void button(String name, Map<String, String> values, java.util.function.Consumer<org.bukkit.event.inventory.ClickType> action) {
        MenuConfig.Button button = name.endsWith("-label") ? config.button(name) : config.button("buttons." + name);
        if (button.shown()) {
            set(button.slot(), button.item(player, values), action);
        }
    }

    private void placeMarker(int slot, int t, XpCurve curve, long xp, int tier) {
        String state;
        Material material;
        if (t <= tier) {
            state = "reached";
            material = config.material("marker.reached", "LIME_STAINED_GLASS_PANE");
        } else if (t == tier + 1) {
            state = "current";
            material = config.material("marker.current", "YELLOW_STAINED_GLASS_PANE");
        } else {
            state = "locked";
            material = config.material("marker.locked", "RED_STAINED_GLASS_PANE");
        }
        Map<String, String> values = new HashMap<>();
        values.put("tier", String.valueOf(t));
        values.put("next_tier", String.valueOf(t));
        values.put("xp_in_tier", plugin.settings().number(curve.progressInTier(xp)));
        values.put("xp_next", plugin.settings().number(curve.costOf(t)));
        values.put("xp_left", plugin.settings().number(Math.max(0L, curve.xpForTier(t) - xp)));
        values.put("marker_status", TextParser.applyRaw(config.string("marker.status-" + state, ""), values));
        ItemStack item = ItemFactory.button(material, config.string("marker.name", "<white>Tier {tier}"),
                MenuConfig.expand(config.lines("marker.lore"), Map.of(), values), player, values);
        if (item != null) {
            item.setAmount(Math.max(1, Math.min(64, t)));
        }
        set(slot, item, null);
    }

    private void placeReward(int slot, int t, Track track, SeasonContent content, PassData data, int tier, boolean premium) {
        Reward reward = content.reward(t, track);
        if (reward.empty()) {
            Material empty = config.material("empty-material", "");
            if (empty != null) {
                set(slot, ItemFactory.button(empty, "<dark_gray>Tier " + t, List.of(), player, Map.of()), null);
            }
            return;
        }
        boolean claimed = data.claimed(t, track);
        String state;
        if (claimed) {
            state = "claimed";
        } else if (t > tier) {
            state = "locked";
        } else if (track == Track.PREMIUM && !premium) {
            state = "premium";
        } else {
            state = "claimable";
        }
        Map<String, String> values = new HashMap<>();
        values.put("tier", String.valueOf(t));
        values.put("track", plugin.settings().message(track == Track.PREMIUM ? "track-premium" : "track-free"));
        List<String> description = plugin.rewards().describe(reward);
        values.put("reward_name", rewardName(reward, description, t));
        values.put("status", TextParser.applyRaw(config.string("reward.status-" + state, ""), values));
        List<String> lore = MenuConfig.expand(config.lines("reward.lore"), Map.of("rewards", description), values);

        ItemSpec look = reward.icon() != null ? reward.icon() : reward.items().isEmpty() ? null : reward.items().get(0);
        ItemStack base = look == null ? null : ItemFactory.build(look, player, values);
        if (base == null) {
            base = new ItemStack(reward.money().signum() > 0 ? Material.GOLD_NUGGET : Material.CHEST);
        }
        ItemStack item = ItemFactory.relabel(base, config.string("reward.name", "{reward_name}"), lore, player, values);
        if ("claimable".equals(state) && config.bool("reward.glow-claimable", true)) {
            ItemFactory.glow(item, true);
        }
        if ("claimable".equals(state)) {
            set(slot, item, click -> plugin.service().claim(player, t, track, false, given -> {
                if (given) {
                    plugin.menus().refresh(player);
                }
            }));
        } else if ("premium".equals(state)) {
            set(slot, item, click -> later(() -> plugin.menus().openPremium(player)));
        } else {
            set(slot, item, null);
        }
    }

    private static String rewardName(Reward reward, List<String> description, int tier) {
        if (reward.icon() != null && reward.icon().name() != null && !reward.icon().name().isBlank()) {
            return reward.icon().name();
        }
        if (reward.items().size() == 1 && reward.items().get(0).name() != null && !reward.items().get(0).name().isBlank()) {
            return reward.items().get(0).name();
        }
        if (!description.isEmpty()) {
            return description.get(0).replace("<gray>", "<white>");
        }
        return "<white>Tier " + tier + " reward";
    }
}
