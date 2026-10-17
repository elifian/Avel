package dev.elifian.avel.common.world.hook;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.elifian.avel.common.api.control.AvelSkyElement;
import dev.elifian.avel.common.world.AvelFrameInput;
import dev.elifian.avel.common.world.AvelRuntime.SkyObject;
import dev.elifian.avel.common.world.AvelRuntime;
import dev.elifian.avel.common.world.AvelWorld;
import dev.elifian.avel.common.world.AvelWorldPhase;
import dev.elifian.avel.common.world.render.AvelSkyHorizon;
import java.util.EnumSet;
import java.util.Set;

public final class AvelSkyHooks {
    private static final int RED = 0;
    private static final int GREEN = 1;
    private static final int BLUE = 2;
    private static final int ALPHA = 3;
    private static final float[] SAVED_SHADER_COLOR = new float[4];
    private static final Set<AvelSkyElement> MOD_RENDERED_THIS_FRAME = EnumSet.noneOf(AvelSkyElement.class);

    private static boolean isShaderColorTinted;

    private AvelSkyHooks() {
    }

    static void beginFrame() {
        MOD_RENDERED_THIS_FRAME.clear();
    }

    public static void onSkySection() {
        if (!AvelFrameHooks.isInFrame()) {
            return;
        }
        AvelPhaseHooks.enterPhase(AvelWorldPhase.SKY);
        AvelFrameInput frameInput = AvelFrameHooks.frameInput();
        switch (AvelWorld.control().mode(AvelSkyElement.SKY)) {
            case PACK -> AvelSkyHorizon.render(frameInput.modelView, frameInput.projection);
            case MOD -> renderModSkyObjectOnce(AvelSkyElement.SKY, SkyObject.SKY_DISC);
            case VANILLA, HIDDEN -> {
            }
        }
    }

    public static boolean shouldDrawClouds() {
        return shouldDrawVanillaElement(AvelSkyElement.CLOUDS, AvelWorld.runtime().shouldDrawClouds());
    }

    public static boolean shouldDrawWeather() {
        return shouldDrawVanillaElement(AvelSkyElement.WEATHER, AvelWorld.runtime().shouldDrawWeather());
    }

    public static boolean shouldSpawnWeatherParticles() {
        return AvelWorld.runtime().shouldSpawnWeatherParticles();
    }

    public static boolean beginWeatherMaskOverSkyOverride() {
        return AvelFrameHooks.isInFrame() && AvelWorld.runtime().beginWeatherMaskOverSkyOverride();
    }

    public static void endWeatherMaskOverSkyOverride() {
        AvelWorld.runtime().endWeatherMaskOverSkyOverride();
    }

    public static void tiltSunPath(PoseStack poseStack) {
        float degrees = AvelWorld.runtime().sunPathRotation();
        if (degrees != 0.0f) {
            poseStack.mulPose(Axis.ZP.rotationDegrees(degrees));
        }
    }

    public static boolean beginSkyObject(SkyObject object) {
        AvelSkyElement element = elementOf(object);
        if (!shouldDrawSkyObject(element, object)) {
            return false;
        }
        float[] tint = skyObjectTint(element, object);
        if (tint != null) {
            tintShaderColor(tint);
        }
        AvelWorld.runtime().setCurrentSkyObject(object);
        return true;
    }

    public static void endSkyObject() {
        AvelWorld.runtime().setCurrentSkyObject(null);
        if (isShaderColorTinted) {
            isShaderColorTinted = false;
            RenderSystem.setShaderColor(SAVED_SHADER_COLOR[RED], SAVED_SHADER_COLOR[GREEN], SAVED_SHADER_COLOR[BLUE],
                    SAVED_SHADER_COLOR[ALPHA]);
        }
    }

    private static boolean shouldDrawVanillaElement(AvelSkyElement element, boolean isEnabledByPack) {
        return switch (AvelWorld.control().mode(element)) {
            case PACK -> isEnabledByPack;
            case VANILLA -> true;
            case HIDDEN -> false;
            case MOD -> {
                renderModElementOnce(element);
                yield false;
            }
        };
    }

    private static boolean shouldDrawSkyObject(AvelSkyElement element, SkyObject object) {
        return switch (AvelWorld.control().mode(element)) {
            case HIDDEN -> false;
            case MOD -> {
                renderModSkyObjectOnce(element, object);
                yield false;
            }
            case PACK -> AvelWorld.runtime().shouldDrawSkyObject(object);
            case VANILLA -> true;
        };
    }

    private static AvelSkyElement elementOf(SkyObject object) {
        return switch (object) {
            case SUN -> AvelSkyElement.SUN;
            case MOON -> AvelSkyElement.MOON;
            case STARS -> AvelSkyElement.STARS;
            case SKY_DISC, VOID_DISC, SUNSET, HORIZON -> AvelSkyElement.SKY;
        };
    }

    private static float[] skyObjectTint(AvelSkyElement element, SkyObject object) {
        if (object == SkyObject.HORIZON) {
            return AvelWorld.runtime().skyObjectTint(object);
        }
        return AvelWorld.control().spriteTint(element);
    }

    private static void tintShaderColor(float[] tint) {
        float[] color = RenderSystem.getShaderColor();
        System.arraycopy(color, 0, SAVED_SHADER_COLOR, 0, SAVED_SHADER_COLOR.length);
        RenderSystem.setShaderColor(color[RED] * tint[RED], color[GREEN] * tint[GREEN], color[BLUE] * tint[BLUE],
                color[ALPHA]);
        isShaderColorTinted = true;
    }

    private static void renderModElementOnce(AvelSkyElement element) {
        if (claimModRenderThisFrame(element)) {
            AvelWorld.control().renderModElement(element, AvelFrameHooks.frameInput());
        }
    }

    private static void renderModSkyObjectOnce(AvelSkyElement element, SkyObject object) {
        if (!claimModRenderThisFrame(element)) {
            return;
        }
        AvelRuntime runtime = AvelWorld.runtime();
        runtime.setCurrentSkyObject(object);
        try {
            AvelWorld.control().renderModElement(element, AvelFrameHooks.frameInput());
        } finally {
            runtime.setCurrentSkyObject(null);
        }
    }

    private static boolean claimModRenderThisFrame(AvelSkyElement element) {
        if (!AvelFrameHooks.isInFrame() || MOD_RENDERED_THIS_FRAME.contains(element)) {
            return false;
        }
        MOD_RENDERED_THIS_FRAME.add(element);
        return true;
    }
}
