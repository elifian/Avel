//#file-if MC >= 26.3
package dev.elifian.avel.common.mixin.render.client.vk;

import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.frontend.FrontendRenderPass;
import com.mojang.renderpearl.frontend.FrontendRenderPipeline;
import java.util.HashMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(FrontendRenderPass.class)
public interface FrontendRenderPassAccessor {
    @Accessor("boundPipeline")
    FrontendRenderPipeline avel$getBoundPipeline();

    @Accessor("vertexBuffers")
    GpuBufferSlice[] avel$getVertexBuffers();

    @Accessor("indexBuffer")
    GpuBuffer avel$getIndexBuffer();

    @Accessor("uniforms")
    HashMap<String, Object> avel$getUniforms();
}
