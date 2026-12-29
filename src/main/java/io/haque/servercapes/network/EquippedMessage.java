package io.haque.servercapes.network;

import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

import io.haque.servercapes.client.ClientCapes;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

/** Player to cape ID. An empty ID means no cape. */
public record EquippedMessage(Map<UUID, String> changes) {
    public void encode(FriendlyByteBuf buffer) {
        buffer.writeMap(changes, FriendlyByteBuf::writeUUID, FriendlyByteBuf::writeUtf);
    }

    public static EquippedMessage decode(FriendlyByteBuf buffer) {
        return new EquippedMessage(buffer.readMap(FriendlyByteBuf::readUUID, FriendlyByteBuf::readUtf));
    }

    public void handle(Supplier<NetworkEvent.Context> context) {
        context.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> ClientCapes.updateEquipped(changes)));
        context.get().setPacketHandled(true);
    }
}
