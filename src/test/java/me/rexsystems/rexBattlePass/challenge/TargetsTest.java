package me.rexsystems.rexBattlePass.challenge;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TargetsTest {

    @Test
    void wildcards() {
        Targets targets = new Targets(List.of("*_log", "DIAMOND_*", "STONE", "*nether*"));
        assertTrue(targets.matches("OAK_LOG"));
        assertTrue(targets.matches("diamond_ore"));
        assertTrue(targets.matches("STONE"));
        assertTrue(targets.matches("NETHERRACK"));
        assertTrue(targets.matches("RED_NETHER_BRICKS"));
        assertFalse(targets.matches("STONE_BRICKS"));
        assertFalse(targets.matches("OAK_PLANKS"));
        assertFalse(targets.matches(null));
    }

    @Test
    void emptyMatchesAll() {
        assertTrue(Targets.any().matches("ANYTHING"));
        assertTrue(Targets.any().matches(null));
    }

    @Test
    void middleWildcard() {
        assertTrue(Targets.wildcard("A*C", "ABC"));
        assertTrue(Targets.wildcard("A*C", "AC"));
        assertFalse(Targets.wildcard("AB*BC", "ABC"));
        assertTrue(Targets.wildcard("*", "X"));
    }
}
