package dev.elifian.avel.common.world.hook;

import com.mojang.blaze3d.shaders.FogShape;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.elifian.avel.common.api.control.AvelSceneValue;
import dev.elifian.avel.common.world.AvelWorld;
import dev.elifian.avel.common.world.AvelWorldControl;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.phys.Vec3;

public final class AvelSceneHooks {
    public static final int RED = 0;
    public static final int GREEN = 1;
    public static final int BLUE = 2;

    private static final long TICKS_PER_DAY = 24000L;
    private static final int SPHERE_FOG_SHAPE = 0;
    private static final int CYLINDER_FOG_SHAPE = 1;
    private static final float CLEAR_ALPHA = 0.0f;
    private static final float[] FOG_RGB = new float[3];
    private static final float[] COLOR_RGB = new float[3];

    private AvelSceneHooks() {
    }

    public static float celestialAngle(DimensionType dimensionType, long dayTime) {
        AvelWorldControl control = AvelWorld.control();
        int vanillaTimeOfDay = (int) Math.floorMod(dayTime, TICKS_PER_DAY);
        int timeOfDay = control.overrideSceneInt(AvelSceneValue.WORLD_TIME, vanillaTimeOfDay);
        long startOfDay = Math.floorDiv(dayTime, TICKS_PER_DAY) * TICKS_PER_DAY;
        float vanillaAngle = dimensionType.timeOfDay(startOfDay + timeOfDay);
        return control.overrideSceneFloat(AvelSceneValue.CELESTIAL_ANGLE, vanillaAngle);
    }

    public static int moonPhase(DimensionType dimensionType, long dayTime) {
        return AvelWorld.control().overrideSceneInt(AvelSceneValue.MOON_PHASE, dimensionType.moonPhase(dayTime));
    }

    public static Vec3 skyColor(Vec3 vanillaColor) {
        return overrideColor(AvelSceneValue.SKY_COLOR, vanillaColor);
    }

    public static Vec3 cloudColor(Vec3 vanillaColor) {
        return overrideColor(AvelSceneValue.CLOUD_COLOR, vanillaColor);
    }

    public static float starBrightness(float vanillaBrightness) {
        return AvelWorld.control().overrideSceneFloat(AvelSceneValue.STAR_BRIGHTNESS, vanillaBrightness);
    }

    public static float cloudHeight(float vanillaHeight) {
        return AvelWorld.control().overrideSceneFloat(AvelSceneValue.CLOUD_HEIGHT, vanillaHeight);
    }

    public static float rainStrength(float vanillaStrength) {
        return AvelWorld.control().overrideSceneFloat(AvelSceneValue.RAIN_STRENGTH, vanillaStrength);
    }

    public static float thunderStrength(float vanillaStrength) {
        return AvelWorld.control().overrideSceneFloat(AvelSceneValue.THUNDER_STRENGTH, vanillaStrength);
    }

    public static ResourceLocation sunTexture(ResourceLocation vanillaTexture) {
        return overrideTexture(AvelSceneValue.SUN_TEXTURE, vanillaTexture);
    }

    public static ResourceLocation moonTexture(ResourceLocation vanillaTexture) {
        return overrideTexture(AvelSceneValue.MOON_TEXTURE, vanillaTexture);
    }

    public static float[] overrideFogColor(float red, float green, float blue) {
        float[] rgb = fill(FOG_RGB, red, green, blue);
        if (!AvelWorld.control().overrideSceneVec3(AvelSceneValue.FOG_COLOR, rgb)) {
            return null;
        }
        RenderSystem.clearColor(rgb[RED], rgb[GREEN], rgb[BLUE], CLEAR_ALPHA);
        return rgb;
    }

    public static void overrideFogRange() {
        AvelWorldControl control = AvelWorld.control();
        RenderSystem.setShaderFogStart(
                control.overrideSceneFloat(AvelSceneValue.FOG_START, RenderSystem.getShaderFogStart()));
        RenderSystem.setShaderFogEnd(control.overrideSceneFloat(AvelSceneValue.FOG_END,
                RenderSystem.getShaderFogEnd()));
        int vanillaShape = RenderSystem.getShaderFogShape() == FogShape.CYLINDER ? CYLINDER_FOG_SHAPE
                : SPHERE_FOG_SHAPE;
        int shape = control.overrideSceneInt(AvelSceneValue.FOG_SHAPE, vanillaShape);
        if (shape != vanillaShape) {
            RenderSystem.setShaderFogShape(shape == CYLINDER_FOG_SHAPE ? FogShape.CYLINDER : FogShape.SPHERE);
        }
    }

    private static Vec3 overrideColor(AvelSceneValue value, Vec3 vanillaColor) {
        float[] rgb = fill(COLOR_RGB, (float) vanillaColor.x, (float) vanillaColor.y, (float) vanillaColor.z);
        if (!AvelWorld.control().overrideSceneVec3(value, rgb)) {
            return vanillaColor;
        }
        return new Vec3(rgb[RED], rgb[GREEN], rgb[BLUE]);
    }

    private static ResourceLocation overrideTexture(AvelSceneValue value, ResourceLocation vanillaTexture) {
        ResourceLocation replacement = AvelWorld.control().overrideSceneTexture(value);
        return replacement == null ? vanillaTexture : replacement;
    }

    private static float[] fill(float[] rgb, float red, float green, float blue) {
        rgb[RED] = red;
        rgb[GREEN] = green;
        rgb[BLUE] = blue;
        return rgb;
    }
}
