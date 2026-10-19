//#file-if MC >= 26.3
package dev.elifian.avel.common.mixin.render.client.vk;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.pipeline.PipelineCache;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import dev.elifian.avel.common.runtime.draw.host.AvelHostPipelines;
import java.util.Map;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PipelineCache.class)
abstract class PipelineCacheMixin {
    @Shadow
    @Final
    private Map<RenderPipeline, CompiledRenderPipeline> cache;

    @Inject(method = "insert", at = @At("HEAD"))
    private void avel$rememberInserted(RenderPipeline pipeline, CompiledRenderPipeline compiled, CallbackInfo ci) {
        AvelHostPipelines.remember(compiled, pipeline);
    }

    @Inject(method = "get", at = @At(value = "INVOKE", target = "Ljava/util/Map;put(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;"))
    private void avel$rememberCompiled(RenderPipeline pipeline, CallbackInfoReturnable<CompiledRenderPipeline> cir, @Local(ordinal = 1) CompiledRenderPipeline compiled) {
        AvelHostPipelines.remember(compiled, pipeline);
    }

    @Inject(method = "clear", at = @At("HEAD"))
    private void avel$forgetCleared(CallbackInfo ci) {
        AvelHostPipelines.forget(this.cache.values());
    }
}
