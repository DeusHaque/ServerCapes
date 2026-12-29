package io.haque.servercapes.network;

import java.util.Map;
import java.util.function.Supplier;

import io.haque.servercapes.client.ClientCapes;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

/** ID to content hash. An empty hash means the cape was removed. */
public record CatalogMessage(Map<String, String> changes) {
    public void encode(FriendlyByteBuf buffer) {
        buffer.writeMap(changes, FriendlyByteBuf::writeUtf, FriendlyByteBuf::writeUtf);
    }

    public static CatalogMessage decode(FriendlyByteBuf buffer) {
        return new CatalogMessage(buffer.readMap(FriendlyByteBuf::readUtf, FriendlyByteBuf::readUtf));
    }

    public void handle(Supplier<NetworkEvent.Context> context) {
        context.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> ClientCapes.updateCatalog(changes)));
        context.get().setPacketHandled(true);
    }
}
