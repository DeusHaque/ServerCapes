package io.haque.servercapes;

import static io.haque.servercapes.CapeTestServer.assertEquals;

import java.util.List;
import java.util.function.Predicate;
import java.util.stream.IntStream;

import io.haque.servercapes.command.CapeTexts;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(ServerCapes.MOD_ID)
@PrefixGameTestTemplate(false)
public class CapeTextsGameTest {
    private static final String START = "{gold}Capes{gray} » {}";
    private static final String WEAR = "{yellow|run_command|/cape equip wizard|Click to wear this cape}[Wear]";
    private static final String TAKE_OFF = "{yellow|run_command|/cape unequip|Click to take off your cape}[Take off]";
    private static final String MY_CAPES = "{yellow|run_command|/cape list|Click to see your capes}[My capes]";

    @GameTest(template = "empty")
    public static void usesTheSingularForOne(GameTestHelper helper) {
        check("Loaded 12 capes: {gray}2 added, 1 changed, 1 removed.", CapeTexts.loaded(12, 2, 1, 1, 0));
        check("Loaded 1 cape: {gray}1 added, 0 changed, 0 removed.{}\n  Ignored 1 item that is not a cape PNG.",
                CapeTexts.loaded(1, 1, 0, 0, 1));
        check("Loaded 1 cape: {gray}1 added, 0 changed, 0 removed.{}\n  Ignored 3 items that are not cape PNGs.",
                CapeTexts.loaded(1, 1, 0, 0, 3));
        check("Granted {aqua}wizard{} to 1 player. 3 already had it.", CapeTexts.grantedSeveral("wizard", 1, 3));
        check("1 cape: " + copyable("wizard"), CapeTexts.allCapes(List.of("wizard")));
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void leavesOutTheSecondSentenceIfItDoesNotApply(GameTestHelper helper) {
        check("Granted {aqua}wizard{} to 12 players.", CapeTexts.grantedSeveral("wizard", 12, 0));
        check("Revoked {aqua}wizard{} from 12 players.", CapeTexts.revokedSeveral("wizard", 12, 0));
        check("Revoked {aqua}wizard{} from 12 players. 3 did not have it.",
                CapeTexts.revokedSeveral("wizard", 12, 3));
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void showsAtMostTenProblems(GameTestHelper helper) {
        List<String> problems = IntStream.rangeClosed(1, 14).mapToObj(i -> "p" + i).toList();
        check("Nothing was changed. 14 problems in config/servercapes/capes:{gray}"
                        + "\n  p1\n  p2\n  p3\n  p4\n  p5\n  p6\n  p7\n  p8\n  p9\n  p10"
                        + "\n  ...and 4 more. See the server log.",
                CapeTexts.reloadProblems(problems));
        check("Nothing was changed. 1 problem in config/servercapes/capes:{gray}\n  p1",
                CapeTexts.reloadProblems(List.of("p1")));
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void infoHasFourLinesWithGreyLabels(GameTestHelper helper) {
        check("Alice{gray}\n  Permanent grants: {}none{gray}\n  Through ranks: {}none{gray}\n  Equipped: {}none",
                CapeTexts.info("Alice", List.of(), CapeTexts.names(List.of()), null, id -> true));
        check("Alice{gray}\n  Permanent grants: {}bingo{gray}, {}old_cape{gray} (no valid file)"
                        + "\n  Through ranks: {}knight{gray}, {}wizard{gray}\n  Equipped: {aqua}wizard",
                CapeTexts.info("Alice", List.of("bingo", "old_cape"), CapeTexts.names(List.of("knight", "wizard")),
                        "wizard", id -> !id.equals("old_cape")));
        check("Alice{gray}\n  Permanent grants: {}none{gray}"
                        + "\n  Through ranks: {}unknown while the player is offline{gray}"
                        + "\n  Equipped: {aqua}old_cape{gray} (no valid file)",
                CapeTexts.info("Alice", List.of(), CapeTexts.RANKS_UNKNOWN, "old_cape", id -> !id.equals("old_cape")));
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void listMarksTheWornCapeAndMakesTheOthersClickable(GameTestHelper helper) {
        Predicate<String> hasFile = id -> !id.equals("old_cape");
        check("Your capes {gray}(3){}: " + wearable("bingo") + "{gray}, " + wearable("knight")
                        + "{gray}, {aqua}wizard{gray} (worn)",
                CapeTexts.yourCapes(List.of("bingo", "knight", "wizard"), "wizard", hasFile));
        String onlyBingo = "Your capes {gray}(1){}: " + wearable("bingo");
        check(onlyBingo, CapeTexts.yourCapes(List.of("bingo"), null, hasFile));
        check(onlyBingo + "{gray}\n  Equipped: {aqua}old_cape{gray} (no valid file)",
                CapeTexts.yourCapes(List.of("bingo"), "old_cape", hasFile));
        check("You have no capes yet.", CapeTexts.yourCapes(List.of(), null, hasFile));
        check("You have no capes yet.{gray}\n  Equipped: {aqua}old_cape{gray} (no valid file)",
                CapeTexts.yourCapes(List.of(), "old_cape", hasFile));
        check("You have no capes yet.{gray}\n  Equipped: {aqua}wizard",
                CapeTexts.yourCapes(List.of(), "wizard", hasFile));
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void coloursTheCapeAndEndsWithTheButton(GameTestHelper helper) {
        check("You are now wearing the {aqua}wizard{} cape. " + TAKE_OFF, CapeTexts.nowWearing("wizard"));
        check("You are already wearing the {aqua}wizard{} cape. " + TAKE_OFF, CapeTexts.alreadyWearing("wizard"));
        check("You unlocked the {aqua}wizard{} cape! You are now wearing it. " + TAKE_OFF,
                CapeTexts.unlockedAndWorn("wizard"));
        check("You unlocked the {aqua}wizard{} cape! " + WEAR, CapeTexts.unlocked("wizard"));
        check("You can no longer wear the {aqua}wizard{} cape, so it was taken off.", CapeTexts.lost("wizard"));
        check("A moderator equipped the {aqua}wizard{} cape for you. " + TAKE_OFF, CapeTexts.setForYou("wizard"));
        check("Granted {aqua}wizard{} to Alice.", CapeTexts.granted("wizard", "Alice"));
        check("Alice already has a grant for {aqua}wizard{}. {gray}Nothing changed.",
                CapeTexts.alreadyGranted("wizard", "Alice"));
        check("Revoked {aqua}wizard{} from Alice.", CapeTexts.revoked("wizard", "Alice"));
        check("Alice has no grant for {aqua}wizard{}. {gray}Nothing changed.",
                CapeTexts.notGranted("wizard", "Alice"));
        check("Alice is now wearing the {aqua}wizard{} cape.", CapeTexts.set("wizard", "Alice"));
        check("2 capes: " + copyable("bingo") + "{gray}, " + copyable("wizard"),
                CapeTexts.allCapes(List.of("bingo", "wizard")));
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void errorsHaveNoColourOfTheirOwn(GameTestHelper helper) {
        check("You do not have a cape called \"wizard\". " + MY_CAPES, CapeTexts.notYours("wizard"));
        check("Alice does not have the wizard cape. Use /cape grant first.",
                CapeTexts.setWithoutAccess("wizard", "Alice"));
        check("Capes are locked because players.json could not be read. Nothing was changed. "
                + "Tell a server moderator.", CapeTexts.LOCKED);
        check("players.json could not be read, so capes stay locked. Fix the file or restore players.json.bak, "
                + "then run /cape reload. See the server log.", CapeTexts.STILL_LOCKED);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void theWriteWarningIsAllYellow(GameTestHelper helper) {
        assertEquals("{gold}Capes{gray} » {yellow}Warning: players.json could not be written. "
                        + "The change is active but is lost if the server stops. See the server log.",
                ChatMarkup.of(CapeTexts.WRITE_FAILED));
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void aFullListFitsInOneChatMessage(GameTestHelper helper) {
        // The longest file name without .png
        List<String> ids = IntStream.range(0, 256).mapToObj(i -> String.format("%03d", i) + "x".repeat(248)).toList();
        for (Component message : List.of(CapeTexts.allCapes(ids), CapeTexts.yourCapes(ids, null, id -> true))) {
            assertEquals(true,
                    Component.Serializer.toJson(message).length() < FriendlyByteBuf.MAX_COMPONENT_STRING_LENGTH);
        }
        helper.succeed();
    }

    private static void check(String afterStart, Component message) {
        assertEquals(START + afterStart, ChatMarkup.of(message));
    }

    /** A cape in the list that is not worn. */
    private static String wearable(String id) {
        return "{|run_command|/cape equip " + id + "|Click to wear this cape}" + id;
    }

    private static String copyable(String id) {
        return "{|copy_to_clipboard|" + id + "|Click to copy this ID}" + id;
    }
}
