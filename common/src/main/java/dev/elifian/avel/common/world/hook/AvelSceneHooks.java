package dev.elifian.avel.common.world.hook;

import dev.elifian.avel.common.api.control.AvelSceneValue;
import dev.elifian.avel.common.runtime.host.AvelWorld;
import dev.elifian.avel.common.runtime.host.AvelWorldControl;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
//#if MC < 26.3
import com.mojang.blaze3d.shaders.FogShape;
import com.mojang.blaze3d.systems.RenderSystem;
//#endif
//#if MC >= 26.3
//$$ import net.minecraft.client.Minecraft;
//$$ import net.minecraft.client.multiplayer.ClientLevel;
//$$ import net.minecraft.client.renderer.fog.FogData;
//$$ import net.minecraft.util.Mth;
//$$ import net.minecraft.world.attribute.EnvironmentAttribute;
//$$ import net.minecraft.world.attribute.EnvironmentAttributes;
//$$ import net.minecraft.world.level.MoonPhase;
//$$ import org.joml.Vector3f;
//$$ import org.joml.Vector3fc;
//$$ import org.joml.Vector4f;
//$$ import org.joml.Vector4fc;
//#else
import net.minecraft.world.level.dimension.DimensionType;
//#endif

public final class AvelSceneHooks {
    public static final int RED = 0;
    public static final int GREEN = 1;
    public static final int BLUE = 2;

    private static final long TICKS_PER_DAY = 24000L;
    private static final int SPHERE_FOG_SHAPE = 0;
    private static final int CYLINDER_FOG_SHAPE = 1;
    private static final float[] FOG_RGB = new float[3];
    private static final float[] COLOR_RGB = new float[3];

