package dev.elifian.chaoslumen.common.mixin.render.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import dev.elifian.chaoslumen.common.world.LumenShaderHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(RenderTarget.class)
public abstract class RenderTargetMixin {
    @Inject(method = "bindWrite", at = @At("TAIL"))
    private void chaoslumen$redirectMainTargetIntoPack(boolean setViewport, CallbackInfo ci) {
        LumenShaderHooks.onTargetBound((RenderTarget) (Object) this);
    }
}
