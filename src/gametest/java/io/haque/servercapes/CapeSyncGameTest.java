package io.haque.servercapes;

import static io.haque.servercapes.CapeTestServer.assertEquals;

import java.util.Arrays;
import java.util.Map;
import java.util.UUID;

import io.haque.servercapes.catalog.CapePng;
import io.haque.servercapes.network.CatalogMessage;
import io.haque.servercapes.network.EquippedMessage;
import io.haque.servercapes.network.TextureMessage;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(ServerCapes.MOD_ID)
@PrefixGameTestTemplate(false)
public class CapeSyncGameTest {
    @GameTest(template = "empty")
    public static void messagesSurviveTheWire(GameTestHelper helper) {
        CatalogMessage catalog = new CatalogMessage(Map.of("wizard", "abc", "gone", ""));
        FriendlyByteBuf buffer = buffer();
        catalog.encode(buffer);
        assertEquals(catalog.changes(), CatalogMessage.decode(buffer).changes());

        TextureMessage texture = new TextureMessage("wizard", new byte[] {1, 2, 3});
        buffer = buffer();
        texture.encode(buffer);
        TextureMessage received = TextureMessage.decode(buffer);
        assertEquals("wizard", received.id());
        assertEquals(true, Arrays.equals(texture.png(), received.png()));

        UUID alice = Player.createPlayerUUID("Alice");
        UUID bob = Player.createPlayerUUID("Bob");
        EquippedMessage equipped = new EquippedMessage(Map.of(alice, "wizard", bob, ""));
        buffer = buffer();
        equipped.encode(buffer);
        assertEquals(equipped.changes(), EquippedMessage.decode(buffer).changes());
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void aTextureAboveTheLimitIsRefused(GameTestHelper helper) {
        FriendlyByteBuf buffer = buffer();
        new TextureMessage("wizard", new byte[CapePng.MAX_BYTES + 1]).encode(buffer);
        try {
            TextureMessage.decode(buffer);
        } catch (DecoderException e) {
            helper.succeed();
            return;
        }
        helper.fail("a texture above the limit was decoded");
    }

    private static FriendlyByteBuf buffer() {
        return new FriendlyByteBuf(Unpooled.buffer());
    }
}
