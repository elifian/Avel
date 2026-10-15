package dev.elifian.chaoslumen.common.world.hook;

import com.mojang.blaze3d.shaders.FogShape;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.elifian.chaoslumen.common.api.control.LumenSceneValue;
import dev.elifian.chaoslumen.common.world.LumenWorld;
import dev.elifian.chaoslumen.common.world.LumenWorldControl;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.phys.Vec3;

public final class LumenSceneHooks {
    public static final int RED = 0;
    public static final int GREEN = 1;
    public static final int BLUE = 2;

    private static final long TICKS_PER_DAY = 24000L;
    private static final int SPHERE_FOG_SHAPE = 0;
    private static final int CYLINDER_FOG_SHAPE = 1;
    private static final float CLEAR_ALPHA = 0.0f;
    private static final float[] FOG_RGB = new float[3];
    private static final float[] COLOR_RGB = new float[3];

    private LumenSceneHooks() {
    }

    public static float celestialAngle(DimensionType dimensionType, long dayTime) {
        LumenWorldControl control = LumenWorld.control();
        int vanillaTimeOfDay = (int) Math.floorMod(dayTime, TICKS_PER_DAY);
        int timeOfDay = control.overrideSceneInt(LumenSceneValue.WORLD_TIME, vanillaTimeOfDay);
        long startOfDay = Math.floorDiv(dayTime, TICKS_PER_DAY) * TICKS_PER_DAY;
        float vanillaAngle = dimensionType.timeOfDay(startOfDay + timeOfDay);
        return control.overrideSceneFloat(LumenSceneValue.CELESTIAL_ANGLE, vanillaAngle);
    }

    public static int moonPhase(DimensionType dimensionType, long dayTime) {
        return LumenWorld.control().overrideSceneInt(LumenSceneValue.MOON_PHASE, dimensionType.moonPhase(dayTime));
    }

    public static Vec3 skyColor(Vec3 vanillaColor) {
        return overrideColor(LumenSceneValue.SKY_COLOR, vanillaColor);
    }

    public static Vec3 cloudColor(Vec3 vanillaColor) {
        return overrideColor(LumenSceneValue.CLOUD_COLOR, vanillaColor);
    }

    public static float starBrightness(float vanillaBrightness) {
        return LumenWorld.control().overrideSceneFloat(LumenSceneValue.STAR_BRIGHTNESS, vanillaBrightness);
    }

    public static float cloudHeight(float vanillaHeight) {
        return LumenWorld.control().overrideSceneFloat(LumenSceneValue.CLOUD_HEIGHT, vanillaHeight);
    }

    public static float rainStrength(float vanillaStrength) {
        return LumenWorld.control().overrideSceneFloat(LumenSceneValue.RAIN_STRENGTH, vanillaStrength);
    }

    public static float thunderStrength(float vanillaStrength) {
        return LumenWorld.control().overrideSceneFloat(LumenSceneValue.THUNDER_STRENGTH, vanillaStrength);
    }

    public static ResourceLocation sunTexture(ResourceLocation vanillaTexture) {
        return overrideTexture(LumenSceneValue.SUN_TEXTURE, vanillaTexture);
    }

    public static ResourceLocation moonTexture(ResourceLocation vanillaTexture) {
        return overrideTexture(LumenSceneValue.MOON_TEXTURE, vanillaTexture);
    }

    public static float[] overrideFogColor(float red, float green, float blue) {
        float[] rgb = fill(FOG_RGB, red, green, blue);
        if (!LumenWorld.control().overrideSceneVec3(LumenSceneValue.FOG_COLOR, rgb)) {
            return null;
        }
        RenderSystem.clearColor(rgb[RED], rgb[GREEN], rgb[BLUE], CLEAR_ALPHA);
        return rgb;
    }

    public static void overrideFogRange() {
        LumenWorldControl control = LumenWorld.control();
        RenderSystem.setShaderFogStart(
                control.overrideSceneFloat(LumenSceneValue.FOG_START, RenderSystem.getShaderFogStart()));
        RenderSystem.setShaderFogEnd(control.overrideSceneFloat(LumenSceneValue.FOG_END,
                RenderSystem.getShaderFogEnd()));
        int vanillaShape = RenderSystem.getShaderFogShape() == FogShape.CYLINDER ? CYLINDER_FOG_SHAPE
                : SPHERE_FOG_SHAPE;
        int shape = control.overrideSceneInt(LumenSceneValue.FOG_SHAPE, vanillaShape);
        if (shape != vanillaShape) {
            RenderSystem.setShaderFogShape(shape == CYLINDER_FOG_SHAPE ? FogShape.CYLINDER : FogShape.SPHERE);
        }
    }

    private static Vec3 overrideColor(LumenSceneValue value, Vec3 vanillaColor) {
        float[] rgb = fill(COLOR_RGB, (float) vanillaColor.x, (float) vanillaColor.y, (float) vanillaColor.z);
        if (!LumenWorld.control().overrideSceneVec3(value, rgb)) {
            return vanillaColor;
        }
        return new Vec3(rgb[RED], rgb[GREEN], rgb[BLUE]);
    }

    private static ResourceLocation overrideTexture(LumenSceneValue value, ResourceLocation vanillaTexture) {
        ResourceLocation replacement = LumenWorld.control().overrideSceneTexture(value);
        return replacement == null ? vanillaTexture : replacement;
    }

    private static float[] fill(float[] rgb, float red, float green, float blue) {
        rgb[RED] = red;
        rgb[GREEN] = green;
        rgb[BLUE] = blue;
        return rgb;
    }
}
