package dev.elifian.chaoslumen.common.runtime.effect;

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
import dev.elifian.chaoslumen.common.ChaosLumen;
import dev.elifian.chaoslumen.common.glsl.resource.LumenShaderResources;
import dev.elifian.chaoslumen.common.pack.LumenPack;
import dev.elifian.chaoslumen.common.pack.program.LumenComputeChain;
import dev.elifian.chaoslumen.common.pack.program.LumenProgramSource;
import dev.elifian.chaoslumen.common.pack.properties.LumenPackProperties.LumenExpressionBinding;
import dev.elifian.chaoslumen.common.runtime.texture.target.LumenTargets;
import dev.elifian.chaoslumen.common.runtime.uniform.LumenStandardUniforms;
import java.nio.FloatBuffer;
import java.util.Map;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import org.lwjgl.system.MemoryUtil;

public final class LumenCenterDepth {
    private static final String SHADER = "runtime/center_depth.csh";
    private static final String LABEL = "lumen center depth";
    private static final Pattern READS_CENTER_DEPTH = Pattern.compile("\\bcenterDepthSmooth\\b");
    private static final int FRAMES_IN_FLIGHT = 4;
    private static final int DEPTH_BINDING = 0;
    private static final int DEPTH_UNIT = 0;

    private final ChaosGpuExecutor executor;
    private final LumenTargets targets;
    private final LumenStandardUniforms standardUniforms;
    private final ChaosGpuBindings bindings = new ChaosGpuBindings();
    private final ChaosGpuBuffer[] samples = new ChaosGpuBuffer[FRAMES_IN_FLIGHT];
    private final FloatBuffer readback = MemoryUtil.memAllocFloat(1);
    private final ChaosGpuPipeline pipeline;
    private int frame;

    private LumenCenterDepth(ChaosGpuExecutor executor, LumenTargets targets, LumenStandardUniforms standardUniforms,
            ChaosGpuPipeline pipeline) {
        this.executor = executor;
        this.targets = targets;
        this.standardUniforms = standardUniforms;
        this.pipeline = pipeline;
        for (int i = 0; i < FRAMES_IN_FLIGHT; i++) {
            this.samples[i] = executor.createBuffer(LABEL + " " + i, Float.BYTES, ChaosGpuBufferUsage.STREAM);
        }
    }

    public static LumenCenterDepth createIfRead(ChaosGpuExecutor executor, LumenPack pack, LumenTargets targets,
            LumenStandardUniforms standardUniforms, Consumer<String> problemReporter) {
        if (!isRead(pack)) {
            return null;
        }
        if (!executor.supports(ChaosGpuFeature.COMPUTE)) {
            problemReporter.accept("centerDepthSmooth stays at its default: this GPU has no compute shaders");
            return null;
        }
        try {
            ChaosGpuPipeline pipeline = executor.createPipeline(ChaosGpuPipelineDescriptor.compute(LABEL,
                    ChaosGpuShaderSource.raw(LABEL, LumenShaderResources.load(SHADER))));
            return new LumenCenterDepth(executor, targets, standardUniforms, pipeline);
        } catch (RuntimeException exception) {
            ChaosLumen.LOGGER.error("Cannot build {}", LABEL, exception);
            problemReporter.accept("centerDepthSmooth stays at its default: " + exception.getMessage());
            return null;
        }
    }

    private static boolean isRead(LumenPack pack) {
        for (Map<?, LumenProgramSource> programs : pack.programs().values()) {
            for (LumenProgramSource program : programs.values()) {
                if (reads(program)) {
                    return true;
                }
            }
        }
        for (Map<?, LumenComputeChain> chains : pack.computeChains().values()) {
            for (LumenComputeChain chain : chains.values()) {
                for (LumenProgramSource stage : chain.stages()) {
                    if (reads(stage)) {
                        return true;
                    }
                }
            }
        }
        for (LumenExpressionBinding binding : pack.properties().customUniforms()) {
            if (READS_CENTER_DEPTH.matcher(binding.expression()).find()) {
                return true;
            }
        }
        return false;
    }

    private static boolean reads(LumenProgramSource program) {
        for (String text : program.stages().values()) {
            if (READS_CENTER_DEPTH.matcher(text).find()) {
                return true;
            }
        }
        return false;
    }

    public void sample() {
        ChaosGpuBuffer target = this.samples[this.frame % FRAMES_IN_FLIGHT];
        ChaosGpuComputePass pass = this.executor.beginComputePass(LABEL);
        try {
            pass.setPipeline(this.pipeline);
            pass.bind(this.bindings.clear().storage(DEPTH_BINDING, target)
                    .texture2D(DEPTH_UNIT, this.targets.depthTexture(LumenTargets.MAIN_DEPTH)));
            pass.uniformInt(this.pipeline.uniform("lumen_depth"), DEPTH_UNIT);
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

    public void close() {
        for (ChaosGpuBuffer sample : this.samples) {
            sample.close();
        }
        this.pipeline.close();
        MemoryUtil.memFree(this.readback);
    }
}
