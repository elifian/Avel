package dev.elifian.chaoslumen.common.api.geometry;

import java.util.Map;
import java.util.function.IntSupplier;

/**
 * Foreign geometry drawn through pack programs. {@code opaqueProgram} and {@code translucentProgram} are pack file
 * stems (such as {@code dh_terrain}) that compile like {@code gbuffers_terrain} and {@code gbuffers_water}; a pack
 * without them leaves the source undrawable. {@code macros} (name to value, empty for a bare define) are defined for every
 * pack program and take effect on the next pack load. The source draws into its own depth buffer, readable through
 * {@link LumenGeometry#depthTexture}. {@code reach} is the distance in blocks the drawn geometry extends to; while it is
 * merged into scene depth, fullscreen programs see it as {@code far}. A null {@code shadow} keeps the source out of the
 * shadow map.
 */
public record LumenGeometrySource(String id, LumenVertexFormat format, String opaqueProgram,
        String translucentProgram, IntSupplier reach, LumenGeometryShadow shadow, Map<String, String> macros) {
    public LumenGeometrySource {
        macros = Map.copyOf(macros);
    }
}
