package io.haque.servercapes.command;

import static com.mojang.brigadier.arguments.StringArgumentType.getString;
import static com.mojang.brigadier.arguments.StringArgumentType.word;
import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;
import static net.minecraft.commands.arguments.GameProfileArgument.gameProfile;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.SortedSet;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.BiPredicate;
import java.util.function.BinaryOperator;
import java.util.stream.Collectors;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.mojang.logging.LogUtils;
import org.slf4j.Logger;

import io.haque.servercapes.CapeServer;
import io.haque.servercapes.access.PlayerNames;
import io.haque.servercapes.catalog.CapeCatalog;
import io.haque.servercapes.catalog.CapeIds;
import io.haque.servercapes.storage.PlayerCapes;
import net.minecraft.Util;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.GameProfileArgument;
import net.minecraft.network.chat.TextComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.UsernameCache;

/** The /cape command tree. */
public final class CapeCommand {
    private static final Logger LOGGER = LogUtils.getLogger();

    private static final SuggestionProvider<CommandSourceStack> OWN_CAPES = (context, builder) ->
            SharedSuggestionProvider.suggest(
                    CapeServer.current().access(context.getSource().getPlayerOrException()), builder);
    private static final SuggestionProvider<CommandSourceStack> CATALOG = (context, builder) ->
            SharedSuggestionProvider.suggest(CapeServer.current().catalog().capes().keySet(), builder);
    private static final SuggestionProvider<CommandSourceStack> CATALOG_AND_GRANTED = (context, builder) -> {
        SortedSet<String> ids = new TreeSet<>(CapeServer.current().grantedIds());
        ids.addAll(CapeServer.current().catalog().capes().keySet());
        return SharedSuggestionProvider.suggest(ids, builder);
    };

    private interface SeveralText {
        String of(String cape, int changed, int unchanged);
    }

    private CapeCommand() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(literal("cape")
                .then(literal("list").executes(CapeCommand::list))
                .then(literal("equip")
                        .then(argument("cape", word()).suggests(OWN_CAPES).executes(CapeCommand::equip)))
                .then(literal("unequip").executes(CapeCommand::unequip))
                .then(moderator("reload").executes(CapeCommand::reload))
                .then(moderator("listall").executes(CapeCommand::listAll))
                .then(moderator("grant").then(argument("targets", gameProfile())
                        .then(argument("cape", word()).suggests(CATALOG).executes(CapeCommand::grant))))
                .then(moderator("revoke").then(argument("targets", gameProfile())
                        .then(argument("cape", word()).suggests(CATALOG_AND_GRANTED).executes(CapeCommand::revoke))))
                .then(moderator("info")
                        .then(argument("player", gameProfile()).executes(CapeCommand::info)))
                .then(moderator("set").then(argument("player", gameProfile())
                        .then(argument("cape", word()).suggests(CATALOG).executes(CapeCommand::set)))));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> moderator(String name) {
        return literal(name).requires(source -> source.hasPermission(2));
    }

    private static int list(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        CapeServer capes = unlocked();
        SortedSet<String> access = capes.access(player);
        if (access.isEmpty()) {
            say(context, CapeTexts.NO_CAPES_YET);
        } else {
            say(context, CapeTexts.yourCapes(access));
            say(context, equippedLine(capes, capes.player(player.getUUID())));
        }
        return 1;
    }

    private static int equip(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        CapeServer capes = unlocked();
        limit(capes, player);
        String cape = getString(context, "cape");
        // Before comparing, so that a rank gained just now is announced before it is worn
        capes.check(player);
        boolean allowed = capes.access(player).contains(cape);
        boolean worn = cape.equals(capes.player(player.getUUID()).equipped);
        if (allowed && !worn) {
            capes.wear(player.getUUID(), cape);
        }
        capes.commit();
        if (!allowed) {
            fail(context, CapeTexts.notYours(cape));
            return 0;
        }
        say(context, worn ? CapeTexts.alreadyWearing(cape) : CapeTexts.nowWearing(cape));
        return worn ? 0 : 1;
    }

