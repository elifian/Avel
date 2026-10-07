package dev.elifian.chaoslumen.common.runtime.decal;

import dev.elifian.chaoslib.common.engine.gpu.ChaosGpu;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBuffer;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBufferUsage;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureBufferFormat;
import dev.elifian.chaoslib.common.engine.gpu.gl.ChaosGlInterop;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;

final class LumenDecalGpuBuffer {
    private static final String LABEL = "chaoslumen decals";
    private static final int NO_TEXTURE = 0;

    private final FloatBuffer staging = ByteBuffer
            .allocateDirect(LumenDecalGrid.TOTAL_TEXELS * LumenDecalGrid.FLOATS_PER_TEXEL * Float.BYTES)
            .order(ByteOrder.nativeOrder()).asFloatBuffer();
    private ChaosGpuBuffer buffer;
    private ChaosGpuTexture texture;

    int textureId() {
        return this.texture == null ? NO_TEXTURE : ChaosGlInterop.id(this.texture);
    }

    void upload(LumenDecalGrid grid) {
        ChaosGpuExecutor executor = ChaosGpu.executor();
        ensureAllocated(executor);
        float[] texels = grid.texels();
        int cellAndReferenceTexels = LumenDecalGrid.REFERENCE_BASE_TEXEL + grid.referenceCount();
        uploadTexels(executor, texels, 0, cellAndReferenceTexels);
        uploadTexels(executor, texels, LumenDecalGrid.DECAL_BASE_TEXEL,
                grid.decalCount() * LumenDecalGrid.TEXELS_PER_DECAL);
    }

    void close() {
        if (this.texture != null) {
            this.texture.close();
            this.texture = null;
        }
        if (this.buffer != null) {
            this.buffer.close();
            this.buffer = null;
        }
    }

    private void ensureAllocated(ChaosGpuExecutor executor) {
        if (this.buffer != null) {
            return;
        }
        long bytes = (long) this.staging.capacity() * Float.BYTES;
        this.buffer = executor.createBuffer(LABEL, bytes, ChaosGpuBufferUsage.DYNAMIC);
        this.texture = executor.createTextureBuffer(LABEL, this.buffer, ChaosGpuTextureBufferFormat.RGBA32F);
    }

    private void uploadTexels(ChaosGpuExecutor executor, float[] texels, int firstTexel, int texelCount) {
        if (texelCount <= 0) {
            return;
        }
        int firstFloat = firstTexel * LumenDecalGrid.FLOATS_PER_TEXEL;
        int floatCount = texelCount * LumenDecalGrid.FLOATS_PER_TEXEL;
        this.staging.clear();
        this.staging.put(texels, firstFloat, floatCount).flip();
        executor.writeBuffer(this.buffer, (long) firstFloat * Float.BYTES, this.staging);
    }
}
