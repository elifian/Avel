package dev.elifian.chaoslumen.common.mixin.render.client;

import dev.elifian.chaoslumen.common.runtime.material.LumenMaterialIds;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MultiBufferSource.BufferSource.class)
public abstract class BufferSourceMixin {
    @Inject(method = "getBuffer", at = @At("HEAD"))
    private void chaoslumen$flushGeometryQueuedUnderOtherIds(RenderType renderType, CallbackInfoReturnable<?> cir) {
        LumenMaterialIds.emit((MultiBufferSource.BufferSource) (Object) this);
        LumenMaterialIds.beginBatch();
    }

    @Inject(method = "getBuffer", at = @At("RETURN"))
    private void chaoslumen$endImplicitBatchDraw(RenderType renderType, CallbackInfoReturnable<?> cir) {
        LumenMaterialIds.endBatch();
    }

    @Inject(method = "endBatch(Lnet/minecraft/client/renderer/RenderType;)V", at = @At("HEAD"))
    private void chaoslumen$beginQueuedBatchDraw(RenderType renderType, CallbackInfo ci) {
        LumenMaterialIds.beginBatch();
    }

    @Inject(method = "endBatch(Lnet/minecraft/client/renderer/RenderType;)V", at = @At("RETURN"))
    private void chaoslumen$endQueuedBatchDraw(RenderType renderType, CallbackInfo ci) {
        LumenMaterialIds.endBatch();
    }
}
