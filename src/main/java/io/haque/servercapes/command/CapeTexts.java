package io.haque.servercapes.command;

import java.util.Collection;
import java.util.List;
import java.util.function.Function;
import java.util.function.Predicate;
import javax.annotation.Nullable;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.TextComponent;

/**
 * Every chat text of the mod, with its colours, clicks and hover texts. Plain English, because clients without the mod
 * would see raw translation keys.
 */
public final class CapeTexts {
    public static final String FOLDER = "config/servercapes/capes";
    private static final int MAX_PROBLEM_LINES = 10;
    private static final String NONE = "none";

    public static final Component UNEQUIPPED = message("Your cape is off. Your Mojang cape shows if you have one.");
    public static final Component NOTHING_EQUIPPED = message("You have no cape equipped.");
    public static final Component TOO_FAST = message("Wait a moment before you change your cape again.");
    public static final Component NO_CAPES_ON_SERVER =
            message("There are no capes. Put PNG files in " + FOLDER + " and run /cape reload.");
    /** Only the value after "Through ranks: ". */
    public static final Component RANKS_UNKNOWN = new TextComponent("unknown while the player is offline");
    /** Only the value after "Through ranks: ". */
    public static final Component RANKS_NOT_INSTALLED = new TextComponent("FTB Ranks is not installed");
    public static final Component LOCKED = message(
            "Capes are locked because players.json could not be read. Nothing was changed. Tell a server moderator.");
    public static final Component STILL_LOCKED = message("players.json could not be read, so capes stay locked. "
            + "Fix the file or restore players.json.bak, then run /cape reload. See the server log.");
    public static final Component WRITE_FAILED = message("").append(new TextComponent("Warning: players.json could "
            + "not be written. The change is active but is lost if the server stops. See the server log.")
            .withStyle(ChatFormatting.YELLOW));

    private CapeTexts() {
    }

    /** The answer of /cape list. The selected cape may be missing in capes. */
    public static Component yourCapes(Collection<String> capes, @Nullable String equipped, Predicate<String> hasFile) {
        MutableComponent text;
        if (capes.isEmpty()) {
            text = message("You have no capes yet.");
        } else {
            text = message("Your capes ").append(detail("(" + capes.size() + ")")).append(": ")
                    .append(ComponentUtils.formatList(capes, id -> id.equals(equipped)
                            ? noted(cape(id), " (worn)")
                            : equipOnClick(new TextComponent(id), id)));
        }
        if (equipped != null && !capes.contains(equipped)) {
            text.append(equippedLine(equipped, hasFile));
        }
        return text;
    }

    /** The four lines of /cape info. */
    public static Component info(String player, Collection<String> grants, Component ranks, @Nullable String equipped,
            Predicate<String> hasFile) {
        return message(player)
                .append(detail("\n  Permanent grants: "))
                .append(listOrNone(grants, id -> filed(new TextComponent(id), id, hasFile)))
                .append(detail("\n  Through ranks: "))
                .append(ranks)
                .append(equippedLine(equipped, hasFile));
    }

    /** IDs with grey commas, or none. */
    public static Component names(Collection<String> ids) {
        return listOrNone(ids, TextComponent::new);
    }

    public static Component nowWearing(String id) {
        return message("You are now wearing the ").append(cape(id)).append(" cape. ").append(takeOff());
    }

    public static Component alreadyWearing(String id) {
        return message("You are already wearing the ").append(cape(id)).append(" cape. ").append(takeOff());
    }

    public static Component notYours(String id) {
        return message("You do not have a cape called \"" + id + "\". ")
                .append(button("[My capes]", "/cape list", "Click to see your capes"));
    }

    public static Component unlockedAndWorn(String id) {
        return message("You unlocked the ").append(cape(id)).append(" cape! You are now wearing it. ")
                .append(takeOff());
    }

    public static Component unlocked(String id) {
        return message("You unlocked the ").append(cape(id)).append(" cape! ")
                .append(equipOnClick(new TextComponent("[Wear]").withStyle(ChatFormatting.YELLOW), id));
    }

    public static Component lost(String id) {
        return message("You can no longer wear the ").append(cape(id)).append(" cape, so it was taken off.");
    }

    public static Component setForYou(String id) {
        return message("A moderator equipped the ").append(cape(id)).append(" cape for you. ").append(takeOff());
    }

    public static Component loaded(int capes, int added, int changed, int removed, int ignored) {
        MutableComponent text = message("Loaded " + count(capes, "cape") + ": ")
                .append(detail(added + " added, " + changed + " changed, " + removed + " removed."));
        if (ignored > 0) {
            text.append(ignored == 1 ? "\n  Ignored 1 item that is not a cape PNG."
                    : "\n  Ignored " + ignored + " items that are not cape PNGs.");
        }
        return text;
    }

