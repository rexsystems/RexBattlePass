package me.rexsystems.rexBattlePass.util;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

/**
 * Whole numbers for messages: {@code 12,500} or {@code 12.5K}.
 */
public final class Numbers {

    private static final String[] SUFFIXES = {"", "K", "M", "B", "T"};

    private Numbers() {
    }

    public static String format(long value, boolean compact) {
        if (!compact || Math.abs(value) < 1000) {
            DecimalFormat format = new DecimalFormat("#,##0", DecimalFormatSymbols.getInstance(Locale.ROOT));
            return format.format(value);
        }
        double shown = Math.abs((double) value);
        int index = 0;
        while (shown >= 1000 && index < SUFFIXES.length - 1) {
            shown /= 1000;
            index++;
        }
        DecimalFormat format = new DecimalFormat("0.#", DecimalFormatSymbols.getInstance(Locale.ROOT));
        format.setRoundingMode(java.math.RoundingMode.DOWN);
        return (value < 0 ? "-" : "") + format.format(shown) + SUFFIXES[index];
    }

    public static String multiplier(double value) {
        DecimalFormat format = new DecimalFormat("0.##", DecimalFormatSymbols.getInstance(Locale.ROOT));
        return format.format(value) + "x";
    }

    public static Long parseLong(String raw) {
        if (raw == null) {
            return null;
        }
        try {
            return Long.parseLong(raw.trim().replace(",", "").replace("_", ""));
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    public static Integer parseInt(String raw) {
        Long value = parseLong(raw);
        if (value == null || value > Integer.MAX_VALUE || value < Integer.MIN_VALUE) {
            return null;
        }
        return value.intValue();
    }
}
