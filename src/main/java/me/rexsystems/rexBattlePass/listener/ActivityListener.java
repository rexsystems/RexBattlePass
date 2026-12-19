package me.rexsystems.rexBattlePass.listener;

import io.papermc.paper.event.player.AsyncChatEvent;
import io.papermc.paper.event.player.PlayerTradeEvent;
import me.rexsystems.rexBattlePass.RexBattlePass;
import me.rexsystems.rexBattlePass.api.XpCause;
import me.rexsystems.rexBattlePass.challenge.ChallengeType;
import me.rexsystems.rexBattlePass.config.Settings;
import me.rexsystems.rexBattlePass.player.PassData;
import me.rexsystems.rexBattlePass.util.SchedulerUtils;
import me.rexsystems.rexBattlePass.xp.XpMath;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.block.data.Ageable;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Item;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.enchantment.EnchantItemEvent;
import org.bukkit.event.entity.EntityBreedEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityTameEvent;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.inventory.FurnaceExtractEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerExpChangeEvent;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerShearEntityEvent;
import org.bukkit.inventory.ItemStack;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Turns what players do into challenge progress and activity XP, and loads and saves data on join and quit.
 */
public final class ActivityListener implements Listener {

    /** Longest step one move event may add, so teleports and lag spikes don't count as walking. */
    private static final double MAX_STEP = 10.0D;

    private final RexBattlePass plugin;
    private final PlacedBlocks placed = new PlacedBlocks();
    private final Map<String, Long> recentKills = new ConcurrentHashMap<>();
    private final Map<UUID, Long> lastActive = new ConcurrentHashMap<>();

    public ActivityListener(RexBattlePass plugin) {
        this.plugin = plugin;
    }

    private Settings settings() {
        return plugin.settings();
    }

    /**
     * Counts an action: challenge progress first, then activity XP from config.yml's xp.sources.
     */
    public void record(Player player, ChallengeType type, String target, long amount) {
        if (amount <= 0 || plugin.season() == null) {
            return;
        }
        if (settings().worldDisabled(player.getWorld().getName())) {
            return;
        }
        if (settings().ignoreCreative()
                && (player.getGameMode() == GameMode.CREATIVE || player.getGameMode() == GameMode.SPECTATOR)) {
            return;
        }
        PassData data = plugin.service().data(player);
        if (data == null) {
            return;
        }
        plugin.challenges().progress(player, type, target, amount);
        Settings.XpSource source = settings().xp().sources().get(type);
        if (source == null || (type.targeted() && !source.targets().matches(target))) {
            return;
        }
        long xp = XpMath.fromActivity(amount, source.every(), source.xp(), data.activityCounter(type.key()));
        if (xp > 0) {
            plugin.service().giveXp(player, xp, XpCause.ACTIVITY, type.key());
        }
    }

    public boolean afk(Player player, long now) {
        int minutes = settings().antiAbuse().afkMinutes();
        if (minutes <= 0) {
            return false;
        }
        Long last = lastActive.get(player.getUniqueId());
        return last != null && now - last > minutes * 60_000L;
    }

    private void active(Player player) {
        lastActive.put(player.getUniqueId(), System.currentTimeMillis());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        active(player);
        long delay = settings().storage().mysql() ? settings().storage().joinDelayTicks() : 0L;
        plugin.passes().load(player, delay);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        lastActive.remove(player.getUniqueId());
        plugin.service().forget(player);
        plugin.passes().unload(player.getUniqueId());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        Block block = event.getBlock();
        String key = PlacedBlocks.key(block.getWorld().getName(), block.getX(), block.getY(), block.getZ());
        boolean wasPlaced = placed.consume(key);
        BlockData data = block.getBlockData();
        Player player = event.getPlayer();
        if (data instanceof Ageable crop && isCrop(block)) {
            // Crops grow from placed seeds, so only ripe crops count and the placed check is skipped.
            if (crop.getAge() >= crop.getMaximumAge()) {
                record(player, ChallengeType.HARVEST, block.getType().name(), 1);
                record(player, ChallengeType.BREAK_BLOCK, block.getType().name(), 1);
            }
            return;
        }
        if (wasPlaced && settings().antiAbuse().ignorePlacedBlocks()) {
            return;
        }
        record(player, ChallengeType.BREAK_BLOCK, block.getType().name(), 1);
    }

