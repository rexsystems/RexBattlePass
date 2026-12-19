package me.rexsystems.rexBattlePass.challenge;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.TemporalAdjusters;

/**
 * When daily and weekly challenges start over. Each period is named by the date it started on.
 */
public record ResetSchedule(ZoneId zone, LocalTime dailyTime, DayOfWeek weeklyDay, LocalTime weeklyTime) {

    public ResetSchedule {
        zone = zone == null ? ZoneId.systemDefault() : zone;
        dailyTime = dailyTime == null ? LocalTime.MIDNIGHT : dailyTime;
        weeklyDay = weeklyDay == null ? DayOfWeek.MONDAY : weeklyDay;
        weeklyTime = weeklyTime == null ? LocalTime.MIDNIGHT : weeklyTime;
    }

    public ZonedDateTime periodStart(ChallengePeriod period, Instant now) {
        ZonedDateTime local = now.atZone(zone);
        if (period == ChallengePeriod.WEEKLY) {
            LocalDate day = local.toLocalDate().with(TemporalAdjusters.previousOrSame(weeklyDay));
            ZonedDateTime start = ZonedDateTime.of(day, weeklyTime, zone);
            return start.isAfter(local) ? ZonedDateTime.of(day.minusWeeks(1), weeklyTime, zone) : start;
        }
        ZonedDateTime today = ZonedDateTime.of(local.toLocalDate(), dailyTime, zone);
        return today.isAfter(local) ? ZonedDateTime.of(local.toLocalDate().minusDays(1), dailyTime, zone) : today;
    }

    public ZonedDateTime nextReset(ChallengePeriod period, Instant now) {
        ZonedDateTime start = periodStart(period, now);
        if (period == ChallengePeriod.WEEKLY) {
            return ZonedDateTime.of(start.toLocalDate().plusWeeks(1), weeklyTime, zone);
        }
        return ZonedDateTime.of(start.toLocalDate().plusDays(1), dailyTime, zone);
    }

    /**
     * @return the date the current daily or weekly period started on, for example {@code 2026-12-19}.
     */
    public String periodKey(ChallengePeriod period, Instant now) {
        return periodStart(period, now).toLocalDate().toString();
    }
}
