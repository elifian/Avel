//#file-if MC < 26.3
package dev.elifian.avel.common.mixin.render.client.gl;

import com.mojang.blaze3d.pipeline.RenderTarget;
import dev.elifian.avel.common.runtime.host.AvelRuntime;
import dev.elifian.avel.common.world.hook.AvelShaderHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(RenderTarget.class)
public abstract class RenderTargetMixin {
    @Inject(method = "bindWrite", at = @At("HEAD"), cancellable = true)
    private void avel$redirectMainTargetIntoPack(boolean setViewport, CallbackInfo ci) {
        if (AvelShaderHooks.redirectTarget((RenderTarget) (Object) this)) ci.cancel();
    }

    @Inject(method = "getDepthTextureId", at = @At("HEAD"), cancellable = true)
    private void avel$exposePackSceneDepth(CallbackInfoReturnable<Integer> cir) {
        int sceneDepth = AvelShaderHooks.sceneDepthFor((RenderTarget) (Object) this);
        if (sceneDepth != AvelRuntime.NO_SCENE_DEPTH) cir.setReturnValue(sceneDepth);
    }
}
