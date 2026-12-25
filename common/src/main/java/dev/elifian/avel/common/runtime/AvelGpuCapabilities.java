package dev.elifian.avel.common.runtime;

import dev.elifian.avel.common.pack.properties.AvelPackFeature;
import dev.elifian.avel.common.shader.reflect.AvelShaderFeature;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuFeature;
import java.util.EnumSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class AvelGpuCapabilities {
    private static final int GLSL_150 = 150;
    private static final int GLSL_330 = 330;
    private static final Pattern GL_VERSION = Pattern.compile("(\\d+)\\.(\\d+)");
    private static final int MAJOR_VERSION_WEIGHT = 100;
    private static final int MINOR_VERSION_WEIGHT = 10;
    private static final int UNKNOWN_GL_VERSION = 330;
    private static final String VULKAN_EXECUTOR = "vulkan";
    private static final int VULKAN_GLSL_VERSION = 460;
    private static final int VULKAN_MINIMUM_GLSL_VERSION = 450;
    private static final int NO_MINIMUM_GLSL_VERSION = 0;

    private AvelGpuCapabilities() {
    }

    public static int glVersion(ChaosGpuExecutor executor) {
        if (isVulkan(executor)) return VULKAN_GLSL_VERSION;
        String version = executor.version();
        if (version == null) return UNKNOWN_GL_VERSION;
        Matcher matcher = GL_VERSION.matcher(version);
        if (!matcher.find()) return UNKNOWN_GL_VERSION;
        return Integer.parseInt(matcher.group(1)) * MAJOR_VERSION_WEIGHT + Integer.parseInt(matcher.group(2)) * MINOR_VERSION_WEIGHT;
    }

    public static int maxGlslVersion(ChaosGpuExecutor executor) {
        if (!executor.supports(ChaosGpuFeature.GLSL_330)) return GLSL_150;
        return Math.max(GLSL_330, glVersion(executor));
    }

    public static int minimumGlslVersion(ChaosGpuExecutor executor) {
        return isVulkan(executor) ? VULKAN_MINIMUM_GLSL_VERSION : NO_MINIMUM_GLSL_VERSION;
    }

    public static boolean reducesTrigonometry(ChaosGpuExecutor executor) {
        return isVulkan(executor);
    }

    public static boolean isVulkan(ChaosGpuExecutor executor) {
        return executor.name().equals(VULKAN_EXECUTOR);
    }

    public static boolean hasComputeShaders(ChaosGpuExecutor executor) {
        return executor.supports(ChaosGpuFeature.COMPUTE) && executor.supports(ChaosGpuFeature.GLSL_430);
    }

    public static boolean hasCustomImages(ChaosGpuExecutor executor) {
        return executor.supports(ChaosGpuFeature.SHADER_IMAGE) && hasComputeShaders(executor);
    }

    /**
     * Stores outside compute stages a device lacks: Vulkan makes them optional, and ChaosLib reports both store features
     * and unformatted image access as one, while GL 4.3 has them in core.
     */
    public static Set<AvelShaderFeature> lackingStores(ChaosGpuExecutor executor) {
        if (!isVulkan(executor) || executor.supports(ChaosGpuFeature.SHADER_IMAGE)) return Set.of();
        return EnumSet.of(AvelShaderFeature.VERTEX_STORES, AvelShaderFeature.FRAGMENT_STORES);
    }

    public static boolean hasStorageBuffers(ChaosGpuExecutor executor) {
        return executor.supports(ChaosGpuFeature.SHADER_STORAGE) && executor.supports(ChaosGpuFeature.GLSL_430);
    }

    public static Set<AvelPackFeature> packFeatures(ChaosGpuExecutor executor) {
        Set<AvelPackFeature> features = EnumSet.copyOf(AvelPackFeature.independentOfGpu());
        addIf(features, AvelPackFeature.COMPUTE_SHADERS, hasComputeShaders(executor));
        addIf(features, AvelPackFeature.TESSELLATION_SHADERS, executor.supports(ChaosGpuFeature.TESSELLATION));
        addIf(features, AvelPackFeature.SSBO, hasStorageBuffers(executor));
        addIf(features, AvelPackFeature.CUSTOM_IMAGES, hasCustomImages(executor));
        addIf(features, AvelPackFeature.PER_BUFFER_BLENDING, executor.supports(ChaosGpuFeature.PER_ATTACHMENT_BLEND));
        return features;
    }

    private static void addIf(Set<AvelPackFeature> features, AvelPackFeature feature, boolean isSupported) {
        if (isSupported) features.add(feature);
    }
}
