package io.haque.servercapes;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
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
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.player.Player;
import org.apache.commons.io.FileUtils;

/** A CapeServer on a folder of its own, with fake players and ranks. */
final class CapeTestServer implements AutoCloseable {
    static final int RED = 0xFFFF0000;
    static final UUID ALICE = Player.createPlayerUUID("Alice");
    static final UUID BOB = Player.createPlayerUUID("Bob");
    static final String UNLOCKED = "Capes » You unlocked the wizard cape! You are now wearing it. [Take off]";
    static final String LOST = "Capes » You can no longer wear the wizard cape, so it was taken off.";
    static final String NOT_A_PNG = "text";

    final Path folder;
    /** Entries like "Alice wizard". */
    final Set<String> ranks = new HashSet<>();
    private final MinecraftServer server;
    private final boolean withRanks;
    private final List<TestPlayer> players = new ArrayList<>();

    CapeTestServer(GameTestHelper helper) throws IOException {
        this(helper, false);
    }

    private CapeTestServer(GameTestHelper helper, boolean withRanks) throws IOException {
        server = helper.getLevel().getServer();
        this.withRanks = withRanks;
        folder = Files.createTempDirectory("servercapes");
    }

    /** A server, not yet started, with the ranks in {@link #ranks}. */
    static CapeTestServer withRanks(GameTestHelper helper) throws IOException {
        return new CapeTestServer(helper, true);
    }

    /** A running server with these capes and no ranks. */
    static CapeTestServer start(GameTestHelper helper, String... capes) throws IOException {
        CapeTestServer server = new CapeTestServer(helper);
        for (String cape : capes) {
            server.putCape(cape, RED);
        }
        server.start();
        return server;
    }

    static void grant(UUID player, String cape) {
        CapeServer.current().grant(player, cape);
        CapeServer.current().commit();
    }

    static String worn(UUID player) {
        return CapeServer.current().player(player).equipped;
    }

    static void assertEquals(Object expected, Object actual) {
        if (!Objects.equals(expected, actual)) {
            throw new GameTestAssertException("expected " + expected + " but was " + actual);
        }
    }

    void putCape(String id, int argb) throws IOException {
        write("capes/" + id + ".png", TestPngs.solid(64, 32, argb));
    }

    void removeCape(String id) throws IOException {
        Files.delete(folder.resolve("capes/" + id + ".png"));
    }

    void write(String file, String content) throws IOException {
        write(file, content.getBytes(StandardCharsets.UTF_8));
    }

    void write(String file, byte[] content) throws IOException {
        Path target = folder.resolve(file);
        Files.createDirectories(target.getParent());
        Files.write(target, content);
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
    public void close() throws IOException {
        players.forEach(TestPlayer::leave);
        CapeServer.stop();
        FileUtils.deleteDirectory(folder.toFile());
    }
}
