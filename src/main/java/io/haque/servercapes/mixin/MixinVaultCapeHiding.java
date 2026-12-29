package io.haque.servercapes.mixin;

import java.util.Optional;
import java.util.function.Consumer;

import com.mojang.blaze3d.vertex.PoseStack;

import io.haque.servercapes.client.ClientCapes;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.CapeLayer;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Dynamic;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Vault Hunters means to hide capes under its Frozen Throne chestplate, but compares only the namespace of the
 * model, so every Vault chestplate hides them. The priority is above its mixin's, or its handler cannot be a target.
 */
@Mixin(value = CapeLayer.class, priority = 1500)
public abstract class MixinVaultCapeHiding {
    // By descriptor: Mixin generates the handler's name, and a pattern never matches methods that a mixin added.
    // Not required: without Vault Hunters there is no such handler
    @Dynamic("The handler that iskallia.vault.mixin.MixinCapeLayer adds to render")
    @Redirect(
            method = "(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/client/player/AbstractClientPlayer;FFFFFFLorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;)V",
            at = @At(value = "INVOKE", target = "Ljava/util/Optional;ifPresent(Ljava/util/function/Consumer;)V"),
            remap = false, require = 0)
    private void servercapes$hideOnlyUnderFrozenThrone(
            Optional<ResourceLocation> model, Consumer<ResourceLocation> hideCape,
            PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player,
            float limbSwing, float limbSwingAmount, float partialTick, float age, float headYaw, float headPitch,
            CallbackInfo callback) {
        if (ClientCapes.cape(player) == null) {
            model.ifPresent(hideCape);
        } else {
            // The black ice and snowflake variants start the same
            model.filter(id -> id.getPath().startsWith("gear/armor/frozen_throne")).ifPresent(hideCape);
        }
    }
}
