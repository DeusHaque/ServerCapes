package io.haque.servercapes;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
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
import io.haque.servercapes.catalog.CapeCatalog;
import io.haque.servercapes.catalog.CapeFolder;
import io.haque.servercapes.command.CapeTexts;
import io.haque.servercapes.storage.PlayerCapes;
import io.haque.servercapes.storage.PlayerStore;
import net.minecraft.Util;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** The cape state of the running server. Server thread only, apart from {@link #requestCheck}. */
public final class CapeServer {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int CHECK_INTERVAL_TICKS = 600;

    @Nullable
    private static volatile CapeServer current;

    private final MinecraftServer server;
    private final Path folder;
    @Nullable
    private final BiPredicate<ServerPlayer, String> rankAccess;
    private final EquipLimiter limiter = new EquipLimiter();
    private final CapeSync sync;
    private CapeCatalog catalog;
    /** Null while capes are locked, because players.json could not be read. */
    @Nullable
    private PlayerStore store;
    private int ticks;
    private volatile boolean checkRequested;

    public enum EquipResult {
        NOT_OWNED, ALREADY_WORN, EQUIPPED
    }

    public record Reload(@Nullable CapeCatalog.Changes changes, List<String> problems, int ignored,
            boolean stillLocked, boolean saved) {
    }

    private CapeServer(MinecraftServer server, Path folder, @Nullable BiPredicate<ServerPlayer, String> rankAccess) {
        this.server = server;
        this.folder = folder;
        this.rankAccess = rankAccess;
        sync = new CapeSync(server);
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
        return server.getPlayerList().getPlayer(id);
    }

    public void join(ServerPlayer player) {
        sync.join(player, catalog);
        check(player);
        commit();
    }

    public void leave(ServerPlayer player) {
        limiter.forget(player.getUUID());
        sync.leave(player.getUUID());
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
        return onGrantChanged(player, store.get(player).grants.add(cape));
    }

    public boolean revoke(UUID player, String cape) {
        return onGrantChanged(player, store.get(player).grants.remove(cape));
    }

    private boolean onGrantChanged(UUID player, boolean changed) {
        if (changed) {
            store.markChanged();
            ServerPlayer online = online(player);
            if (online != null) {
                check(online);
            }
        }
        return changed;
    }

    public EquipResult equip(ServerPlayer player, String cape) {
        // Pick up rank changes first
        check(player);
        if (!access(player).contains(cape)) {
            return EquipResult.NOT_OWNED;
        }
        if (cape.equals(store.get(player.getUUID()).equipped)) {
            return EquipResult.ALREADY_WORN;
        }
        wear(player.getUUID(), cape);
        return EquipResult.EQUIPPED;
    }

    public void unequip(UUID player) {
        wear(player, null);
    }

    private void wear(UUID player, @Nullable String cape) {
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
            sync.sendCatalogChanges(catalog, changes);
        } else {
            catalog = catalog.afterRejected(scan.catalog());
        }
        LOGGER.info("Reload {}: {} capes, {} problems, {} other items",
                changes == null ? "rejected" : "done", catalog.capes().size(), scan.problems().size(), scan.ignored());
        // Online players get a message, so check them first
        server.getPlayerList().getPlayers().forEach(this::check);
        unequipDeleted();
        boolean saved = commit();
        return new Reload(changes, scan.problems(), scan.ignored(), store == null, saved);
    }

    /** Saves what has changed and shows it to the clients. */
    public boolean commit() {
        boolean saved = save();
        sync.syncShown(wornNow());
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

    private Map<UUID, String> wornNow() {
        Map<UUID, String> worn = new HashMap<>();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            String cape = store == null ? null : store.get(player.getUUID()).equipped;
            if (cape != null && catalog.contains(cape)) {
                worn.put(player.getUUID(), cape);
            }
        }
        return worn;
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
        unequipDeleted();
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

    /** Unequips capes whose file was deleted. */
    private void unequipDeleted() {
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

    private static void tell(ServerPlayer player, Component text) {
        player.sendMessage(text, Util.NIL_UUID);
    }
}
