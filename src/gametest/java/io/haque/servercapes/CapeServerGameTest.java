package io.haque.servercapes;

import static io.haque.servercapes.CapeTestServer.ALICE;
import static io.haque.servercapes.CapeTestServer.BOB;
import static io.haque.servercapes.CapeTestServer.LOST;
import static io.haque.servercapes.CapeTestServer.NOT_A_PNG;
import static io.haque.servercapes.CapeTestServer.RED;
import static io.haque.servercapes.CapeTestServer.UNLOCKED;
import static io.haque.servercapes.CapeTestServer.assertEquals;
import static io.haque.servercapes.CapeTestServer.grant;
import static io.haque.servercapes.CapeTestServer.worn;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraftforge.event.server.ServerStartingEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import org.apache.commons.io.FileUtils;

@GameTestHolder(ServerCapes.MOD_ID)
@PrefixGameTestTemplate(false)
public class CapeServerGameTest {
    @GameTest(template = "empty")
    public static void folderAtServerStart(GameTestHelper helper) throws IOException {
        assertEquals(false, ModList.get().isLoaded("ftbranks"));
        Path capes = FMLPaths.CONFIGDIR.get().resolve(ServerCapes.MOD_ID).resolve("capes");
        deleteIfEmpty(capes);
        boolean running = CapeServer.current() != null;
        try {
            ServerEvents.onStarting(new ServerStartingEvent(helper.getLevel().getServer()));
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
    public static void onlineGrant(GameTestHelper helper) throws IOException {
        try (CapeTestServer server = new CapeTestServer(helper)) {
            server.putCape("wizard", RED);
            server.start();
            TestPlayer alice = server.join("Alice");
            grant(ALICE, "wizard");
            assertEquals(List.of(UNLOCKED), alice.chat());
            assertEquals("wizard", worn(ALICE));
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void offlineGrant(GameTestHelper helper) throws IOException {
        try (CapeTestServer server = new CapeTestServer(helper)) {
            server.putCape("wizard", RED);
            server.start();
            server.join("Alice").leave();
            grant(ALICE, "wizard");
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
    public static void revoke(GameTestHelper helper) throws IOException {
        try (CapeTestServer server = new CapeTestServer(helper)) {
            server.putCape("wizard", RED);
            server.start();
            TestPlayer alice = server.join("Alice");
            grant(ALICE, "wizard");
            alice.chat();
            assertEquals(true, CapeServer.current().revoke(ALICE, "wizard"));
            assertEquals(false, CapeServer.current().revoke(ALICE, "wizard"));
            assertEquals(List.of(LOST), alice.chat());
            assertEquals(null, worn(ALICE));
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void revokeWithRank(GameTestHelper helper) throws IOException {
        try (CapeTestServer server = CapeTestServer.withRanks(helper)) {
            server.putCape("wizard", RED);
            server.ranks.add("Alice wizard");
            server.start();
            TestPlayer alice = server.join("Alice");
            grant(ALICE, "wizard");
            alice.chat();
            CapeServer.current().revoke(ALICE, "wizard");
            assertEquals(List.of(), alice.chat());
            assertEquals("wizard", worn(ALICE));
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void lostRankAfterEvent(GameTestHelper helper) throws IOException {
        try (CapeTestServer server = CapeTestServer.withRanks(helper)) {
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
    public static void lostRankWithoutEvent(GameTestHelper helper) throws IOException {
        try (CapeTestServer server = CapeTestServer.withRanks(helper)) {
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
    public static void removedFile(GameTestHelper helper) throws IOException {
        try (CapeTestServer server = new CapeTestServer(helper)) {
            server.putCape("wizard", RED);
            server.start();
            TestPlayer alice = server.join("Alice");
            TestPlayer bob = server.join("Bob");
            grant(ALICE, "wizard");
            grant(BOB, "wizard");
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
    public static void brokenFileAtStart(GameTestHelper helper) throws IOException {
        try (CapeTestServer server = new CapeTestServer(helper)) {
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
    public static void unreadableFolderAtStart(GameTestHelper helper) throws IOException {
        try (CapeTestServer server = new CapeTestServer(helper)) {
            wearAndLeave(server);
            CapeServer.stop();
            FileUtils.deleteDirectory(server.folder.resolve("capes").toFile());
            server.write("capes", NOT_A_PNG);
            server.start();
            server.join("Alice");
            assertEquals("wizard", worn(ALICE));
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void fileRemovedWhileStopped(GameTestHelper helper) throws IOException {
        try (CapeTestServer server = new CapeTestServer(helper)) {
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
    public static void rejectedReload(GameTestHelper helper) throws IOException {
        try (CapeTestServer server = new CapeTestServer(helper)) {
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
    public static void lockUntilReload(GameTestHelper helper) throws IOException {
        try (CapeTestServer server = new CapeTestServer(helper)) {
            server.putCape("wizard", RED);
            server.write("players.json", "{");
            server.start();
            TestPlayer alice = server.join("Alice");
            CapeServer.Reload reload = CapeServer.current().reload();
            assertEquals(true, CapeServer.current().isLocked());
            assertEquals(true, reload.stillLocked());
            assertEquals("{", Files.readString(server.folder.resolve("players.json")));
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
    public static void unlockWithBadFile(GameTestHelper helper) throws IOException {
        try (CapeTestServer server = new CapeTestServer(helper)) {
            server.putCape("wizard", RED);
            server.write("players.json", "{");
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
    public static void unlockKeepsNewSelections(GameTestHelper helper) throws IOException {
        try (CapeTestServer server = new CapeTestServer(helper)) {
            server.write("players.json", "{");
            server.start();
            TestPlayer alice = server.join("Alice");
            server.putCape("knight", RED);
            server.write("capes/bad.png", NOT_A_PNG);
            String knight = "\":{\"grants\":[\"knight\"],\"equipped\":\"knight\",\"announced\":[\"knight\"]}";
            server.write("players.json", "{\"players\":{\"" + ALICE + knight + ",\"" + BOB + knight + "}}");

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
    public static void writeFailure(GameTestHelper helper) throws IOException {
        try (CapeTestServer server = new CapeTestServer(helper)) {
            server.putCape("wizard", RED);
            server.start();
            server.write("players.json.tmp/blocker", NOT_A_PNG);
            CapeServer.current().grant(ALICE, "wizard");
            assertEquals(false, CapeServer.current().commit());
            assertEquals(Set.of("wizard"), CapeServer.current().player(ALICE).grants);
            FileUtils.deleteDirectory(server.folder.resolve("players.json.tmp").toFile());
            CapeServer.stop();
            server.start();
            assertEquals(Set.of("wizard"), CapeServer.current().player(ALICE).grants);
        }
        helper.succeed();
    }

    /** Alice online, wearing a cape that only her rank gives. */
    private static TestPlayer joinWithRank(CapeTestServer server) throws IOException {
        server.putCape("wizard", RED);
        server.ranks.add("Alice wizard");
        server.start();
        TestPlayer alice = server.join("Alice");
        assertEquals(List.of(UNLOCKED), alice.chat());
        return alice;
    }

    private static void wearAndLeave(CapeTestServer server) throws IOException {
        server.putCape("wizard", RED);
        server.start();
        TestPlayer alice = server.join("Alice");
        grant(ALICE, "wizard");
        alice.leave();
    }

    private static void deleteIfEmpty(Path folder) throws IOException {
        if (Files.isDirectory(folder) && FileUtils.isEmptyDirectory(folder.toFile())) {
            Files.delete(folder);
        }
    }

    private static String grantFile() {
        return "{\"players\":{\"" + ALICE + "\":{\"grants\":[\"wizard\"]}}}";
    }
}
