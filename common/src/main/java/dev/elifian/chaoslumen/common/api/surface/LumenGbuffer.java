package dev.elifian.chaoslumen.common.api.surface;

import dev.elifian.chaoslib.common.api.ChaosApi;
import dev.elifian.chaoslumen.common.api.shader.LumenShaderHook;

/**
 * G-buffer semantics of the active pack. LumenShaderHook.SURFACE hooks use the same description to read and
 * write lumen_surface, so mods that only touch the struct work on every pack; mods sampling the targets
 * themselves (deferred passes, decals) read the mapping here.
 */
@ChaosApi.Since("0.1.0")
public interface LumenGbuffer {
    /**
     * Layout of the active pack, LumenGbufferLayout.defaults() while no pack is loaded or the pack's compat
     * file has no "gbuffer" section.
     */
    LumenGbufferLayout describe();
}
