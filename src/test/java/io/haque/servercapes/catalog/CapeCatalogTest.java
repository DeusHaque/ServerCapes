package io.haque.servercapes.catalog;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;

import org.junit.jupiter.api.Test;

class CapeCatalogTest {
    /** Capes given as "id" or "id:hash". */
    private static SortedMap<String, Cape> capes(String... entries) {
        SortedMap<String, Cape> capes = new TreeMap<>();
        for (String entry : entries) {
            String[] parts = entry.split(":");
            capes.put(parts[0], new Cape(parts[0], new byte[0], parts[parts.length - 1]));
        }
        return capes;
    }

    @Test
    void aCapeIsGoneOnlyIfItsFileIsReallyMissing() {
        CapeCatalog catalog = new CapeCatalog(capes("wizard"), Set.of("broken"), true);
        assertFalse(catalog.isGone("wizard"));
        assertFalse(catalog.isGone("broken"));
        assertTrue(catalog.isGone("removed"));
        assertFalse(CapeCatalog.unreadable().isGone("removed"));
    }

    @Test
    void afterARejectedScanOnlyMissingFilesAreGone() {
        CapeCatalog old = new CapeCatalog(capes("wizard"), Set.of(), true);
        CapeCatalog kept = old.afterRejected(new CapeCatalog(capes("new"), Set.of("broken"), true));
        assertEquals(Set.of("wizard"), kept.capes().keySet());
        assertFalse(kept.isGone("new"));
        assertFalse(kept.isGone("broken"));
        assertTrue(kept.isGone("removed"));
        assertFalse(old.afterRejected(CapeCatalog.unreadable()).isGone("removed"));
    }

    @Test
    void changesListsAddedChangedAndRemoved() {
        CapeCatalog old = new CapeCatalog(capes("a:h1", "b:h1", "c:h1"), Set.of(), true);
        CapeCatalog next = new CapeCatalog(capes("b:h1", "c:h2", "d:h1"), Set.of(), true);
        CapeCatalog.Changes changes = old.changesTo(next);
        assertEquals(Set.of("d"), changes.added());
        assertEquals(Set.of("c"), changes.changed());
        assertEquals(Set.of("a"), changes.removed());
    }
}