    public static Component reloadProblems(List<String> problems) {
        StringBuilder lines = new StringBuilder();
        problems.stream().limit(MAX_PROBLEM_LINES).forEach(problem -> lines.append("\n  ").append(problem));
        if (problems.size() > MAX_PROBLEM_LINES) {
            lines.append("\n  ...and ").append(problems.size() - MAX_PROBLEM_LINES)
                    .append(" more. See the server log.");
        }
        return message("Nothing was changed. " + count(problems.size(), "problem") + " in " + FOLDER + ":")
                .append(detail(lines.toString()));
    }

    public static Component granted(String id, String player) {
        return message("Granted ").append(cape(id)).append(" to " + player + ".");
    }

    public static Component alreadyGranted(String id, String player) {
        return message(player + " already has a grant for ").append(cape(id)).append(". ")
                .append(detail("Nothing changed."));
    }

    public static Component grantedSeveral(String id, int changed, int unchanged) {
        return message("Granted ").append(cape(id)).append(" to " + count(changed, "player") + "."
                + (unchanged > 0 ? " " + unchanged + " already had it." : ""));
    }

    public static Component revoked(String id, String player) {
        return message("Revoked ").append(cape(id)).append(" from " + player + ".");
    }

    public static Component notGranted(String id, String player) {
        return message(player + " has no grant for ").append(cape(id)).append(". ")
                .append(detail("Nothing changed."));
    }

    public static Component revokedSeveral(String id, int changed, int unchanged) {
        return message("Revoked ").append(cape(id)).append(" from " + count(changed, "player") + "."
                + (unchanged > 0 ? " " + unchanged + " did not have it." : ""));
    }

    public static Component set(String id, String player) {
        return message(player + " is now wearing the ").append(cape(id)).append(" cape.");
    }

    public static Component setWithoutAccess(String id, String player) {
        return message(player + " does not have the " + id + " cape. Use /cape grant first.");
    }

    public static Component allCapes(Collection<String> ids) {
        return message(count(ids.size(), "cape") + ": ").append(ComponentUtils.formatList(ids,
                id -> clickable(new TextComponent(id), ClickEvent.Action.COPY_TO_CLIPBOARD, id,
                        "Click to copy this ID")));
    }

    public static Component noSuchCape(String id) {
        return message("There is no cape called \"" + id + "\". Use /cape listall to see all capes.");
    }

    public static Component malformedId(String id) {
        return message("\"" + id + "\" is not a valid cape ID. Use a-z, 0-9, _ and -.");
    }

    public static Component unknownPlayer(String name) {
        return message("No player called \"" + name + "\" has joined this server. Players must join once first.");
    }

    public static Component ambiguousPlayer(String name) {
        return message("Several players were last seen as \"" + name
                + "\". Ask the right one to join, then try again.");
    }

    /** The root has no style, or everything after the prefix would take it over. */
    private static MutableComponent message(String text) {
        return new TextComponent("")
                .append(new TextComponent("Capes").withStyle(ChatFormatting.GOLD))
                .append(detail(" » "))
                .append(text);
    }

    private static Component detail(String text) {
        return new TextComponent(text).withStyle(ChatFormatting.GRAY);
    }

    private static Component cape(String id) {
        return new TextComponent(id).withStyle(ChatFormatting.AQUA);
    }

    private static Component noted(Component part, String note) {
        return new TextComponent("").append(part).append(detail(note));
    }

    private static Component filed(Component part, String id, Predicate<String> hasFile) {
        return hasFile.test(id) ? part : noted(part, " (no valid file)");
    }

    private static Component equippedLine(@Nullable String equipped, Predicate<String> hasFile) {
        return new TextComponent("")
                .append(detail("\n  Equipped: "))
                .append(equipped == null ? new TextComponent(NONE) : filed(cape(equipped), equipped, hasFile));
    }

    private static Component listOrNone(Collection<String> values, Function<String, Component> part) {
        return values.isEmpty() ? new TextComponent(NONE) : ComponentUtils.formatList(values, part);
    }

    private static Component clickable(MutableComponent text, ClickEvent.Action action, String value, String hover) {
        return text.withStyle(style -> style.withClickEvent(new ClickEvent(action, value))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, new TextComponent(hover))));
    }

    private static Component button(String label, String command, String hover) {
        return clickable(new TextComponent(label).withStyle(ChatFormatting.YELLOW), ClickEvent.Action.RUN_COMMAND,
                command, hover);
    }

    private static Component takeOff() {
        return button("[Take off]", "/cape unequip", "Click to take off your cape");
    }

    private static Component equipOnClick(MutableComponent text, String id) {
        return clickable(text, ClickEvent.Action.RUN_COMMAND, "/cape equip " + id, "Click to wear this cape");
    }

    private static String count(int number, String noun) {
        return number + " " + noun + (number == 1 ? "" : "s");
    }
}
