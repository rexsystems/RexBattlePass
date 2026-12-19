package me.rexsystems.rexBattlePass.season;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

/**
 * Picks the running season from the templates in seasons.yml. When two overlap, the one that started last wins, so
 * a one-off event season can sit on top of a repeating one.
 */
public final class SeasonClock {

    private final List<SeasonTemplate> templates;
    private final ZoneId zone;

    public SeasonClock(List<SeasonTemplate> templates, ZoneId zone) {
        this.templates = templates == null ? List.of() : List.copyOf(templates);
        this.zone = zone == null ? ZoneId.systemDefault() : zone;
    }

    public List<SeasonTemplate> templates() {
        return templates;
    }

    public ZoneId zone() {
        return zone;
    }

    public Season active(Instant now) {
        Season best = null;
        for (SeasonTemplate template : templates) {
            Season season = instanceAt(template, now);
            if (season != null && season.running(now) && (best == null || season.start().isAfter(best.start()))) {
                best = season;
            }
        }
        return best;
    }

    /**
     * @return the season that starts soonest after {@code now}, or null when none is planned.
     */
    public Season next(Instant now) {
        Season best = null;
        for (SeasonTemplate template : templates) {
            Season candidate;
            Instant start = instant(template.start());
            if (start.isAfter(now)) {
                candidate = build(template, start, 1);
            } else if (template.repeat()) {
                Season current = instanceAt(template, now);
                candidate = current == null ? null : build(template, current.end(), current.cycle() + 1);
            } else {
                candidate = null;
            }
            if (candidate != null && candidate.start().isAfter(now)
                    && (best == null || candidate.start().isBefore(best.start()))) {
                best = candidate;
            }
        }
        return best;
    }

    /**
     * Finds a season by its id, also older copies of repeating seasons like {@code summer-2}.
     */
    public Season byId(String id) {
        if (id == null) {
            return null;
        }
        for (SeasonTemplate template : templates) {
            if (!template.repeat() && template.id().equalsIgnoreCase(id)) {
                return build(template, instant(template.start()), 1);
            }
            if (template.repeat()) {
                String prefix = template.id() + "-";
                if (id.regionMatches(true, 0, prefix, 0, prefix.length())) {
                    try {
                        int cycle = Integer.parseInt(id.substring(prefix.length()));
                        if (cycle >= 1) {
                            Instant start = instant(template.start()).plus(template.length().multipliedBy(cycle - 1L));
                            return build(template, start, cycle);
                        }
                    } catch (NumberFormatException ignored) {
                        // Not a copy of this template.
                    }
                }
            }
        }
        return null;
    }

    private Season instanceAt(SeasonTemplate template, Instant now) {
        Instant start = instant(template.start());
        if (now.isBefore(start)) {
            return null;
        }
        if (!template.repeat()) {
            return build(template, start, 1);
        }
        long lengthMillis = template.length().toMillis();
        long passed = Duration.between(start, now).toMillis();
        long index = passed / lengthMillis;
        return build(template, start.plus(template.length().multipliedBy(index)), (int) Math.min(Integer.MAX_VALUE - 1, index + 1));
    }

    private Season build(SeasonTemplate template, Instant start, int cycle) {
        if (template.repeat()) {
            Instant end = start.plus(template.length());
            String id = template.id() + "-" + cycle;
            String name = template.name().replace("{cycle}", String.valueOf(cycle));
            return new Season(id, name, start, end, cycle, template);
        }
        // A one-off season without an end date simply runs for a very long time.
        Instant end = template.end() == null ? start.plus(Duration.ofDays(36_500)) : instant(template.end());
        return new Season(template.id(), template.name().replace("{cycle}", "1"), start, end, 1, template);
    }

    private Instant instant(LocalDateTime time) {
        return time.atZone(zone).toInstant();
    }
}
