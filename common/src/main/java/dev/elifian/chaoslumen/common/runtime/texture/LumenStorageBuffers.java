package dev.elifian.chaoslumen.common.runtime.texture;

import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBindings;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBuffer;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBufferUsage;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslumen.common.pack.properties.directive.LumenPassDirectives;
import java.util.Collection;
import java.util.List;

public final class LumenStorageBuffers {
    private static final String LABEL_PREFIX = "lumen bufferObject.";
    private static final long CLEAR_WORD_BYTES = Integer.BYTES;

    private final ChaosGpuExecutor executor;
    private final List<DeclaredBuffer> declaredBuffers;
    private int renderWidth;
    private int renderHeight;

    public LumenStorageBuffers(ChaosGpuExecutor executor, Collection<LumenPassDirectives.BufferObject> objects) {
        this.executor = executor;
        this.declaredBuffers = objects.stream().map(DeclaredBuffer::new).toList();
    }

    public void resize(int width, int height) {
        boolean hasRenderSizeChanged = width != this.renderWidth || height != this.renderHeight;
        this.renderWidth = width;
        this.renderHeight = height;
        for (DeclaredBuffer declared : this.declaredBuffers) {
            if (needsAllocation(declared, hasRenderSizeChanged)) {
                declared.release();
                declared.buffer = allocateZeroedBuffer(declared.declaration, width, height);
            }
        }
    }

    public void bind(ChaosGpuBindings bindings) {
        for (DeclaredBuffer declared : this.declaredBuffers) {
            if (declared.buffer != null) {
                bindings.storage(declared.declaration.index(), declared.buffer);
            }
        }
    }

    public ChaosGpuBuffer buffer(int index) {
        for (DeclaredBuffer declared : this.declaredBuffers) {
            if (declared.declaration.index() == index) {
                return declared.buffer;
            }
        }
        return null;
    }

    public void close() {
        for (DeclaredBuffer declared : this.declaredBuffers) {
            declared.release();
        }
    }

    private static boolean needsAllocation(DeclaredBuffer declared, boolean hasRenderSizeChanged) {
        boolean isAllocated = declared.buffer != null;
        boolean followsRenderSize = declared.declaration.isRelative();
        return !isAllocated || hasRenderSizeChanged && followsRenderSize;
    }

    private ChaosGpuBuffer allocateZeroedBuffer(LumenPassDirectives.BufferObject declaration, int width, int height) {
        long bytes = roundUpToClearWords(declaration.bytes(width, height));
        ChaosGpuBuffer buffer = this.executor.createBuffer(LABEL_PREFIX + declaration.index(), bytes,
                ChaosGpuBufferUsage.DYNAMIC);
        this.executor.clearBuffer(buffer);
        return buffer;
    }

    private static long roundUpToClearWords(long bytes) {
        return (bytes + CLEAR_WORD_BYTES - 1) & ~(CLEAR_WORD_BYTES - 1);
    }

    private static final class DeclaredBuffer {
        private final LumenPassDirectives.BufferObject declaration;
        private ChaosGpuBuffer buffer;

        private DeclaredBuffer(LumenPassDirectives.BufferObject declaration) {
            this.declaration = declaration;
        }

        private void release() {
            if (this.buffer != null) {
                this.buffer.close();
                this.buffer = null;
            }
        }
    }
}
