package dev.elifian.chaoslumen.common.api.lightmap;

import dev.elifian.chaoslumen.common.api.control.LumenOverride;

/**
 * Custom lightmap colours, e.g. coloured night light in a modded dimension, a blue moonlight or a warm torch tint.
 *
 * <p>Generators are {@link LumenOverride}s: they run in ascending precedence after vanilla computed a texel and are
 * mixed over the colour below by their fade weight; one generator per owner (setting another replaces it). They apply
 * with and without a pack and appear in the player's mod override settings as {@code lightmap:LIGHTMAP}. Render
 * thread only.</p>
 */
public interface LumenLightmap {
    /** Adds or replaces the generator of {@code override}'s owner. */
    void set(LumenOverride override, LumenLightmapGenerator generator);

    /** Fades out the generator of {@code owner}. */
    void clear(String owner);

    /** Whether some generator currently changes the lightmap. */
    boolean isOverridden();
}
