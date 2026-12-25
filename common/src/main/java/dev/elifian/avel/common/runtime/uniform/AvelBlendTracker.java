//#file-if MC < 26.3
package dev.elifian.avel.common.runtime.uniform;

import com.mojang.blaze3d.platform.GlStateManager;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBlend;
import java.util.HashMap;
import java.util.Map;

public final class AvelBlendTracker {
    private static final int GL_ZERO = GlStateManager.SourceFactor.ZERO.value;
    private static final int GL_ONE = GlStateManager.SourceFactor.ONE.value;
    private static final Map<Integer, ChaosGpuBlend.Factor> GPU_FACTOR_BY_GL_ENUM = gpuFactorsByGlEnum();

    private static boolean isEnabled;
    private static int cachedSourceRgb = GL_ONE;
    private static int cachedDestinationRgb = GL_ZERO;
    private static int cachedSourceAlpha = GL_ONE;
    private static int cachedDestinationAlpha = GL_ZERO;
    private static int sourceRgb = GL_ONE;
    private static int destinationRgb = GL_ZERO;
    private static int sourceAlpha = GL_ONE;
    private static int destinationAlpha = GL_ZERO;
    private static ChaosGpuBlend currentBlend;

    private AvelBlendTracker() {
    }

    public static void enabled(boolean value) {
        if (isEnabled != value) {
            isEnabled = value;
            currentBlend = null;
        }
    }

    public static void blendFunc(int source, int destination) {
        if (source != cachedSourceRgb || destination != cachedDestinationRgb) {
            cachedSourceRgb = source;
            cachedDestinationRgb = destination;
            setGlFactors(source, destination, source, destination);
        }
    }

    public static void blendFuncSeparate(int sourceRgb, int destinationRgb, int sourceAlpha, int destinationAlpha) {
        boolean differsFromCache = sourceRgb != cachedSourceRgb || destinationRgb != cachedDestinationRgb || sourceAlpha != cachedSourceAlpha || destinationAlpha != cachedDestinationAlpha;
        if (differsFromCache) {
            cachedSourceRgb = sourceRgb;
            cachedDestinationRgb = destinationRgb;
            cachedSourceAlpha = sourceAlpha;
            cachedDestinationAlpha = destinationAlpha;
            setGlFactors(sourceRgb, destinationRgb, sourceAlpha, destinationAlpha);
        }
    }

    public static boolean isEnabled() {
        return isEnabled;
    }

    public static int sourceRgb() {
        return sourceRgb;
    }

    public static int destinationRgb() {
        return destinationRgb;
    }

    public static int sourceAlpha() {
        return sourceAlpha;
    }

    public static int destinationAlpha() {
        return destinationAlpha;
    }

    public static ChaosGpuBlend current() {
        if (currentBlend == null) {
            currentBlend = isEnabled ? new ChaosGpuBlend(gpuFactor(sourceRgb), gpuFactor(destinationRgb), gpuFactor(sourceAlpha), gpuFactor(destinationAlpha)) : ChaosGpuBlend.OFF;
        }
        return currentBlend;
    }

    private static Map<Integer, ChaosGpuBlend.Factor> gpuFactorsByGlEnum() {
        Map<Integer, ChaosGpuBlend.Factor> factors = new HashMap<>();
        for (ChaosGpuBlend.Factor factor : ChaosGpuBlend.Factor.values()) {
            factors.putIfAbsent(GlStateManager.SourceFactor.valueOf(factor.name()).value, factor);
        }
        return factors;
    }

    private static void setGlFactors(int newSourceRgb, int newDestinationRgb, int newSourceAlpha, int newDestinationAlpha) {
        sourceRgb = newSourceRgb;
        destinationRgb = newDestinationRgb;
        sourceAlpha = newSourceAlpha;
        destinationAlpha = newDestinationAlpha;
        currentBlend = null;
    }

    private static ChaosGpuBlend.Factor gpuFactor(int glFactor) {
        return GPU_FACTOR_BY_GL_ENUM.getOrDefault(glFactor, ChaosGpuBlend.Factor.ONE);
    }
}
