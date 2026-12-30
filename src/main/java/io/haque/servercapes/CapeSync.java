package io.haque.servercapes;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.SortedSet;
import java.util.TreeSet;
import java.util.UUID;

import io.haque.servercapes.catalog.Cape;
import io.haque.servercapes.catalog.CapeCatalog;
import io.haque.servercapes.network.CapeNetwork;
import io.haque.servercapes.network.CatalogMessage;
import io.haque.servercapes.network.EquippedMessage;
import io.haque.servercapes.network.TextureMessage;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** Tells the clients which capes exist and who wears them. */
final class CapeSync {
    private final MinecraftServer server;
    /** What clients were last told about online players. */
    private Map<UUID, String> shown = new HashMap<>();

    CapeSync(MinecraftServer server) {
        this.server = server;
    }

    void join(ServerPlayer player, CapeCatalog catalog) {
        Map<String, String> hashes = new LinkedHashMap<>();
        catalog.capes().values().forEach(cape -> hashes.put(cape.id(), cape.hash()));
        CapeNetwork.send(player, new CatalogMessage(hashes));
        catalog.capes().values().forEach(cape -> CapeNetwork.send(player, texture(cape)));
        if (!shown.isEmpty()) {
            CapeNetwork.send(player, new EquippedMessage(shown));
        }
    }

    void leave(UUID player) {
        // Not syncShown: the player is still in the player list at this event
        if (shown.remove(player) != null) {
            sendToAll(new EquippedMessage(Map.of(player, "")));
        }
    }

    /** Sends what differs from last time. {@code now} holds the cape of every online player who shows one. */
    void syncShown(Map<UUID, String> now) {
        Map<UUID, String> changes = new HashMap<>();
        shown.keySet().forEach(id -> changes.put(id, ""));
        changes.putAll(now);
        changes.entrySet().removeIf(change -> change.getValue().equals(shown.get(change.getKey())));
        shown = now;
        if (!changes.isEmpty()) {
            sendToAll(new EquippedMessage(changes));
        }
    }

    void sendCatalogChanges(CapeCatalog catalog, CapeCatalog.Changes changes) {
        SortedSet<String> updated = new TreeSet<>(changes.added());
        updated.addAll(changes.changed());
        Map<String, String> hashes = new LinkedHashMap<>();
        updated.forEach(id -> hashes.put(id, catalog.capes().get(id).hash()));
        changes.removed().forEach(id -> hashes.put(id, ""));
        if (hashes.isEmpty()) {
            return;
        }
        sendToAll(new CatalogMessage(hashes));
        updated.forEach(id -> sendToAll(texture(catalog.capes().get(id))));
    }

    private void sendToAll(Object message) {
        server.getPlayerList().getPlayers().forEach(player -> CapeNetwork.send(player, message));
    }

    private static TextureMessage texture(Cape cape) {
        return new TextureMessage(cape.id(), cape.png());
    }
}
