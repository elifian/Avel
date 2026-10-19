package dev.elifian.avel.common.world.render;

//#if MC >= 26.3
//$$ import com.mojang.blaze3d.systems.RenderSystem;
//$$ import com.mojang.renderpearl.api.textures.GpuTexture;
//$$ import dev.elifian.avel.common.api.lightmap.AvelLightmapGenerator;
//$$ import dev.elifian.avel.common.runtime.AvelRuntimeManager;
//$$ import dev.elifian.avel.common.runtime.control.scene.AvelLightmapImpl;
//$$ import java.nio.ByteBuffer;
//$$ import net.minecraft.client.Minecraft;
//$$ import net.minecraft.client.multiplayer.ClientLevel;
//$$ import net.minecraft.client.renderer.state.LightmapRenderState;
//$$ import net.minecraft.util.Mth;
//$$ import org.joml.Vector3fc;
//$$ import org.lwjgl.system.MemoryUtil;
//$$
//$$ public final class AvelLightmapPixels {
    //$$ private static final int LIGHT_LEVELS = 16;
    //$$ private static final int MAX_LEVEL = 15;
    //$$ private static final int BYTES_PER_TEXEL = 4;
    //$$ private static final int CHANNEL_MASK = 0xFF;
    //$$ private static final int SECOND_CHANNEL_SHIFT = 8;
    //$$ private static final int THIRD_CHANNEL_SHIFT = 16;
    //$$ private static final float BLOCK_LIGHT_WHITENING = 0.9f;
    //$$ private static final float BOSS_DARKENING_RED = 0.7f;
    //$$ private static final float BOSS_DARKENING_GREEN_BLUE = 0.6f;
    //$$ private static final ByteBuffer TEXELS = MemoryUtil.memAlloc(LIGHT_LEVELS * LIGHT_LEVELS * BYTES_PER_TEXEL);
//$$
    //$$ private AvelLightmapPixels() {
    //$$ }
//$$
    //$$ public static void applyGenerators(GpuTexture lightmapTexture, LightmapRenderState state) {
        //$$ AvelLightmapImpl lightmap = AvelRuntimeManager.get().lightmap();
        //$$ Minecraft minecraft = Minecraft.getInstance();
        //$$ ClientLevel level = minecraft.level;
        //$$ if (level == null || !lightmap.isOverridden()) return;
        //$$ float partialTick = minecraft.getTimer().getGameTimeDeltaPartialTick(false);
        //$$ LightmapContext context = new LightmapContext(level, partialTick, state.skyFactor, state.blockFactor);
        //$$ for (int skyLight = 0; skyLight < LIGHT_LEVELS; skyLight++) {
            //$$ for (int blockLight = 0; blockLight < LIGHT_LEVELS; blockLight++) {
                //$$ int rgb = lightmap.color(blockLight, skyLight, vanillaColor(state, blockLight, skyLight), context);
                //$$ int offset = (skyLight * LIGHT_LEVELS + blockLight) * BYTES_PER_TEXEL;
                //$$ TEXELS.put(offset, (byte) (rgb >> THIRD_CHANNEL_SHIFT));
                //$$ TEXELS.put(offset + 1, (byte) (rgb >> SECOND_CHANNEL_SHIFT));
                //$$ TEXELS.put(offset + 2, (byte) rgb);
                //$$ TEXELS.put(offset + 3, (byte) CHANNEL_MASK);
            //$$ }
        //$$ }
        //$$ RenderSystem.getDevice().createCommandEncoder().writeToTexture(lightmapTexture, TEXELS, 0, 0, 0, 0, LIGHT_LEVELS, LIGHT_LEVELS);
    //$$ }
