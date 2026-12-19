package me.rexsystems.rexBattlePass.command;

import me.rexsystems.rexBattlePass.RexBattlePass;
import me.rexsystems.rexBattlePass.api.XpCause;
import me.rexsystems.rexBattlePass.challenge.ChallengePeriod;
import me.rexsystems.rexBattlePass.challenge.ChallengeType;
import me.rexsystems.rexBattlePass.config.Settings;
import me.rexsystems.rexBattlePass.player.PassData;
import me.rexsystems.rexBattlePass.season.Season;
import me.rexsystems.rexBattlePass.season.Track;
import me.rexsystems.rexBattlePass.util.DurationParser;
import me.rexsystems.rexBattlePass.util.MessageService;
import me.rexsystems.rexBattlePass.util.Numbers;
import me.rexsystems.rexBattlePass.util.SchedulerUtils;
import me.rexsystems.rexBattlePass.util.TextParser;
import me.rexsystems.rexBattlePass.util.TimeFormat;
import me.rexsystems.rexBattlePass.xp.Booster;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * /battlepass and its admin commands. Admin commands that change XP or premium also work for offline players,
 * so web stores and other plugins can use them any time.
 */
public final class BattlePassCommand implements TabExecutor {

    private static final String ADMIN = "rexbattlepass.admin";

    private record Target(UUID uuid, String name, Player online) {
    }

    private final RexBattlePass plugin;

    public BattlePassCommand(RexBattlePass plugin) {
        this.plugin = plugin;
    }

    private Settings settings() {
        return plugin.settings();
    }

    private void send(CommandSender sender, String key) {
        MessageService.send(sender, settings().prefixed(key));
    }

    private void send(CommandSender sender, String key, Map<String, String> values) {
        MessageService.send(sender, settings().prefixed(key), values);
    }

    private void usage(CommandSender sender, String usage) {
        send(sender, "usage", Map.of("usage", usage));
    }

