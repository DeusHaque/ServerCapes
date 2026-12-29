package io.haque.servercapes.storage;

import java.util.SortedSet;
import java.util.TreeSet;
import javax.annotation.Nullable;

/** What players.json holds for one player. */
public final class PlayerCapes {
    public final SortedSet<String> grants = new TreeSet<>();
    /** The capes the player has been told about. */
    public final SortedSet<String> announced = new TreeSet<>();
    @Nullable
    public String equipped;

    boolean isEmpty() {
        return grants.isEmpty() && announced.isEmpty() && equipped == null;
    }
}
