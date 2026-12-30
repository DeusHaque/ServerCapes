package io.haque.servercapes;

import static io.haque.servercapes.CapeTestServer.ALICE;
import static io.haque.servercapes.CapeTestServer.BOB;
import static io.haque.servercapes.CapeTestServer.LOST;
import static io.haque.servercapes.CapeTestServer.NOT_A_PNG;
import static io.haque.servercapes.CapeTestServer.RED;
import static io.haque.servercapes.CapeTestServer.UNLOCKED;
import static io.haque.servercapes.CapeTestServer.assertEquals;
import static io.haque.servercapes.CapeTestServer.grant;
import static io.haque.servercapes.CapeTestServer.start;
import static io.haque.servercapes.CapeTestServer.worn;

import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.suggestion.Suggestion;

import io.haque.servercapes.command.CapeTexts;
import io.haque.servercapes.network.EquippedMessage;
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
    @GameTest(template = "empty")
    public static void list(GameTestHelper helper) throws IOException {
        try (CapeTestServer server = start(helper, "wizard", "bingo")) {
            TestPlayer alice = server.join("Alice");
            assertEquals(List.of("Capes » You have no capes yet."), alice.run("cape list"));
            grant(ALICE, "wizard");
            grant(ALICE, "bingo");
            assertEquals(List.of("Capes » Your capes (2): bingo, wizard (worn)"), alice.run("cape list"));
            alice.run("cape unequip");
            assertEquals(List.of("Capes » Your capes (2): bingo, wizard"), alice.run("cape list"));
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void equipAndUnequip(GameTestHelper helper) throws IOException {
        try (CapeTestServer server = start(helper, "wizard", "bingo")) {
            TestPlayer alice = server.join("Alice");
            grant(ALICE, "wizard");
            grant(ALICE, "bingo");
            assertEquals(List.of("Capes » You are now wearing the bingo cape. [Take off]"),
                    alice.run("cape equip bingo"));
            assertEquals("bingo", worn(ALICE));
            alice = rejoin(server, alice);
            assertEquals(List.of("Capes » You are already wearing the bingo cape. [Take off]"),
                    alice.run("cape equip bingo"));
            alice = rejoin(server, alice);
            assertEquals(List.of("Capes » Your cape is off. Your Mojang cape shows if you have one."),
                    alice.run("cape unequip"));
            assertEquals(null, worn(ALICE));
            alice = rejoin(server, alice);
            assertEquals(List.of("Capes » You have no cape equipped."), alice.run("cape unequip"));
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void equipWithoutAccess(GameTestHelper helper) throws IOException {
        try (CapeTestServer server = start(helper, "wizard")) {
            TestPlayer alice = server.join("Alice");
            alice.chat();
            // Not even an operator gets a cape without access, and an unknown ID answers the same
            for (String cape : List.of("wizard", "wizrd")) {
                CommandSourceStack operator = alice.player.createCommandSourceStack().withPermission(4);
                helper.getLevel().getServer().getCommands().performCommand(operator, "cape equip " + cape);
                assertEquals(List.of("Capes » You do not have a cape called \"" + cape + "\". [My capes]"),
                        alice.chat());
                assertEquals(null, worn(ALICE));
                alice = rejoin(server, alice);
                alice.chat();
            }
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void equipLimit(GameTestHelper helper) throws IOException {
        try (CapeTestServer server = start(helper, "wizard", "bingo")) {
            TestPlayer alice = server.join("Alice");
            grant(ALICE, "wizard");
            grant(ALICE, "bingo");
            alice.run("cape equip bingo");
            assertEquals(List.of("Capes » Wait a moment before you change your cape again."),
                    alice.run("cape unequip"));
            assertEquals("bingo", worn(ALICE));
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void moderatorOnly(GameTestHelper helper) throws IOException {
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
    public static void grantAnswers(GameTestHelper helper) throws IOException {
        try (CapeTestServer server = start(helper, "wizard")) {
            server.join("Alice");
            TestPlayer bob = server.join("Bob");
            assertEquals(List.of("Capes » Granted wizard to Alice."), bob.runAsModerator("cape grant Alice wizard"));
            assertEquals(List.of("Capes » Alice already has a grant for wizard. Nothing changed."),
                    bob.runAsModerator("cape grant Alice wizard"));
            assertEquals(List.of("Capes » There is no cape called \"wizrd\". Use /cape listall to see all capes."),
                    bob.runAsModerator("cape grant Alice wizrd"));
            assertEquals(List.of("Capes » No player called \"Nobody\" has joined this server. "
                    + "Players must join once first."),
                    bob.runAsModerator("cape grant Nobody wizard"));
            assertEquals(List.of("Capes » No player called \"" + ALICE
                            + "\" has joined this server. Players must join once first."),
                    bob.runAsModerator("cape grant " + ALICE + " wizard"));
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void ambiguousName(GameTestHelper helper) throws IOException {
        try (CapeTestServer server = start(helper, "wizard")) {
            // Names that differ only in case are one name to a lookup, but give two UUIDs
            server.join("Twin").leave();
            server.join("TWIN").leave();
            assertEquals(List.of("Capes » Several players were last seen as \"Twin\". "
                            + "Ask the right one to join, then try again."),
                    server.console("cape grant Twin wizard"));
            assertEquals(Set.of(), grants(Player.createPlayerUUID("Twin")));
            assertEquals(Set.of(), grants(Player.createPlayerUUID("TWIN")));
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void grantOfflinePlayer(GameTestHelper helper) throws IOException {
        try (CapeTestServer server = start(helper, "wizard")) {
            server.join("Alice").leave();
            assertEquals(List.of("Capes » Granted wizard to Alice."), server.console("cape grant ALICE wizard"));
            assertEquals(Set.of("wizard"), grants(ALICE));
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void grantSelector(GameTestHelper helper) throws IOException {
        try (CapeTestServer server = start(helper, "wizard")) {
            server.join("Alice");
            server.join("Bob");
            server.join("Carol");
            grant(ALICE, "wizard");
            assertEquals(List.of("Capes » Granted wizard to 2 players. 1 already had it."),
                    server.console("cape grant @a wizard"));
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void emptySelector(GameTestHelper helper) throws IOException {
        try (CapeTestServer server = start(helper, "wizard")) {
            server.join("Alice");
            assertEquals(List.of("No player was found"), server.console("cape grant @a[name=Nobody] wizard"));
            assertEquals(Set.of(), CapeServer.current().grantedIds());
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void grantThroughExecute(GameTestHelper helper) throws IOException {
        try (CapeTestServer server = start(helper, "wizard")) {
            server.join("Alice").leave();
            // Bob is who @a finds, so reading the selector of execute instead of the name would grant him
            server.join("Bob");
            assertEquals(List.of("Capes » Granted wizard to Alice."),
                    server.console("execute as @a run cape grant Alice wizard"));
            assertEquals(Set.of("wizard"), grants(ALICE));
            assertEquals(Set.of(), grants(BOB));
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void revokeAnswers(GameTestHelper helper) throws IOException {
        try (CapeTestServer server = start(helper, "wizard")) {
            server.join("Alice");
            server.join("Bob");
            server.join("Carol");
            grant(ALICE, "wizard");
            assertEquals(List.of("Capes » Revoked wizard from Alice."), server.console("cape revoke Alice wizard"));
            assertEquals(List.of("Capes » Alice has no grant for wizard. Nothing changed."),
                    server.console("cape revoke Alice wizard"));
            grant(ALICE, "wizard");
            grant(BOB, "wizard");
            assertEquals(List.of("Capes » Revoked wizard from 2 players. 1 did not have it."),
                    server.console("cape revoke @a wizard"));
            assertEquals(List.of("Capes » \"Wiz.ard\" is not a valid cape ID. Use a-z, 0-9, _ and -."),
                    server.console("cape revoke Alice Wiz.ard"));
            grant(ALICE, "old_cape");
            assertEquals(List.of("Capes » Revoked old_cape from Alice."),
                    server.console("cape revoke Alice old_cape"));
            assertEquals(Set.of(), grants(ALICE));
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void setNeedsAccess(GameTestHelper helper) throws IOException {
        try (CapeTestServer server = start(helper, "wizard", "bingo")) {
            TestPlayer alice = server.join("Alice");
            TestPlayer bob = server.join("Bob");
            assertEquals(List.of("Capes » Alice does not have the wizard cape. Use /cape grant first."),
                    bob.runAsModerator("cape set Alice wizard"));
            assertEquals(null, worn(ALICE));
            grant(ALICE, "bingo");
            grant(ALICE, "wizard");
            alice.chat();
            assertEquals(List.of("Capes » Alice is now wearing the wizard cape."),
                    bob.runAsModerator("cape set Alice wizard"));
            assertEquals(List.of("Capes » A moderator equipped the wizard cape for you. [Take off]"),
                    alice.chat());
            assertEquals("wizard", worn(ALICE));
            assertEquals(List.of("Capes » Alice is now wearing the wizard cape."),
                    bob.runAsModerator("cape set Alice wizard"));
            assertEquals(List.of(), alice.chat());
            assertEquals(List.of("Only one player is allowed, but the provided selector allows more than one"),
                    server.console("cape set @a wizard"));
            alice.leave();
            assertEquals(List.of("No player was found"), server.console("cape set Alice wizard"));
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void info(GameTestHelper helper) throws IOException {
        try (CapeTestServer server = start(helper, "wizard")) {
            server.join("Alice");
            grant(ALICE, "old_cape");
            assertEquals(List.of("Capes » Alice\n  Permanent grants: old_cape (no valid file)"
                            + "\n  Through ranks: FTB Ranks is not installed\n  Equipped: none"),
                    server.console("cape info Alice"));
        }
        try (CapeTestServer server = CapeTestServer.withRanks(helper)) {
            server.putCape("wizard", RED);
            server.ranks.add("Alice wizard");
            server.start();
            TestPlayer alice = server.join("Alice");
            assertEquals(List.of("Capes » Alice\n  Permanent grants: none"
                    + "\n  Through ranks: wizard\n  Equipped: wizard"),
                    server.console("cape info Alice"));
            alice.leave();
            assertEquals(List.of("Capes » Alice\n  Permanent grants: none"
                            + "\n  Through ranks: unknown while the player is offline\n  Equipped: wizard"),
                    server.console("cape info Alice"));
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void listallAndReloadAnswers(GameTestHelper helper) throws IOException {
        try (CapeTestServer server = start(helper)) {
            assertEquals(List.of("Capes » There are no capes. "
                    + "Put PNG files in config/servercapes/capes and run /cape reload."),
                    server.console("cape listall"));
            server.putCape("wizard", RED);
            server.putCape("bingo", RED);
            server.write("capes/notes.txt", NOT_A_PNG);
            assertEquals(List.of("Capes » Loaded 2 capes: 2 added, 0 changed, 0 removed."
                    + "\n  Ignored 1 item that is not a cape PNG."), server.console("cape reload"));
            assertEquals(List.of("Capes » 2 capes: bingo, wizard"), server.console("cape listall"));
            server.write("capes/bad.png", NOT_A_PNG);
            assertEquals(List.of("Capes » Nothing was changed. 1 problem in config/servercapes/capes:"
                    + "\n  bad.png: not a PNG file"), server.console("cape reload"));
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void lockedCommands(GameTestHelper helper) throws IOException {
        try (CapeTestServer server = new CapeTestServer(helper)) {
            server.putCape("wizard", RED);
            server.write("players.json", "{");
            server.start();
            TestPlayer alice = server.join("Alice");
            List<String> locked = List.of(CapeTexts.LOCKED.getString());
            for (String command : List.of("cape list", "cape equip x", "cape unequip")) {
                assertEquals(locked, alice.run(command));
            }
            for (String command : List.of("cape grant Alice wizard", "cape revoke Alice wizard",
                    "cape info Alice", "cape set Alice wizard")) {
                assertEquals(locked, server.console(command));
            }
            assertEquals(List.of("Capes » 1 cape: wizard"), server.console("cape listall"));
            assertEquals(List.of("Capes » Loaded 1 cape: 0 added, 0 changed, 0 removed.",
                    CapeTexts.STILL_LOCKED.getString()),
                    server.console("cape reload"));
            assertEquals("{", Files.readString(server.folder.resolve("players.json")));
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void writeWarning(GameTestHelper helper) throws IOException {
        try (CapeTestServer server = start(helper, "wizard")) {
            server.join("Alice");
            server.write("players.json.tmp/blocker", NOT_A_PNG);
            assertEquals(List.of("Capes » Granted wizard to Alice.", CapeTexts.WRITE_FAILED.getString()),
                    server.console("cape grant Alice wizard"));
            // Only a change is written, so this reload takes a worn cape away
            server.removeCape("wizard");
            assertEquals(List.of("Capes » Loaded 0 capes: 0 added, 0 changed, 1 removed.",
                    CapeTexts.WRITE_FAILED.getString()),
                    server.console("cape reload"));
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void moderatorCopies(GameTestHelper helper) throws IOException {
        try (CapeTestServer server = start(helper, "wizard")) {
            TestPlayer alice = server.join("Alice");
            TestPlayer bob = server.join("Bob");
            server.join("Carol");
            PlayerList players = helper.getLevel().getServer().getPlayerList();
            players.op(bob.player.getGameProfile());
            try {
                bob.chat();
                alice.runAsModerator("cape grant Carol wizard");
                List<String> copies = bob.styledChat();
                assertEquals(1, copies.size());
                // Before it comes vanilla's "[Alice: ", with a tooltip
                assertEquals("{gold|italic}Capes{gray|italic} » Granted {aqua|italic}wizard{gray|italic} to Carol.]",
                        copies.get(0).substring(copies.get(0).indexOf("{gold")));
                alice.runAsModerator("cape set Carol wizard");
                assertEquals(List.of("[Alice: Capes » Carol is now wearing the wizard cape.]"), bob.chat());
            } finally {
                players.deop(bob.player.getGameProfile());
            }
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void errorColours(GameTestHelper helper) throws IOException {
        try (CapeTestServer server = start(helper, "wizard")) {
            server.join("Alice");
            TestPlayer bob = server.join("Bob");
            assertEquals(List.of("{gold}Capes{gray} » {red}You do not have a cape called \"wizard\". "
                            + "{yellow|run_command|/cape list|Click to see your capes}[My capes]"),
                    bob.runStyled("cape equip wizard"));
            // Thrown, not sent with sendFailure
            assertEquals(List.of("{gold}Capes{gray} » {red}Wait a moment before you change your cape again."),
                    bob.runStyled("cape unequip"));
            server.write("capes/bad.png", NOT_A_PNG);
            assertEquals(List.of("{gold}Capes{gray} » {red}Nothing was changed. 1 problem in "
                            + "config/servercapes/capes:{gray}\n  bad.png: not a PNG file"),
                    bob.runStyled("cape reload"));
            server.write("players.json.tmp/blocker", NOT_A_PNG);
            List<String> granted = bob.runStyled("cape grant Alice wizard");
            assertEquals(2, granted.size());
            assertEquals("{gold}Capes{gray} » {yellow}Warning: players.json could not be written. "
                    + "The change is active but is lost if the server stops. See the server log.", granted.get(1));
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void clickCommands(GameTestHelper helper) throws IOException {
        try (CapeTestServer server = start(helper, "wizard", "bingo")) {
            TestPlayer alice = server.join("Alice");
            alice.chat();
            grant(ALICE, "wizard");
            grant(ALICE, "bingo");
            List<String> unlocked = alice.styledChat();
            assertEquals(2, unlocked.size());
            assertEquals(true, unlocked.get(0).endsWith(
                    "{yellow|run_command|/cape unequip|Click to take off your cape}[Take off]"));
            assertEquals(true, unlocked.get(1).endsWith(
                    "{yellow|run_command|/cape equip bingo|Click to wear this cape}[Wear]"));
            alice.run("/cape equip bingo");
            assertEquals("bingo", worn(ALICE));
            alice = rejoin(server, alice);
            alice.run("/cape unequip");
            assertEquals(null, worn(ALICE));
            assertEquals(List.of("Capes » Your capes (2): bingo, wizard"), alice.run("/cape list"));
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void listSkippedFile(GameTestHelper helper) throws IOException {
        try (CapeTestServer server = start(helper, "wizard", "bingo")) {
            TestPlayer alice = server.join("Alice");
            grant(ALICE, "wizard");
            grant(ALICE, "bingo");
            alice.leave();
            server.write("capes/wizard.png", NOT_A_PNG);
            CapeServer.stop();
            server.start();
            alice = server.join("Alice");
            assertEquals(List.of("Capes » Your capes (1): bingo\n  Equipped: wizard (no valid file)"),
                    alice.run("cape list"));
            CapeServer.current().revoke(ALICE, "bingo");
            assertEquals(List.of("Capes » You have no capes yet.\n  Equipped: wizard (no valid file)"),
                    alice.run("cape list"));
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void listUncheckedLoss(GameTestHelper helper) throws IOException {
        try (CapeTestServer server = CapeTestServer.withRanks(helper)) {
            server.putCape("wizard", RED);
            server.ranks.add("Alice wizard");
            server.start();
            TestPlayer alice = server.join("Alice");
            server.ranks.clear();
            assertEquals(List.of("Capes » You have no capes yet.\n  Equipped: wizard"), alice.run("cape list"));
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void commandResults(GameTestHelper helper) throws IOException {
        try (CapeTestServer server = start(helper, "wizard", "bingo")) {
            TestPlayer alice = server.join("Alice");
            TestPlayer bob = server.join("Bob");
            assertEquals(0, bob.performAsModerator("cape set Alice wizard"));
            assertEquals(1, bob.performAsModerator("cape grant Alice wizard"));
            assertEquals(0, bob.performAsModerator("cape grant Alice wizard"));
            assertEquals(1, bob.performAsModerator("cape grant Alice bingo"));
            assertEquals(1, bob.performAsModerator("cape set Alice bingo"));
            assertEquals(0, bob.performAsModerator("cape set Alice bingo"));
            assertEquals(1, alice.perform("cape list"));
            assertEquals(1, bob.performAsModerator("cape info Alice"));
            assertEquals(1, bob.performAsModerator("cape listall"));
            assertEquals(1, bob.performAsModerator("cape reload"));

            assertEquals(1, alice.perform("cape equip wizard"));
            alice = rejoin(server, alice);
            assertEquals(0, alice.perform("cape equip wizard"));
            alice = rejoin(server, alice);
            assertEquals(0, alice.perform("cape equip knight"));
            alice = rejoin(server, alice);
            assertEquals(1, alice.perform("cape unequip"));
            alice = rejoin(server, alice);
            assertEquals(0, alice.perform("cape unequip"));

            assertEquals(1, bob.performAsModerator("cape revoke Alice wizard"));
            assertEquals(0, bob.performAsModerator("cape revoke Alice wizard"));
            server.write("capes/bad.png", NOT_A_PNG);
            assertEquals(0, bob.performAsModerator("cape reload"));
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void equipAfterRankGain(GameTestHelper helper) throws IOException {
        try (CapeTestServer server = CapeTestServer.withRanks(helper)) {
            server.putCape("wizard", RED);
            server.start();
            TestPlayer alice = server.join("Alice");
            TestPlayer bob = server.join("Bob");
            server.ranks.add("Alice wizard");
            alice.chat();
            bob.messages();

            assertEquals(0, alice.perform("cape equip wizard"));
            assertEquals(List.of(UNLOCKED, "Capes » You are already wearing the wizard cape. [Take off]"),
                    alice.chat());
            assertEquals(List.of(new EquippedMessage(Map.of(ALICE, "wizard"))), bob.messages());
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void setAfterRankGain(GameTestHelper helper) throws IOException {
        try (CapeTestServer server = CapeTestServer.withRanks(helper)) {
            server.putCape("wizard", RED);
            server.start();
            TestPlayer alice = server.join("Alice");
            TestPlayer bob = server.join("Bob");
            server.ranks.add("Alice wizard");
            alice.chat();
            bob.chat();

            assertEquals(0, bob.performAsModerator("cape set Alice wizard"));
            assertEquals(List.of(UNLOCKED), alice.chat());
            assertEquals(List.of("Capes » Alice is now wearing the wizard cape."), bob.chat());
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void equipAfterRankLoss(GameTestHelper helper) throws IOException {
        try (CapeTestServer server = CapeTestServer.withRanks(helper)) {
            server.putCape("wizard", RED);
            server.ranks.add("Alice wizard");
            server.start();
            TestPlayer alice = server.join("Alice");
            server.ranks.clear();
            alice.chat();

            assertEquals(0, alice.perform("cape equip wizard"));
            assertEquals(List.of(LOST, "Capes » You do not have a cape called \"wizard\". [My capes]"),
                    alice.chat());
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void suggestionsPerCommand(GameTestHelper helper) throws IOException {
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

    private static List<String> suggestions(GameTestHelper helper, CommandSourceStack source, String text) {
        CommandDispatcher<CommandSourceStack> dispatcher = helper.getLevel().getServer().getCommands().getDispatcher();
        return dispatcher.getCompletionSuggestions(dispatcher.parse(text, source)).join().getList().stream()
                .map(Suggestion::getText)
                .toList();
    }

    // Also resets the equip limiter
    private static TestPlayer rejoin(CapeTestServer server, TestPlayer player) {
        player.leave();
        return server.join(player.player.getGameProfile().getName());
    }

    private static Set<String> grants(UUID player) {
        return CapeServer.current().player(player).grants;
    }
}
