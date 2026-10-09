package dev.elifian.chaoslumen.common.runtime;

import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuFeature;
import dev.elifian.chaoslumen.common.pack.properties.LumenIrisFeature;
import java.util.EnumSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class LumenGpuCapabilities {
    private static final int GLSL_150 = 150;
    private static final int GLSL_330 = 330;
    private static final Pattern GL_VERSION = Pattern.compile("(\\d+)\\.(\\d+)");
    private static final int MAJOR_VERSION_WEIGHT = 100;
    private static final int MINOR_VERSION_WEIGHT = 10;
    private static final int UNKNOWN_GL_VERSION = 330;

    private LumenGpuCapabilities() {
    }

    public static int glVersion(ChaosGpuExecutor executor) {
        String version = executor.version();
        if (version == null) {
            return UNKNOWN_GL_VERSION;
        }
        Matcher matcher = GL_VERSION.matcher(version);
        if (!matcher.find()) {
            return UNKNOWN_GL_VERSION;
        }
        return Integer.parseInt(matcher.group(1)) * MAJOR_VERSION_WEIGHT
                + Integer.parseInt(matcher.group(2)) * MINOR_VERSION_WEIGHT;
    }

    public static int maxGlslVersion(ChaosGpuExecutor executor) {
        if (!executor.supports(ChaosGpuFeature.GLSL_330)) {
            return GLSL_150;
        }
        return Math.max(GLSL_330, glVersion(executor));
    }

    public static boolean hasComputeShaders(ChaosGpuExecutor executor) {
        return executor.supports(ChaosGpuFeature.COMPUTE) && executor.supports(ChaosGpuFeature.GLSL_430);
    }

    public static boolean hasCustomImages(ChaosGpuExecutor executor) {
        return executor.supports(ChaosGpuFeature.SHADER_IMAGE) && hasComputeShaders(executor);
    }

    public static boolean hasStorageBuffers(ChaosGpuExecutor executor) {
        return executor.supports(ChaosGpuFeature.SHADER_STORAGE) && executor.supports(ChaosGpuFeature.GLSL_430);
    }

    public static Set<LumenIrisFeature> irisFeatures(ChaosGpuExecutor executor) {
        Set<LumenIrisFeature> features = EnumSet.copyOf(LumenIrisFeature.independentOfGpu());
        addIf(features, LumenIrisFeature.COMPUTE_SHADERS, hasComputeShaders(executor));
        addIf(features, LumenIrisFeature.TESSELLATION_SHADERS, executor.supports(ChaosGpuFeature.TESSELLATION));
        addIf(features, LumenIrisFeature.SSBO, hasStorageBuffers(executor));
        addIf(features, LumenIrisFeature.CUSTOM_IMAGES, hasCustomImages(executor));
        addIf(features, LumenIrisFeature.PER_BUFFER_BLENDING,
                executor.supports(ChaosGpuFeature.PER_ATTACHMENT_BLEND));
        return features;
    }

    private static void addIf(Set<LumenIrisFeature> features, LumenIrisFeature feature, boolean isSupported) {
        if (isSupported) {
            features.add(feature);
        }
    }
}
