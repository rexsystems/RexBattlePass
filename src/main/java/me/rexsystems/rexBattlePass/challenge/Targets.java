package me.rexsystems.rexBattlePass.challenge;

import java.util.List;
import java.util.Locale;

/**
 * Material and entity name lists with {@code *} wildcards, like {@code *_LOG} or {@code DIAMOND_*}.
 */
public final class Targets {

    private final List<String> patterns;

    public Targets(List<String> patterns) {
        this.patterns = patterns == null ? List.of() : patterns.stream()
                .filter(p -> p != null && !p.isBlank())
                .map(p -> p.trim().toUpperCase(Locale.ROOT))
                .toList();
    }

    public static Targets any() {
        return new Targets(List.of());
    }

    public boolean isAny() {
        return patterns.isEmpty();
    }

    public List<String> patterns() {
        return patterns;
    }

    public boolean matches(String value) {
        if (patterns.isEmpty()) {
            return true;
        }
        if (value == null) {
            return false;
        }
        String upper = value.toUpperCase(Locale.ROOT);
        for (String pattern : patterns) {
            if (wildcard(pattern, upper)) {
                return true;
            }
        }
        return false;
    }

    static boolean wildcard(String pattern, String value) {
        if (pattern.equals("*")) {
            return true;
        }
        if (pattern.indexOf('*') < 0) {
            return pattern.equals(value);
        }
        String[] parts = pattern.split("\\*", -1);
        int index = 0;
        for (int i = 0; i < parts.length; i++) {
            String part = parts[i];
            if (part.isEmpty()) {
                continue;
            }
            if (i == 0) {
                if (!value.startsWith(part)) {
                    return false;
                }
                index = part.length();
                continue;
            }
            if (i == parts.length - 1) {
                return value.length() - part.length() >= index && value.endsWith(part);
            }
            int found = value.indexOf(part, index);
            if (found < 0) {
                return false;
            }
            index = found + part.length();
        }
        return true;
    }
}
