package io.haque.servercapes;

import static io.haque.servercapes.CapeTestServer.assertEquals;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.suggestion.Suggestion;

import io.haque.servercapes.command.CapeTexts;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(ServerCapes.MOD_ID)
@PrefixGameTestTemplate(false)
public class CapeCommandGameTest {
    private static final int RED = 0xFFFF0000;
    private static final UUID ALICE = Player.createPlayerUUID("Alice");
    private static final UUID BOB = Player.createPlayerUUID("Bob");

    @GameTest(template = "empty")
    public static void listShowsOwnCapesAndTheEquippedOne(GameTestHelper helper) {
        try (CapeTestServer server = start(helper, "wizard", "bingo")) {
            TestPlayer alice = server.join("Alice");
            assertEquals(List.of("You have no capes yet."), alice.run("cape list"));
            grant(ALICE, "wizard");
            grant(ALICE, "bingo");
            assertEquals(List.of("Your capes (2): bingo, wizard", "Equipped: wizard"), alice.run("cape list"));
            alice.run("cape unequip");
            assertEquals(List.of("Your capes (2): bingo, wizard", "Equipped: none"), alice.run("cape list"));
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void equipAndUnequip(GameTestHelper helper) {
        try (CapeTestServer server = start(helper, "wizard", "bingo")) {
            TestPlayer alice = server.join("Alice");
            grant(ALICE, "wizard");
            grant(ALICE, "bingo");
            assertEquals(List.of("You are now wearing the bingo cape."), alice.run("cape equip bingo"));
            assertEquals("bingo", worn(ALICE));
            alice = rejoin(server, alice);
            assertEquals(List.of("You are already wearing the bingo cape."), alice.run("cape equip bingo"));
            alice = rejoin(server, alice);
            assertEquals(List.of("Your cape is off. Your Mojang cape shows if you have one."),
                    alice.run("cape unequip"));
            assertEquals(null, worn(ALICE));
            alice = rejoin(server, alice);
            assertEquals(List.of("You have no cape equipped."), alice.run("cape unequip"));
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void equipDoesNotRevealOtherCapes(GameTestHelper helper) {
        try (CapeTestServer server = start(helper, "wizard")) {
            TestPlayer alice = server.join("Alice");
            assertEquals(List.of("You do not have a cape called \"wizard\". Use /cape list to see your capes."),
                    alice.run("cape equip wizard"));
            alice = rejoin(server, alice);
            assertEquals(List.of("You do not have a cape called \"wizrd\". Use /cape list to see your capes."),
                    alice.run("cape equip wizrd"));
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void aSecondChangeWithinASecondIsRefused(GameTestHelper helper) {
        try (CapeTestServer server = start(helper, "wizard", "bingo")) {
            TestPlayer alice = server.join("Alice");
            grant(ALICE, "wizard");
            grant(ALICE, "bingo");
            alice.run("cape equip bingo");
            assertEquals(List.of("Wait a moment before you change your cape again."), alice.run("cape unequip"));
            assertEquals("bingo", worn(ALICE));
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void equipWithoutAccessChangesNothing(GameTestHelper helper) {
        try (CapeTestServer server = start(helper, "wizard")) {
            TestPlayer alice = server.join("Alice");
            alice.chat();
            CommandSourceStack operator = alice.player.createCommandSourceStack().withPermission(4);
            helper.getLevel().getServer().getCommands().performCommand(operator, "cape equip wizard");
            assertEquals(List.of(CapeTexts.notYours("wizard")), alice.chat());
            assertEquals(null, worn(ALICE));
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void playersCannotRunModeratorCommands(GameTestHelper helper) {
        try (CapeTestServer server = start(helper, "wizard", "bingo")) {
            TestPlayer alice = server.join("Alice");
            grant(ALICE, "bingo");
            server.putCape("knight", RED);
            for (String command : List.of("cape reload", "cape grant Alice wizard", "cape revoke Alice bingo",
                    "cape listall", "cape info Alice", "cape set Alice bingo")) {
                assertEquals("Incorrect argument for command", alice.run(command).get(0));
            }
            assertEquals(Set.of("bingo", "wizard"), CapeServer.current().catalog().capes().keySet());
            assertEquals(Set.of("bingo"), grants(ALICE));
            assertEquals("bingo", worn(ALICE));
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void grantAnswers(GameTestHelper helper) {
        try (CapeTestServer server = start(helper, "wizard")) {
            server.join("Alice");
            TestPlayer bob = server.join("Bob");
            assertEquals(List.of("Granted wizard to Alice."), bob.runAsModerator("cape grant Alice wizard"));
            assertEquals(List.of("Alice already has a grant for wizard. Nothing changed."),
                    bob.runAsModerator("cape grant Alice wizard"));
            assertEquals(List.of("There is no cape called \"wizrd\". Use /cape listall to see all capes."),
                    bob.runAsModerator("cape grant Alice wizrd"));
            assertEquals(List.of("No player called \"Nobody\" has joined this server. Players must join once first."),
                    bob.runAsModerator("cape grant Nobody wizard"));
            assertEquals(List.of("No player called \"" + ALICE
                            + "\" has joined this server. Players must join once first."),
                    bob.runAsModerator("cape grant " + ALICE + " wizard"));
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void grantFindsAnOfflinePlayerInAnyCase(GameTestHelper helper) {
        try (CapeTestServer server = start(helper, "wizard")) {
            server.join("Alice").leave();
            assertEquals(List.of("Granted wizard to Alice."), server.console("cape grant ALICE wizard"));
            assertEquals(Set.of("wizard"), grants(ALICE));
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void grantWithASelectorCountsPlayers(GameTestHelper helper) {
        try (CapeTestServer server = start(helper, "wizard")) {
            server.join("Alice");
            server.join("Bob");
            server.join("Carol");
            grant(ALICE, "wizard");
            assertEquals(List.of("Granted wizard to 2 players. 1 already had it."),
                    server.console("cape grant @a wizard"));
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void aSelectorThatMatchesNobodyIsVanillasError(GameTestHelper helper) {
        try (CapeTestServer server = start(helper, "wizard")) {
            server.join("Alice");
            assertEquals(List.of("No player was found"), server.console("cape grant @a[name=Nobody] wizard"));
            assertEquals(Set.of(), CapeServer.current().grantedIds());
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void grantWorksThroughExecute(GameTestHelper helper) {
        try (CapeTestServer server = start(helper, "wizard")) {
            server.join("Alice").leave();
            // Bob is who @a finds, so reading the selector of execute instead of the name would grant him
            server.join("Bob");
            assertEquals(List.of("Granted wizard to Alice."),
                    server.console("execute as @a run cape grant Alice wizard"));
            assertEquals(Set.of("wizard"), grants(ALICE));
            assertEquals(Set.of(), grants(BOB));
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void revokeAnswers(GameTestHelper helper) {
        try (CapeTestServer server = start(helper, "wizard")) {
            server.join("Alice");
            server.join("Bob");
            server.join("Carol");
            grant(ALICE, "wizard");
            assertEquals(List.of("Revoked wizard from Alice."), server.console("cape revoke Alice wizard"));
            assertEquals(List.of("Alice has no grant for wizard. Nothing changed."),
                    server.console("cape revoke Alice wizard"));
            grant(ALICE, "wizard");
            grant(BOB, "wizard");
            assertEquals(List.of("Revoked wizard from 2 players. 1 did not have it."),
                    server.console("cape revoke @a wizard"));
            assertEquals(List.of("\"Wiz.ard\" is not a valid cape ID. Use a-z, 0-9, _ and -."),
                    server.console("cape revoke Alice Wiz.ard"));
            grant(ALICE, "old_cape");
            assertEquals(List.of("Revoked old_cape from Alice."), server.console("cape revoke Alice old_cape"));
            assertEquals(Set.of(), grants(ALICE));
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void setNeedsAccess(GameTestHelper helper) {
        try (CapeTestServer server = start(helper, "wizard", "bingo")) {
            TestPlayer alice = server.join("Alice");
            TestPlayer bob = server.join("Bob");
            assertEquals(List.of("Alice does not have the wizard cape. Use /cape grant first."),
                    bob.runAsModerator("cape set Alice wizard"));
            assertEquals(null, worn(ALICE));
            grant(ALICE, "bingo");
            grant(ALICE, "wizard");
            alice.chat();
            assertEquals(List.of("Alice is now wearing the wizard cape."), bob.runAsModerator("cape set Alice wizard"));
            assertEquals(List.of("A moderator equipped the wizard cape for you. Use /cape unequip to take it off."),
                    alice.chat());
            assertEquals("wizard", worn(ALICE));
            assertEquals(List.of("Alice is now wearing the wizard cape."), bob.runAsModerator("cape set Alice wizard"));
            assertEquals(List.of(), alice.chat());
            assertEquals(List.of("Only one player is allowed, but the provided selector allows more than one"),
                    server.console("cape set @a wizard"));
            alice.leave();
            assertEquals(List.of("No player was found"), server.console("cape set Alice wizard"));
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void infoShowsFourLines(GameTestHelper helper) {
        try (CapeTestServer server = start(helper, "wizard")) {
            server.join("Alice");
            grant(ALICE, "old_cape");
            assertEquals(List.of("Alice", "Permanent grants: old_cape (no valid file)",
                            "Through ranks: FTB Ranks is not installed", "Equipped: none"),
                    server.console("cape info Alice"));
        }
        try (CapeTestServer server = new CapeTestServer(helper, true)) {
            server.putCape("wizard", RED);
            server.ranks.add("Alice wizard");
            server.start();
            TestPlayer alice = server.join("Alice");
            assertEquals(List.of("Alice", "Permanent grants: none", "Through ranks: wizard", "Equipped: wizard"),
                    server.console("cape info Alice"));
            alice.leave();
            assertEquals(List.of("Alice", "Permanent grants: none",
                            "Through ranks: unknown while the player is offline", "Equipped: wizard"),
                    server.console("cape info Alice"));
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void listallAndReloadAnswers(GameTestHelper helper) {
        try (CapeTestServer server = start(helper)) {
            assertEquals(List.of("There are no capes. Put PNG files in config/servercapes/capes and run /cape reload."),
                    server.console("cape listall"));
            server.putCape("wizard", RED);
            server.putCape("bingo", RED);
            server.write("capes/notes.txt", "text".getBytes(StandardCharsets.UTF_8));
            assertEquals(List.of("Loaded 2 capes: 2 added, 0 changed, 0 removed.",
                    "Ignored 1 item that is not a cape PNG."), server.console("cape reload"));
            assertEquals(List.of("2 capes: bingo, wizard"), server.console("cape listall"));
            server.write("capes/bad.png", "text".getBytes(StandardCharsets.UTF_8));
            assertEquals(List.of("Nothing was changed. 1 problem in config/servercapes/capes:",
                    "bad.png: not a PNG file"), server.console("cape reload"));
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void whileLockedOnlyReloadAndListallWork(GameTestHelper helper) {
        try (CapeTestServer server = new CapeTestServer(helper, false)) {
            server.putCape("wizard", RED);
            server.write("players.json", "{".getBytes(StandardCharsets.UTF_8));
            server.start();
            TestPlayer alice = server.join("Alice");
            List<String> locked = List.of(CapeTexts.LOCKED);
            for (String command : List.of("cape list", "cape equip x", "cape unequip")) {
                assertEquals(locked, alice.run(command));
            }
            for (String command : List.of("cape grant Alice wizard", "cape revoke Alice wizard",
                    "cape info Alice", "cape set Alice wizard")) {
                assertEquals(locked, server.console(command));
            }
            assertEquals(List.of("1 cape: wizard"), server.console("cape listall"));
            assertEquals(List.of("Loaded 1 cape: 0 added, 0 changed, 0 removed.", CapeTexts.STILL_LOCKED),
                    server.console("cape reload"));
            assertEquals("{", Files.readString(server.folder.resolve("players.json")));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void aFailedWriteWarnsTheModerator(GameTestHelper helper) {
        try (CapeTestServer server = start(helper, "wizard")) {
            server.join("Alice");
            server.write("players.json.tmp/blocker", "text".getBytes(StandardCharsets.UTF_8));
            assertEquals(List.of("Granted wizard to Alice.", CapeTexts.WRITE_FAILED),
                    server.console("cape grant Alice wizard"));
            // Only a change is written, so this reload takes a worn cape away
            server.removeCape("wizard");
            assertEquals(List.of("Loaded 0 capes: 0 added, 0 changed, 1 removed.", CapeTexts.WRITE_FAILED),
                    server.console("cape reload"));
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void otherModeratorsSeeResults(GameTestHelper helper) {
        try (CapeTestServer server = start(helper, "wizard")) {
            TestPlayer alice = server.join("Alice");
            TestPlayer bob = server.join("Bob");
            server.join("Carol");
            PlayerList players = helper.getLevel().getServer().getPlayerList();
            players.op(bob.player.getGameProfile());
            try {
                bob.chat();
                alice.runAsModerator("cape grant Carol wizard");
                assertEquals(List.of("[Alice: Granted wizard to Carol.]"), bob.chat());
                alice.runAsModerator("cape set Carol wizard");
                assertEquals(List.of("[Alice: Carol is now wearing the wizard cape.]"), bob.chat());
            } finally {
                players.deop(bob.player.getGameProfile());
            }
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void suggestionsFitTheCommand(GameTestHelper helper) {
        try (CapeTestServer server = start(helper, "wizard", "bingo", "knight")) {
            TestPlayer alice = server.join("Alice");
            grant(ALICE, "wizard");
            grant(ALICE, "bingo");
            grant(ALICE, "old_cape");
            CommandSourceStack player = alice.player.createCommandSourceStack();
            CommandSourceStack moderator = player.withPermission(2);
            assertEquals(List.of("bingo", "wizard"), suggestions(helper, player, "cape equip "));
            assertEquals(List.of("bingo", "knight", "wizard"), suggestions(helper, moderator, "cape grant Alice "));
            assertEquals(List.of("bingo", "knight", "wizard"), suggestions(helper, moderator, "cape set Alice "));
            assertEquals(List.of("bingo", "knight", "old_cape", "wizard"),
                    suggestions(helper, moderator, "cape revoke Alice "));
        }
        helper.succeed();
    }

    /** A running server with these capes and no ranks. */
    private static CapeTestServer start(GameTestHelper helper, String... capes) {
        CapeTestServer server = new CapeTestServer(helper, false);
        for (String cape : capes) {
            server.putCape(cape, RED);
        }
        server.start();
        return server;
    }

    private static List<String> suggestions(GameTestHelper helper, CommandSourceStack source, String text) {
        CommandDispatcher<CommandSourceStack> dispatcher = helper.getLevel().getServer().getCommands().getDispatcher();
        return dispatcher.getCompletionSuggestions(dispatcher.parse(text, source)).join().getList().stream()
                .map(Suggestion::getText)
                .toList();
    }

    private static TestPlayer rejoin(CapeTestServer server, TestPlayer player) {
        player.leave();
        return server.join(player.player.getGameProfile().getName());
    }

    private static void grant(UUID player, String cape) {
        CapeServer.current().grant(player, cape);
        CapeServer.current().commit();
    }

    private static Set<String> grants(UUID player) {
        return CapeServer.current().player(player).grants;
    }

    private static String worn(UUID player) {
        return CapeServer.current().player(player).equipped;
    }
}
