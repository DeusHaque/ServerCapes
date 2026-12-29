package io.haque.servercapes;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import org.apache.commons.io.FileUtils;

/** A CapeServer on a folder of its own, with fake players and ranks. */
final class CapeTestServer implements AutoCloseable {
    final Path folder;
    /** Entries like "Alice wizard". */
    final Set<String> ranks = new HashSet<>();
    private final MinecraftServer server;
    private final boolean withRanks;
    private final List<TestPlayer> players = new ArrayList<>();

    CapeTestServer(GameTestHelper helper, boolean withRanks) {
        server = helper.getLevel().getServer();
        this.withRanks = withRanks;
        try {
            folder = Files.createTempDirectory("servercapes");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static void assertEquals(Object expected, Object actual) {
        if (!Objects.equals(expected, actual)) {
            throw new GameTestAssertException("expected " + expected + " but was " + actual);
        }
    }

    void putCape(String id, int argb) {
        write("capes/" + id + ".png", TestPngs.solid(64, 32, argb));
    }

    void removeCape(String id) {
        try {
            Files.delete(folder.resolve("capes/" + id + ".png"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    void write(String file, byte[] content) {
        try {
            Path target = folder.resolve(file);
            Files.createDirectories(target.getParent());
            Files.write(target, content);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    void start() {
        CapeServer.start(server, folder,
                withRanks ? (player, cape) -> ranks.contains(player.getGameProfile().getName() + " " + cape) : null);
    }

    TestPlayer join(String name) {
        TestPlayer player = TestPlayer.join(server, name, true);
        players.add(player);
        return player;
    }

    @Override
    public void close() {
        players.forEach(TestPlayer::leave);
        CapeServer.stop();
        try {
            FileUtils.deleteDirectory(folder.toFile());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
