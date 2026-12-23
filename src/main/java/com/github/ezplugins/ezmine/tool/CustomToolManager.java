package com.github.ezplugins.ezmine.tool;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Per-player custom tool state. Which actions a tool has always comes from the item being held;
 * this class only remembers what the player toggled.
 */
public class CustomToolManager {

    private final Set<UUID> disabled = ConcurrentHashMap.newKeySet();
    private final Set<UUID> vertical = ConcurrentHashMap.newKeySet();

    private final Map<UUID, Long> lastOreSearch = new ConcurrentHashMap<>();

    /** True when the player's ore searcher is off cooldown; starts a new cooldown when it is. */
    public boolean tryOreSearch(UUID playerId, long cooldownMillis) {
        long now = System.nanoTime() / 1_000_000L;
        Long last = this.lastOreSearch.get(playerId);
        if (last != null && now - last < cooldownMillis) {
            return false;
        }
        this.lastOreSearch.put(playerId, now);
        return true;
    }

    /**
     * Toggles the abilities of the player's tool.
     *
     * @return true when the abilities are now enabled
     */
    public boolean toggle(UUID playerId) {
        if (this.disabled.remove(playerId)) {
            return true;
        }
        this.disabled.add(playerId);
        return false;
    }

    public boolean isEnabled(UUID playerId) {
        return !this.disabled.contains(playerId);
    }

    /**
     * Switches the 3x3 mining direction.
     *
     * @return true when the direction is now vertical
     */
    public boolean toggleVertical(UUID playerId) {
        if (this.vertical.remove(playerId)) {
            return false;
        }
        this.vertical.add(playerId);
        return true;
    }

    public boolean isVertical(UUID playerId) {
        return this.vertical.contains(playerId);
    }

    /** Re-enables abilities, used when the player switches to another item. */
    public void resetToggle(UUID playerId) {
        this.disabled.remove(playerId);
    }

    public void clear(UUID playerId) {
        this.disabled.remove(playerId);
        this.vertical.remove(playerId);
        this.lastOreSearch.remove(playerId);
    }

    public void clearAll() {
        this.disabled.clear();
        this.vertical.clear();
        this.lastOreSearch.clear();
    }
}
