package io.haque.servercapes.command;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/** Every chat text of the mod. Plain English, because clients without the mod would see raw translation keys. */
public final class CapeTexts {
    public static final String FOLDER = "config/servercapes/capes";
    private static final int MAX_PROBLEM_LINES = 10;
    private static final String NONE = "none";

    public static final String NO_CAPES_YET = "You have no capes yet.";
    public static final String UNEQUIPPED = "Your cape is off. Your Mojang cape shows if you have one.";
    public static final String NOTHING_EQUIPPED = "You have no cape equipped.";
    public static final String TOO_FAST = "Wait a moment before you change your cape again.";
    public static final String NO_CAPES_ON_SERVER = "There are no capes. Put PNG files in " + FOLDER + " and run /cape reload.";
    public static final String RANKS_UNKNOWN = "Through ranks: unknown while the player is offline";
    public static final String RANKS_NOT_INSTALLED = "Through ranks: FTB Ranks is not installed";
    public static final String LOCKED = "Capes are locked because players.json could not be read. Nothing was changed. Tell a server moderator.";
    public static final String STILL_LOCKED = "players.json could not be read, so capes stay locked. Fix the file or restore players.json.bak, then run /cape reload. See the server log.";
    public static final String WRITE_FAILED = "Warning: players.json could not be written. The change is active but is lost if the server stops. See the server log.";

    private CapeTexts() {
    }

    public static String yourCapes(Collection<String> ids) {
        return "Your capes (" + ids.size() + "): " + String.join(", ", ids);
    }

    public static String equipped(String cape) {
        return "Equipped: " + (cape == null ? NONE : cape);
    }

    public static String nowWearing(String id) {
        return "You are now wearing the " + id + " cape.";
    }

    public static String alreadyWearing(String id) {
        return "You are already wearing the " + id + " cape.";
    }

    public static String notYours(String id) {
        return "You do not have a cape called \"" + id + "\". Use /cape list to see your capes.";
    }

    public static String unlockedAndWorn(String id) {
        return "You unlocked the " + id + " cape! You are now wearing it.";
    }

    public static String unlocked(String id) {
        return "You unlocked the " + id + " cape! Use /cape equip " + id + " to wear it.";
    }

    public static String lost(String id) {
        return "You can no longer wear the " + id + " cape, so it was taken off.";
    }

    public static String setForYou(String id) {
        return "A moderator equipped the " + id + " cape for you. Use /cape unequip to take it off.";
    }

    public static String loaded(int capes, int added, int changed, int removed) {
        return "Loaded " + count(capes, "cape") + ": " + added + " added, " + changed + " changed, " + removed + " removed.";
    }

    public static String ignored(int items) {
        return items == 1 ? "Ignored 1 item that is not a cape PNG." : "Ignored " + items + " items that are not cape PNGs.";
    }

    public static List<String> reloadProblems(List<String> problems) {
        List<String> lines = new ArrayList<>();
        lines.add("Nothing was changed. " + count(problems.size(), "problem") + " in " + FOLDER + ":");
        lines.addAll(problems.subList(0, Math.min(MAX_PROBLEM_LINES, problems.size())));
        if (problems.size() > MAX_PROBLEM_LINES) {
            lines.add("...and " + (problems.size() - MAX_PROBLEM_LINES) + " more. See the server log.");
        }
        return lines;
    }

    public static String granted(String id, String player) {
        return "Granted " + id + " to " + player + ".";
    }

    public static String alreadyGranted(String id, String player) {
        return player + " already has a grant for " + id + ". Nothing changed.";
    }

    public static String grantedSeveral(String id, int changed, int unchanged) {
        return "Granted " + id + " to " + count(changed, "player") + "." + (unchanged > 0 ? " " + unchanged + " already had it." : "");
    }

    public static String revoked(String id, String player) {
        return "Revoked " + id + " from " + player + ".";
    }

    public static String notGranted(String id, String player) {
        return player + " has no grant for " + id + ". Nothing changed.";
    }

    public static String revokedSeveral(String id, int changed, int unchanged) {
        return "Revoked " + id + " from " + count(changed, "player") + "." + (unchanged > 0 ? " " + unchanged + " did not have it." : "");
    }

    public static String set(String id, String player) {
        return player + " is now wearing the " + id + " cape.";
    }

    public static String setWithoutAccess(String id, String player) {
        return player + " does not have the " + id + " cape. Use /cape grant first.";
    }

    public static String allCapes(Collection<String> ids) {
        return count(ids.size(), "cape") + ": " + String.join(", ", ids);
    }

    public static String permanentGrants(Collection<String> capes) {
        return "Permanent grants: " + orNone(capes);
    }

    public static String throughRanks(Collection<String> ids) {
        return "Through ranks: " + orNone(ids);
    }

    public static String withoutFile(String id) {
        return id + " (no valid file)";
    }

    public static String noSuchCape(String id) {
        return "There is no cape called \"" + id + "\". Use /cape listall to see all capes.";
    }

    public static String malformedId(String id) {
        return "\"" + id + "\" is not a valid cape ID. Use a-z, 0-9, _ and -.";
    }

    public static String unknownPlayer(String name) {
        return "No player called \"" + name + "\" has joined this server. Players must join once first.";
    }

    public static String ambiguousPlayer(String name) {
        return "Several players were last seen as \"" + name + "\". Ask the right one to join, then try again.";
    }

    private static String count(int number, String noun) {
        return number + " " + noun + (number == 1 ? "" : "s");
    }

    private static String orNone(Collection<String> values) {
        return values.isEmpty() ? NONE : String.join(", ", values);
    }
}
