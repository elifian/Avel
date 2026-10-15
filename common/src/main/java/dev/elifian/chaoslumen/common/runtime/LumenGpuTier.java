package dev.elifian.chaoslumen.common.runtime;

import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import java.util.Locale;
import java.util.regex.Pattern;

public enum LumenGpuTier {
    INTEGRATED(0.75f, 2, 1024, 4),
    MAINSTREAM(1.0f, 1, 2048, 8),
    HIGH(1.0f, 1, LumenGpuTier.UNLIMITED, LumenGpuTier.UNLIMITED);

    public static final int UNLIMITED = Integer.MAX_VALUE;

    private static final Pattern INTEGRATED_PATTERN = Pattern.compile(
            "intel|llvmpipe|softpipe|mali|adreno|\\buhd\\b|iris xe|apple m\\d|radeon\\(tm\\) graphics|vega \\d+ "
            + "graphics");
    private static final Pattern MAINSTREAM_PATTERN = Pattern.compile(
            "gtx (9\\d\\d|10\\d\\d)|gt \\d+|rx 5\\d\\d|\\brx 4\\d\\d|vega|r9 |hd \\d{4}|quadro k");

    private final float renderScale;
    private final int shadowCadence;
    private final int maxShadowMapResolution;
    private final int shadowRenderDistanceChunks;

    LumenGpuTier(float renderScale, int shadowCadence, int maxShadowMapResolution, int shadowRenderDistanceChunks) {
        this.renderScale = renderScale;
        this.shadowCadence = shadowCadence;
        this.maxShadowMapResolution = maxShadowMapResolution;
        this.shadowRenderDistanceChunks = shadowRenderDistanceChunks;
    }

    public float defaultRenderScale() {
        return this.renderScale;
    }

    public int defaultShadowCadence() {
        return this.shadowCadence;
    }

    public int maxShadowMapResolution() {
        return this.maxShadowMapResolution;
    }

    public int defaultShadowRenderDistanceChunks() {
        return this.shadowRenderDistanceChunks;
    }

    public static LumenGpuTier detect(ChaosGpuExecutor executor) {
        return classify(executor.renderer() + " " + executor.vendor());
    }

    static LumenGpuTier classify(String rendererDescription) {
        String description = rendererDescription == null ? "" : rendererDescription.toLowerCase(Locale.ROOT);
        if (INTEGRATED_PATTERN.matcher(description).find()) {
            return INTEGRATED;
        }
        if (MAINSTREAM_PATTERN.matcher(description).find()) {
            return MAINSTREAM;
        }
        return HIGH;
    }

    public static LumenGpuTier parse(String name) {
        if (name == null || name.isBlank()) {
            return null;
        }
        try {
            return valueOf(name.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }
}
