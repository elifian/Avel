package dev.elifian.chaoslumen.common.compat.indigo;

import dev.elifian.chaoslumen.common.world.LumenWorld;

public final class LumenIndigoShading {
    private static final int ALPHA_SHIFT = 24;
    private static final int RED_SHIFT = 16;
    private static final int GREEN_SHIFT = 8;
    private static final int BLUE_SHIFT = 0;
    private static final int CHANNEL_MASK = 0xFF;
    private static final int CHANNEL_MAX = 255;
    private static final int ALPHA_BITS = 0xFF000000;
    private static final int RGB_BITS = 0x00FFFFFF;
    private static final float ROUND_TO_NEAREST = 0.5f;

    private LumenIndigoShading() {
    }

    public static int shadeVertexColor(int color, float shade) {
        if (LumenWorld.hasSeparateAo()) {
            return multiplyAlphaKeepingTint(color, shade);
        }
        return multiplyRgbLikeIndigo(color, shade);
    }

    private static int multiplyAlphaKeepingTint(int color, float shade) {
        int alpha = Math.min(CHANNEL_MAX, (int) (channel(color, ALPHA_SHIFT) * shade + ROUND_TO_NEAREST));
        return color & RGB_BITS | alpha << ALPHA_SHIFT;
    }

    private static int multiplyRgbLikeIndigo(int color, float shade) {
        int red = (int) (channel(color, RED_SHIFT) * shade);
        int green = (int) (channel(color, GREEN_SHIFT) * shade);
        int blue = (int) (channel(color, BLUE_SHIFT) * shade);
        return color & ALPHA_BITS | red << RED_SHIFT | green << GREEN_SHIFT | blue << BLUE_SHIFT;
    }

    private static int channel(int color, int shift) {
        return color >>> shift & CHANNEL_MASK;
    }
}