//$$
    //$$ private static int vanillaColor(LightmapRenderState state, int blockLight, int skyLight) {
        //$$ float blockLevel = blockLight / (float) MAX_LEVEL;
        //$$ float blockBrightness = brightness(blockLevel) * state.blockFactor;
        //$$ float skyBrightness = brightness(skyLight / (float) MAX_LEVEL) * state.skyFactor;
        //$$ float blockMix = 2.0f * blockLevel - 1.0f;
        //$$ float whitening = BLOCK_LIGHT_WHITENING * blockMix * blockMix;
        //$$ Vector3fc ambient = state.ambientColor;
        //$$ Vector3fc nightVision = state.nightVisionColor;
        //$$ float nightVisionFactor = state.nightVisionEffectIntensity;
        //$$ float red = Math.max(ambient.x(), nightVision.x() * nightVisionFactor) + state.skyLightColor.x() * skyBrightness + blockChannel(state.blockLightTint.x(), whitening) * blockBrightness;
        //$$ float green = Math.max(ambient.y(), nightVision.y() * nightVisionFactor) + state.skyLightColor.y() * skyBrightness + blockChannel(state.blockLightTint.y(), whitening) * blockBrightness;
        //$$ float blue = Math.max(ambient.z(), nightVision.z() * nightVisionFactor) + state.skyLightColor.z() * skyBrightness + blockChannel(state.blockLightTint.z(), whitening) * blockBrightness;
        //$$ float darkening = state.bossOverlayWorldDarkening;
        //$$ red = Mth.clamp(red * (1.0f - darkening * (1.0f - BOSS_DARKENING_RED)) - state.darknessEffectScale, 0.0f, 1.0f);
        //$$ green = Mth.clamp(green * (1.0f - darkening * (1.0f - BOSS_DARKENING_GREEN_BLUE)) - state.darknessEffectScale, 0.0f, 1.0f);
        //$$ blue = Mth.clamp(blue * (1.0f - darkening * (1.0f - BOSS_DARKENING_GREEN_BLUE)) - state.darknessEffectScale, 0.0f, 1.0f);
        //$$ float maxComponent = Math.max(Math.max(red, green), blue);
        //$$ if (maxComponent > 0.0f) {
            //$$ float inverted = 1.0f - maxComponent;
            //$$ float gammaScale = 1.0f + state.brightness * ((1.0f - inverted * inverted * inverted * inverted) / maxComponent - 1.0f);
            //$$ red *= gammaScale;
            //$$ green *= gammaScale;
            //$$ blue *= gammaScale;
        //$$ }
        //$$ return channel(red) << THIRD_CHANNEL_SHIFT | channel(green) << SECOND_CHANNEL_SHIFT | channel(blue);
    //$$ }
//$$
    //$$ private static float brightness(float level) {
        //$$ return level / (4.0f - 3.0f * level);
    //$$ }
//$$
    //$$ private static float blockChannel(float tint, float whitening) {
        //$$ return tint + (1.0f - tint) * whitening;
    //$$ }
//$$
    //$$ private static int channel(float value) {
        //$$ return Math.round(value * CHANNEL_MASK);
    //$$ }
//$$
    //$$ private record LightmapContext(ClientLevel level, float partialTick, float skyBrightness, float blockLightFlicker) implements AvelLightmapGenerator.Context {
    //$$ }
//$$ }
//#else
import com.mojang.blaze3d.platform.NativeImage;
import dev.elifian.avel.common.api.lightmap.AvelLightmapGenerator;
import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import dev.elifian.avel.common.runtime.control.scene.AvelLightmapImpl;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;

public final class AvelLightmapPixels {
    private static final int LIGHT_LEVELS = 16;
    private static final int OPAQUE_ALPHA = 0xFF000000;
    private static final int CHANNEL_MASK = 0xFF;
    private static final int SECOND_CHANNEL_SHIFT = 8;
    private static final int THIRD_CHANNEL_SHIFT = 16;

    private AvelLightmapPixels() {
    }

    public static void applyGenerators(NativeImage lightPixels, float partialTick, float blockLightFlicker) {
        AvelLightmapImpl lightmap = AvelRuntimeManager.get().lightmap();
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || !lightmap.isOverridden()) {
            return;
        }
        LightmapContext context = new LightmapContext(level, partialTick, level.getSkyDarken(partialTick), blockLightFlicker);
        for (int skyLight = 0; skyLight < LIGHT_LEVELS; skyLight++) {
            for (int blockLight = 0; blockLight < LIGHT_LEVELS; blockLight++) {
                int vanillaRgb = rgbOfAbgr(lightPixels.getPixelRGBA(blockLight, skyLight));
                int rgb = lightmap.color(blockLight, skyLight, vanillaRgb, context);
                lightPixels.setPixelRGBA(blockLight, skyLight, abgrOfRgb(rgb));
            }
        }
    }

    private static int rgbOfAbgr(int abgr) {
        int red = abgr & CHANNEL_MASK;
        int green = abgr >> SECOND_CHANNEL_SHIFT & CHANNEL_MASK;
        int blue = abgr >> THIRD_CHANNEL_SHIFT & CHANNEL_MASK;
        return red << THIRD_CHANNEL_SHIFT | green << SECOND_CHANNEL_SHIFT | blue;
    }

    private static int abgrOfRgb(int rgb) {
        int red = rgb >> THIRD_CHANNEL_SHIFT & CHANNEL_MASK;
        int green = rgb >> SECOND_CHANNEL_SHIFT & CHANNEL_MASK;
        int blue = rgb & CHANNEL_MASK;
        return OPAQUE_ALPHA | blue << THIRD_CHANNEL_SHIFT | green << SECOND_CHANNEL_SHIFT | red;
    }

    private record LightmapContext(ClientLevel level, float partialTick, float skyBrightness, float blockLightFlicker) implements AvelLightmapGenerator.Context {
    }
}
//#endif
