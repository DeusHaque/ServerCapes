package io.haque.servercapes;

import io.haque.servercapes.compat.ftbranks.FtbRanks;
import io.haque.servercapes.network.CapeNetwork;
import net.minecraftforge.fml.IExtensionPoint;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.NetworkConstants;

@Mod(ServerCapes.MOD_ID)
public class ServerCapes {
    public static final String MOD_ID = "servercapes";

    public ServerCapes() {
        CapeNetwork.register();
        // Without this the server list shows a red cross to players who lack the mod
        ModLoadingContext.get().registerExtensionPoint(IExtensionPoint.DisplayTest.class,
                () -> new IExtensionPoint.DisplayTest(() -> NetworkConstants.IGNORESERVERONLY,
                        (version, fromServer) -> true));
        if (ModList.get().isLoaded(FtbRanks.MOD_ID)) {
            FtbRanks.onRankChange(CapeServer::requestCheck);
        }
    }
}
