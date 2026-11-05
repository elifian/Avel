//#file-if MC >= 1.21.1 && MC < 26.3
package dev.elifian.avel.common.mixin.text.client;

import dev.elifian.avel.common.world.text.AvelTextMeshCache;
import net.minecraft.client.renderer.blockentity.SignRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SignRenderer.class)
public abstract class SignRendererTextMixin {
    @Inject(method = "renderSignText", at = @At("HEAD"))
    private void avel$beginSignText(CallbackInfo ci) {
        AvelTextMeshCache.enterLines();
    }

    @Inject(method = "renderSignText", at = @At("RETURN"))
    private void avel$endSignText(CallbackInfo ci) {
        AvelTextMeshCache.leave();
    }
}
