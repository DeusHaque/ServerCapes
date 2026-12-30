package io.haque.servercapes.client;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.logging.LogUtils;
import org.slf4j.Logger;

import io.haque.servercapes.ServerCapes;
import io.haque.servercapes.catalog.CapeIds;
import io.haque.servercapes.catalog.CapePng;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.PlayerModelPart;

/** The capes this client knows and who wears them. Used on the render thread only. */
public final class ClientCapes {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final ResourceLocation DEFAULT_WINGS = new ResourceLocation("textures/entity/elytra.png");
    private static final Map<String, CapeTexture> TEXTURES = new HashMap<>();
    private static final Map<String, String> HASHES = new HashMap<>();
    private static final Map<UUID, String> EQUIPPED = new HashMap<>();

    private record CapeTexture(ResourceLocation location, boolean wings) {
    }

    private ClientCapes() {
    }

    /** ID to content hash. An empty hash means removed. */
    public static void updateCatalog(Map<String, String> changes) {
        changes.forEach((id, hash) -> {
            if (!CapeIds.isValid(id)) {
                LOGGER.warn("Ignored a catalog entry with an invalid cape ID: {}", id);
                return;
            }
            release(id);
            if (hash.isEmpty()) {
                HASHES.remove(id);
            } else {
                HASHES.put(id, hash);
            }
        });
    }

    public static void addTexture(String id, byte[] png) {
        // Before decoding: an image smaller than the wing area would crash the wing check
        if (CapePng.headerProblem(png) != null || !CapePng.sha256(png).equals(HASHES.get(id))) {
            LOGGER.error("Refused the texture of cape {}: it is not the image the catalog names", id);
            return;
        }
        release(id);
        try {
            NativeImage image = NativeImage.read(new ByteArrayInputStream(png));
            boolean wings = CapePng.hasWings((x, y) -> NativeImage.getA(image.getPixelRGBA(x, y)));
            DynamicTexture texture = new DynamicTexture(image);
            // Free the image; TextureManager.release only deletes the GL texture
            texture.setPixels(null);
            ResourceLocation location = new ResourceLocation(ServerCapes.MOD_ID, "capes/" + id);
            Minecraft.getInstance().getTextureManager().register(location, texture);
            TEXTURES.put(id, new CapeTexture(location, wings));
        } catch (IOException e) {
            LOGGER.error("Cape {} cannot be decoded and is not shown", id, e);
        }
    }

    /** Empty text means no cape. */
    public static void updateEquipped(Map<UUID, String> changes) {
        changes.forEach((player, id) -> {
            if (id.isEmpty()) {
                EQUIPPED.remove(player);
            } else {
                EQUIPPED.put(player, id);
            }
        });
    }

    public static void clear() {
        TEXTURES.values().forEach(ClientCapes::free);
        TEXTURES.clear();
        HASHES.clear();
        EQUIPPED.clear();
    }

    @Nullable
    public static ResourceLocation cape(AbstractClientPlayer player) {
        CapeTexture loaded = worn(player);
        return loaded == null ? null : loaded.location();
    }

    /** Returns the default wings instead of null, or vanilla falls back to the cape texture. */
    @Nullable
    public static ResourceLocation wings(AbstractClientPlayer player) {
        CapeTexture loaded = worn(player);
        if (loaded == null) {
            return null;
        }
        return loaded.wings() && player.isModelPartShown(PlayerModelPart.CAPE) ? loaded.location() : DEFAULT_WINGS;
    }

    public static boolean isCustom(ResourceLocation texture) {
        return texture.getNamespace().equals(ServerCapes.MOD_ID);
    }

    @Nullable
    private static CapeTexture worn(AbstractClientPlayer player) {
        return TEXTURES.get(EQUIPPED.get(player.getUUID()));
    }

    private static void release(String id) {
        CapeTexture loaded = TEXTURES.remove(id);
        if (loaded != null) {
            free(loaded);
        }
    }

    private static void free(CapeTexture loaded) {
        Minecraft.getInstance().getTextureManager().release(loaded.location());
    }
}
