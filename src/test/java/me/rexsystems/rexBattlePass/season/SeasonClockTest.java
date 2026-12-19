package me.rexsystems.rexBattlePass.season;

import me.rexsystems.rexBattlePass.reward.Reward;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class SeasonClockTest {

    private static final ZoneId UTC = ZoneOffset.UTC;
    private static final SeasonContent CONTENT = new SeasonContent(XpCurve.linear(10, 100), Map.of(), 0, Reward.NONE);

    private static Instant at(String time) {
        return LocalDateTime.parse(time).toInstant(ZoneOffset.UTC);
    }

    @Test
    void oneOffSeasonRunsBetweenItsDates() {
        SeasonTemplate winter = new SeasonTemplate("winter", "Winter", LocalDateTime.parse("2027-01-01T00:00"),
                LocalDateTime.parse("2027-02-01T00:00"), false, null, CONTENT);
        SeasonClock clock = new SeasonClock(List.of(winter), UTC);
        assertNull(clock.active(at("2026-12-31T23:59")));
        assertEquals("winter", clock.active(at("2027-01-15T12:00")).id());
        assertNull(clock.active(at("2027-02-01T00:00")));
        assertEquals("winter", clock.next(at("2026-12-01T00:00")).id());
    }

    @Test
    void repeatingSeasonCountsCopies() {
        SeasonTemplate monthly = new SeasonTemplate("pass", "Season {cycle}", LocalDateTime.parse("2027-01-01T00:00"),
                null, true, Duration.ofDays(30), CONTENT);
        SeasonClock clock = new SeasonClock(List.of(monthly), UTC);
        Season first = clock.active(at("2027-01-10T00:00"));
        assertEquals("pass-1", first.id());
        assertEquals("Season 1", first.name());
        Season third = clock.active(at("2027-03-05T00:00"));
        assertEquals("pass-3", third.id());
        assertEquals(at("2027-03-02T00:00"), third.start());
        assertEquals("pass-4", clock.next(at("2027-03-05T00:00")).id());
        Season old = clock.byId("pass-2");
        assertNotNull(old);
        assertEquals(at("2027-01-31T00:00"), old.start());
        assertNull(clock.byId("pass-x"));
        assertNull(clock.byId("pass-0"));
    }

    @Test
    void laterStartWinsWhenSeasonsOverlap() {
        SeasonTemplate monthly = new SeasonTemplate("pass", "Pass", LocalDateTime.parse("2027-01-01T00:00"),
                null, true, Duration.ofDays(30), CONTENT);
        SeasonTemplate event = new SeasonTemplate("halloween", "Halloween", LocalDateTime.parse("2027-01-20T00:00"),
                LocalDateTime.parse("2027-01-25T00:00"), false, null, CONTENT);
        SeasonClock clock = new SeasonClock(List.of(monthly, event), UTC);
        assertEquals("halloween", clock.active(at("2027-01-21T00:00")).id());
        assertEquals("pass-1", clock.active(at("2027-01-26T00:00")).id());
    }

    @Test
    void timeZoneShiftsStart() {
        SeasonTemplate winter = new SeasonTemplate("winter", "Winter", LocalDateTime.parse("2027-01-01T00:00"),
                LocalDateTime.parse("2027-02-01T00:00"), false, null, CONTENT);
        SeasonClock clock = new SeasonClock(List.of(winter), ZoneId.of("Europe/Bucharest"));
        assertNotNull(clock.active(at("2026-12-31T22:30")));
    }

    @Test
    void elapsedFraction() {
        SeasonTemplate winter = new SeasonTemplate("w", "W", LocalDateTime.parse("2027-01-01T00:00"),
                LocalDateTime.parse("2027-01-11T00:00"), false, null, CONTENT);
        Season season = new SeasonClock(List.of(winter), UTC).active(at("2027-01-06T00:00"));
        assertEquals(0.5D, season.elapsedFraction(at("2027-01-06T00:00")), 1e-9);
        assertEquals(Duration.ofDays(5), season.remaining(at("2027-01-06T00:00")));
    }
}
