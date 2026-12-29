package io.haque.servercapes.access;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Finds the players a typed name can mean. */
public final class PlayerNames {
    public record Target(UUID id, String name) {
    }

    private PlayerNames() {
    }

    /** An online player wins; otherwise every known player last seen under that name. */
    public static List<Target> find(String typed, Map<UUID, String> online, Map<UUID, String> known) {
        List<Target> found = matches(typed, online);
        return found.isEmpty() ? matches(typed, known) : found;
    }

    private static List<Target> matches(String typed, Map<UUID, String> players) {
        return players.entrySet().stream()
                .filter(player -> player.getValue().equalsIgnoreCase(typed))
                .map(player -> new Target(player.getKey(), player.getValue()))
                .toList();
    }
}
