package io.haque.servercapes.access;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;
import java.util.SortedMap;
import java.util.SortedSet;
import java.util.TreeMap;
import java.util.TreeSet;

import io.haque.servercapes.catalog.Cape;
import io.haque.servercapes.catalog.CapeCatalog;
import io.haque.servercapes.storage.PlayerCapes;
import org.junit.jupiter.api.Test;

class AccessRulesTest {
    private static final CapeCatalog CATALOG = catalog();

    private static CapeCatalog catalog() {
        SortedMap<String, Cape> capes = new TreeMap<>();
        for (String id : List.of("bingo", "wizard")) {
            capes.put(id, new Cape(id, new byte[0], id));
        }
        return new CapeCatalog(capes, Set.of("broken"), true);
    }

    private static PlayerCapes player(String equipped, String... announced) {
        PlayerCapes player = new PlayerCapes();
        player.equipped = equipped;
        player.announced.addAll(List.of(announced));
        return player;
    }

    private static AccessRules.Outcome check(PlayerCapes player, String... access) {
        SortedSet<String> set = new TreeSet<>(List.of(access));
        return AccessRules.check(player, CATALOG, set);
    }

    @Test
    void accessNeedsTheCatalogAndAGrantOrARank() {
        PlayerCapes player = new PlayerCapes();
        player.grants.addAll(List.of("bingo", "old"));
        assertEquals(List.of("bingo", "wizard"), List.copyOf(
                AccessRules.access(player, CATALOG, id -> id.equals("wizard") || id.equals("old"))));
    }

    @Test
    void aNewCapeIsAnnouncedAndEquipped() {
        PlayerCapes player = new PlayerCapes();
        AccessRules.Outcome outcome = check(player, "wizard");
        assertNull(outcome.lost());
        assertEquals(List.of("wizard"), outcome.unlocked());
        assertEquals("wizard", outcome.autoEquipped());
        assertTrue(outcome.changed());
        assertEquals("wizard", player.equipped);
        assertEquals(Set.of("wizard"), player.announced);
    }

    @Test
    void severalNewCapesEquipTheFirst() {
        PlayerCapes player = new PlayerCapes();
        AccessRules.Outcome outcome = check(player, "bingo", "wizard");
        assertEquals(List.of("bingo", "wizard"), outcome.unlocked());
        assertEquals("bingo", outcome.autoEquipped());
        assertEquals("bingo", player.equipped);
    }

    @Test
    void aChosenCapeIsNeverReplaced() {
        PlayerCapes player = player("wizard", "wizard");
        AccessRules.Outcome outcome = check(player, "bingo", "wizard");
        assertEquals(List.of("bingo"), outcome.unlocked());
        assertNull(outcome.autoEquipped());
        assertEquals("wizard", player.equipped);
    }

    @Test
    void aSecondCheckChangesNothing() {
        PlayerCapes player = new PlayerCapes();
        check(player, "wizard");
        AccessRules.Outcome outcome = check(player, "wizard");
        assertNull(outcome.lost());
        assertEquals(List.of(), outcome.unlocked());
        assertNull(outcome.autoEquipped());
        assertFalse(outcome.changed());
        assertEquals("wizard", player.equipped);
        assertEquals(Set.of("wizard"), player.announced);
    }

    @Test
    void losingTheWornCapeTakesItOff() {
        PlayerCapes player = player("wizard", "wizard");
        AccessRules.Outcome outcome = check(player);
        assertEquals("wizard", outcome.lost());
        assertTrue(outcome.changed());
        assertNull(player.equipped);
        assertEquals(Set.of(), player.announced);
    }

    @Test
    void aCapeGotBackIsNewAgain() {
        PlayerCapes player = player("wizard", "wizard");
        check(player);
        assertEquals(List.of("wizard"), check(player, "wizard").unlocked());
    }

    @Test
    void losingAnotherCapeIsSilent() {
        PlayerCapes player = player("wizard", "bingo", "wizard");
        AccessRules.Outcome outcome = check(player, "wizard");
        assertNull(outcome.lost());
        assertEquals(Set.of("wizard"), player.announced);
        assertTrue(outcome.changed());
    }

    @Test
    void aSkippedCapeIsKeptAndCountsAsEquipped() {
        PlayerCapes player = player("broken", "broken");
        AccessRules.Outcome outcome = check(player, "wizard");
        assertNull(outcome.lost());
        assertEquals("broken", player.equipped);
        assertNull(outcome.autoEquipped());
        assertEquals(Set.of("broken", "wizard"), player.announced);
    }

    @Test
    void aRemovedCapeIsTakenOffButStaysAnnounced() {
        PlayerCapes player = player("old", "old");
        AccessRules.Outcome outcome = check(player);
        assertEquals("old", outcome.lost());
        assertTrue(outcome.changed());
        assertNull(player.equipped);
        assertEquals(Set.of("old"), player.announced);
    }
}
