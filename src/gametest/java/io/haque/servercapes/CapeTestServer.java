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
import java.util.UUID;

import net.minecraft.commands.CommandSource;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.commands.CommandSource;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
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
        return TestPlayer.join(server, name, true, players);
    }

    TestPlayer joinWithoutMod(String name) {
        return TestPlayer.join(server, name, false, players);
    }

    /** Runs a command as the server console, and returns the lines it was answered with. */
    List<String> console(String command) {
        List<String> lines = new ArrayList<>();
        server.getCommands().performCommand(server.createCommandSourceStack().withSource(new CommandSource() {
            @Override
            public void sendMessage(Component message, UUID sender) {
                lines.add(message.getString());
            }

            @Override
            public boolean acceptsSuccess() {
                return true;
            }

            @Override
            public boolean acceptsFailure() {
                return true;
            }

            @Override
            public boolean shouldInformAdmins() {
                return true;
            }
        }), command);
        return lines;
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
