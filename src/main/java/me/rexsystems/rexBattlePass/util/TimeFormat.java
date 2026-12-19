package me.rexsystems.rexBattlePass.util;

import java.time.Duration;

/**
 * Short durations for messages, like {@code 2d 5h} or {@code 14m 3s}.
 */
public final class TimeFormat {

    private TimeFormat() {
    }

    /**
     * Shows the two largest units that are not zero.
     */
    public static String format(Duration duration) {
        long seconds = duration == null ? 0L : Math.max(0L, duration.getSeconds());
        long days = seconds / 86_400;
        long hours = seconds % 86_400 / 3_600;
        long minutes = seconds % 3_600 / 60;
        long secs = seconds % 60;
        long[] values = {days, hours, minutes, secs};
        String[] units = {"d", "h", "m", "s"};
        StringBuilder out = new StringBuilder();
        int shown = 0;
        for (int i = 0; i < values.length && shown < 2; i++) {
            if (values[i] == 0 && shown == 0) {
                continue;
            }
            if (values[i] == 0) {
                break;
            }
            if (!out.isEmpty()) {
                out.append(' ');
            }
            out.append(values[i]).append(units[i]);
            shown++;
        }
        return out.isEmpty() ? "0s" : out.toString();
    }
}
