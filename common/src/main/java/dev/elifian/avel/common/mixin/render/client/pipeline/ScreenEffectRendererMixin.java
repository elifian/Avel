package dev.elifian.avel.common.mixin.render.client.pipeline;

import dev.elifian.avel.common.world.hook.AvelOverlayHooks;
import net.minecraft.client.renderer.ScreenEffectRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ScreenEffectRenderer.class)
public abstract class ScreenEffectRendererMixin {
//#if MC >= 26.3
    //$$ @Inject(method = "submitWater", at = @At("HEAD"), cancellable = true)
//#else
    @Inject(method = "renderWater", at = @At("HEAD"), cancellable = true)
//#endif
    private static void avel$hideUnderwaterOverlayForPack(CallbackInfo ci) {
        if (!AvelOverlayHooks.shouldDrawUnderwaterOverlay()) ci.cancel();
    }
}
