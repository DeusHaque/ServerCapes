package io.haque.servercapes;

import static io.haque.servercapes.CapeTestServer.ALICE;
import static io.haque.servercapes.CapeTestServer.BOB;
import static io.haque.servercapes.CapeTestServer.NOT_A_PNG;
import static io.haque.servercapes.CapeTestServer.RED;
import static io.haque.servercapes.CapeTestServer.assertEquals;
import static io.haque.servercapes.CapeTestServer.grant;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;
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
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(ServerCapes.MOD_ID)
@PrefixGameTestTemplate(false)
public class CapeSyncGameTest {
    private static final int BLUE = 0xFF0000FF;

    @GameTest(template = "empty")
    public static void wireFormat(GameTestHelper helper) {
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

        EquippedMessage equipped = new EquippedMessage(Map.of(ALICE, "wizard", BOB, ""));
        buffer = buffer();
        equipped.encode(buffer);
        assertEquals(equipped.changes(), EquippedMessage.decode(buffer).changes());
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void textureLimit(GameTestHelper helper) {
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

    @GameTest(template = "empty")
    public static void joinPacketOrder(GameTestHelper helper) throws IOException {
        try (CapeTestServer server = twoCapes(helper)) {
            server.start();
            TestPlayer alice = joinWearing(server, "wizard");
            grant(BOB, "bingo");
            alice.messages();

            List<Object> received = server.join("Bob").messages();

            assertEquals(5, received.size());
            assertEquals(Map.of("wizard", hash("wizard"), "bingo", hash("bingo")),
                    ((CatalogMessage) received.get(0)).changes());
            assertEquals(List.of("bingo", "wizard"), textureIds(received.subList(1, 3)));
            assertEquals(Map.of(ALICE, "wizard"), ((EquippedMessage) received.get(3)).changes());
            assertEquals(Map.of(BOB, "bingo"), ((EquippedMessage) received.get(4)).changes());
            assertEquals(List.of(equipped(BOB, "bingo")), alice.messages());
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void changePacket(GameTestHelper helper) throws IOException {
        try (CapeTestServer server = twoCapes(helper)) {
            server.start();
            TestPlayer alice = joinWearing(server, "wizard");
            grant(ALICE, "bingo");
            TestPlayer bob = server.join("Bob");
            bob.messages();

            alice.run("cape equip bingo");
            assertEquals(List.of(equipped(ALICE, "bingo")), bob.messages());

            alice.messages();
            // Not alice.run: it drains her packets, cape messages too
            alice.perform("cape list");
            assertEquals(List.of(), bob.messages());
            assertEquals(List.of(), alice.messages());
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void changeWithFailedSave(GameTestHelper helper) throws IOException {
        try (CapeTestServer server = twoCapes(helper)) {
            server.start();
            TestPlayer alice = joinWearing(server, "wizard");
            grant(ALICE, "bingo");
            TestPlayer bob = server.join("Bob");
            bob.messages();

            server.write("players.json.tmp/blocker", new byte[0]);
            alice.run("cape equip bingo");
            assertEquals(List.of(equipped(ALICE, "bingo")), bob.messages());
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void unequipAndLeavePackets(GameTestHelper helper) throws IOException {
        try (CapeTestServer server = twoCapes(helper)) {
            server.start();
            TestPlayer alice = joinWearing(server, "wizard");
            TestPlayer bob = server.join("Bob");
            bob.messages();

            alice.run("cape unequip");
            assertEquals(List.of(equipped(ALICE, "")), bob.messages());

            CapeServer.current().equip(alice.player, "wizard");
            CapeServer.current().commit();
            bob.messages();
            alice.leave();
            assertEquals(List.of(equipped(ALICE, "")), bob.messages());
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void rejoinWithoutCape(GameTestHelper helper) throws IOException {
        try (CapeTestServer server = twoCapes(helper)) {
            server.start();
            TestPlayer alice = joinWearing(server, "wizard");
            TestPlayer bob = server.join("Bob");
            bob.messages();

            alice.leave();
            CapeServer.current().revoke(ALICE, "wizard");
            CapeServer.current().commit();
            server.join("Alice");

            String last = null;
            for (Object message : bob.messages()) {
                if (message instanceof EquippedMessage update) {
                    last = update.changes().getOrDefault(ALICE, last);
                }
            }
            assertEquals("", last);
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void reloadPackets(GameTestHelper helper) throws IOException {
        try (CapeTestServer server = twoCapes(helper)) {
            server.putCape("old", RED);
            server.start();
            joinWearing(server, "old");
            TestPlayer bob = server.join("Bob");
            bob.messages();

            server.putCape("wizard", BLUE);
            server.putCape("new", RED);
            server.removeCape("old");
            CapeServer.current().reload();
            List<Object> received = bob.messages();

            assertEquals(4, received.size());
            assertEquals(Map.of("old", "", "new", hash("new"), "wizard", hash("wizard")),
                    ((CatalogMessage) received.get(0)).changes());
            assertEquals(List.of("new", "wizard"), textureIds(received.subList(1, 3)));
            for (Object message : received.subList(1, 3)) {
                TextureMessage texture = (TextureMessage) message;
                assertEquals(((CatalogMessage) received.get(0)).changes().get(texture.id()),
                        CapePng.sha256(texture.png()));
            }
            assertEquals(Map.of(ALICE, ""), ((EquippedMessage) received.get(3)).changes());
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void rejectedReloadPackets(GameTestHelper helper) throws IOException {
        try (CapeTestServer server = twoCapes(helper)) {
            server.start();
            joinWearing(server, "wizard");
            TestPlayer bob = server.join("Bob");
            bob.messages();

            server.putCape("new", RED);
            server.write("capes/bad.png", NOT_A_PNG);
            CapeServer.current().reload();
            assertEquals(List.of(), bob.messages());
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void unlockPackets(GameTestHelper helper) throws IOException {
        try (CapeTestServer server = twoCapes(helper)) {
            server.write("players.json", "{");
            server.start();
            TestPlayer alice = server.join("Alice");
            List<Object> received = alice.messages();
            assertEquals(3, received.size());
            assertEquals(true, received.get(0) instanceof CatalogMessage);
            assertEquals(List.of("bingo", "wizard"), textureIds(received.subList(1, 3)));

            server.write("players.json", wizardWorn());
            CapeServer.current().reload();
            assertEquals(List.of(equipped(ALICE, "wizard")), alice.messages());
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void rejectedReloadWhileLocked(GameTestHelper helper) throws IOException {
        try (CapeTestServer server = twoCapes(helper)) {
            server.write("players.json", "{");
            server.start();
            TestPlayer alice = server.join("Alice");
            alice.messages();

            server.write("players.json", wizardWorn());
            server.write("capes/bad.png", NOT_A_PNG);
            assertEquals(null, CapeServer.current().reload().changes());
            assertEquals(List.of(equipped(ALICE, "wizard")), alice.messages());
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void grantSelectorPacket(GameTestHelper helper) throws IOException {
        try (CapeTestServer server = twoCapes(helper)) {
            server.start();
            TestPlayer alice = server.join("Alice");
            TestPlayer bob = server.join("Bob");
            bob.messages();

            assertEquals(2, alice.performAsModerator("cape grant @a wizard"));
            assertEquals(List.of(new EquippedMessage(Map.of(ALICE, "wizard", BOB, "wizard"))), bob.messages());
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void withoutMod(GameTestHelper helper) throws IOException {
        try (CapeTestServer server = twoCapes(helper)) {
            server.start();
            joinWearing(server, "wizard");
            TestPlayer carl = server.joinWithoutMod("Carl");
            grant(carl.player.getUUID(), "bingo");

            assertEquals(List.of(), carl.messages());
            assertEquals(List.of("Capes » Your capes (1): bingo (worn)"), carl.run("cape list"));
        }
        helper.succeed();
    }

    private static CapeTestServer twoCapes(GameTestHelper helper) throws IOException {
        CapeTestServer server = new CapeTestServer(helper);
        server.putCape("wizard", RED);
        server.putCape("bingo", BLUE);
        return server;
    }

    private static String wizardWorn() {
        return "{\"players\":{\"" + ALICE + "\":{\"grants\":[\"wizard\"],\"equipped\":\"wizard\"}}}";
    }

    /** Alice online, granted the cape and wearing it. */
    private static TestPlayer joinWearing(CapeTestServer server, String cape) {
        TestPlayer alice = server.join("Alice");
        grant(ALICE, cape);
        return alice;
    }

    private static String hash(String id) {
        return CapeServer.current().catalog().capes().get(id).hash();
    }

    private static List<String> textureIds(List<Object> messages) {
        return messages.stream().map(message -> ((TextureMessage) message).id()).sorted().toList();
    }

    private static EquippedMessage equipped(UUID player, String cape) {
        return new EquippedMessage(Map.of(player, cape));
    }

    private static FriendlyByteBuf buffer() {
        return new FriendlyByteBuf(Unpooled.buffer());
    }
}
