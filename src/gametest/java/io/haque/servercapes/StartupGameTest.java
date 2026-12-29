package io.haque.servercapes;

import static io.haque.servercapes.CapeTestServer.assertEquals;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(ServerCapes.MOD_ID)
@PrefixGameTestTemplate(false)
public class StartupGameTest {
    @GameTest(template = "empty")
    public static void modIsLoadedOnADedicatedServer(GameTestHelper helper) {
        if (!ModList.get().isLoaded(ServerCapes.MOD_ID)) {
            helper.fail("servercapes is not loaded");
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void runsWithoutFtbRanks(GameTestHelper helper) {
        if (ModList.get().isLoaded("ftbranks")) {
            helper.fail("ftbranks is loaded");
        }
        try (CapeTestServer server = new CapeTestServer(helper, false)) {
            server.start();
            server.join("Alice");
            assertEquals("  Through ranks: FTB Ranks is not installed",
                    server.console("cape info Alice").get(0).lines().toList().get(2));
        }
        helper.succeed();
    }
}
