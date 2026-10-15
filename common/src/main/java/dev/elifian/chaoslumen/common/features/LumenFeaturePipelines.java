package dev.elifian.chaoslumen.common.features;

import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipeline;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipelineDescriptor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuShaderSource;
import dev.elifian.chaoslumen.common.ChaosLumen;
import dev.elifian.chaoslumen.common.glsl.resource.LumenShaderResources;

public final class LumenFeaturePipelines {
    private static final String VERTEX_SHADER = "runtime/menu/layer.vsh";
    private static final String CORRECTION_LIBRARY = "runtime/color/correction.glsl";
    private static final String CORRECTION_INCLUDE = "#include \"correction.glsl\"";

    private LumenFeaturePipelines() {
    }

    public static ChaosGpuPipeline compile(ChaosGpuExecutor executor, String label, String fragmentShader) {
        String fragment = LumenShaderResources.load(fragmentShader)
                .replace(CORRECTION_INCLUDE, LumenShaderResources.load(CORRECTION_LIBRARY));
        try {
            return executor.createPipeline(ChaosGpuPipelineDescriptor.draw(label,
                    ChaosGpuShaderSource.raw(label + " vertex", LumenShaderResources.load(VERTEX_SHADER)),
                    ChaosGpuShaderSource.raw(label, fragment)));
        } catch (RuntimeException exception) {
            ChaosLumen.LOGGER.error("Cannot compile {}", label, exception);
            return null;
        }
    }
}
