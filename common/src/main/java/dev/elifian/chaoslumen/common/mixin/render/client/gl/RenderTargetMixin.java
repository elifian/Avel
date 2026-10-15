package dev.elifian.chaoslumen.common.mixin.render.client.gl;

import com.mojang.blaze3d.pipeline.RenderTarget;
import dev.elifian.chaoslumen.common.world.hook.LumenShaderHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(RenderTarget.class)
public abstract class RenderTargetMixin {
    @Inject(method = "bindWrite", at = @At("TAIL"))
    private void chaoslumen$redirectMainTargetIntoPack(boolean setViewport, CallbackInfo ci) {
        LumenShaderHooks.onTargetBound((RenderTarget) (Object) this);
    }

    @Inject(method = "getDepthTextureId", at = @At("HEAD"), cancellable = true)
    private void chaoslumen$exposePackSceneDepth(CallbackInfoReturnable<Integer> cir) {
        int sceneDepth = LumenShaderHooks.sceneDepthFor((RenderTarget) (Object) this);
        if (sceneDepth != LumenShaderHooks.NO_SCENE_DEPTH) {
            cir.setReturnValue(sceneDepth);
        }
    }
}
