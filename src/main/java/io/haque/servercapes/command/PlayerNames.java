package io.haque.servercapes.command;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.mojang.authlib.GameProfile;

/** Finds the players a typed name can mean. */
public final class PlayerNames {
    private PlayerNames() {
    }

    /** An online player wins; otherwise every known player last seen under that name. */
    public static List<GameProfile> find(String typed, Map<UUID, String> online, Map<UUID, String> known) {
        List<GameProfile> found = matches(typed, online);
        return found.isEmpty() ? matches(typed, known) : found;
    }

    private static List<GameProfile> matches(String typed, Map<UUID, String> players) {
        return players.entrySet().stream()
                .filter(player -> player.getValue().equalsIgnoreCase(typed))
                .map(player -> new GameProfile(player.getKey(), player.getValue()))
                .toList();
    }
}
