package dev.elifian.chaoslumen.common.api.pack;

import java.util.List;

/**
 * Read-only description of the loaded pack.
 *
 * @param name         pack file or folder name
 * @param profile      active profile or {@code null}
 * @param replacesSky  whether the pack provides {@code gbuffers_skybasic}/{@code gbuffers_skytextured}
 * @param hasShadows   whether the pack renders a shadow pass
 * @param hasCompute   whether the pack uses compute passes
 * @param warnings     non-fatal load diagnostics
 */
public record LumenPackInfo(String name, String profile, boolean replacesSky, boolean hasShadows, boolean hasCompute,
        List<String> warnings) {
}
