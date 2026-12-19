package me.rexsystems.rexBattlePass.listener;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Remembers blocks players placed for a while, so breaking them again doesn't count for XP and challenges.
 */
public final class PlacedBlocks {

    private final Map<String, Long> placed = new ConcurrentHashMap<>();

    public static String key(String world, int x, int y, int z) {
        return world + ':' + x + ':' + y + ':' + z;
    }

    public void mark(String key, long now) {
        placed.put(key, now);
    }

    /**
     * Forgets the block and says whether a player had placed it.
     */
    public boolean consume(String key) {
        return placed.remove(key) != null;
    }

    public void forget(String key) {
        placed.remove(key);
    }

    /**
     * Drops entries older than {@code maxAgeMillis}.
     */
    public int purge(long now, long maxAgeMillis) {
        int before = placed.size();
        placed.entrySet().removeIf(entry -> now - entry.getValue() > maxAgeMillis);
        return before - placed.size();
    }

    public int size() {
        return placed.size();
    }

    public void clear() {
        placed.clear();
    }
}
