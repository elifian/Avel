package dev.elifian.chaoslumen.common.api.lightmap;

import dev.elifian.chaoslumen.common.api.control.LumenOverride;

/**
 * Blends custom generators over vanilla lightmap texels by override precedence and weight. Generators work with or
 * without a shader pack.
 */
public interface LumenLightmap {
    /** Adds or replaces the generator of override's owner. */
    void set(LumenOverride override, LumenLightmapGenerator generator);

    /** Fades out the generator of owner. */
    void clear(String owner);

    /** Whether some generator currently changes the lightmap. */
    boolean isOverridden();
}
