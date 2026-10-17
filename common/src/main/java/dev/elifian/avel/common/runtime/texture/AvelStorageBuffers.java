package dev.elifian.avel.common.runtime.texture;

import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBindings;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBuffer;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBufferUsage;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.avel.common.pack.properties.directive.AvelPassDirectives;
import java.util.Collection;
import java.util.List;

public final class AvelStorageBuffers {
    private static final String LABEL_PREFIX = "avel bufferObject.";
    private static final long CLEAR_WORD_BYTES = Integer.BYTES;

    private final ChaosGpuExecutor executor;
    private final List<DeclaredBuffer> declaredBuffers;
    private int renderWidth;
    private int renderHeight;

    public AvelStorageBuffers(ChaosGpuExecutor executor, Collection<AvelPassDirectives.BufferObject> objects) {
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

    private ChaosGpuBuffer allocateZeroedBuffer(AvelPassDirectives.BufferObject declaration, int width, int height) {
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
        private final AvelPassDirectives.BufferObject declaration;
        private ChaosGpuBuffer buffer;

        private DeclaredBuffer(AvelPassDirectives.BufferObject declaration) {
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
