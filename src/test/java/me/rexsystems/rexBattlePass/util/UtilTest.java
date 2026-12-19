package me.rexsystems.rexBattlePass.util;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class UtilTest {

    @Test
    void durations() {
        assertEquals(Duration.ofDays(30), DurationParser.parse("30d"));
        assertEquals(Duration.ofHours(2).plusMinutes(30), DurationParser.parse("2h30m"));
        assertEquals(Duration.ofDays(14), DurationParser.parse("2w"));
        assertEquals(Duration.ofMinutes(90), DurationParser.parse("90"));
        assertNull(DurationParser.parse("abc"));
        assertNull(DurationParser.parse("5x"));
        assertNull(DurationParser.parse("0"));
        assertNull(DurationParser.parse(""));
    }

    @Test
    void numbers() {
        assertEquals("12,500", Numbers.format(12_500, false));
        assertEquals("12.5K", Numbers.format(12_500, true));
        assertEquals("999", Numbers.format(999, true));
        assertEquals("1.5x", Numbers.multiplier(1.5));
        assertEquals(42L, Numbers.parseLong("42"));
        assertNull(Numbers.parseInt("x"));
    }
}
