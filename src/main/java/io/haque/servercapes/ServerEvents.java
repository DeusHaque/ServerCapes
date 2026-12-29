package io.haque.servercapes;

import io.haque.servercapes.command.CapeCommand;
import io.haque.servercapes.compat.ftbranks.FtbRanks;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStartingEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLPaths;

/** Passes Forge's events on to the {@link CapeServer}. */
@Mod.EventBusSubscriber(modid = ServerCapes.MOD_ID)
public final class ServerEvents {
    private ServerEvents() {
    }

    @SubscribeEvent
    public static void commands(RegisterCommandsEvent event) {
        CapeCommand.register(event.getDispatcher());
    }

    @SubscribeEvent
    public static void starting(ServerStartingEvent event) {
        CapeServer.start(event.getServer(), FMLPaths.CONFIGDIR.get().resolve(ServerCapes.MOD_ID),
                ModList.get().isLoaded(FtbRanks.MOD_ID) ? FtbRanks::mayUse : null);
    }

    @SubscribeEvent
    public static void stopped(ServerStoppedEvent event) {
        CapeServer.stop();
    }

    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.START && CapeServer.current() != null) {
            CapeServer.current().tick();
        }
    }

    @SubscribeEvent
    public static void loggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (CapeServer.current() != null && event.getPlayer() instanceof ServerPlayer player) {
            CapeServer.current().join(player);
        }
    }

    @SubscribeEvent
    public static void loggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (CapeServer.current() != null && event.getPlayer() instanceof ServerPlayer player) {
            CapeServer.current().leave(player);
        }
    }
}
