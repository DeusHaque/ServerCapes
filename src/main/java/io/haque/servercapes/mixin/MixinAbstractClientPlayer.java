package io.haque.servercapes.mixin;

import io.haque.servercapes.client.ClientCapes;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractClientPlayer.class)
public abstract class MixinAbstractClientPlayer {
    @Inject(method = "getCloakTextureLocation", at = @At("HEAD"), cancellable = true)
    private void servercapes$customCape(CallbackInfoReturnable<ResourceLocation> callback) {
        ResourceLocation cape = ClientCapes.cape((AbstractClientPlayer) (Object) this);
        if (cape != null) {
            callback.setReturnValue(cape);
        }
    }

    @Inject(method = "getElytraTextureLocation", at = @At("HEAD"), cancellable = true)
    private void servercapes$customWings(CallbackInfoReturnable<ResourceLocation> callback) {
        ResourceLocation wings = ClientCapes.wings((AbstractClientPlayer) (Object) this);
        if (wings != null) {
            callback.setReturnValue(wings);
        }
    }
}
