package dev.elifian.chaoslumen.common.world.render;

import com.mojang.blaze3d.platform.NativeImage;
import dev.elifian.chaoslumen.common.api.lightmap.LumenLightmapGenerator;
import dev.elifian.chaoslumen.common.runtime.LumenRuntimeManager;
import dev.elifian.chaoslumen.common.runtime.control.scene.LumenLightmapImpl;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;

public final class LumenLightmapPixels {
    private static final int LIGHT_LEVELS = 16;
    private static final int OPAQUE_ALPHA = 0xFF000000;
    private static final int CHANNEL_MASK = 0xFF;
    private static final int SECOND_CHANNEL_SHIFT = 8;
    private static final int THIRD_CHANNEL_SHIFT = 16;

    private LumenLightmapPixels() {
    }

    public static void applyGenerators(NativeImage lightPixels, float partialTick, float blockLightFlicker) {
        LumenLightmapImpl lightmap = LumenRuntimeManager.get().lightmap();
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || !lightmap.isOverridden()) {
            return;
        }
        LightmapContext context = new LightmapContext(level, partialTick, level.getSkyDarken(partialTick),
                blockLightFlicker);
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

    private record LightmapContext(ClientLevel level, float partialTick, float skyBrightness, float blockLightFlicker)
            implements LumenLightmapGenerator.Context {
    }
}
