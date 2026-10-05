package dev.elifian.chaoslumen.common.api.surface;

import dev.elifian.chaoslumen.common.api.shader.LumenShaderHook;

/**
 * G-buffer semantics of the active pack. {@link LumenShaderHook#SURFACE} hooks use the same description to read and
 * write {@code lumen_surface}, so mods that only touch the struct work on every pack; mods sampling the targets
 * themselves (deferred passes, decals) read the mapping here.
 */
public interface LumenGbuffer {
    /**
     * Layout of the active pack, {@link LumenGbufferLayout#defaults()} while no pack is loaded or the pack's compat
     * file has no {@code "gbuffer"} section.
     */
    LumenGbufferLayout describe();
}
