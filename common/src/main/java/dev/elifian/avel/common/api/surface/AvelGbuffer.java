package dev.elifian.avel.common.api.surface;

import dev.elifian.chaoslib.common.api.ChaosApi;
import dev.elifian.avel.common.api.shader.AvelShaderHook;

/**
 * G-buffer semantics of the active pack. AvelShaderHook.SURFACE hooks use the same description to read and
 * write avel_surface, so mods that only touch the struct work on every pack; mods sampling the targets
 * themselves (deferred passes, decals) read the mapping here.
 */
@ChaosApi.Since("0.1.0")
public interface AvelGbuffer {
    /**
     * Layout of the active pack, AvelGbufferLayout.defaults() while no pack is loaded or the pack's compat
     * file has no "gbuffer" section.
     */
    AvelGbufferLayout describe();
}
