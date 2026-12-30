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
import java.util.stream.Collectors;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.mojang.logging.LogUtils;
import org.slf4j.Logger;

import io.haque.servercapes.CapeServer;
import io.haque.servercapes.catalog.CapeCatalog;
import io.haque.servercapes.catalog.CapeIds;
import io.haque.servercapes.storage.PlayerCapes;
import net.minecraft.Util;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.GameProfileArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.UsernameCache;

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
        say(context, CapeTexts.yourCapes(capes.access(player), capes.player(player.getUUID()).equipped,
                capes.catalog()::contains));
        return 1;
    }

    private static int equip(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        CapeServer capes = unlocked();
        limit(capes, player);
        String cape = getString(context, "cape");
        CapeServer.EquipResult equipped = capes.equip(player, cape);
        capes.commit();
        if (equipped == CapeServer.EquipResult.NOT_OWNED) {
            fail(context, CapeTexts.notYours(cape));
            return 0;
        }
        boolean worn = equipped == CapeServer.EquipResult.ALREADY_WORN;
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
        capes.unequip(player.getUUID());
        capes.commit();
        say(context, CapeTexts.UNEQUIPPED);
        return 1;
    }

    private static int grant(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        CapeServer capes = unlocked();
        String cape = knownCape(context, capes);
        List<GameProfile> targets = targets(context, "targets");
        int changed = 0;
        for (GameProfile target : targets) {
            if (capes.grant(target.getId(), cape)) {
                changed++;
                LOGGER.info("Granted {} to {} ({}), by {}", cape, target.getName(), target.getId(),
                        actor(context.getSource()));
            }
        }
        String first = targets.get(0).getName();
        return answerChange(context, capes, targets.size(), changed,
                changed == 1 ? CapeTexts.granted(cape, first) : CapeTexts.alreadyGranted(cape, first),
                CapeTexts.grantedSeveral(cape, changed, targets.size() - changed));
    }

    private static int revoke(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        CapeServer capes = unlocked();
        String cape = getString(context, "cape");
        if (!CapeIds.isValid(cape)) {
            throw error(CapeTexts.malformedId(cape));
        }
        List<GameProfile> targets = targets(context, "targets");
        int changed = 0;
        for (GameProfile target : targets) {
            if (capes.revoke(target.getId(), cape)) {
                changed++;
                LOGGER.info("Revoked {} from {} ({}), by {}", cape, target.getName(), target.getId(),
                        actor(context.getSource()));
            }
        }
        String first = targets.get(0).getName();
        return answerChange(context, capes, targets.size(), changed,
                changed == 1 ? CapeTexts.revoked(cape, first) : CapeTexts.notGranted(cape, first),
                CapeTexts.revokedSeveral(cape, changed, targets.size() - changed));
    }

    /** Saves a grant or revoke and answers with the text for one or for several targets. */
    private static int answerChange(CommandContext<CommandSourceStack> context, CapeServer capes, int targets,
            int changed, Component single, Component several) {
        boolean saved = capes.commit();
        result(context, targets == 1 ? single : several);
        warnUnsaved(context, saved);
        return changed;
    }

    private static int set(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        CapeServer capes = unlocked();
        String cape = knownCape(context, capes);
        GameProfile target = target(context);
        ServerPlayer player = capes.online(target.getId());
        if (player == null) {
            throw EntityArgument.NO_PLAYERS_FOUND.create();
        }
        CapeServer.EquipResult equipped = capes.equip(player, cape);
        boolean changed = equipped == CapeServer.EquipResult.EQUIPPED;
        if (changed) {
            player.sendMessage(CapeTexts.setForYou(cape), Util.NIL_UUID);
            LOGGER.info("Set {} on {} ({}), by {}", cape, target.getName(), target.getId(), actor(context.getSource()));
        }
        boolean saved = capes.commit();
        if (equipped != CapeServer.EquipResult.NOT_OWNED) {
            result(context, CapeTexts.set(cape, target.getName()));
        } else {
            fail(context, CapeTexts.setWithoutAccess(cape, target.getName()));
        }
        warnUnsaved(context, saved);
        return changed ? 1 : 0;
    }

    private static int info(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        CapeServer capes = unlocked();
        GameProfile target = target(context);
        PlayerCapes data = capes.player(target.getId());
        ServerPlayer player = capes.online(target.getId());
        Component ranks;
        if (!capes.hasRanks()) {
            ranks = CapeTexts.RANKS_NOT_INSTALLED;
        } else if (player == null) {
            ranks = CapeTexts.RANKS_UNKNOWN;
        } else {
            ranks = CapeTexts.idList(capes.rankCapes(player));
        }
        say(context, CapeTexts.info(target.getName(), data.grants, ranks, data.equipped, capes.catalog()::contains));
        return 1;
    }

    private static int reload(CommandContext<CommandSourceStack> context) {
        CapeServer.Reload reload = CapeServer.current().reload();
        CapeCatalog.Changes changes = reload.changes();
        if (changes == null) {
            fail(context, CapeTexts.reloadProblems(reload.problems()));
        } else {
            result(context, CapeTexts.loaded(CapeServer.current().catalog().capes().size(),
                    changes.added().size(), changes.changed().size(), changes.removed().size(), reload.ignored()));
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

    private static GameProfile target(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        List<GameProfile> targets = targets(context, "player");
        if (targets.size() > 1) {
            throw EntityArgument.ERROR_NOT_SINGLE_PLAYER.create();
        }
        return targets.get(0);
    }

    private static List<GameProfile> targets(CommandContext<CommandSourceStack> context, String argument)
            throws CommandSyntaxException {
        // Node ranges count in the whole input, also behind /execute ... run
        String typed = context.getNodes().stream()
                .filter(node -> node.getNode().getName().equals(argument))
                .map(node -> node.getRange().get(context.getInput()))
                .findFirst().orElseThrow();
        if (typed.startsWith("@")) {
            return List.copyOf(GameProfileArgument.getGameProfiles(context, argument));
        }
        // The argument itself would look names up in GameProfileCache, which can invent a UUID
        List<GameProfile> found = PlayerNames.find(typed, onlineNames(context.getSource().getServer()),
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

    private static String actor(CommandSourceStack source) {
        return source.getEntity() instanceof ServerPlayer player
                ? player.getGameProfile().getName() + " (" + player.getUUID() + ")"
                : "Server";
    }

    private static CommandSyntaxException error(Component text) {
        return new SimpleCommandExceptionType(text).create();
    }

    private static void say(CommandContext<CommandSourceStack> context, Component text) {
        context.getSource().sendSuccess(text, false);
    }

    /** An answer that the other moderators see too. */
    private static void result(CommandContext<CommandSourceStack> context, Component text) {
        context.getSource().sendSuccess(text, true);
    }

    private static void fail(CommandContext<CommandSourceStack> context, Component text) {
        context.getSource().sendFailure(text);
    }

    private static void warnUnsaved(CommandContext<CommandSourceStack> context, boolean saved) {
        if (!saved) {
            fail(context, CapeTexts.WRITE_FAILED);
        }
    }
}