    private static int unequip(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        CapeServer capes = unlocked();
        limit(capes, player);
        if (capes.player(player.getUUID()).equipped == null) {
            say(context, CapeTexts.NOTHING_EQUIPPED);
            return 0;
        }
        capes.wear(player.getUUID(), null);
        capes.commit();
        say(context, CapeTexts.UNEQUIPPED);
        return 1;
    }

    private static int grant(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        CapeServer capes = unlocked();
        String cape = knownCape(context, capes);
        return change(context, capes, cape, capes::grant, "Granted {} to {} ({}), by {}",
                CapeTexts::granted, CapeTexts::alreadyGranted, CapeTexts::grantedSeveral);
    }

    private static int revoke(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        CapeServer capes = unlocked();
        String cape = getString(context, "cape");
        if (!CapeIds.isValid(cape)) {
            throw error(CapeTexts.malformedId(cape));
        }
        return change(context, capes, cape, capes::revoke, "Revoked {} from {} ({}), by {}",
                CapeTexts::revoked, CapeTexts::notGranted, CapeTexts::revokedSeveral);
    }

    private static int change(CommandContext<CommandSourceStack> context, CapeServer capes, String cape,
            BiPredicate<UUID, String> change, String log, BinaryOperator<String> done,
            BinaryOperator<String> nothing, SeveralText several) throws CommandSyntaxException {
        List<PlayerNames.Target> targets = targets(context, "targets");
        int changed = 0;
        for (PlayerNames.Target target : targets) {
            if (change.test(target.id(), cape)) {
                changed++;
                LOGGER.info(log, cape, target.name(), target.id(), actor(context.getSource()));
            }
        }
        boolean saved = capes.commit();
        if (targets.size() == 1) {
            result(context, (changed == 1 ? done : nothing).apply(cape, targets.get(0).name()));
        } else {
            result(context, several.of(cape, changed, targets.size() - changed));
        }
        warnUnsaved(context, saved);
        return changed;
    }

    private static int set(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        CapeServer capes = unlocked();
        String cape = knownCape(context, capes);
        PlayerNames.Target target = target(context);
        ServerPlayer player = capes.online(target.id());
        if (player == null) {
            throw EntityArgument.NO_PLAYERS_FOUND.create();
        }
        capes.check(player);
        boolean allowed = capes.access(player).contains(cape);
        boolean changed = allowed && !cape.equals(capes.player(target.id()).equipped);
        if (changed) {
            capes.wear(target.id(), cape);
            player.sendMessage(new TextComponent(CapeTexts.setForYou(cape)), Util.NIL_UUID);
            LOGGER.info("Set {} on {} ({}), by {}", cape, target.name(), target.id(), actor(context.getSource()));
        }
        boolean saved = capes.commit();
        if (allowed) {
            result(context, CapeTexts.set(cape, target.name()));
        } else {
            fail(context, CapeTexts.setWithoutAccess(cape, target.name()));
        }
        warnUnsaved(context, saved);
        return changed ? 1 : 0;
    }

    private static int info(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        CapeServer capes = unlocked();
        PlayerNames.Target target = target(context);
        PlayerCapes data = capes.player(target.id());
        ServerPlayer player = capes.online(target.id());
        say(context, target.name());
        say(context, CapeTexts.permanentGrants(data.grants.stream().map(id -> label(capes, id)).toList()));
        if (!capes.hasRanks()) {
            say(context, CapeTexts.RANKS_NOT_INSTALLED);
        } else if (player == null) {
            say(context, CapeTexts.RANKS_UNKNOWN);
        } else {
            say(context, CapeTexts.throughRanks(capes.rankCapes(player)));
        }
        say(context, equippedLine(capes, data));
        return 1;
    }

    private static int reload(CommandContext<CommandSourceStack> context) {
        CapeServer.Reload reload = CapeServer.current().reload();
        CapeCatalog.Changes changes = reload.changes();
        if (changes == null) {
            CapeTexts.reloadProblems(reload.problems()).forEach(line -> fail(context, line));
        } else {
            result(context, CapeTexts.loaded(CapeServer.current().catalog().capes().size(),
                    changes.added().size(), changes.changed().size(), changes.removed().size()));
            if (reload.ignored() > 0) {
                result(context, CapeTexts.ignored(reload.ignored()));
            }
        }
        if (reload.stillLocked()) {
            fail(context, CapeTexts.STILL_LOCKED);
        }
        warnUnsaved(context, reload.saved());
        return changes == null ? 0 : 1;
    }

