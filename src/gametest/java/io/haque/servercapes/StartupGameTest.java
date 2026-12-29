package io.haque.servercapes;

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
}