    private static boolean isCrop(Block block) {
        return switch (block.getType()) {
            case WHEAT, CARROTS, POTATOES, BEETROOTS, NETHER_WART, COCOA, SWEET_BERRY_BUSH, TORCHFLOWER_CROP,
                 PITCHER_CROP -> true;
            default -> false;
        };
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        Block block = event.getBlockPlaced();
        if (settings().antiAbuse().ignorePlacedBlocks()) {
            placed.mark(PlacedBlocks.key(block.getWorld().getName(), block.getX(), block.getY(), block.getZ()),
                    System.currentTimeMillis());
        }
        record(event.getPlayer(), ChallengeType.PLACE_BLOCK, block.getType().name(), 1);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeath(EntityDeathEvent event) {
        LivingEntity dead = event.getEntity();
        Player killer = dead.getKiller();
        if (killer == null || killer.equals(dead)) {
            return;
        }
        if (dead instanceof Player victim) {
            int cooldown = settings().antiAbuse().playerKillCooldownSeconds();
            if (cooldown > 0) {
                String pair = killer.getUniqueId() + ":" + victim.getUniqueId();
                long now = System.currentTimeMillis();
                Long last = recentKills.put(pair, now);
                if (last != null && now - last < cooldown * 1000L) {
                    return;
                }
            }
            record(killer, ChallengeType.KILL_PLAYER, null, 1);
            return;
        }
        if (!settings().antiAbuse().countSpawnerMobs() && dead.fromMobSpawner()) {
            return;
        }
        record(killer, ChallengeType.KILL_MOB, dead.getType().name(), 1);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onFish(PlayerFishEvent event) {
        if (event.getState() != PlayerFishEvent.State.CAUGHT_FISH) {
            return;
        }
        String target = null;
        int amount = 1;
        if (event.getCaught() instanceof Item item) {
            target = item.getItemStack().getType().name();
            amount = Math.max(1, item.getItemStack().getAmount());
        }
        record(event.getPlayer(), ChallengeType.FISH, target, amount);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onCraft(CraftItemEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        ItemStack result = event.getRecipe().getResult();
        int crafts = 1;
        if (event.isShiftClick()) {
            int fewest = Integer.MAX_VALUE;
            for (ItemStack ingredient : event.getInventory().getMatrix()) {
                if (ingredient != null && !ingredient.getType().isAir()) {
                    fewest = Math.min(fewest, ingredient.getAmount());
                }
            }
            crafts = fewest == Integer.MAX_VALUE ? 1 : fewest;
        }
        record(player, ChallengeType.CRAFT, result.getType().name(), (long) crafts * Math.max(1, result.getAmount()));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onSmelt(FurnaceExtractEvent event) {
        record(event.getPlayer(), ChallengeType.SMELT, event.getItemType().name(), event.getItemAmount());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEnchant(EnchantItemEvent event) {
        record(event.getEnchanter(), ChallengeType.ENCHANT, event.getItem().getType().name(), 1);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreed(EntityBreedEvent event) {
        if (event.getBreeder() instanceof Player player) {
            record(player, ChallengeType.BREED, event.getEntity().getType().name(), 1);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTame(EntityTameEvent event) {
        if (event.getOwner() instanceof Player player) {
            record(player, ChallengeType.TAME, event.getEntity().getType().name(), 1);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onShear(PlayerShearEntityEvent event) {
        record(event.getPlayer(), ChallengeType.SHEAR, event.getEntity().getType().name(), 1);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onConsume(PlayerItemConsumeEvent event) {
        record(event.getPlayer(), ChallengeType.CONSUME, event.getItem().getType().name(), 1);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTrade(PlayerTradeEvent event) {
        ItemStack result = event.getTrade().getResult();
        record(event.getPlayer(), ChallengeType.TRADE, result.getType().name(), 1);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onExp(PlayerExpChangeEvent event) {
        if (event.getAmount() > 0) {
            record(event.getPlayer(), ChallengeType.GAIN_XP, null, event.getAmount());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onChat(AsyncChatEvent event) {
        active(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent event) {
        active(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        Location from = event.getFrom();
        Location to = event.getTo();
        Player player = event.getPlayer();
        if (from.getYaw() != to.getYaw() || from.getPitch() != to.getPitch()) {
            active(player);
        }
        if (from.getWorld() != to.getWorld()) {
            return;
        }
        double dx = to.getX() - from.getX();
        double dz = to.getZ() - from.getZ();
        if (dx == 0 && dz == 0) {
            return;
        }
        if (settings().antiAbuse().walkOnFootOnly() && (player.isFlying() || player.isGliding() || player.isInsideVehicle())) {
            return;
        }
        double step = Math.sqrt(dx * dx + dz * dz);
        if (step > MAX_STEP) {
            return;
        }
        PassData data = plugin.service().data(player);
        if (data == null) {
            return;
        }
        long blocks = data.addWalk(step);
        if (blocks > 0) {
            record(player, ChallengeType.WALK, null, blocks);
        }
    }

    /**
     * Counts a minute of play for everyone who isn't AFK. Runs once a minute.
     */
    public void playMinute() {
        long now = System.currentTimeMillis();
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            SchedulerUtils.runForPlayer(plugin, player, () -> {
                if (!afk(player, now)) {
                    record(player, ChallengeType.PLAY_TIME, null, 1);
                }
            });
        }
    }

    /**
     * Forgets old placed blocks and old player kills. Runs every few minutes.
     */
    public void cleanup() {
        long now = System.currentTimeMillis();
        placed.purge(now, settings().antiAbuse().placedMemoryMinutes() * 60_000L);
        long cooldown = settings().antiAbuse().playerKillCooldownSeconds() * 1000L;
        recentKills.entrySet().removeIf(entry -> now - entry.getValue() >= cooldown);
    }
}
