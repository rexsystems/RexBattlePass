package me.rexsystems.rexBattlePass.util;

import java.time.Duration;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads durations like {@code 30d}, {@code 2h30m}, {@code 1w} or {@code 90} (minutes).
 */
public final class DurationParser {

    private static final Pattern PART = Pattern.compile("(\\d+)\\s*([smhdw])");

    private DurationParser() {
    }

    /**
     * @return the duration, or null when the text isn't one.
     */
    public static Duration parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String text = raw.trim().toLowerCase(Locale.ROOT).replace(" ", "");
        if (text.chars().allMatch(Character::isDigit)) {
            try {
                long minutes = Long.parseLong(text);
                return minutes > 0 ? Duration.ofMinutes(minutes) : null;
            } catch (NumberFormatException ex) {
                return null;
            }
        }
        Matcher matcher = PART.matcher(text);
        Duration total = Duration.ZERO;
        int end = 0;
        while (matcher.find()) {
            if (matcher.start() != end) {
                return null;
            }
            end = matcher.end();
            long value;
            try {
                value = Long.parseLong(matcher.group(1));
            } catch (NumberFormatException ex) {
                return null;
            }
            total = total.plus(switch (matcher.group(2)) {
                case "s" -> Duration.ofSeconds(value);
                case "m" -> Duration.ofMinutes(value);
                case "h" -> Duration.ofHours(value);
                case "d" -> Duration.ofDays(value);
                default -> Duration.ofDays(value * 7);
            });
        }
        if (end != text.length() || total.isZero()) {
            return null;
        }
        return total;
    }
}
