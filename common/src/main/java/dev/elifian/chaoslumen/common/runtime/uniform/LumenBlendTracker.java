package dev.elifian.chaoslumen.common.runtime.uniform;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBlend;
import java.util.HashMap;
import java.util.Map;

public final class LumenBlendTracker {
    private static final int GL_ZERO = GlStateManager.SourceFactor.ZERO.value;
    private static final int GL_ONE = GlStateManager.SourceFactor.ONE.value;
    private static final Map<Integer, ChaosGpuBlend.Factor> GPU_FACTOR_BY_GL_ENUM = gpuFactorsByGlEnum();
    private static final SavedBlend RESYNC_SCRATCH = new SavedBlend();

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

    public static final class SavedBlend {
        private boolean isEnabled;
        private int sourceRgb;
        private int destinationRgb;
        private int sourceAlpha;
        private int destinationAlpha;
    }

    private LumenBlendTracker() {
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
        boolean differsFromCache = sourceRgb != cachedSourceRgb || destinationRgb != cachedDestinationRgb
                || sourceAlpha != cachedSourceAlpha || destinationAlpha != cachedDestinationAlpha;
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
            currentBlend = isEnabled ? new ChaosGpuBlend(gpuFactor(sourceRgb), gpuFactor(destinationRgb),
                    gpuFactor(sourceAlpha), gpuFactor(destinationAlpha)) : ChaosGpuBlend.OFF;
        }
        return currentBlend;
    }

    public static void save(SavedBlend into) {
        into.isEnabled = isEnabled;
        into.sourceRgb = sourceRgb;
        into.destinationRgb = destinationRgb;
        into.sourceAlpha = sourceAlpha;
        into.destinationAlpha = destinationAlpha;
    }

    public static void restore(SavedBlend saved, boolean hasPerAttachmentBlending) {
        if (hasPerAttachmentBlending) {
            invalidateGlStateManagerCache();
        }
        RenderSystem.blendFuncSeparate(saved.sourceRgb, saved.destinationRgb, saved.sourceAlpha,
                saved.destinationAlpha);
        if (saved.isEnabled) {
            RenderSystem.enableBlend();
        } else {
            RenderSystem.disableBlend();
        }
    }

    public static void resync() {
        save(RESYNC_SCRATCH);
        restore(RESYNC_SCRATCH, true);
    }

    private static Map<Integer, ChaosGpuBlend.Factor> gpuFactorsByGlEnum() {
        Map<Integer, ChaosGpuBlend.Factor> factors = new HashMap<>();
        for (ChaosGpuBlend.Factor factor : ChaosGpuBlend.Factor.values()) {
            factors.putIfAbsent(GlStateManager.SourceFactor.valueOf(factor.name()).value, factor);
        }
        return factors;
    }

    private static void setGlFactors(int newSourceRgb, int newDestinationRgb, int newSourceAlpha,
            int newDestinationAlpha) {
        sourceRgb = newSourceRgb;
        destinationRgb = newDestinationRgb;
        sourceAlpha = newSourceAlpha;
        destinationAlpha = newDestinationAlpha;
        currentBlend = null;
    }

    private static void invalidateGlStateManagerCache() {
        RenderSystem.disableBlend();
        int factorDifferingFromCache = cachedSourceRgb == GL_ZERO ? GL_ONE : GL_ZERO;
        RenderSystem.blendFuncSeparate(factorDifferingFromCache, factorDifferingFromCache, factorDifferingFromCache,
                factorDifferingFromCache);
    }

    private static ChaosGpuBlend.Factor gpuFactor(int glFactor) {
        return GPU_FACTOR_BY_GL_ENUM.getOrDefault(glFactor, ChaosGpuBlend.Factor.ONE);
    }
}
