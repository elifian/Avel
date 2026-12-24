package dev.elifian.avel.common.runtime.effect;

import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.AvelShaderResources;
import dev.elifian.avel.common.glsl.program.AvelProgramSource;
import dev.elifian.avel.common.glsl.text.AvelTextLines;
import dev.elifian.avel.common.pack.AvelPack;
import dev.elifian.avel.common.pack.program.AvelComputeChain;
import dev.elifian.avel.common.pack.properties.AvelPackProperties.AvelExpressionBinding;
import dev.elifian.avel.common.runtime.graph.AvelEffectContext;
import dev.elifian.avel.common.runtime.graph.AvelGraphEffect;
import dev.elifian.avel.common.runtime.program.AvelPipelineBuild;
import dev.elifian.avel.common.runtime.uniform.AvelStandardUniforms;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBarrier;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBindings;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBuffer;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBufferUsage;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuComputePass;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuFeature;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipeline;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipelineDescriptor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuShaderSource;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import java.nio.FloatBuffer;
import java.util.Map;
import java.util.function.Consumer;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.system.MemoryUtil;

/**
 * Samples the main depth at the screen centre for {@code centerDepthSmooth}, the effect of
 * {@link AvelBuiltinGraph#CENTER_DEPTH}. Reads back the sample of {@value #FRAMES_IN_FLIGHT} frames ago, so it never
 * stalls on the GPU.
 */
public final class AvelCenterDepth implements AvelGraphEffect {
    private static final String SHADER = "runtime/center_depth.csh";
    private static final String LABEL = "avel center depth";
    private static final String CENTER_DEPTH_UNIFORM = "centerDepthSmooth";
    private static final int FRAMES_IN_FLIGHT = 4;
    private static final int DEPTH_BINDING = 0;
    private static final int DEPTH_UNIT = 0;

    private final ChaosGpuExecutor executor;
    private final AvelStandardUniforms standardUniforms;
    private final ChaosGpuBindings bindings = new ChaosGpuBindings();
    private final ChaosGpuBuffer[] samples = new ChaosGpuBuffer[FRAMES_IN_FLIGHT];
    private final FloatBuffer readback = MemoryUtil.memAllocFloat(1);
    private final Consumer<String> problemReporter;
    private @Nullable AvelPipelineBuild build;
    private @Nullable ChaosGpuPipeline pipeline;
    private int frame;

    private AvelCenterDepth(ChaosGpuExecutor executor, AvelStandardUniforms standardUniforms, Consumer<String> problemReporter, AvelPipelineBuild build) {
        this.executor = executor;
        this.standardUniforms = standardUniforms;
        this.problemReporter = problemReporter;
        this.build = build;
        for (int i = 0; i < FRAMES_IN_FLIGHT; i++) {
            this.samples[i] = executor.createBuffer(LABEL + " " + i, Float.BYTES, ChaosGpuBufferUsage.STREAM);
        }
    }

    public static AvelCenterDepth createIfRead(ChaosGpuExecutor executor, AvelPack pack, AvelStandardUniforms standardUniforms, Consumer<String> problemReporter) {
        if (!isRead(pack)) return null;
        if (!executor.supports(ChaosGpuFeature.COMPUTE)) {
            problemReporter.accept("centerDepthSmooth stays at its default: this GPU has no compute shaders");
            return null;
        }
        try {
            ChaosGpuShaderSource source = ChaosGpuShaderSource.raw(LABEL, AvelShaderResources.load(SHADER));
            return new AvelCenterDepth(executor, standardUniforms, problemReporter, new AvelPipelineBuild(executor, ChaosGpuPipelineDescriptor.compute(LABEL, source)));
        } catch (RuntimeException exception) {
            Avel.LOGGER.error("Cannot build {}", LABEL, exception);
            problemReporter.accept("centerDepthSmooth stays at its default: " + exception.getMessage());
            return null;
        }
    }

    private static boolean isRead(AvelPack pack) {
        for (Map<?, AvelProgramSource> programs : pack.programs().values()) {
            for (AvelProgramSource program : programs.values()) {
                if (reads(program)) return true;
            }
        }
        for (Map<?, AvelComputeChain> chains : pack.computeChains().values()) {
            for (AvelComputeChain chain : chains.values()) {
                for (AvelProgramSource stage : chain.stages()) {
                    if (reads(stage)) return true;
                }
            }
        }
        for (AvelExpressionBinding binding : pack.properties().customUniforms()) {
            if (AvelTextLines.countWord(binding.expression(), CENTER_DEPTH_UNIFORM, 1) > 0) return true;
        }
        return false;
    }

    private static boolean reads(AvelProgramSource program) {
        for (String text : program.stages().values()) {
            if (AvelTextLines.countWord(text, CENTER_DEPTH_UNIFORM, 1) > 0) return true;
        }
        return false;
    }

    /** True once the pipeline linked or failed; a failed build leaves centerDepthSmooth at its default. */
    @Override
    public boolean isReady() {
        if (this.build == null) return true;
        if (!this.build.isReady()) return false;
        AvelPipelineBuild build = this.build;
        this.build = null;
        try {
            this.pipeline = build.finish()[0];
        } catch (RuntimeException exception) {
            Avel.LOGGER.error("Cannot build {}", LABEL, exception);
            this.problemReporter.accept("centerDepthSmooth stays at its default: " + exception.getMessage());
        }
        return true;
    }

    /** The built-in node's one access is the main depth. */
    @Override
    public void run(AvelEffectContext context) {
        sample(context.texture(0));
    }

    public void sample(ChaosGpuTexture depth) {
        if (this.pipeline == null) return;
        ChaosGpuBuffer target = this.samples[this.frame % FRAMES_IN_FLIGHT];
        ChaosGpuComputePass pass = this.executor.beginComputePass(LABEL);
        try {
            pass.setPipeline(this.pipeline);
            pass.bind(this.bindings.clear().storage(DEPTH_BINDING, target).texture2D(DEPTH_UNIT, depth));
            pass.uniformInt(this.pipeline.uniform("avel_depth"), DEPTH_UNIT);
            pass.dispatch(1, 1, 1);
            pass.barrier(ChaosGpuBarrier.BUFFER_UPDATE);
        } finally {
            pass.close();
        }
        this.frame++;
        if (this.frame >= FRAMES_IN_FLIGHT) {
            ChaosGpuBuffer oldest = this.samples[this.frame % FRAMES_IN_FLIGHT];
            this.executor.readBuffer(oldest, 0L, this.readback);
            this.standardUniforms.recordCenterDepth(this.readback.get(0));
        }
    }

    @Override
    public void close() {
        for (ChaosGpuBuffer sample : this.samples) sample.close();
        if (this.pipeline != null) this.pipeline.close();
        if (this.build != null) this.build.cancel();
        MemoryUtil.memFree(this.readback);
    }
}
