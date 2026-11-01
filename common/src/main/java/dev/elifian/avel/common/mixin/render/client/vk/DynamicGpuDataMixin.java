//#file-if MC >= 26.3
package dev.elifian.avel.common.mixin.render.client.vk;

import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import dev.elifian.avel.common.runtime.coreshader.AvelCoreUniformBuffers;
import dev.elifian.avel.common.runtime.draw.host.AvelDynamicData;
import net.minecraft.client.renderer.DynamicGpuData;
import org.joml.Matrix4fc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(DynamicGpuData.class)
abstract class DynamicGpuDataMixin {
    @Inject(method = "writeTransform(Lnet/minecraft/client/renderer/DynamicGpuData$Transform;)Lcom/mojang/renderpearl/api/buffers/GpuBufferSlice;", at = @At("RETURN"))
    private void avel$recordTransform(DynamicGpuData.Transform transform, CallbackInfoReturnable<GpuBufferSlice> cir) {
        AvelDynamicData.recordTransform(cir.getReturnValue(), transform);
    }

    @Inject(method = "writeTransforms", at = @At("RETURN"))
    private void avel$recordTransforms(DynamicGpuData.Transform[] transforms, CallbackInfoReturnable<GpuBufferSlice[]> cir) {
        AvelDynamicData.recordTransforms(cir.getReturnValue(), transforms);
    }

    @Inject(method = "writeTerrainTransform", at = @At("RETURN"))
    private void avel$recordTerrainTransform(Matrix4fc modelView, int atlasWidth, int atlasHeight, CallbackInfoReturnable<GpuBufferSlice> cir) {
        AvelDynamicData.recordTerrainTransform(cir.getReturnValue(), modelView, atlasWidth, atlasHeight);
    }

    @Inject(method = "writeChunkSections", at = @At("RETURN"))
    private void avel$recordChunkSections(DynamicGpuData.ChunkSectionInfo[] infos, CallbackInfoReturnable<GpuBufferSlice[]> cir) {
        AvelDynamicData.recordChunkSections(cir.getReturnValue(), infos);
    }

    @Inject(method = "reset", at = @At("TAIL"))
    private void avel$endCoreUniformFrame(CallbackInfo ci) {
        AvelCoreUniformBuffers.endFrame();
    }
}
