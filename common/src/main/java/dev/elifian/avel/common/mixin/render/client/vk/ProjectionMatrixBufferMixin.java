//#file-if MC >= 26.3
package dev.elifian.avel.common.mixin.render.client.vk;

import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import dev.elifian.avel.common.runtime.draw.host.AvelDynamicData;
import net.minecraft.client.renderer.ProjectionMatrixBuffer;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ProjectionMatrixBuffer.class)
abstract class ProjectionMatrixBufferMixin {
    @Shadow
    private GpuBufferSlice bufferSlice;

    @Inject(method = "writeBuffer", at = @At("HEAD"))
    private void avel$recordProjection(Matrix4f projectionMatrix, CallbackInfoReturnable<GpuBufferSlice> cir) {
        AvelDynamicData.recordProjection(this.bufferSlice, projectionMatrix);
    }
}
