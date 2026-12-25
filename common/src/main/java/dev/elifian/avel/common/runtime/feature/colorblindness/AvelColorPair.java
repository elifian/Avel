package dev.elifian.avel.common.runtime.feature.colorblindness;

import net.minecraft.world.item.DyeColor;

public enum AvelColorPair {
    RED_GREEN(DyeColor.RED, DyeColor.GREEN),
    YELLOW_LIME(DyeColor.YELLOW, DyeColor.LIME),
    PINK_LIGHT_GRAY(DyeColor.PINK, DyeColor.LIGHT_GRAY),
    GREEN_BROWN(DyeColor.GREEN, DyeColor.BROWN),
    LIGHT_BLUE_CYAN(DyeColor.LIGHT_BLUE, DyeColor.CYAN),
    GREEN_GRAY(DyeColor.GREEN, DyeColor.GRAY),
    CYAN_GRAY(DyeColor.CYAN, DyeColor.GRAY),
    BLUE_PURPLE(DyeColor.BLUE, DyeColor.PURPLE);

    public final DyeColor first;
    public final DyeColor second;

    AvelColorPair(DyeColor first, DyeColor second) {
        this.first = first;
        this.second = second;
    }

    public float[][] equalLuminance(float noise) {
        float[] first = AvelColorModel.toLinear(encoded(this.first));
        float[] second = AvelColorModel.toLinear(encoded(this.second));
        float luminance = Math.min((AvelColorModel.luminance(first) + AvelColorModel.luminance(second)) * 0.5f, Math.min(gamutLuminance(first, noise), gamutLuminance(second, noise)));
        return new float[][] {withLuminance(first, luminance), withLuminance(second, luminance)};
    }

    public float[][] natural(float noise) {
        float[] first = AvelColorModel.toLinear(encoded(this.first));
        float[] second = AvelColorModel.toLinear(encoded(this.second));
        float peak = Math.max(Math.max(first[0], Math.max(first[1], first[2])), Math.max(second[0], Math.max(second[1], second[2])));
        float scale = Math.min(1.0f, 1.0f / (peak * (1.0f + noise)));
        return new float[][] {scaled(first, scale), scaled(second, scale)};
    }

    private static float gamutLuminance(float[] linear, float noise) {
        float peak = Math.max(linear[0], Math.max(linear[1], linear[2]));
        return AvelColorModel.luminance(linear) / (peak * (1.0f + noise));
    }

    private static float[] withLuminance(float[] linear, float luminance) {
        return scaled(linear, luminance / AvelColorModel.luminance(linear));
    }

    private static float[] scaled(float[] linear, float scale) {
        return new float[] {linear[0] * scale, linear[1] * scale, linear[2] * scale};
    }

//#if MC >= 1.21.1
    private static float[] encoded(DyeColor dye) {
        int rgb = dye.getTextureDiffuseColor();
        return new float[] {(rgb >> 16 & 0xFF) / 255.0f, (rgb >> 8 & 0xFF) / 255.0f, (rgb & 0xFF) / 255.0f};
    }
//#else
    //$$ private static float[] encoded(DyeColor dye) {
        //$$ return dye.getTextureDiffuseColors();
    //$$ }
//#endif
}
