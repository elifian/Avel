package dev.elifian.avel.common.api.lightmap;

import dev.elifian.chaoslib.common.api.ChaosApi;
import dev.elifian.avel.common.api.control.AvelOverride;

/**
 * Blends custom generators over vanilla lightmap texels by override precedence and weight. Generators work with or
 * without a shader pack.
 */
@ChaosApi.Since("0.1.0")
public interface AvelLightmap {
    /** Adds or replaces the generator of override's owner. */
    void set(AvelOverride override, AvelLightmapGenerator generator);

    /** Fades out the generator of owner. */
    void clear(String owner);

    /** Whether some generator currently changes the lightmap. */
    boolean isOverridden();
}
