package dev.elifian.avel.common.runtime.feature;

import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.AvelShaderResources;
import dev.elifian.avel.common.runtime.program.AvelPipelineBuild;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipeline;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipelineDescriptor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuShaderSource;
import org.jetbrains.annotations.Nullable;

public final class AvelFeaturePipelines {
    private static final String VERTEX_SHADER = "runtime/menu/layer.vsh";
    private static final String CORRECTION_LIBRARY = "runtime/color/correction.glsl";
    private static final String CORRECTION_INCLUDE = "#include \"correction.glsl\"";

    private AvelFeaturePipelines() {
    }

    public static ChaosGpuPipelineDescriptor pipeline(String label, String fragmentShader) {
        String fragment = AvelShaderResources.load(fragmentShader).replace(CORRECTION_INCLUDE, AvelShaderResources.load(CORRECTION_LIBRARY));
        return ChaosGpuPipelineDescriptor.draw(label, ChaosGpuShaderSource.raw(label + " vertex", AvelShaderResources.load(VERTEX_SHADER)), ChaosGpuShaderSource.raw(label, fragment));
    }

    /** The pipelines of a ready build, in descriptor order; null when one failed, which it logs under label. */
    public static ChaosGpuPipeline @Nullable [] finish(AvelPipelineBuild build, String label) {
        try {
            return build.finish();
        } catch (RuntimeException exception) {
            Avel.LOGGER.error("Cannot compile {}", label, exception);
            return null;
        }
    }
}
