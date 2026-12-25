package dev.elifian.avel.common.runtime.program;

import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPendingPipeline;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipeline;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipelineDescriptor;

/**
 * Built-in pipelines building off the render thread, taken together once every one has linked, so a frame never waits
 * on a compile: until {@link #isReady()} the owner keeps doing what it did without them.
 *
 * <p>Render thread only. Owns the pending builds until {@link #finish()} hands the pipelines over or {@link #cancel()}
 * drops them.
 */
public final class AvelPipelineBuild {
    private final ChaosGpuPendingPipeline[] pending;

    public AvelPipelineBuild(ChaosGpuExecutor executor, ChaosGpuPipelineDescriptor... descriptors) {
        this.pending = new ChaosGpuPendingPipeline[descriptors.length];
        for (int i = 0; i < descriptors.length; i++) this.pending[i] = executor.beginPipeline(descriptors[i]);
    }

    public boolean isReady() {
        for (ChaosGpuPendingPipeline pipeline : this.pending) {
            if (!pipeline.isReady()) return false;
        }
        return true;
    }

    /**
     * Returns the pipelines in descriptor order. A pipeline that failed to link throws after the ones taken before it
     * are closed and the rest cancelled.
     */
    public ChaosGpuPipeline[] finish() {
        ChaosGpuPipeline[] pipelines = new ChaosGpuPipeline[this.pending.length];
        for (int i = 0; i < this.pending.length; i++) {
            try {
                pipelines[i] = this.pending[i].finish();
            } catch (RuntimeException exception) {
                for (int taken = 0; taken < i; taken++) pipelines[taken].close();
                for (int rest = i + 1; rest < this.pending.length; rest++) this.pending[rest].cancel();
                throw exception;
            }
        }
        return pipelines;
    }

    public void cancel() {
        for (ChaosGpuPendingPipeline pipeline : this.pending) pipeline.cancel();
    }
}