    private AvelSceneHooks() {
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

    //#if MC >= 26.3
    //$$ private static final float FULL_TURN_DEGREES = 360.0f;
    //$$ private static final float MOON_OFFSET_DEGREES = 180.0f;
    //$$ private static final double QUARTER_TURN = 0.25;
    //$$ private static final float NO_FOG = Float.MAX_VALUE;
//$$
    //$$ // each attribute constant fixes V, so the casts match the caller's type
    //$$ @SuppressWarnings("unchecked")
    //$$ public static <V> V attribute(EnvironmentAttribute<V> attribute, V value) {
        //$$ if (attribute == EnvironmentAttributes.SUN_ANGLE || attribute == EnvironmentAttributes.STAR_ANGLE) {
            //$$ return (V) (Float) celestialDegrees((Float) value, 0.0f);
        //$$ }
        //$$ if (attribute == EnvironmentAttributes.MOON_ANGLE) {
            //$$ return (V) (Float) celestialDegrees((Float) value, MOON_OFFSET_DEGREES);
        //$$ }
        //$$ if (attribute == EnvironmentAttributes.MOON_PHASE) {
            //$$ MoonPhase phase = (MoonPhase) value;
            //$$ int index = AvelWorld.control().overrideSceneInt(AvelSceneValue.MOON_PHASE, phase.index());
            //$$ return (V) (index == phase.index() ? phase : MoonPhase.values()[Math.floorMod(index, MoonPhase.COUNT)]);
        //$$ }
        //$$ if (attribute == EnvironmentAttributes.SKY_COLOR) {
            //$$ return (V) overrideColor(AvelSceneValue.SKY_COLOR, (Vector3fc) value);
        //$$ }
        //$$ if (attribute == EnvironmentAttributes.CLOUD_COLOR) {
            //$$ Vector4fc color = (Vector4fc) value;
            //$$ float[] rgb = fill(COLOR_RGB, color.x(), color.y(), color.z());
            //$$ boolean isOverridden = AvelWorld.control().overrideSceneVec3(AvelSceneValue.CLOUD_COLOR, rgb);
            //$$ return (V) (isOverridden ? new Vector4f(rgb[RED], rgb[GREEN], rgb[BLUE], color.w()) : color);
        //$$ }
        //$$ if (attribute == EnvironmentAttributes.STAR_BRIGHTNESS) return (V) (Float) starBrightness((Float) value);
        //$$ if (attribute == EnvironmentAttributes.CLOUD_HEIGHT) return (V) (Float) cloudHeight((Float) value);
        //$$ return value;
    //$$ }
//$$
    //$$ public static void overrideFog(FogData fog) {
        //$$ AvelWorldControl control = AvelWorld.control();
        //$$ float[] rgb = fill(FOG_RGB, fog.color.x(), fog.color.y(), fog.color.z());
        //$$ if (control.overrideSceneVec3(AvelSceneValue.FOG_COLOR, rgb)) {
            //$$ fog.color.set(rgb[RED], rgb[GREEN], rgb[BLUE], fog.color.w());
        //$$ }
        //$$ boolean isEnvironmentalFogClosest = fog.environmentalEnd < fog.renderDistanceEnd;
        //$$ int vanillaShape = isEnvironmentalFogClosest ? SPHERE_FOG_SHAPE : CYLINDER_FOG_SHAPE;
        //$$ float vanillaStart = isEnvironmentalFogClosest ? fog.environmentalStart : fog.renderDistanceStart;
        //$$ float vanillaEnd = isEnvironmentalFogClosest ? fog.environmentalEnd : fog.renderDistanceEnd;
        //$$ float start = control.overrideSceneFloat(AvelSceneValue.FOG_START, vanillaStart);
        //$$ float end = control.overrideSceneFloat(AvelSceneValue.FOG_END, vanillaEnd);
        //$$ int shape = control.overrideSceneInt(AvelSceneValue.FOG_SHAPE, vanillaShape);
        //$$ if (start == vanillaStart && end == vanillaEnd && shape == vanillaShape) return;
        //$$ boolean isSphere = shape != CYLINDER_FOG_SHAPE;
        //$$ fog.environmentalStart = isSphere ? start : NO_FOG;
        //$$ fog.environmentalEnd = isSphere ? end : NO_FOG;
        //$$ fog.renderDistanceStart = isSphere ? NO_FOG : start;
        //$$ fog.renderDistanceEnd = isSphere ? NO_FOG : end;
    //$$ }
//$$
    //$$ private static float celestialDegrees(float vanillaDegrees, float offsetDegrees) {
        //$$ ClientLevel level = Minecraft.getInstance().level;
        //$$ if (level == null) return vanillaDegrees;
        //$$ AvelWorldControl control = AvelWorld.control();
        //$$ int vanillaTimeOfDay = (int) Math.floorMod(level.getDefaultClockTime(), TICKS_PER_DAY);
        //$$ int timeOfDay = control.overrideSceneInt(AvelSceneValue.WORLD_TIME, vanillaTimeOfDay);
        //$$ float vanillaAngle = (vanillaDegrees - offsetDegrees) / FULL_TURN_DEGREES;
        //$$ float timeAngle = timeOfDay == vanillaTimeOfDay ? vanillaAngle : celestialAngle(timeOfDay);
        //$$ float angle = control.overrideSceneFloat(AvelSceneValue.CELESTIAL_ANGLE, timeAngle);
        //$$ return angle == vanillaAngle ? vanillaDegrees : angle * FULL_TURN_DEGREES + offsetDegrees;
    //$$ }
//$$
    //$$ private static float celestialAngle(long dayTime) {
        //$$ double phase = Mth.frac(dayTime / (double) TICKS_PER_DAY - QUARTER_TURN);
        //$$ double eased = 0.5 - Math.cos(phase * Math.PI) / 2.0;
        //$$ return (float) (phase * 2.0 + eased) / 3.0f;
    //$$ }
//$$
    //$$ private static Vector3fc overrideColor(AvelSceneValue value, Vector3fc vanillaColor) {
        //$$ float[] rgb = fill(COLOR_RGB, vanillaColor.x(), vanillaColor.y(), vanillaColor.z());
        //$$ return AvelWorld.control().overrideSceneVec3(value, rgb) ? new Vector3f(rgb[RED], rgb[GREEN], rgb[BLUE]) : vanillaColor;
    //$$ }
    //#else
    private static final float CLEAR_ALPHA = 0.0f;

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

    public static float[] overrideFogColor(float red, float green, float blue) {
        float[] rgb = fill(FOG_RGB, red, green, blue);
        if (!AvelWorld.control().overrideSceneVec3(AvelSceneValue.FOG_COLOR, rgb)) return null;
        RenderSystem.clearColor(rgb[RED], rgb[GREEN], rgb[BLUE], CLEAR_ALPHA);
        return rgb;
    }

    public static void overrideFogRange() {
        AvelWorldControl control = AvelWorld.control();
        RenderSystem.setShaderFogStart(control.overrideSceneFloat(AvelSceneValue.FOG_START, RenderSystem.getShaderFogStart()));
        RenderSystem.setShaderFogEnd(control.overrideSceneFloat(AvelSceneValue.FOG_END, RenderSystem.getShaderFogEnd()));
        int vanillaShape = RenderSystem.getShaderFogShape() == FogShape.CYLINDER ? CYLINDER_FOG_SHAPE : SPHERE_FOG_SHAPE;
        int shape = control.overrideSceneInt(AvelSceneValue.FOG_SHAPE, vanillaShape);
        if (shape != vanillaShape) {
            RenderSystem.setShaderFogShape(shape == CYLINDER_FOG_SHAPE ? FogShape.CYLINDER : FogShape.SPHERE);
        }
    }

    private static Vec3 overrideColor(AvelSceneValue value, Vec3 vanillaColor) {
        float[] rgb = fill(COLOR_RGB, (float) vanillaColor.x, (float) vanillaColor.y, (float) vanillaColor.z);
        if (!AvelWorld.control().overrideSceneVec3(value, rgb)) return vanillaColor;
        return new Vec3(rgb[RED], rgb[GREEN], rgb[BLUE]);
    }
    //#endif
}
