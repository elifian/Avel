package dev.elifian.avel.common.api.shader;

import dev.elifian.chaoslib.common.api.ChaosApi;

/** Blending of a core shader render type. */
@ChaosApi.Since("0.1.0")
public enum AvelCoreBlend {
    OPAQUE,
    /** Alpha blending with depth writes and sorted quads, like vanilla translucent entities. */
    TRANSLUCENT,
    /** Adds the colour without writing depth. */
    ADDITIVE
}
