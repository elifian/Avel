//#file-if MC >= 26.3
package dev.elifian.avel.common.runtime.draw.host;

import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.frontend.FrontendRenderPass;
import com.mojang.renderpearl.frontend.FrontendRenderPipeline;
import dev.elifian.avel.common.mixin.render.client.vk.FrontendRenderPassAccessor;
import dev.elifian.avel.common.world.AvelWorld;

public final class AvelHostDraws {
    private static final int VERTEX_SLOT = 0;
    private static final int INSTANCE_SLOT = 1;
    private static final AvelHostDraw DRAW = new AvelHostDraw();

    private AvelHostDraws() {
    }

    public static boolean takeOverIndexed(FrontendRenderPass pass, int indexCount, int instanceCount, int firstIndex, int baseVertex) {
        GpuBuffer indexBuffer = ((FrontendRenderPassAccessor) pass).avel$getIndexBuffer();
        return indexBuffer != null && takeOver(pass, indexBuffer, null, indexCount, instanceCount, firstIndex, baseVertex);
    }

    public static boolean takeOverIndexedIndirect(FrontendRenderPass pass, GpuBufferSlice commands, int drawCount) {
        GpuBuffer indexBuffer = ((FrontendRenderPassAccessor) pass).avel$getIndexBuffer();
        return indexBuffer != null && takeOver(pass, indexBuffer, commands, drawCount, 1, 0, 0);
    }

    public static boolean takeOverVertices(FrontendRenderPass pass, int vertexCount, int instanceCount, int firstVertex) {
        return takeOver(pass, null, null, vertexCount, instanceCount, firstVertex, 0);
    }

    public static boolean takesOverTerrainDraws() {
        return AvelWorld.runtime().takesOverTerrainDraws();
    }

    private static boolean takeOver(FrontendRenderPass pass, GpuBuffer indexBuffer, GpuBufferSlice indirectCommands, int count, int instanceCount, int first, int baseVertex) {
        FrontendRenderPassAccessor state = (FrontendRenderPassAccessor) pass;
        FrontendRenderPipeline pipeline = state.avel$getBoundPipeline();
        GpuBufferSlice[] vertexBuffers = state.avel$getVertexBuffers();
        GpuBufferSlice vertexBuffer = vertexBuffers[VERTEX_SLOT];
        if (pipeline == null || vertexBuffer == null) return false;
        GpuBufferSlice instanceBuffer = null;
        if (hasInstancedBinding(pipeline)) {
            instanceBuffer = vertexBuffers[INSTANCE_SLOT];
            if (indirectCommands == null || instanceBuffer == null) return false;
        }
        AvelHostDraw draw = DRAW.set(pipeline, vertexBuffer, instanceBuffer, indexBuffer, ((AvelHostPass) pass).avel$indexType(), indirectCommands, state.avel$getUniforms(), count, instanceCount, first, baseVertex);
        return AvelWorld.runtime().takeOverDraw(draw);
    }

    private static boolean hasInstancedBinding(FrontendRenderPipeline pipeline) {
        return pipeline.vertexFormats().size() > INSTANCE_SLOT && pipeline.vertexFormats().get(INSTANCE_SLOT) != null;
    }
}
