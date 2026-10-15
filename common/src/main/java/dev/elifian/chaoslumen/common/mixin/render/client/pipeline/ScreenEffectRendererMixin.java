package dev.elifian.chaoslumen.common.mixin.render.client.pipeline;

import dev.elifian.chaoslumen.common.world.hook.LumenOverlayHooks;
import net.minecraft.client.renderer.ScreenEffectRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ScreenEffectRenderer.class)
public abstract class ScreenEffectRendererMixin {
    @Inject(method = "renderWater", at = @At("HEAD"), cancellable = true)
    private static void chaoslumen$hideUnderwaterOverlayForPack(CallbackInfo ci) {
        if (!LumenOverlayHooks.shouldDrawUnderwaterOverlay()) {
            ci.cancel();
        }
    }
}
