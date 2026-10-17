package dev.elifian.avel.common.features;

import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipeline;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipelineDescriptor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuShaderSource;
import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.glsl.resource.AvelShaderResources;

public final class AvelFeaturePipelines {
    private static final String VERTEX_SHADER = "runtime/menu/layer.vsh";
    private static final String CORRECTION_LIBRARY = "runtime/color/correction.glsl";
    private static final String CORRECTION_INCLUDE = "#include \"correction.glsl\"";

    private AvelFeaturePipelines() {
    }

    public static ChaosGpuPipeline compile(ChaosGpuExecutor executor, String label, String fragmentShader) {
        String fragment = AvelShaderResources.load(fragmentShader)
                .replace(CORRECTION_INCLUDE, AvelShaderResources.load(CORRECTION_LIBRARY));
        try {
            return executor.createPipeline(ChaosGpuPipelineDescriptor.draw(label,
                    ChaosGpuShaderSource.raw(label + " vertex", AvelShaderResources.load(VERTEX_SHADER)),
                    ChaosGpuShaderSource.raw(label, fragment)));
        } catch (RuntimeException exception) {
            Avel.LOGGER.error("Cannot compile {}", label, exception);
            return null;
        }
    }
}
