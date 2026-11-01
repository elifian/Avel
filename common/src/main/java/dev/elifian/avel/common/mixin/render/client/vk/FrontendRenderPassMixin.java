//#file-if MC >= 26.3
package dev.elifian.avel.common.mixin.render.client.vk;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.pipeline.IndexType;
import com.mojang.renderpearl.backend.api.RenderPassBackend;
import com.mojang.renderpearl.frontend.FrontendRenderPass;
import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import dev.elifian.avel.common.runtime.draw.host.AvelHostDraws;
import dev.elifian.avel.common.runtime.draw.host.AvelHostPass;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FrontendRenderPass.class)
abstract class FrontendRenderPassMixin implements AvelHostPass {
    @Unique
    private IndexType avel$indexType;

    @Inject(method = "setIndexBuffer", at = @At("HEAD"))
    private void avel$rememberIndexType(GpuBuffer indexBuffer, IndexType indexType, CallbackInfo ci) {
        this.avel$indexType = indexType;
    }

    @WrapOperation(method = {"drawIndexed", "drawMultipleIndexed"}, at = @At(value = "INVOKE", target = "Lcom/mojang/renderpearl/backend/api/RenderPassBackend;drawIndexed(IIIII)V"))
    private void avel$takeOverIndexedDraw(RenderPassBackend backend, int indexCount, int instanceCount, int firstIndex, int baseVertex, int firstInstance, Operation<Void> original) {
        FrontendRenderPass pass = (FrontendRenderPass) (Object) this;
        if (!AvelHostDraws.takeOverIndexed(pass, indexCount, instanceCount, firstIndex, baseVertex)) {
            AvelRuntimeManager.get().profiler().countDraw();
            original.call(backend, indexCount, instanceCount, firstIndex, baseVertex, firstInstance);
        }
    }

    @WrapOperation(method = "draw", at = @At(value = "INVOKE", target = "Lcom/mojang/renderpearl/backend/api/RenderPassBackend;draw(IIII)V"))
    private void avel$takeOverDraw(RenderPassBackend backend, int vertexCount, int instanceCount, int firstVertex, int firstInstance, Operation<Void> original) {
        FrontendRenderPass pass = (FrontendRenderPass) (Object) this;
        if (!AvelHostDraws.takeOverVertices(pass, vertexCount, instanceCount, firstVertex)) {
            AvelRuntimeManager.get().profiler().countDraw();
            original.call(backend, vertexCount, instanceCount, firstVertex, firstInstance);
        }
    }

    @WrapOperation(method = "drawIndexedIndirect", at = @At(value = "INVOKE", target = "Lcom/mojang/renderpearl/backend/api/RenderPassBackend;drawIndexedIndirect(Lcom/mojang/renderpearl/api/buffers/GpuBufferSlice;I)V"))
    private void avel$takeOverIndirectDraw(RenderPassBackend backend, GpuBufferSlice commands, int drawCount, Operation<Void> original) {
        if (!AvelHostDraws.takeOverIndexedIndirect((FrontendRenderPass) (Object) this, commands, drawCount)) {
            AvelRuntimeManager.get().profiler().countDraw();
            original.call(backend, commands, drawCount);
        }
    }

    @Override
    public IndexType avel$indexType() {
        return this.avel$indexType;
    }
}
