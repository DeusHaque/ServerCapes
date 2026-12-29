package io.haque.servercapes.client;

import io.haque.servercapes.ServerCapes;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Forge's client events. */
@Mod.EventBusSubscriber(modid = ServerCapes.MOD_ID, value = Dist.CLIENT)
public final class ClientEvents {
    private ClientEvents() {
    }

    // Also cleared here: a proxy can switch servers without a logout
    @SubscribeEvent
    public static void onLogin(ClientPlayerNetworkEvent.LoggedInEvent event) {
        ClientCapes.clear();
        SpikeCape.wear(event.getPlayer().getUUID());
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggedOutEvent event) {
        ClientCapes.clear();
    }
}
