package dev.mysticpowers.manager;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * Timestamp-based cooldowns: no per-tick task. Entries are removed lazily when read and
 * by {@link #purgeExpired()}. Main thread only.
 */
public final class CooldownManager {

    private final Map<UUID, Map<String, Long>> expiries = new HashMap<>();

    public void start(UUID player, String abilityId, long millis) {
        if (millis <= 0L) {
            return;
        }
        expiries.computeIfAbsent(player, k -> new HashMap<>())
                .put(abilityId, System.currentTimeMillis() + millis);
    }

    /** Milliseconds left, or 0 when ready. */
    public long remaining(UUID player, String abilityId) {
        Map<String, Long> map = expiries.get(player);
        if (map == null) {
            return 0L;
        }
        Long end = map.get(abilityId);
        if (end == null) {
            return 0L;
        }
        long left = end - System.currentTimeMillis();
        if (left <= 0L) {
            map.remove(abilityId);
            if (map.isEmpty()) {
                expiries.remove(player);
            }
            return 0L;
        }
        return left;
    }

    public boolean isReady(UUID player, String abilityId) {
        return remaining(player, abilityId) == 0L;
    }

    public void reset(UUID player, String abilityId) {
        Map<String, Long> map = expiries.get(player);
        if (map != null) {
            map.remove(abilityId);
            if (map.isEmpty()) {
                expiries.remove(player);
            }
        }
    }

    public void clear(UUID player) {
        expiries.remove(player);
    }

    /** Drops expired entries (also of offline players) so the map cannot grow forever. */
    public void purgeExpired() {
        long now = System.currentTimeMillis();
        Iterator<Map.Entry<UUID, Map<String, Long>>> players = expiries.entrySet().iterator();
        while (players.hasNext()) {
            Map<String, Long> map = players.next().getValue();
            map.values().removeIf(end -> end <= now);
            if (map.isEmpty()) {
                players.remove();
            }
        }
    }

    public void clearAll() {
        expiries.clear();
    }
}
