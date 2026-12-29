package io.haque.servercapes;

import static io.haque.servercapes.CapeTestServer.assertEquals;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.server.ServerStartingEvent;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import org.apache.commons.io.FileUtils;

@GameTestHolder(ServerCapes.MOD_ID)
@PrefixGameTestTemplate(false)
public class CapeServerGameTest {
    private static final int RED = 0xFFFF0000;
    private static final UUID ALICE = Player.createPlayerUUID("Alice");
    private static final UUID BOB = Player.createPlayerUUID("Bob");
    private static final String UNLOCKED = "Capes » You unlocked the wizard cape! You are now wearing it. [Take off]";
    private static final String LOST = "Capes » You can no longer wear the wizard cape, so it was taken off.";
    private static final byte[] NOT_A_PNG = "text".getBytes(StandardCharsets.UTF_8);

    @GameTest(template = "empty")
    public static void theFolderIsMadeAtServerStart(GameTestHelper helper) {
        Path capes = FMLPaths.CONFIGDIR.get().resolve(ServerCapes.MOD_ID).resolve("capes");
        deleteIfEmpty(capes);
        boolean running = CapeServer.current() != null;
        try {
            ServerEvents.starting(new ServerStartingEvent(helper.getLevel().getServer()));
            assertEquals(true, Files.isDirectory(capes));
            // The test server has no FTB Ranks
            assertEquals(false, CapeServer.current().hasRanks());
        } finally {
            if (!running) {
                CapeServer.stop();
            }
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void aGrantWhileOnlineIsAnnouncedAndWorn(GameTestHelper helper) {
        try (CapeTestServer server = new CapeTestServer(helper, false)) {
            server.putCape("wizard", RED);
            server.start();
            TestPlayer alice = server.join("Alice");
            grantAndCommit(ALICE);
            assertEquals(List.of(UNLOCKED), alice.chat());
            assertEquals("wizard", worn(ALICE));
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void aGrantWhileOfflineArrivesAtTheNextJoin(GameTestHelper helper) {
        try (CapeTestServer server = new CapeTestServer(helper, false)) {
            server.putCape("wizard", RED);
            server.start();
            server.join("Alice").leave();
            grantAndCommit(ALICE);
            CapeServer.stop();
            server.start();
            TestPlayer alice = server.join("Alice");
            assertEquals(List.of(UNLOCKED), alice.chat());
            alice.leave();
            assertEquals(List.of(), server.join("Alice").chat());
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void aRevokedCapeIsTakenOff(GameTestHelper helper) {
        try (CapeTestServer server = new CapeTestServer(helper, false)) {
            server.putCape("wizard", RED);
            server.start();
            TestPlayer alice = server.join("Alice");
            grantAndCommit(ALICE);
            alice.chat();
            assertEquals(true, CapeServer.current().revoke(ALICE, "wizard"));
            assertEquals(false, CapeServer.current().revoke(ALICE, "wizard"));
            assertEquals(List.of(LOST), alice.chat());
            assertEquals(null, worn(ALICE));
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void aRankKeepsTheCapeAfterARevoke(GameTestHelper helper) {
        try (CapeTestServer server = new CapeTestServer(helper, true)) {
            server.putCape("wizard", RED);
            server.ranks.add("Alice wizard");
            server.start();
            TestPlayer alice = server.join("Alice");
            grantAndCommit(ALICE);
            alice.chat();
            CapeServer.current().revoke(ALICE, "wizard");
            assertEquals(List.of(), alice.chat());
            assertEquals("wizard", worn(ALICE));
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void aLostRankIsNoticedOnTheNextTickAfterAnEvent(GameTestHelper helper) {
        try (CapeTestServer server = new CapeTestServer(helper, true)) {
            TestPlayer alice = joinWithRank(server);
            server.ranks.clear();
            CapeServer.requestCheck();
            CapeServer.current().tick();
            assertEquals(List.of(LOST), alice.chat());
            assertEquals(null, worn(ALICE));
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void aLostRankIsNoticedWithin600TicksWithoutAnEvent(GameTestHelper helper) {
        try (CapeTestServer server = new CapeTestServer(helper, true)) {
            TestPlayer alice = joinWithRank(server);
            server.ranks.clear();
            for (int i = 0; i < 600; i++) {
                CapeServer.current().tick();
            }
            assertEquals(List.of(LOST), alice.chat());
            assertEquals(null, worn(ALICE));
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void aRemovedFileTakesTheCapeOffForEveryone(GameTestHelper helper) {
        try (CapeTestServer server = new CapeTestServer(helper, false)) {
            server.putCape("wizard", RED);
            server.start();
            TestPlayer alice = server.join("Alice");
            TestPlayer bob = server.join("Bob");
            grantAndCommit(ALICE);
            grantAndCommit(BOB);
            bob.leave();
            alice.chat();

            server.removeCape("wizard");
            CapeServer.current().reload();
            server.putCape("wizard", RED);
            CapeServer.current().reload();
            bob = server.join("Bob");

            assertEquals(List.of(LOST), alice.chat());
            assertEquals(List.of(), bob.chat());
            assertEquals(Set.of("wizard"), CapeServer.current().player(ALICE).grants);
            assertEquals(Set.of("wizard"), CapeServer.current().player(BOB).grants);
            assertEquals(null, worn(ALICE));
            assertEquals(null, worn(BOB));
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void aBrokenFileAtStartKeepsTheSelection(GameTestHelper helper) {
        try (CapeTestServer server = new CapeTestServer(helper, false)) {
            wearAndLeave(server);
            server.write("capes/wizard.png", NOT_A_PNG);
            CapeServer.stop();
            server.start();
            TestPlayer alice = server.join("Alice");
            assertEquals("wizard", worn(ALICE));
            server.putCape("wizard", RED);
            CapeServer.current().reload();
            assertEquals("wizard", worn(ALICE));
            assertEquals(true, CapeServer.current().catalog().contains("wizard"));
            assertEquals(List.of(), alice.chat());
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void anUnreadableFolderAtStartKeepsEverySelection(GameTestHelper helper) {
        try (CapeTestServer server = new CapeTestServer(helper, false)) {
            wearAndLeave(server);
            CapeServer.stop();
            delete(server.folder.resolve("capes"));
            server.write("capes", NOT_A_PNG);
            server.start();
            server.join("Alice");
            assertEquals("wizard", worn(ALICE));
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void aFileRemovedWhileStoppedClearsTheSelection(GameTestHelper helper) {
        try (CapeTestServer server = new CapeTestServer(helper, false)) {
            wearAndLeave(server);
            CapeServer.stop();
            server.removeCape("wizard");
            server.start();
            server.putCape("wizard", RED);
            CapeServer.current().reload();
            TestPlayer alice = server.join("Alice");
            assertEquals(null, worn(ALICE));
            assertEquals(List.of(), alice.chat());
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void aBadFileKeepsTheOldCatalog(GameTestHelper helper) {
        try (CapeTestServer server = new CapeTestServer(helper, false)) {
            server.putCape("wizard", RED);
            server.start();
            // The rejected scan must differ from the old catalog, or a partial reload would pass
            server.removeCape("wizard");
            server.putCape("knight", RED);
            server.write("capes/bad.png", NOT_A_PNG);
            CapeServer.Reload reload = CapeServer.current().reload();
            assertEquals(null, reload.changes());
            assertEquals(1, reload.problems().size());
            assertEquals(Set.of("wizard"), CapeServer.current().catalog().capes().keySet());
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void aBrokenPlayersFileLocksUntilReload(GameTestHelper helper) {
        try (CapeTestServer server = new CapeTestServer(helper, false)) {
            server.putCape("wizard", RED);
            server.write("players.json", "{".getBytes(StandardCharsets.UTF_8));
            server.start();
            TestPlayer alice = server.join("Alice");
            CapeServer.Reload reload = CapeServer.current().reload();
            assertEquals(true, CapeServer.current().isLocked());
            assertEquals(true, reload.stillLocked());
            assertEquals("{", read(server.folder.resolve("players.json")));
            assertEquals(Set.of(), CapeServer.current().access(alice.player));
            assertEquals(List.of(), alice.chat());

            server.write("players.json", grantFile());
            reload = CapeServer.current().reload();
            assertEquals(false, reload.stillLocked());
            assertEquals(false, CapeServer.current().isLocked());
            assertEquals(List.of(UNLOCKED), alice.chat());
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void reloadUnlocksEvenIfACapeFileIsBad(GameTestHelper helper) {
        try (CapeTestServer server = new CapeTestServer(helper, false)) {
            server.putCape("wizard", RED);
            server.write("players.json", "{".getBytes(StandardCharsets.UTF_8));
            server.start();
            server.write("players.json", grantFile());
            server.write("capes/bad.png", NOT_A_PNG);
            CapeServer.Reload reload = CapeServer.current().reload();
            assertEquals(false, reload.problems().isEmpty());
            assertEquals(false, reload.stillLocked());
            assertEquals(false, CapeServer.current().isLocked());
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void unlockingWithABadFileKeepsSelectionsOfNewCapes(GameTestHelper helper) {
        try (CapeTestServer server = new CapeTestServer(helper, false)) {
            server.write("players.json", "{".getBytes(StandardCharsets.UTF_8));
            server.start();
            TestPlayer alice = server.join("Alice");
            server.putCape("knight", RED);
            server.write("capes/bad.png", NOT_A_PNG);
            String knight = "\":{\"grants\":[\"knight\"],\"equipped\":\"knight\",\"announced\":[\"knight\"]}";
            server.write("players.json", ("{\"players\":{\"" + ALICE + knight + ",\"" + BOB + knight + "}}")
                    .getBytes(StandardCharsets.UTF_8));

            CapeServer.current().reload();
            assertEquals(false, CapeServer.current().isLocked());
            // The checks after the reload must keep it too
            CapeServer.requestCheck();
            CapeServer.current().tick();
            assertEquals("knight", worn(ALICE));
            assertEquals("knight", worn(BOB));

            server.removeCape("bad");
            CapeServer.current().reload();
            assertEquals(true, CapeServer.current().catalog().contains("knight"));
            assertEquals("knight", worn(ALICE));
            assertEquals("knight", worn(BOB));
            assertEquals(List.of(), alice.chat());
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void aWriteFailureIsReportedAndKeptInMemory(GameTestHelper helper) {
        try (CapeTestServer server = new CapeTestServer(helper, false)) {
            server.putCape("wizard", RED);
            server.start();
            server.write("players.json.tmp/blocker", NOT_A_PNG);
            CapeServer.current().grant(ALICE, "wizard");
            assertEquals(false, CapeServer.current().commit());
            assertEquals(Set.of("wizard"), CapeServer.current().player(ALICE).grants);
            delete(server.folder.resolve("players.json.tmp"));
            CapeServer.stop();
            server.start();
            assertEquals(Set.of("wizard"), CapeServer.current().player(ALICE).grants);
        }
        helper.succeed();
    }

    private static void grantAndCommit(UUID player) {
        CapeServer.current().grant(player, "wizard");
        CapeServer.current().commit();
    }

    private static String worn(UUID player) {
        return CapeServer.current().player(player).equipped;
    }

    /** Alice online, wearing a cape that only her rank gives. */
    private static TestPlayer joinWithRank(CapeTestServer server) {
        server.putCape("wizard", RED);
        server.ranks.add("Alice wizard");
        server.start();
        TestPlayer alice = server.join("Alice");
        assertEquals(List.of(UNLOCKED), alice.chat());
        return alice;
    }

    private static void wearAndLeave(CapeTestServer server) {
        server.putCape("wizard", RED);
        server.start();
        TestPlayer alice = server.join("Alice");
        grantAndCommit(ALICE);
        alice.leave();
    }

    private static byte[] grantFile() {
        return ("{\"players\":{\"" + ALICE + "\":{\"grants\":[\"wizard\"]}}}").getBytes(StandardCharsets.UTF_8);
    }

    private static String read(Path file) {
        try {
            return Files.readString(file);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void deleteIfEmpty(Path folder) {
        try {
            if (Files.isDirectory(folder) && FileUtils.isEmptyDirectory(folder.toFile())) {
                Files.delete(folder);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void delete(Path folder) {
        try {
            FileUtils.deleteDirectory(folder.toFile());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
