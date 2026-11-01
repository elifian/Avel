package dev.elifian.avel.common.world.hook;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.elifian.avel.common.api.control.AvelSkyElement;
import dev.elifian.avel.common.world.AvelFrameInput;
import dev.elifian.avel.common.world.AvelRuntime;
import dev.elifian.avel.common.world.AvelRuntime.SkyObject;
import dev.elifian.avel.common.world.AvelWorld;
import dev.elifian.avel.common.world.AvelWorldPhase;
import dev.elifian.avel.common.world.sky.AvelSkyHorizon;
import java.util.EnumSet;
import java.util.Set;
//#if MC >= 26.3
//$$ import com.mojang.blaze3d.pipeline.RenderTarget;
//$$ import com.mojang.renderpearl.api.commands.RenderPass;
//$$ import com.mojang.renderpearl.api.textures.GpuTextureView;
//$$ import dev.elifian.avel.common.api.control.AvelElementMode;
//$$ import java.util.Optional;
//$$ import java.util.OptionalDouble;
//$$ import net.minecraft.client.Minecraft;
//$$ import org.joml.Vector4f;
//$$ import org.joml.Vector4fc;
//#endif

public final class AvelSkyHooks {
    private static final int RED = 0;
    private static final int GREEN = 1;
    private static final int BLUE = 2;
    private static final Set<AvelSkyElement> MOD_RENDERED_THIS_FRAME = EnumSet.noneOf(AvelSkyElement.class);
    private static final Set<AvelSkyElement> MAIN_CLAIMS = EnumSet.noneOf(AvelSkyElement.class);

    private AvelSkyHooks() {
    }

    static void beginFrame() {
        MOD_RENDERED_THIS_FRAME.clear();
        //#if MC >= 26.3
        //$$ hasEnteredSky = false;
        //#endif
    }

    public static void onSkySection() {
        if (!AvelFrameHooks.isInFrame()) return;
        //#if MC >= 26.3
        //$$ hasEnteredSky = true;
        //#endif
        AvelPhaseHooks.enterPhase(AvelWorldPhase.SKY);
        AvelFrameInput frameInput = AvelFrameHooks.frameInput();
        switch (AvelWorld.control().mode(AvelSkyElement.SKY)) {
            case PACK -> AvelSkyHorizon.render(frameInput.modelView, frameInput.projection);
            case MOD -> renderModSkyDisc();
            case VANILLA, HIDDEN -> {
            }
        }
    }

