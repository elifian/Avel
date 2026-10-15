package dev.elifian.chaoslumen.common.world.hook;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.elifian.chaoslumen.common.api.control.LumenSkyElement;
import dev.elifian.chaoslumen.common.world.LumenFrameInput;
import dev.elifian.chaoslumen.common.world.LumenRuntime.SkyObject;
import dev.elifian.chaoslumen.common.world.LumenRuntime;
import dev.elifian.chaoslumen.common.world.LumenWorld;
import dev.elifian.chaoslumen.common.world.LumenWorldPhase;
import dev.elifian.chaoslumen.common.world.render.LumenSkyHorizon;
import java.util.EnumSet;
import java.util.Set;

public final class LumenSkyHooks {
    private static final int RED = 0;
    private static final int GREEN = 1;
    private static final int BLUE = 2;
    private static final int ALPHA = 3;
    private static final float[] SAVED_SHADER_COLOR = new float[4];
    private static final Set<LumenSkyElement> MOD_RENDERED_THIS_FRAME = EnumSet.noneOf(LumenSkyElement.class);

    private static boolean isShaderColorTinted;

    private LumenSkyHooks() {
    }

    static void beginFrame() {
        MOD_RENDERED_THIS_FRAME.clear();
    }

    public static void onSkySection() {
        if (!LumenFrameHooks.isInFrame()) {
            return;
        }
        LumenPhaseHooks.enterPhase(LumenWorldPhase.SKY);
        LumenFrameInput frameInput = LumenFrameHooks.frameInput();
        switch (LumenWorld.control().mode(LumenSkyElement.SKY)) {
            case PACK -> LumenSkyHorizon.render(frameInput.modelView, frameInput.projection);
            case MOD -> renderModSkyObjectOnce(LumenSkyElement.SKY, SkyObject.SKY_DISC);
            case VANILLA, HIDDEN -> {
            }
        }
    }

    public static boolean shouldDrawClouds() {
        return shouldDrawVanillaElement(LumenSkyElement.CLOUDS, LumenWorld.runtime().shouldDrawClouds());
    }

    public static boolean shouldDrawWeather() {
        return shouldDrawVanillaElement(LumenSkyElement.WEATHER, LumenWorld.runtime().shouldDrawWeather());
    }

    public static boolean shouldSpawnWeatherParticles() {
        return LumenWorld.runtime().shouldSpawnWeatherParticles();
    }

    public static boolean beginWeatherMaskOverSkyOverride() {
        return LumenFrameHooks.isInFrame() && LumenWorld.runtime().beginWeatherMaskOverSkyOverride();
    }

    public static void endWeatherMaskOverSkyOverride() {
        LumenWorld.runtime().endWeatherMaskOverSkyOverride();
    }

    public static void tiltSunPath(PoseStack poseStack) {
        float degrees = LumenWorld.runtime().sunPathRotation();
        if (degrees != 0.0f) {
            poseStack.mulPose(Axis.ZP.rotationDegrees(degrees));
        }
    }

    public static boolean beginSkyObject(SkyObject object) {
        LumenSkyElement element = elementOf(object);
        if (!shouldDrawSkyObject(element, object)) {
            return false;
        }
        float[] tint = skyObjectTint(element, object);
        if (tint != null) {
            tintShaderColor(tint);
        }
        LumenWorld.runtime().setCurrentSkyObject(object);
        return true;
    }

    public static void endSkyObject() {
        LumenWorld.runtime().setCurrentSkyObject(null);
        if (isShaderColorTinted) {
            isShaderColorTinted = false;
            RenderSystem.setShaderColor(SAVED_SHADER_COLOR[RED], SAVED_SHADER_COLOR[GREEN], SAVED_SHADER_COLOR[BLUE],
                    SAVED_SHADER_COLOR[ALPHA]);
        }
    }

    private static boolean shouldDrawVanillaElement(LumenSkyElement element, boolean isEnabledByPack) {
        return switch (LumenWorld.control().mode(element)) {
            case PACK -> isEnabledByPack;
            case VANILLA -> true;
            case HIDDEN -> false;
            case MOD -> {
                renderModElementOnce(element);
                yield false;
            }
        };
    }

    private static boolean shouldDrawSkyObject(LumenSkyElement element, SkyObject object) {
        return switch (LumenWorld.control().mode(element)) {
            case HIDDEN -> false;
            case MOD -> {
                renderModSkyObjectOnce(element, object);
                yield false;
            }
            case PACK -> LumenWorld.runtime().shouldDrawSkyObject(object);
            case VANILLA -> true;
        };
    }

    private static LumenSkyElement elementOf(SkyObject object) {
        return switch (object) {
            case SUN -> LumenSkyElement.SUN;
            case MOON -> LumenSkyElement.MOON;
            case STARS -> LumenSkyElement.STARS;
            case SKY_DISC, VOID_DISC, SUNSET, HORIZON -> LumenSkyElement.SKY;
        };
    }

    private static float[] skyObjectTint(LumenSkyElement element, SkyObject object) {
        if (object == SkyObject.HORIZON) {
            return LumenWorld.runtime().skyObjectTint(object);
        }
        return LumenWorld.control().spriteTint(element);
    }

    private static void tintShaderColor(float[] tint) {
        float[] color = RenderSystem.getShaderColor();
        System.arraycopy(color, 0, SAVED_SHADER_COLOR, 0, SAVED_SHADER_COLOR.length);
        RenderSystem.setShaderColor(color[RED] * tint[RED], color[GREEN] * tint[GREEN], color[BLUE] * tint[BLUE],
                color[ALPHA]);
        isShaderColorTinted = true;
    }

    private static void renderModElementOnce(LumenSkyElement element) {
        if (claimModRenderThisFrame(element)) {
            LumenWorld.control().renderModElement(element, LumenFrameHooks.frameInput());
        }
    }

    private static void renderModSkyObjectOnce(LumenSkyElement element, SkyObject object) {
        if (!claimModRenderThisFrame(element)) {
            return;
        }
        LumenRuntime runtime = LumenWorld.runtime();
        runtime.setCurrentSkyObject(object);
        try {
            LumenWorld.control().renderModElement(element, LumenFrameHooks.frameInput());
        } finally {
            runtime.setCurrentSkyObject(null);
        }
    }

    private static boolean claimModRenderThisFrame(LumenSkyElement element) {
        if (!LumenFrameHooks.isInFrame() || MOD_RENDERED_THIS_FRAME.contains(element)) {
            return false;
        }
        MOD_RENDERED_THIS_FRAME.add(element);
        return true;
    }
}
