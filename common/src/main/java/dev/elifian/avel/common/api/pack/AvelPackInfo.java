package dev.elifian.avel.common.api.pack;

import dev.elifian.chaoslib.common.api.ChaosApi;

import java.util.List;

/**
 * Read-only description of the loaded pack.
 *
 * @param name         pack file or folder name
 * @param profile      active profile or null
 * @param replacesSky  whether the pack draws the sky, sun or moon with its own programs
 * @param hasShadows   whether the pack renders a shadow pass under its current options
 * @param hasCompute   whether the pack uses compute passes under its current options
 * @param warnings     non-fatal load diagnostics
 * @param isNative     whether the pack uses the native Avel layout rather than the shaders.properties one
 */
@ChaosApi.Since("0.1.0")
public record AvelPackInfo(String name, String profile, boolean replacesSky, boolean hasShadows, boolean hasCompute, List<String> warnings, boolean isNative) {
}
