package dev.elifian.chaoslumen.common.api.lightmap;

import net.minecraft.client.multiplayer.ClientLevel;

/**
 * Computes the colours of the 16x16 lightmap (block light x sky light) that vanilla and every pack sample for
 * lightmap-lit geometry ({@code lightmap} / {@code gtexture} unit 2 in packs).
 */
@FunctionalInterface
public interface LumenLightmapGenerator {
    /**
     * Colour {@code 0xRRGGBB} of the texel for {@code blockLight} and {@code skyLight} (both 0..15);
     * {@code vanillaColor} is what vanilla (or the generator below this one) computed for it.
     */
    int color(int blockLight, int skyLight, int vanillaColor, Context context);

    /** Inputs of one lightmap update (vanilla updates it once per client tick). */
    interface Context {
        /** Level the lightmap is computed for. */
        ClientLevel level();

        /** Frame partial tick. */
        float partialTick();

        /** Vanilla sky brightness factor 0..1 (darker at night, during rain and thunder). */
        float skyBrightness();

        /** Vanilla torch flicker factor of block light, around 1.5. */
        float blockLightFlicker();
    }
}
