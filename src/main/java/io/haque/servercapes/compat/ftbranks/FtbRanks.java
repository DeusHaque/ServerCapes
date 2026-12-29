package io.haque.servercapes.compat.ftbranks;

import dev.ftb.mods.ftbranks.api.FTBRanksAPI;
import dev.ftb.mods.ftbranks.api.event.RankEvent;
import net.minecraft.server.level.ServerPlayer;

/** The only class that touches FTB Ranks. Never load it without that mod. */
public final class FtbRanks {
    public static final String MOD_ID = "ftbranks";
    private static final String NODE = "servercapes.use.";

    private FtbRanks() {
    }

    public static boolean mayUse(ServerPlayer player, String cape) {
        return FTBRanksAPI.getPermissionValue(player, NODE + cape).asBooleanOrFalse();
    }

    /** Runs the action after anything that can change a rank. These events have no owner to unregister. */
    public static void onRankChange(Runnable action) {
        RankEvent.RELOADED.register(event -> action.run());
        RankEvent.CREATED.register(event -> action.run());
        RankEvent.DELETED.register(event -> action.run());
        RankEvent.ADD_PLAYER.register(event -> action.run());
        RankEvent.REMOVE_PLAYER.register(event -> action.run());
        RankEvent.PERMISSION_CHANGED.register(event -> action.run());
        RankEvent.CONDITION_CHANGED.register(event -> action.run());
    }
}
