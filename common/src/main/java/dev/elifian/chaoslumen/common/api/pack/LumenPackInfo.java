package dev.elifian.chaoslumen.common.api.pack;

import dev.elifian.chaoslib.common.api.ChaosApi;

import java.util.List;

/**
 * Read-only description of the loaded pack.
 *
 * @param name         pack file or folder name
 * @param profile      active profile or null
 * @param replacesSky  whether the pack provides gbuffers_skybasic/gbuffers_skytextured
 * @param hasShadows   whether the pack renders a shadow pass
 * @param hasCompute   whether the pack uses compute passes
 * @param warnings     non-fatal load diagnostics
 * @param isNative     whether the pack uses the native ChaosLumen layout rather than the shaders.properties one
 */
@ChaosApi.Since("0.1.0")
public record LumenPackInfo(String name, String profile, boolean replacesSky, boolean hasShadows, boolean hasCompute,
        List<String> warnings, boolean isNative) {
}