    public void noSeason(CommandSender sender) {
        Season next = plugin.configs().seasons().next(Instant.now());
        if (next == null) {
            send(sender, "no-season");
        } else {
            send(sender, "no-season-next", Map.of("season", next.name(),
                    "time", TimeFormat.format(Duration.between(Instant.now(), next.start()))));
        }
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label,
                             @NotNull String[] args) {
        if (!sender.hasPermission("rexbattlepass.use")) {
            send(sender, "no-permission");
            return true;
        }
        String sub = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "" -> player(sender, player -> plugin.menus().openPass(player));
            case "help", "?" -> help(sender);
            case "challenges", "challenge", "c", "quests" -> player(sender, player -> plugin.menus().openChallenges(player));
            case "claim", "claimall" -> player(sender, player -> plugin.service().claimAll(player, false));
            case "premium", "buy", "shop" -> player(sender, player -> plugin.menus().openPremium(player));
            case "skip" -> player(sender, player -> {
                if (!player.hasPermission("rexbattlepass.skip")) {
                    send(player, "no-permission");
                    return;
                }
                Integer count = args.length > 1 ? Numbers.parseInt(args[1]) : Integer.valueOf(1);
                if (count == null || count < 1) {
                    send(player, "invalid-number", Map.of("value", TextParser.escapeValue(args[1])));
                    return;
                }
                plugin.service().skipTiers(player, count);
            });
            case "top", "leaderboard" -> player(sender, player -> plugin.menus().openTop(player));
            case "stash" -> player(sender, player -> plugin.menus().openStash(player));
            case "info", "stats" -> player(sender, this::info);
            case "reload" -> reload(sender);
            case "admin" -> admin(sender, Arrays.copyOfRange(args, 1, args.length));
            default -> help(sender);
        }
        return true;
    }

    private void player(CommandSender sender, Consumer<Player> action) {
        if (!(sender instanceof Player player)) {
            send(sender, "players-only");
            return;
        }
        if (plugin.season() == null) {
            noSeason(sender);
            return;
        }
        action.accept(player);
    }

    private void help(CommandSender sender) {
        MessageService.send(sender, settings().prefixed("help-header"));
        for (String line : settings().lines("help")) {
            MessageService.send(sender, line);
        }
        if (sender.hasPermission(ADMIN)) {
            for (String line : settings().lines("admin-help")) {
                MessageService.send(sender, line);
            }
        }
    }

    private void info(Player player) {
        PassData data = plugin.service().data(player);
        if (data == null) {
            send(player, "loading");
            return;
        }
        Map<String, String> values = plugin.service().values(player, data, plugin.season());
        for (String line : settings().lines("info")) {
            MessageService.send(player, line.replace("<prefix>", settings().message("prefix")), values);
        }
    }

    private void reload(CommandSender sender) {
        if (!sender.hasPermission(ADMIN)) {
            send(sender, "no-permission");
            return;
        }
        plugin.reloadPlugin();
        send(sender, "reload", Map.of(
                "seasons", String.valueOf(plugin.configs().seasons().templates().size()),
                "challenges", String.valueOf(plugin.configs().challenges().count())));
        if (plugin.configs().warnings() > 0) {
            send(sender, "reload-errors");
        }
    }

    // ------------------------------------------------------------------ admin

    private void admin(CommandSender sender, String[] args) {
        if (!sender.hasPermission(ADMIN)) {
            send(sender, "no-permission");
            return;
        }
        String sub = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
        if (sub.equals("booster")) {
            booster(sender, args);
            return;
        }
        if (sub.equals("season")) {
            seasonInfo(sender);
            return;
        }
        Season season = plugin.season();
        if (!sub.isEmpty() && season == null) {
            noSeason(sender);
            return;
        }
        switch (sub) {
            case "xp" -> xp(sender, args, season);
            case "tier" -> tier(sender, args, season);
            case "premium" -> premium(sender, args, season);
            case "reset" -> reset(sender, args, season);
            case "unclaim" -> unclaim(sender, args, season);
            case "progress" -> progress(sender, args);
            case "complete" -> complete(sender, args);
            case "reroll" -> reroll(sender, args);
            default -> {
                for (String line : settings().lines("admin-help")) {
                    MessageService.send(sender, line);
                }
            }
        }
    }

    private void resolve(CommandSender sender, String name, Consumer<Target> then) {
        Player online = Bukkit.getPlayerExact(name);
        if (online != null) {
            then.accept(new Target(online.getUniqueId(), online.getName(), online));
            return;
        }
        try {
            UUID uuid = UUID.fromString(name);
            Player byId = Bukkit.getPlayer(uuid);
            OfflinePlayer offline = Bukkit.getOfflinePlayer(uuid);
            then.accept(new Target(uuid, offline.getName() == null ? name : offline.getName(), byId));
            return;
        } catch (IllegalArgumentException notUuid) {
            // A name, look it up below.
        }
        OfflinePlayer cached = Bukkit.getOfflinePlayerIfCached(name);
        if (cached != null) {
            then.accept(new Target(cached.getUniqueId(), cached.getName() == null ? name : cached.getName(), null));
            return;
        }
        plugin.database().read(storage -> storage.findUuid(name)).whenComplete((uuid, failure) -> {
            if (failure != null || uuid == null) {
                send(sender, "unknown-player", Map.of("player", TextParser.escapeValue(name)));
                return;
            }
            then.accept(new Target(uuid, name, null));
        });
    }

    /**
     * Runs {@code local} on the player's thread when they are online here and loaded, otherwise {@code remote}.
     */
    private void onTarget(Target target, Consumer<PassData> local, Runnable remote) {
        Player player = target.online();
        if (player != null && player.isOnline()) {
            SchedulerUtils.runForPlayerOrElse(plugin, player, () -> {
                PassData data = plugin.service().data(player);
                if (data == null) {
                    remote.run();
                } else {
                    local.accept(data);
                }
            }, remote);
            return;
        }
        remote.run();
    }

    private Long number(CommandSender sender, String raw) {
        Long value = Numbers.parseLong(raw);
        if (value == null || value < 0) {
            send(sender, "invalid-number", Map.of("value", TextParser.escapeValue(raw)));
            return null;
        }
        return value;
    }

    private void failed(CommandSender sender, Throwable failure) {
        Throwable cause = failure.getCause() != null ? failure.getCause() : failure;
        send(sender, "admin-failed", Map.of("error", TextParser.escapeValue(String.valueOf(cause.getMessage()))));
    }

    private void xp(CommandSender sender, String[] args, Season season) {
        if (args.length < 4) {
            usage(sender, "/bp admin xp <give|take|set> <player> <amount>");
            return;
        }
        String mode = args[1].toLowerCase(Locale.ROOT);
        if (!List.of("give", "add", "take", "remove", "set").contains(mode)) {
            usage(sender, "/bp admin xp <give|take|set> <player> <amount>");
            return;
        }
        Long amount = number(sender, args[3]);
        if (amount == null) {
            return;
        }
        resolve(sender, args[2], target -> changeXp(sender, target, season, mode, amount));
    }

    private void changeXp(CommandSender sender, Target target, Season season, String mode, long amount) {
        onTarget(target, data -> {
            Player player = target.online();
            switch (mode) {
                case "give", "add" -> plugin.service().giveXp(player, amount, XpCause.COMMAND, "command");
                case "take", "remove" -> plugin.service().applyXp(player, data, season, -amount, false);
                default -> plugin.service().applyXp(player, data, season, amount - data.xp(), true);
            }
            send(sender, "admin-xp", Map.of("player", target.name(), "xp", settings().number(data.xp()),
                    "tier", String.valueOf(plugin.service().tier(season, data))));
        }, () -> plugin.database().write(storage -> {
            long delta = switch (mode) {
                case "give", "add" -> amount;
                case "take", "remove" -> -amount;
                default -> amount - storage.loadXp(target.uuid(), season.id());
            };
            storage.addXp(target.uuid(), target.name(), season.id(), delta, System.currentTimeMillis());
            return delta;
        }).whenComplete((delta, failure) -> {
            if (failure != null) {
                failed(sender, failure);
                return;
            }
            send(sender, "admin-xp-offline", Map.of("player", target.name(), "amount", String.valueOf(delta)));
        }));
    }

    private void tier(CommandSender sender, String[] args, Season season) {
        if (args.length < 4) {
            usage(sender, "/bp admin tier <set|add> <player> <tier>");
            return;
        }
        String mode = args[1].toLowerCase(Locale.ROOT);
        Long value = number(sender, args[3]);
        if (value == null) {
            return;
        }
        if (!mode.equals("set") && !mode.equals("add")) {
            usage(sender, "/bp admin tier <set|add> <player> <tier>");
            return;
        }
        resolve(sender, args[2], target -> onTarget(target, data -> {
            Player player = target.online();
            int current = plugin.service().tier(season, data);
            int wanted = (int) Math.min(season.content().maxTier(), mode.equals("add") ? current + value : value);
            long xp = season.content().curve().xpForTier(wanted);
            plugin.service().applyXp(player, data, season, xp - data.xp(), false);
            send(sender, "admin-tier", Map.of("player", target.name(), "tier", String.valueOf(wanted)));
        }, () -> plugin.database().write(storage -> {
            long stored = storage.loadXp(target.uuid(), season.id());
            int current = season.content().curve().tierFor(stored);
            int wanted = (int) Math.min(season.content().maxTier(), mode.equals("add") ? current + value : value);
            long xp = season.content().curve().xpForTier(wanted);
            storage.addXp(target.uuid(), target.name(), season.id(), xp - stored, System.currentTimeMillis());
            return wanted;
        }).whenComplete((wanted, failure) -> {
            if (failure != null) {
                failed(sender, failure);
                return;
            }
            send(sender, "admin-tier", Map.of("player", target.name(), "tier", String.valueOf(wanted)));
        })));
    }

    private void premium(CommandSender sender, String[] args, Season season) {
        if (args.length < 3 || !List.of("give", "take").contains(args[1].toLowerCase(Locale.ROOT))) {
            usage(sender, "/bp admin premium <give|take> <player>");
            return;
        }
        boolean give = args[1].equalsIgnoreCase("give");
        resolve(sender, args[2], target -> {
            Map<String, String> values = Map.of("player", target.name(), "uuid", target.uuid().toString(),
                    "season", season.name());
            onTarget(target, data -> {
                if (give) {
                    if (!data.storedPremium()) {
                        plugin.service().unlockPremium(target.online(), data, season, false);
                    }
                } else {
                    data.premium(false);
                    plugin.passes().save(data);
                }
                send(sender, give ? "admin-premium-give" : "admin-premium-take", values);
            }, () -> plugin.database().execute(storage -> storage.setPremium(target.uuid(), target.name(), season.id(),
                    give, System.currentTimeMillis())).whenComplete((ok, failure) -> {
                if (failure != null) {
                    failed(sender, failure);
                    return;
                }
                if (give) {
                    plugin.rewards().runCommands(settings().premium().unlockCommands(), values);
                }
                send(sender, give ? "admin-premium-give" : "admin-premium-take", values);
            }));
        });
    }

    private void reset(CommandSender sender, String[] args, Season season) {
        if (args.length < 2) {
            usage(sender, "/bp admin reset <player>");
            return;
        }
        resolve(sender, args[1], target -> {
            Player online = target.online();
            if (online != null) {
                plugin.passes().discard(target.uuid());
            }
            plugin.database().execute(storage -> storage.resetPlayer(target.uuid(), season.id())).whenComplete((ok, failure) -> {
                if (failure != null) {
                    failed(sender, failure);
                    return;
                }
                if (online != null && online.isOnline()) {
                    plugin.passes().load(online, 1L);
                }
                send(sender, "admin-reset", Map.of("player", target.name(), "season", season.name()));
            });
        });
    }

    private void unclaim(CommandSender sender, String[] args, Season season) {
        if (args.length < 4) {
            usage(sender, "/bp admin unclaim <player> <tier> <free|premium>");
            return;
        }
        Long tier = number(sender, args[2]);
        Track track = Track.parse(args[3]);
        if (tier == null) {
            return;
        }
        if (track == null) {
            usage(sender, "/bp admin unclaim <player> <tier> <free|premium>");
            return;
        }
        resolve(sender, args[1], target -> plugin.database()
                .execute(storage -> storage.removeClaim(target.uuid(), season.id(), tier.intValue(), track.key()))
                .whenComplete((ok, failure) -> {
                    if (failure != null) {
                        failed(sender, failure);
                        return;
                    }
                    PassData data = plugin.passes().get(target.uuid());
                    if (data != null) {
                        data.unclaim(tier.intValue(), track);
                    }
                    send(sender, "admin-unclaim", Map.of("player", target.name(), "tier", String.valueOf(tier),
                            "track", settings().message(track == Track.PREMIUM ? "track-premium" : "track-free")));
                }));
    }

    private void progress(CommandSender sender, String[] args) {
        if (args.length < 5) {
            usage(sender, "/bp admin progress <player> <type> <target|*> <amount>");
            return;
        }
        ChallengeType type = ChallengeType.parse(args[2]);
        Long amount = number(sender, args[4]);
        if (type == null || amount == null) {
            if (type == null) {
                usage(sender, "/bp admin progress <player> <type> <target|*> <amount>");
            }
            return;
        }
        String target = args[3].equals("*") ? null : args[3].toUpperCase(Locale.ROOT);
        online(sender, args[1], player -> {
            plugin.challenges().progress(player, type, target, amount);
            send(sender, "admin-progress", Map.of("player", player.getName(), "amount", String.valueOf(amount),
                    "type", type.key()));
        });
    }

    private void complete(CommandSender sender, String[] args) {
        if (args.length < 3) {
            usage(sender, "/bp admin complete <player> <challenge>");
            return;
        }
        String id = args[2];
        online(sender, args[1], player -> {
            Map<String, String> values = Map.of("player", player.getName(), "challenge", TextParser.escapeValue(id));
            send(sender, plugin.challenges().complete(player, id) ? "admin-complete" : "admin-no-challenge", values);
        });
    }

    private void reroll(CommandSender sender, String[] args) {
        if (args.length < 2) {
            usage(sender, "/bp admin reroll <player>");
            return;
        }
        online(sender, args[1], player -> {
            PassData data = plugin.service().data(player);
            plugin.challenges().reset(player, data);
            send(sender, "admin-reroll", Map.of("player", player.getName()));
        });
    }

    private void online(CommandSender sender, String name, Consumer<Player> action) {
        Player player = Bukkit.getPlayerExact(name);
        if (player == null) {
            send(sender, "admin-offline", Map.of("player", TextParser.escapeValue(name)));
            return;
        }
        SchedulerUtils.runForPlayer(plugin, player, () -> {
            if (plugin.service().data(player) == null) {
                send(sender, "admin-offline", Map.of("player", player.getName()));
                return;
            }
            action.accept(player);
        });
    }

    private void booster(CommandSender sender, String[] args) {
        String mode = args.length < 2 ? "info" : args[1].toLowerCase(Locale.ROOT);
        switch (mode) {
            case "start" -> {
                if (args.length < 4) {
                    usage(sender, "/bp admin booster start <multiplier> <time, like 2h>");
                    return;
                }
                double multiplier;
                try {
                    multiplier = Double.parseDouble(args[2].replace("x", ""));
                } catch (NumberFormatException ex) {
                    send(sender, "invalid-number", Map.of("value", TextParser.escapeValue(args[2])));
                    return;
                }
                Duration duration = DurationParser.parse(args[3]);
                if (multiplier <= 0 || duration == null) {
                    usage(sender, "/bp admin booster start <multiplier> <time, like 2h>");
                    return;
                }
                plugin.boosters().start(multiplier, duration, sender.getName());
                if (!settings().announceBoosters()) {
                    send(sender, "booster-info", Map.of("multiplier", Numbers.multiplier(multiplier),
                            "time", TimeFormat.format(duration)));
                }
            }
            case "stop" -> {
                plugin.boosters().stop();
                if (!settings().announceBoosters()) {
                    send(sender, "booster-ended");
                }
            }
            default -> {
                Booster booster = plugin.boosters().active();
                if (booster == null) {
                    send(sender, "booster-none");
                } else {
                    send(sender, "booster-info", Map.of("multiplier", Numbers.multiplier(booster.multiplier()),
                            "time", TimeFormat.format(booster.remaining(Instant.now()))));
                }
            }
        }
    }

    private void seasonInfo(CommandSender sender) {
        Season season = plugin.season();
        if (season == null) {
            noSeason(sender);
            return;
        }
        Season next = plugin.configs().seasons().next(Instant.now());
        Map<String, String> values = new HashMap<>();
        values.put("season", season.name());
        values.put("season_id", season.id());
        values.put("season_ends", TimeFormat.format(season.remaining(Instant.now())));
        values.put("max_tier", String.valueOf(season.content().maxTier()));
        values.put("players", String.valueOf(plugin.leaderboard().players()));
        values.put("next", next == null ? "-" : next.name() + " (" + TimeFormat.format(Duration.between(Instant.now(), next.start())) + ")");
        for (String line : settings().lines("admin-season")) {
            MessageService.send(sender, line.replace("<prefix>", settings().message("prefix")), values);
        }
    }

    // ------------------------------------------------------------------ tab completion

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String alias,
                                      @NotNull String[] args) {
        List<String> options = new ArrayList<>();
        boolean admin = sender.hasPermission(ADMIN);
        if (args.length == 1) {
            options.addAll(List.of("help", "challenges", "claim", "premium", "skip", "top", "stash", "info"));
            if (admin) {
                options.addAll(List.of("admin", "reload"));
            }
        } else if (args[0].equalsIgnoreCase("admin") && admin) {
            options.addAll(adminOptions(args));
        }
        String last = args[args.length - 1].toLowerCase(Locale.ROOT);
        List<String> out = new ArrayList<>();
        for (String option : options) {
            if (option.toLowerCase(Locale.ROOT).startsWith(last)) {
                out.add(option);
            }
        }
        return out;
    }

    private List<String> adminOptions(String[] args) {
        if (args.length == 2) {
            return List.of("xp", "tier", "premium", "progress", "complete", "reroll", "unclaim", "reset", "booster", "season");
        }
        String sub = args[1].toLowerCase(Locale.ROOT);
        List<String> players = new ArrayList<>();
        Bukkit.getOnlinePlayers().forEach(p -> players.add(p.getName()));
        switch (sub) {
            case "xp" -> {
                if (args.length == 3) {
                    return List.of("give", "take", "set");
                }
                if (args.length == 4) {
                    return players;
                }
            }
            case "tier" -> {
                if (args.length == 3) {
                    return List.of("set", "add");
                }
                if (args.length == 4) {
                    return players;
                }
            }
            case "premium" -> {
                if (args.length == 3) {
                    return List.of("give", "take");
                }
                if (args.length == 4) {
                    return players;
                }
            }
            case "booster" -> {
                if (args.length == 3) {
                    return List.of("start", "stop", "info");
                }
                if (args.length == 4 && args[2].equalsIgnoreCase("start")) {
                    return List.of("1.5", "2", "3");
                }
                if (args.length == 5 && args[2].equalsIgnoreCase("start")) {
                    return List.of("30m", "1h", "2h", "1d");
                }
            }
            case "unclaim" -> {
                if (args.length == 3) {
                    return players;
                }
                if (args.length == 5) {
                    return List.of("free", "premium");
                }
            }
            case "progress" -> {
                if (args.length == 3) {
                    return players;
                }
                if (args.length == 4) {
                    List<String> types = new ArrayList<>();
                    for (ChallengeType type : ChallengeType.values()) {
                        types.add(type.key());
                    }
                    return types;
                }
            }
            case "complete" -> {
                if (args.length == 3) {
                    return players;
                }
                if (args.length == 4) {
                    Player player = Bukkit.getPlayerExact(args[2]);
                    PassData data = player == null ? null : plugin.passes().get(player.getUniqueId());
                    List<String> ids = new ArrayList<>();
                    if (data != null) {
                        for (ChallengePeriod period : ChallengePeriod.values()) {
                            data.challenges(period).challenges().forEach(c -> {
                                if (!c.completed()) {
                                    ids.add(c.id());
                                }
                            });
                        }
                    }
                    return ids;
                }
            }
            case "reroll", "reset" -> {
                if (args.length == 3) {
                    return players;
                }
            }
            default -> {
                return List.of();
            }
        }
        return List.of();
    }
}