    private static void renderModSkyDisc() {
        //#if MC < 26.3
        renderModSkyObjectOnce(AvelSkyElement.SKY, SkyObject.SKY_DISC);
        //#endif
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

    public static void tiltSunPath(PoseStack poseStack) {
        float degrees = AvelWorld.runtime().sunPathRotation();
        if (degrees != 0.0f) {
            //#if MC >= 26.3
            //$$ poseStack.rotateDegrees(Axis.ZP, degrees);
            //#else
            poseStack.mulPose(Axis.ZP.rotationDegrees(degrees));
            //#endif
        }
    }

    public static boolean beginSkyObject(SkyObject object) {
        AvelSkyElement element = elementOf(object);
        if (!shouldDrawSkyObject(element, object)) return false;
        float[] tint = skyObjectTint(element, object);
        if (tint != null) tintShaderColor(tint);
        AvelWorld.runtime().setCurrentSkyObject(object);
        return true;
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
        if (object == SkyObject.HORIZON) return AvelWorld.runtime().skyObjectTint(object);
        return AvelWorld.control().spriteTint(element);
    }

    private static void renderModElementOnce(AvelSkyElement element) {
        if (claimModRenderThisFrame(element)) {
            //#if MC >= 26.3
            //$$ AvelWorld.control().renderModElement(element, AvelFrameHooks.frameInput(), elementPass);
            //#else
            AvelWorld.control().renderModElement(element, AvelFrameHooks.frameInput());
            //#endif
        }
    }

    private static void renderModSkyObjectOnce(AvelSkyElement element, SkyObject object) {
        if (!claimModRenderThisFrame(element)) return;
        AvelRuntime runtime = AvelWorld.runtime();
        runtime.setCurrentSkyObject(object);
        try {
            //#if MC >= 26.3
            //$$ AvelWorld.control().renderModElement(element, AvelFrameHooks.frameInput(), elementPass);
            //#else
            AvelWorld.control().renderModElement(element, AvelFrameHooks.frameInput());
            //#endif
        } finally {
            runtime.setCurrentSkyObject(null);
        }
    }

    private static boolean claimModRenderThisFrame(AvelSkyElement element) {
        //#if MC >= 26.3
        //$$ if (elementPass == null) return false;
        //#endif
        if (!AvelFrameHooks.isInFrame() || MOD_RENDERED_THIS_FRAME.contains(element)) return false;
        MOD_RENDERED_THIS_FRAME.add(element);
        return true;
    }

    public static void enterRegion() {
        MAIN_CLAIMS.clear();
        MAIN_CLAIMS.addAll(MOD_RENDERED_THIS_FRAME);
        MOD_RENDERED_THIS_FRAME.clear();
    }

    public static void exitRegion() {
        MOD_RENDERED_THIS_FRAME.clear();
        MOD_RENDERED_THIS_FRAME.addAll(MAIN_CLAIMS);
    }

    //#if MC < 26.3
    private static final int ALPHA = 3;
    private static final float[] SAVED_SHADER_COLOR = new float[4];

    public static boolean beginWeatherMaskOverSkyOverride() {
        return AvelFrameHooks.isInFrame() && AvelWorld.runtime().beginWeatherMaskOverSkyOverride();
    }

    public static void endWeatherMaskOverSkyOverride() {
        AvelWorld.runtime().endWeatherMaskOverSkyOverride();
    }
    //#endif

    //#if MC >= 26.3
    //$$ private static final Vector4fc TRANSPARENT = new Vector4f(0.0F, 0.0F, 0.0F, 0.0F);
    //$$ private static float[] activeTint;
    //$$ private static boolean hasEnteredSky;
    //$$ private static boolean isMaskingWeather;
    //$$ private static RenderPass elementPass;
//$$
    //$$ public static void ensureSkySection() {
        //$$ if (hasEnteredSky) return;
        //$$ onSkySection();
        //$$ if (AvelFrameHooks.isInFrame() && AvelWorld.control().mode(AvelSkyElement.SKY) == AvelElementMode.MOD) {
            //$$ drawModSkyPass();
        //$$ }
    //$$ }
//$$
    //$$ private static void drawModSkyPass() {
        //$$ RenderTarget target = Minecraft.getInstance().getMainRenderTarget();
        //$$ GpuTextureView override = routeSkyPass(target.getColorTextureView());
        //$$ GpuTextureView color = override != null ? override : target.getColorTextureView();
        //$$ Optional<Vector4fc> clearColor = override != null ? Optional.of(TRANSPARENT) : Optional.empty();
        //$$ try (RenderPass renderPass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "Avel sky", color, clearColor, target.getDepthTextureView(), OptionalDouble.empty())) {
            //$$ RenderSystem.bindDefaultUniforms(renderPass);
            //$$ beginSkyPass(renderPass);
            //$$ finishSkyPass();
        //$$ } finally {
            //$$ endSkyPass();
        //$$ }
    //$$ }
//$$
    //$$ public static GpuTextureView routeSkyPass(GpuTextureView mainColor) {
        //$$ return AvelFrameHooks.isInFrame() ? AvelWorld.runtime().routeVanillaSkyPass(mainColor.getWidth(0), mainColor.getHeight(0)) : null;
    //$$ }
//$$
    //$$ public static RenderPass beginSkyPass(RenderPass renderPass) {
        //$$ elementPass = renderPass;
        //$$ return renderPass;
    //$$ }
//$$
    //$$ public static void finishSkyPass() {
        //$$ if (elementPass == null) return;
        //$$ if (AvelWorld.control().mode(AvelSkyElement.SKY) == AvelElementMode.MOD) {
            //$$ renderModSkyObjectOnce(AvelSkyElement.SKY, SkyObject.SKY_DISC);
        //$$ }
        //$$ elementPass = null;
    //$$ }
//$$
    //$$ public static void endSkyPass() {
        //$$ elementPass = null;
        //$$ if (AvelFrameHooks.isInFrame()) AvelWorld.runtime().endVanillaSkyPass();
    //$$ }
//$$
    //$$ public static boolean shouldDrawClouds(RenderPass renderPass) {
        //$$ elementPass = renderPass;
        //$$ try {
            //$$ return shouldDrawClouds();
        //$$ } finally {
            //$$ elementPass = null;
        //$$ }
    //$$ }
//$$
    //$$ public static boolean shouldDrawWeather(RenderPass renderPass) {
        //$$ elementPass = renderPass;
        //$$ try {
            //$$ return shouldDrawWeather();
        //$$ } finally {
            //$$ elementPass = null;
        //$$ }
    //$$ }
//$$
    //$$ public static boolean masksSkyAlpha() {
        //$$ return AvelFrameHooks.isInFrame() && AvelWorld.runtime().masksSkyAlpha();
    //$$ }
//$$
    //$$ public static Vector4f tint(Vector4f colorModulator) {
        //$$ float[] tint = activeTint;
        //$$ if (tint == null) return colorModulator;
        //$$ return colorModulator.mul(tint[RED], tint[GREEN], tint[BLUE], 1.0f);
    //$$ }
//$$
    //$$ public static GpuTextureView beginWeatherMask() {
        //$$ GpuTextureView target = AvelFrameHooks.isInFrame() && shouldDrawWeather() ? AvelWorld.runtime().weatherMaskTarget() : null;
        //$$ isMaskingWeather = target != null;
        //$$ return target;
    //$$ }
//$$
    //$$ public static void endWeatherMask() {
        //$$ isMaskingWeather = false;
    //$$ }
//$$
    //$$ public static boolean isMaskingWeather() {
        //$$ return isMaskingWeather;
    //$$ }
//$$
    //$$ public static void endSkyObject() {
        //$$ AvelWorld.runtime().setCurrentSkyObject(null);
        //$$ activeTint = null;
    //$$ }
//$$
    //$$ private static void tintShaderColor(float[] tint) {
        //$$ activeTint = tint;
    //$$ }
    //#else
    private static boolean isShaderColorTinted;

    public static void endSkyObject() {
        AvelWorld.runtime().setCurrentSkyObject(null);
        if (isShaderColorTinted) {
            isShaderColorTinted = false;
            RenderSystem.setShaderColor(SAVED_SHADER_COLOR[RED], SAVED_SHADER_COLOR[GREEN], SAVED_SHADER_COLOR[BLUE], SAVED_SHADER_COLOR[ALPHA]);
        }
    }

    private static void tintShaderColor(float[] tint) {
        float[] color = RenderSystem.getShaderColor();
        System.arraycopy(color, 0, SAVED_SHADER_COLOR, 0, SAVED_SHADER_COLOR.length);
        RenderSystem.setShaderColor(color[RED] * tint[RED], color[GREEN] * tint[GREEN], color[BLUE] * tint[BLUE], color[ALPHA]);
        isShaderColorTinted = true;
    }
    //#endif

}
