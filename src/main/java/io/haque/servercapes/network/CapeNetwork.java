package io.haque.servercapes.network;

import java.util.Optional;

import io.haque.servercapes.ServerCapes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

/** The channel from the server to the client. No message goes the other way. */
public final class CapeNetwork {
    private static final String PROTOCOL = "1";
    /** The version is in the name, so another version looks like a missing mod and nobody is kicked. */
    public static final ResourceLocation NAME = new ResourceLocation(ServerCapes.MOD_ID, "v" + PROTOCOL);
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(NAME, () -> PROTOCOL,
            NetworkRegistry.acceptMissingOr(PROTOCOL), NetworkRegistry.acceptMissingOr(PROTOCOL));
    private static final Optional<NetworkDirection> TO_CLIENT = Optional.of(NetworkDirection.PLAY_TO_CLIENT);

    private CapeNetwork() {
    }

    public static void register() {
        CHANNEL.registerMessage(0, CatalogMessage.class, CatalogMessage::encode, CatalogMessage::decode,
                CatalogMessage::handle, TO_CLIENT);
        CHANNEL.registerMessage(1, TextureMessage.class, TextureMessage::encode, TextureMessage::decode,
                TextureMessage::handle, TO_CLIENT);
        CHANNEL.registerMessage(2, EquippedMessage.class, EquippedMessage::encode, EquippedMessage::decode,
                EquippedMessage::handle, TO_CLIENT);
    }

    /** Does nothing if the client lacks the channel. */
    public static void send(ServerPlayer player, Object message) {
        if (CHANNEL.isRemotePresent(player.connection.getConnection())) {
            CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), message);
        }
    }
}
