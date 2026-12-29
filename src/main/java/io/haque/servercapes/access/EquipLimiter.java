package io.haque.servercapes.access;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** One equip or unequip per second and player. */
public final class EquipLimiter {
    private static final long WAIT_MILLIS = 1000;

    private final Map<UUID, Long> lastAllowed = new HashMap<>();

    public boolean allow(UUID player, long nowMillis) {
        Long last = lastAllowed.get(player);
        if (last != null && nowMillis - last < WAIT_MILLIS) {
            return false;
        }
        lastAllowed.put(player, nowMillis);
        return true;
    }

    public void forget(UUID player) {
        lastAllowed.remove(player);
    }
}
