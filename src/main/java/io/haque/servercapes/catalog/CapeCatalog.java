package io.haque.servercapes.catalog;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.SortedMap;
import java.util.SortedSet;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * The loaded capes. {@code skipped} holds the IDs of files that are there but were not loaded.
 */
public record CapeCatalog(SortedMap<String, Cape> capes, Set<String> skipped, boolean folderReadable) {

    public record Changes(SortedSet<String> added, SortedSet<String> changed, SortedSet<String> removed) {
    }

    public static CapeCatalog unreadable() {
        return new CapeCatalog(Collections.emptySortedMap(), Set.of(), false);
    }

    public boolean contains(String id) {
        return capes.containsKey(id);
    }

    /** Whether the file is really missing, so that selections of it may be cleared. */
    public boolean isGone(String id) {
        return folderReadable && !contains(id) && !skipped.contains(id);
    }

    /** These capes still, but knowing which files a rejected scan found, so that none of those counts as gone. */
    public CapeCatalog afterRejected(CapeCatalog scanned) {
        Set<String> present = new HashSet<>(skipped);
        present.addAll(scanned.skipped);
        present.addAll(scanned.capes.keySet());
        return new CapeCatalog(capes, present, folderReadable && scanned.folderReadable);
    }

    public Changes changesTo(CapeCatalog next) {
        SortedSet<String> added = new TreeSet<>(next.capes.keySet());
        added.removeAll(capes.keySet());
        SortedSet<String> removed = new TreeSet<>(capes.keySet());
        removed.removeAll(next.capes.keySet());
        SortedSet<String> changed = new TreeSet<>();
        for (Cape cape : capes.values()) {
            Cape other = next.capes.get(cape.id());
            if (other != null && !other.hash().equals(cape.hash())) {
                changed.add(cape.id());
            }
        }
        return new Changes(added, changed, removed);
    }
}
