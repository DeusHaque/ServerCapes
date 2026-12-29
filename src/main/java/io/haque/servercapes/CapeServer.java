package io.haque.servercapes;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.SortedSet;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.BiPredicate;
import java.util.function.Predicate;
import javax.annotation.Nullable;

import com.mojang.logging.LogUtils;
import org.slf4j.Logger;

import io.haque.servercapes.access.AccessRules;
import io.haque.servercapes.access.EquipLimiter;
import io.haque.servercapes.catalog.Cape;
import io.haque.servercapes.catalog.CapeCatalog;
import io.haque.servercapes.catalog.CapeFolder;
import io.haque.servercapes.command.CapeTexts;
import io.haque.servercapes.network.CapeNetwork;
import io.haque.servercapes.network.CatalogMessage;
import io.haque.servercapes.network.EquippedMessage;
import io.haque.servercapes.network.TextureMessage;
import io.haque.servercapes.storage.PlayerCapes;
import io.haque.servercapes.storage.PlayerStore;
import net.minecraft.Util;
import net.minecraft.network.chat.TextComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** The cape state of the running server. Server thread only, apart from {@link #requestCheck}. */
public final class CapeServer {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int CHECK_INTERVAL_TICKS = 600;

    @Nullable
    private static CapeServer current;

    private final MinecraftServer server;
    private final Path folder;
    @Nullable
    private final BiPredicate<ServerPlayer, String> rankAccess;
    private final EquipLimiter limiter = new EquipLimiter();
    private CapeCatalog catalog;
    /** Null while capes are locked, because players.json could not be read. */
    @Nullable
    private PlayerStore store;
    /** What clients were last told about online players. */
    private Map<UUID, String> shown = new HashMap<>();
    private int ticks;
    private volatile boolean checkRequested;

    public record Reload(@Nullable CapeCatalog.Changes changes, List<String> problems, int ignored,
            boolean stillLocked, boolean saved) {
    }

    private CapeServer(MinecraftServer server, Path folder, @Nullable BiPredicate<ServerPlayer, String> rankAccess) {
        this.server = server;
        this.folder = folder;
        this.rankAccess = rankAccess;
    }

    public static void start(MinecraftServer server, Path folder,
            @Nullable BiPredicate<ServerPlayer, String> rankAccess) {
        current = new CapeServer(server, folder, rankAccess);
        current.load();
    }

    public static void stop() {
        if (current != null) {
            current.saveAtStop();
            current = null;
        }
    }

    @Nullable
    public static CapeServer current() {
        return current;
    }

    /** Has every online player checked on the next tick. */
    public static void requestCheck() {
        CapeServer running = current;
        if (running != null) {
            running.checkRequested = true;
        }
    }

    public boolean isLocked() {
        return store == null;
    }

    public boolean hasRanks() {
        return rankAccess != null;
    }

    public CapeCatalog catalog() {
        return catalog;
    }

    /** Only while not locked. */
    public PlayerCapes player(UUID id) {
        return store.get(id);
    }

    public SortedSet<String> grantedIds() {
        return store == null ? new TreeSet<>() : store.grantedIds();
    }

    public SortedSet<String> access(ServerPlayer player) {
        return store == null ? new TreeSet<>()
                : AccessRules.access(store.get(player.getUUID()), catalog, rankOf(player));
    }

    public SortedSet<String> rankCapes(ServerPlayer player) {
        SortedSet<String> capes = new TreeSet<>(catalog.capes().keySet());
        capes.removeIf(rankOf(player).negate());
        return capes;
    }

    private Predicate<String> rankOf(ServerPlayer player) {
        return id -> rankAccess != null && rankAccess.test(player, id);
    }

    @Nullable
    public ServerPlayer online(UUID id) {
        // Not PlayerList.getPlayer: its map is not filled for the players of the game tests
        return server.getPlayerList().getPlayers().stream()
                .filter(player -> player.getUUID().equals(id))
                .findFirst()
                .orElse(null);
    }

    public void join(ServerPlayer player) {
        Map<String, String> hashes = new LinkedHashMap<>();
        catalog.capes().values().forEach(cape -> hashes.put(cape.id(), cape.hash()));
        CapeNetwork.send(player, new CatalogMessage(hashes));
        catalog.capes().values().forEach(cape -> CapeNetwork.send(player, texture(cape)));
        if (!shown.isEmpty()) {
            CapeNetwork.send(player, new EquippedMessage(shown));
        }
        check(player);
        commit();
    }

    public void leave(ServerPlayer player) {
        limiter.forget(player.getUUID());
        // Not syncShown: the player is still in the player list at this event
        if (shown.remove(player.getUUID()) != null) {
            sendToAll(new EquippedMessage(Map.of(player.getUUID(), "")));
        }
    }

    public void tick() {
        if (checkRequested || ++ticks % CHECK_INTERVAL_TICKS == 0) {
            checkRequested = false;
            server.getPlayerList().getPlayers().forEach(this::check);
            commit();
        }
    }

    /** Takes off a lost cape and announces new ones. The caller has to {@link #commit}. */
    public void check(ServerPlayer player) {
        if (store == null) {
            return;
        }
        PlayerCapes capes = store.get(player.getUUID());
        AccessRules.Outcome outcome = AccessRules.check(capes, catalog, access(player));
        if (outcome.changed()) {
            store.markChanged();
        }
        if (outcome.lost() != null) {
            tell(player, CapeTexts.lost(outcome.lost()));
        }
        for (String id : outcome.unlocked()) {
            tell(player, id.equals(outcome.autoEquipped()) ? CapeTexts.unlockedAndWorn(id) : CapeTexts.unlocked(id));
        }
    }

    public boolean grant(UUID player, String cape) {
        return changed(player, store.get(player).grants.add(cape));
    }

    public boolean revoke(UUID player, String cape) {
        return changed(player, store.get(player).grants.remove(cape));
    }

    private boolean changed(UUID player, boolean changed) {
        if (changed) {
            store.markChanged();
            ServerPlayer online = online(player);
            if (online != null) {
                check(online);
            }
        }
        return changed;
    }

    public void wear(UUID player, @Nullable String cape) {
        store.get(player).equipped = cape;
        store.markChanged();
    }

    public boolean mayChangeCape(UUID player) {
        return limiter.allow(player, System.nanoTime() / 1_000_000);
    }

    public Reload reload() {
        if (store == null) {
            readPlayers();
        }
        CapeFolder.Scan scan = readFolder();
        CapeCatalog.Changes changes = null;
        if (scan.problems().isEmpty()) {
            changes = catalog.changesTo(scan.catalog());
            catalog = scan.catalog();
            sendCatalogChanges(changes);
        } else {
            catalog = catalog.afterRejected(scan.catalog());
        }
        LOGGER.info("Reload {}: {} capes, {} problems, {} other items",
                changes == null ? "rejected" : "done", catalog.capes().size(), scan.problems().size(), scan.ignored());
        // Online players first, so that they are told. Then the offline ones
        server.getPlayerList().getPlayers().forEach(this::check);
        clearGone();
        return new Reload(changes, scan.problems(), scan.ignored(), store == null, commit());
    }

    /** Saves what has changed and shows it to the clients. */
    public boolean commit() {
        boolean saved = save();
        syncShown();
        return saved;
    }

    private boolean save() {
        if (store == null) {
            return true;
        }
        try {
            store.saveIfChanged();
            return true;
        } catch (IOException e) {
            LOGGER.error("Could not write players.json in {}", folder, e);
            return false;
        }
    }

    private void syncShown() {
        Map<UUID, String> now = new HashMap<>();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            String cape = store == null ? null : store.get(player.getUUID()).equipped;
            if (cape != null && catalog.contains(cape)) {
                now.put(player.getUUID(), cape);
            }
        }
        Map<UUID, String> changes = new HashMap<>();
        shown.keySet().forEach(id -> changes.put(id, ""));
        changes.putAll(now);
        changes.entrySet().removeIf(change -> change.getValue().equals(shown.get(change.getKey())));
        shown = now;
        if (!changes.isEmpty()) {
            sendToAll(new EquippedMessage(changes));
        }
    }

    private void sendCatalogChanges(CapeCatalog.Changes changes) {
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

    private void load() {
        try {
            Files.createDirectories(folder.resolve("capes"));
        } catch (IOException e) {
            // The scan below reports the folder as a problem too
            LOGGER.error("Could not create the cape folder in {}", folder, e);
        }
        CapeFolder.Scan scan = readFolder();
        catalog = scan.catalog();
        if (!catalog.skipped().isEmpty()) {
            LOGGER.warn("Skipped capes: {}", String.join(", ", new TreeSet<>(catalog.skipped())));
        }
        LOGGER.info("Loaded {} capes, {} problems, {} other items",
                catalog.capes().size(), scan.problems().size(), scan.ignored());
        readPlayers();
        clearGone();
        commit();
    }

    private CapeFolder.Scan readFolder() {
        CapeFolder.Scan scan = CapeFolder.read(folder.resolve("capes"));
        scan.problems().forEach(problem -> LOGGER.error("Cape folder: {}", problem));
        return scan;
    }

    private void readPlayers() {
        Path file = folder.resolve("players.json");
        try {
            store = PlayerStore.load(file);
        } catch (IOException e) {
            LOGGER.error("Could not read {}, so capes are locked", file, e);
        }
    }

    /** Forgets selections of removed files, so that a returned file is not worn again by itself. */
    private void clearGone() {
        if (store != null) {
            store.clearSelections(catalog::isGone);
        }
    }

    private void saveAtStop() {
        if (store != null) {
            try {
                store.saveAtStop();
            } catch (IOException e) {
                LOGGER.error("Could not write players.json in {}", folder, e);
            }
        }
    }

    private static void tell(ServerPlayer player, String text) {
        player.sendMessage(new TextComponent(text), Util.NIL_UUID);
    }
}
