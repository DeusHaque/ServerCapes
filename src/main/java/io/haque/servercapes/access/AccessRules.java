package io.haque.servercapes.access;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.SortedSet;
import java.util.TreeSet;
import java.util.function.Predicate;
import javax.annotation.Nullable;

import io.haque.servercapes.catalog.CapeCatalog;
import io.haque.servercapes.storage.PlayerCapes;

/** Which capes a player may wear, and what a change of that does to their data. */
public final class AccessRules {
    public record Outcome(@Nullable String lost, List<String> unlocked, @Nullable String autoEquipped,
            boolean changed) {
    }

    private AccessRules() {
    }

    public static SortedSet<String> access(PlayerCapes player, CapeCatalog catalog, Predicate<String> rank) {
        SortedSet<String> access = new TreeSet<>();
        for (String id : catalog.capes().keySet()) {
            if (player.grants.contains(id) || rank.test(id)) {
                access.add(id);
            }
        }
        return access;
    }

    public static Outcome check(PlayerCapes player, CapeCatalog catalog, SortedSet<String> access) {
        String worn = player.equipped;
        String lost = null;
        // A cape whose file was only skipped is in neither case, so it stays selected.
        if (worn != null && (catalog.contains(worn) && !access.contains(worn) || catalog.isGone(worn))) {
            lost = worn;
            player.equipped = null;
        }

        List<String> unlocked = new ArrayList<>(access);
        unlocked.removeAll(player.announced);
        String autoEquipped = null;
        if (player.equipped == null && !unlocked.isEmpty()) {
            autoEquipped = unlocked.get(0);
            player.equipped = autoEquipped;
        }

        SortedSet<String> announced = new TreeSet<>(access);
        for (String id : player.announced) {
            if (!catalog.contains(id)) {
                announced.add(id);
            }
        }
        boolean changed = !announced.equals(player.announced) || !Objects.equals(worn, player.equipped);
        player.announced.clear();
        player.announced.addAll(announced);
        return new Outcome(lost, unlocked, autoEquipped, changed);
    }
}
