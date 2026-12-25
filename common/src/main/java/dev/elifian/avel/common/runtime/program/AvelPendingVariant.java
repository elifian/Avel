package dev.elifian.avel.common.runtime.program;

import dev.elifian.avel.common.runtime.pack.AvelShaderWarmup;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipeline;
import java.util.function.Supplier;
import org.jetbrains.annotations.Nullable;

/** One variant of a graph program from its first request to its pipeline or failure. Render thread only. */
public final class AvelPendingVariant implements AvelShaderWarmup.Pending {
    private final AvelPrograms owner;
    private final AvelGraphProgram program;
    private final Supplier<AvelPipelineCompile<?, AvelProgramVariant.Linked>> begin;
    private @Nullable AvelPipelineCompile<?, AvelProgramVariant.Linked> compile;
    private @Nullable AvelProgramVariant variant;

    AvelPendingVariant(AvelPrograms owner, AvelGraphProgram program, Supplier<AvelPipelineCompile<?, AvelProgramVariant.Linked>> begin) {
        this.owner = owner;
        this.program = program;
        this.begin = begin;
    }

    /** Starts the compile on the first call; returns the variant once it linked or failed, null before. */
    @Nullable AvelProgramVariant poll() {
        if (this.variant != null) return this.variant;
        if (this.compile == null) this.compile = this.begin.get();
        if (this.compile.isReady()) this.finish();
        return this.variant;
    }

    /** Starts the compile for the warmup; null when the variant is built or already compiling. */
    @Nullable AvelPendingVariant start() {
        if (this.variant != null || this.compile != null) return null;
        this.compile = this.begin.get();
        return this;
    }

    /** Starts the compile if nothing did; true once {@link #finish} returns without waiting. */
    public boolean isCompiled() {
        if (this.variant != null) return true;
        if (this.compile == null) this.compile = this.begin.get();
        return this.compile.isReady();
    }

    /** The pipeline once the variant linked; null before that or when it failed. */
    public @Nullable ChaosGpuPipeline pipeline() {
        return this.variant instanceof AvelProgramVariant.Linked linked ? linked.pipeline() : null;
    }

    @Override
    public boolean isReady() {
        return this.compile == null || this.compile.isReady();
    }

    /**
     * Does not draw with the program: the driver finishes a program loaded from a binary only on its first draw, 40 ms
     * and more each, and most warmed variants are never drawn. {@link AvelPrograms#firstFrameVariants} names those a new
     * plan draws at once.
     */
    @Override
    public void finish() {
        if (this.variant != null) return;
        if (this.compile == null) this.compile = this.begin.get();
        AvelProgramVariant.Linked linked = this.compile.finish();
        if (linked != null) {
            this.variant = linked;
        } else {
            this.variant = new AvelProgramVariant.Failed(this.program.shader().program(), this.compile.failure());
            this.owner.failed(this.program, this.compile.failure());
        }
        this.compile = null;
    }

    @Override
    public void cancel() {
        if (this.compile == null) return;
        this.compile.cancel();
        this.compile = null;
    }

    void close() {
        this.cancel();
        if (this.variant instanceof AvelProgramVariant.Linked linked) linked.pipeline().close();
        this.variant = null;
    }
}
