//#file-if MC >= 26.3
package dev.elifian.avel.common.runtime.draw.host;

import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.pipeline.IndexType;
import com.mojang.renderpearl.frontend.FrontendRenderPipeline;
import java.util.Map;
import org.jetbrains.annotations.Nullable;

public final class AvelHostDraw {
    private FrontendRenderPipeline pipeline;
    private GpuBufferSlice vertexBuffer;
    private @Nullable GpuBufferSlice instanceBuffer;
    private @Nullable GpuBuffer indexBuffer;
    private IndexType indexType;
    private @Nullable GpuBufferSlice indirectCommands;
    private Map<String, Object> uniforms;
    private int count;
    private int instanceCount;
    private int first;
    private int baseVertex;

    AvelHostDraw set(FrontendRenderPipeline pipeline, GpuBufferSlice vertexBuffer, @Nullable GpuBufferSlice instanceBuffer, @Nullable GpuBuffer indexBuffer, IndexType indexType, @Nullable GpuBufferSlice indirectCommands, Map<String, Object> uniforms, int count, int instanceCount, int first, int baseVertex) {
        this.pipeline = pipeline;
        this.vertexBuffer = vertexBuffer;
        this.instanceBuffer = instanceBuffer;
        this.indexBuffer = indexBuffer;
        this.indexType = indexType;
        this.indirectCommands = indirectCommands;
        this.uniforms = uniforms;
        this.count = count;
        this.instanceCount = instanceCount;
        this.first = first;
        this.baseVertex = baseVertex;
        return this;
    }

    public FrontendRenderPipeline pipeline() {
        return this.pipeline;
    }

    public GpuBufferSlice vertexBuffer() {
        return this.vertexBuffer;
    }

    public @Nullable GpuBufferSlice instanceBuffer() {
        return this.instanceBuffer;
    }

    public @Nullable GpuBuffer indexBuffer() {
        return this.indexBuffer;
    }

    public IndexType indexType() {
        return this.indexType;
    }

    public @Nullable GpuBufferSlice indirectCommands() {
        return this.indirectCommands;
    }

    public Map<String, Object> uniforms() {
        return this.uniforms;
    }

    public int count() {
        return this.count;
    }

    public int instanceCount() {
        return this.instanceCount;
    }

    public int first() {
        return this.first;
    }

    public int baseVertex() {
        return this.baseVertex;
    }
}
