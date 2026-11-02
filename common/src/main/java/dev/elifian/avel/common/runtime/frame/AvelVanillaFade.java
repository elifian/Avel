package dev.elifian.avel.common.runtime.frame;

import net.minecraft.client.Minecraft;

/**
 * Horizontal camera distances over which vanilla terrain dithers out so foreign scene geometry shows through.
 */
public final class AvelVanillaFade {
    private static final float BLOCKS_PER_CHUNK = 16.0f;
    private static final float START_RATIO = 0.8f;

    private AvelVanillaFade() {
    }

    public static float end() {
        return Minecraft.getInstance().options.getEffectiveRenderDistance() * BLOCKS_PER_CHUNK;
    }

    public static float start() {
        return end() * START_RATIO;
    }
}
