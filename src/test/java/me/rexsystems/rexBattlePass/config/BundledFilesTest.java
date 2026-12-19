package me.rexsystems.rexBattlePass.config;

import me.rexsystems.rexBattlePass.challenge.ChallengeDefinition;
import me.rexsystems.rexBattlePass.challenge.ChallengePeriod;
import me.rexsystems.rexBattlePass.season.SeasonContent;
import me.rexsystems.rexBattlePass.season.SeasonTemplate;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The files shipped in the jar must load without a single warning, and every message the code sends must exist.
 */
class BundledFilesTest {

    private static YamlConfiguration resource(String name) {
        InputStream stream = BundledFilesTest.class.getClassLoader().getResourceAsStream(name);
        assertTrue(stream != null, name + " is missing from the jar");
        return YamlConfiguration.loadConfiguration(new InputStreamReader(stream, StandardCharsets.UTF_8));
    }

    @Test
    void defaultSeasonLoadsCleanly() {
        List<String> warnings = new ArrayList<>();
        List<SeasonTemplate> seasons = new ContentReader(warnings::add).seasons(resource("seasons.yml"));
        assertEquals(List.of(), warnings);
        assertEquals(1, seasons.size());
        SeasonTemplate main = seasons.get(0);
        assertTrue(main.repeat());
        SeasonContent content = main.content();
        assertEquals(50, content.maxTier());
        for (int tier = 1; tier <= 50; tier++) {
            assertFalse(content.tier(tier).free().empty(), "tier " + tier + " has no free reward");
            assertFalse(content.tier(tier).premium().empty(), "tier " + tier + " has no premium reward");
        }
        assertTrue(content.bonusEnabled());
    }

    @Test
    void defaultChallengesLoadCleanly() {
        List<String> warnings = new ArrayList<>();
        List<ChallengeDefinition> all = new ContentReader(warnings::add).challenges(resource("challenges.yml"));
        assertEquals(List.of(), warnings);
        ChallengeCatalog catalog = new ChallengeCatalog(all);
        assertTrue(catalog.all(ChallengePeriod.DAILY).size() >= 10);
        assertTrue(catalog.all(ChallengePeriod.WEEKLY).size() >= 8);
        assertTrue(catalog.all(ChallengePeriod.SEASON).size() >= 5);
        for (ChallengeDefinition def : all) {
            assertTrue(def.xp() > 0, def.id() + " gives no XP");
            for (String line : def.description()) {
                assertFalse(line.contains("{amount}"), def.id() + " still has {amount}");
            }
        }
    }

    @Test
    void everyMessageTheCodeSendsExists() throws IOException {
        YamlConfiguration config = resource("config.yml");
        Set<String> keys = config.getConfigurationSection("messages").getKeys(false);
        Pattern call = Pattern.compile("(prefixed|message|lines|send|broadcast)\\(");
        Pattern literal = Pattern.compile("\"([a-z]+(?:-[a-z]+)+)\"");
        Set<String> missing = new TreeSet<>();
        try (Stream<Path> files = Files.walk(Path.of("src/main/java"))) {
            for (Path file : files.filter(p -> p.toString().endsWith(".java")).toList()) {
                for (String line : Files.readAllLines(file)) {
                    if (!call.matcher(line).find() || line.contains("menus") || line.contains("config.")) {
                        continue;
                    }
                    Matcher matcher = literal.matcher(line);
                    while (matcher.find()) {
                        String key = matcher.group(1);
                        if (!keys.contains(key) && !key.startsWith("status-") && !key.startsWith("buttons")) {
                            missing.add(key + " (" + file.getFileName() + ")");
                        }
                    }
                }
            }
        }
        assertEquals(Set.of(), missing);
    }

    @Test
    void configHasEveryMenu() {
        YamlConfiguration config = resource("config.yml");
        for (String menu : List.of("pass", "challenges", "season-challenges", "premium", "top", "stash")) {
            assertTrue(config.isConfigurationSection("menus." + menu), "menus." + menu);
        }
        assertTrue(config.isConfigurationSection("xp.sources"));
        assertEquals(1, config.getInt("config-version"));
    }
}