    private static int listAll(CommandContext<CommandSourceStack> context) {
        Collection<String> ids = CapeServer.current().catalog().capes().keySet();
        say(context, ids.isEmpty() ? CapeTexts.NO_CAPES_ON_SERVER : CapeTexts.allCapes(ids));
        return 1;
    }

    private static CapeServer unlocked() throws CommandSyntaxException {
        CapeServer capes = CapeServer.current();
        if (capes.isLocked()) {
            throw error(CapeTexts.LOCKED);
        }
        return capes;
    }

    private static void limit(CapeServer capes, ServerPlayer player) throws CommandSyntaxException {
        if (!capes.mayChangeCape(player.getUUID())) {
            throw error(CapeTexts.TOO_FAST);
        }
    }

    private static String knownCape(CommandContext<CommandSourceStack> context, CapeServer capes)
            throws CommandSyntaxException {
        String cape = getString(context, "cape");
        if (!capes.catalog().contains(cape)) {
            throw error(CapeTexts.noSuchCape(cape));
        }
        return cape;
    }

    private static PlayerNames.Target target(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        List<PlayerNames.Target> targets = targets(context, "player");
        if (targets.size() > 1) {
            throw EntityArgument.ERROR_NOT_SINGLE_PLAYER.create();
        }
        return targets.get(0);
    }

    private static List<PlayerNames.Target> targets(CommandContext<CommandSourceStack> context, String argument)
            throws CommandSyntaxException {
        // Node ranges count in the whole input, also behind /execute ... run
        String typed = context.getNodes().stream()
                .filter(node -> node.getNode().getName().equals(argument))
                .map(node -> node.getRange().get(context.getInput()))
                .findFirst().orElseThrow();
        if (typed.startsWith("@")) {
            return GameProfileArgument.getGameProfiles(context, argument).stream()
                    .map(profile -> new PlayerNames.Target(profile.getId(), profile.getName())).toList();
        }
        // The argument itself would look names up in GameProfileCache, which can invent a UUID
        List<PlayerNames.Target> found = PlayerNames.find(typed, onlineNames(context.getSource().getServer()),
                UsernameCache.getMap());
        if (found.isEmpty()) {
            throw error(CapeTexts.unknownPlayer(typed));
        }
        if (found.size() > 1) {
            throw error(CapeTexts.ambiguousPlayer(typed));
        }
        return found;
    }

    private static Map<UUID, String> onlineNames(MinecraftServer server) {
        return server.getPlayerList().getPlayers().stream()
                .collect(Collectors.toMap(ServerPlayer::getUUID, player -> player.getGameProfile().getName()));
    }

    private static String equippedLine(CapeServer capes, PlayerCapes data) {
        return CapeTexts.equipped(data.equipped == null ? "none" : label(capes, data.equipped));
    }

    private static String label(CapeServer capes, String id) {
        return capes.catalog().contains(id) ? id : CapeTexts.withoutFile(id);
    }

    /** For the server log. */
    private static String actor(CommandSourceStack source) {
        return source.getEntity() instanceof ServerPlayer player
                ? player.getGameProfile().getName() + " (" + player.getUUID() + ")"
                : "Server";
    }

    private static CommandSyntaxException error(String text) {
        return new SimpleCommandExceptionType(new TextComponent(text)).create();
    }

    private static void say(CommandContext<CommandSourceStack> context, String text) {
        context.getSource().sendSuccess(new TextComponent(text), false);
    }

    /** An answer that the other moderators see too. */
    private static void result(CommandContext<CommandSourceStack> context, String text) {
        context.getSource().sendSuccess(new TextComponent(text), true);
    }

    private static void fail(CommandContext<CommandSourceStack> context, String text) {
        context.getSource().sendFailure(new TextComponent(text));
    }

    private static void warnUnsaved(CommandContext<CommandSourceStack> context, boolean saved) {
        if (!saved) {
            fail(context, CapeTexts.WRITE_FAILED);
        }
    }
}
