package io.haque.servercapes.network;

import java.util.function.Supplier;

import io.haque.servercapes.catalog.CapePng;
import io.haque.servercapes.client.ClientCapes;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

/** One cape's PNG file. */
public record TextureMessage(String id, byte[] png) {
    public void encode(FriendlyByteBuf buffer) {
        buffer.writeUtf(id);
        buffer.writeByteArray(png);
    }

    public static TextureMessage decode(FriendlyByteBuf buffer) {
        return new TextureMessage(buffer.readUtf(), buffer.readByteArray(CapePng.MAX_BYTES));
    }

    public void handle(Supplier<NetworkEvent.Context> context) {
        context.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> ClientCapes.addTexture(id, png)));
        context.get().setPacketHandled(true);
    }
}
