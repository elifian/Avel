package dev.elifian.avel.common.runtime.effect;

import dev.elifian.avel.common.config.AvelConfig;
import dev.elifian.avel.common.runtime.AvelGpuTier;

public record AvelShadowLimits(int maxMapResolution, int maxRenderDistanceChunks) {
    private static final double BLOCKS_PER_CHUNK = 16.0;

    public static AvelShadowLimits of(AvelGpuTier tier, AvelConfig config) {
        return new AvelShadowLimits(tier.maxShadowMapResolution(), config.effectiveShadowDistance(tier));
    }

    public double maxCasterDistanceBlocks() {
        boolean isUnlimited = this.maxRenderDistanceChunks == AvelGpuTier.UNLIMITED;
        return isUnlimited ? Double.POSITIVE_INFINITY : this.maxRenderDistanceChunks * BLOCKS_PER_CHUNK;
    }
}
