package dev.elifian.chaoslumen.common.runtime.effect;

import dev.elifian.chaoslumen.common.config.LumenConfig;
import dev.elifian.chaoslumen.common.runtime.LumenGpuTier;

public record LumenShadowLimits(int maxMapResolution, int maxRenderDistanceChunks) {
    private static final double BLOCKS_PER_CHUNK = 16.0;

    public static LumenShadowLimits of(LumenGpuTier tier, LumenConfig config) {
        return new LumenShadowLimits(tier.maxShadowMapResolution(), config.effectiveShadowDistance(tier));
    }

    public double maxCasterDistanceBlocks() {
        boolean isUnlimited = this.maxRenderDistanceChunks == LumenGpuTier.UNLIMITED;
        return isUnlimited ? Double.POSITIVE_INFINITY : this.maxRenderDistanceChunks * BLOCKS_PER_CHUNK;
    }
}
