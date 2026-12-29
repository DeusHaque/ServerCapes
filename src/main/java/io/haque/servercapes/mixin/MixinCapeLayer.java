package io.haque.servercapes.mixin;

import io.haque.servercapes.client.ClientCapes;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.layers.CapeLayer;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(CapeLayer.class)
public abstract class MixinCapeLayer {
    /** The solid shader ignores alpha. Only custom capes may have holes. */
    @Redirect(
            method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/client/player/AbstractClientPlayer;FFFFFF)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/RenderType;entitySolid(Lnet/minecraft/resources/ResourceLocation;)Lnet/minecraft/client/renderer/RenderType;"))
    private RenderType servercapes$holesInCustomCapes(ResourceLocation texture) {
        return ClientCapes.isCustom(texture) ? RenderType.entityCutout(texture) : RenderType.entitySolid(texture);
    }
}
