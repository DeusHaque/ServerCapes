package io.haque.servercapes;

import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;

import com.mojang.authlib.GameProfile;

import io.haque.servercapes.network.CapeNetwork;
import io.haque.servercapes.network.CatalogMessage;
import io.haque.servercapes.network.EquippedMessage;
import io.haque.servercapes.network.TextureMessage;
import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.Connection;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundChatPacket;
import net.minecraft.network.protocol.game.ClientboundCustomPayloadPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.network.MCRegisterPacketHandler;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkHooks;

/** A player that exists only as a fake connection, whose packets the test can read. */
final class TestPlayer {
    final ServerPlayer player;
    private final MinecraftServer server;
    private final EmbeddedChannel channel;

    private TestPlayer(MinecraftServer server, String name, boolean hasMod) {
        this.server = server;
        player = new ServerPlayer(server, server.overworld(), new GameProfile(Player.createPlayerUUID(name), name));
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        channel = new EmbeddedChannel(connection);
        new ServerGamePacketListenerImpl(server, connection, player);
        MCRegisterPacketHandler.INSTANCE.addChannels(Set.of(), connection);
        if (hasMod) {
            FriendlyByteBuf channels = new FriendlyByteBuf(Unpooled.buffer());
            channels.writeBytes((CapeNetwork.NAME + "\0").getBytes(StandardCharsets.UTF_8));
            NetworkHooks.getChannelList(connection)
                    .updateFrom(() -> null, channels, NetworkEvent.RegistrationChangeType.REGISTER);
        }
    }

    // By hand, because placeNewPlayer needs the profile cache that a game test server lacks
    static TestPlayer join(MinecraftServer server, String name, boolean hasMod, List<TestPlayer> cleanup) {
        TestPlayer test = new TestPlayer(server, name, hasMod);
        server.getPlayerList().addPlayer(test.player);
        playersById(server).put(test.player.getUUID(), test.player);
        // Before the event, so that a join that throws still leaves no stray player
        cleanup.add(test);
        MinecraftForge.EVENT_BUS.post(new PlayerEvent.PlayerLoggedInEvent(test.player));
        return test;
    }

    // addPlayer leaves this map empty, and PlayerList.getPlayer reads it
    @SuppressWarnings("unchecked")
    private static Map<UUID, ServerPlayer> playersById(MinecraftServer server) {
        try {
            Field field = PlayerList.class.getDeclaredField("playersByUUID");
            field.setAccessible(true);
            return (Map<UUID, ServerPlayer>) field.get(server.getPlayerList());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Does nothing if the player has already left. */
    void leave() {
        if (server.getPlayerList().getPlayers().contains(player)) {
            MinecraftForge.EVENT_BUS.post(new PlayerEvent.PlayerLoggedOutEvent(player));
            server.getPlayerList().removePlayer(player);
            playersById(server).remove(player.getUUID());
        }
    }

    /** Runs a command as this player, and returns the chat lines that followed. */
    List<String> run(String command) {
        return run(player.createCommandSourceStack(), command);
    }

    List<String> runAsModerator(String command) {
        return run(player.createCommandSourceStack().withPermission(2), command);
    }

    /** Runs a command as this player, and returns its result. The chat lines stay unread. */
    int perform(String command) {
        return perform(player.createCommandSourceStack(), command);
    }

    int performAsModerator(String command) {
        return perform(player.createCommandSourceStack().withPermission(2), command);
    }

    /** Like {@link #runAsModerator}, but with the style of every message. */
    List<String> runStyled(String command) {
        chat();
        performAsModerator(command);
        return styledChat();
    }

    private List<String> run(CommandSourceStack source, String command) {
        chat();
        perform(source, command);
        return chat();
    }

    private int perform(CommandSourceStack source, String command) {
        return server.getCommands().performCommand(source, command);
    }

    /** The cape messages received since the last call. Drops everything else, chat lines too. */
    List<Object> messages() {
        List<Object> messages = new ArrayList<>();
        for (Object packet = channel.readOutbound(); packet != null; packet = channel.readOutbound()) {
            if (packet instanceof ClientboundCustomPayloadPacket payload
                    && payload.getIdentifier().equals(CapeNetwork.NAME)) {
                FriendlyByteBuf data = payload.getData();
                int index = data.readUnsignedByte();
                messages.add(switch (index) {
                    case 0 -> CatalogMessage.decode(data);
                    case 1 -> TextureMessage.decode(data);
                    case 2 -> EquippedMessage.decode(data);
                    default -> throw new IllegalStateException("unknown cape message " + index);
                });
            }
        }
        return messages;
    }

    /** The chat lines received since the last call. */
    List<String> chat() {
        return chat(Component::getString);
    }

    /** Like {@link #chat}, as {@link ChatMarkup}. */
    List<String> styledChat() {
        return chat(ChatMarkup::of);
    }

    private List<String> chat(Function<Component, String> text) {
        List<String> lines = new ArrayList<>();
        for (Object packet = channel.readOutbound(); packet != null; packet = channel.readOutbound()) {
            if (packet instanceof ClientboundChatPacket chat) {
                lines.add(text.apply(chat.getMessage()));
            }
        }
        return lines;
    }
}
