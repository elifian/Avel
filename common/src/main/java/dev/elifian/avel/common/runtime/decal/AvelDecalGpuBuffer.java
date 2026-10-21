package dev.elifian.avel.common.runtime.decal;

import dev.elifian.chaoslib.common.engine.gpu.ChaosGpu;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBuffer;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBufferUsage;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureBufferFormat;
//#if MC < 26.3
import dev.elifian.chaoslib.common.engine.gpu.gl.ChaosGlInterop;
//#endif
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;

final class AvelDecalGpuBuffer {
    private static final String LABEL = "avel decals";
    //#if MC < 26.3
    private static final int NO_TEXTURE = 0;
    //#endif

    private final FloatBuffer staging = ByteBuffer.allocateDirect(AvelDecalGrid.TOTAL_TEXELS * AvelDecalGrid.FLOATS_PER_TEXEL * Float.BYTES).order(ByteOrder.nativeOrder()).asFloatBuffer();
    private ChaosGpuBuffer buffer;
    private ChaosGpuTexture texture;

    //#if MC >= 26.3
    //$$ ChaosGpuTexture gpuTexture() {
        //$$ return this.texture;
    //$$ }
    //#else
    int textureId() {
        return this.texture == null ? NO_TEXTURE : ChaosGlInterop.id(this.texture);
    }
    //#endif

    void upload(AvelDecalGrid grid) {
        ChaosGpuExecutor executor = ChaosGpu.executor();
        ensureAllocated(executor);
        float[] texels = grid.texels();
        int cellAndReferenceTexels = AvelDecalGrid.REFERENCE_BASE_TEXEL + grid.referenceCount();
        uploadTexels(executor, texels, 0, cellAndReferenceTexels);
        uploadTexels(executor, texels, AvelDecalGrid.DECAL_BASE_TEXEL, grid.decalCount() * AvelDecalGrid.TEXELS_PER_DECAL);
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
        int firstFloat = firstTexel * AvelDecalGrid.FLOATS_PER_TEXEL;
        int floatCount = texelCount * AvelDecalGrid.FLOATS_PER_TEXEL;
        this.staging.clear();
        this.staging.put(texels, firstFloat, floatCount).flip();
        executor.writeBuffer(this.buffer, (long) firstFloat * Float.BYTES, this.staging);
    }
}
