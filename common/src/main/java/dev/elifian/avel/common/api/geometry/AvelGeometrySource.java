package dev.elifian.avel.common.api.geometry;

import dev.elifian.chaoslib.common.api.ChaosApi;

import java.util.Map;
import java.util.function.IntSupplier;

/**
 * Foreign geometry drawn through pack programs into its own depth buffer, see {@link AvelGeometry#depthTexture}.
 *
 * @param opaqueProgram pack file stem such as dh_terrain, compiled like gbuffers_terrain; a pack without it leaves
 *        the source undrawable
 * @param translucentProgram pack file stem compiled like gbuffers_water
 * @param projectionUniform uniform the source's programs project with, such as dhProjection; inside those programs it
 *        and its Inverse twin read the draw projection, which carries the temporal upscaler's jitter. Null for none
 * @param reach distance in blocks the geometry extends to; fullscreen programs see it as far while the source is
 *        merged into scene depth
 * @param drawnReach distance in blocks the geometry is already drawn to in every direction, at most reach, such as
 *        LODs that are still generating; packs end their border fog there
 * @param shadow null keeps the source out of the shadow map
 * @param macros defined for every pack program from the next pack load; an empty value is a bare define
 */
@ChaosApi.Since("0.1.0")
public record AvelGeometrySource(String id, AvelVertexFormat format, String opaqueProgram, String translucentProgram, String projectionUniform, IntSupplier reach, IntSupplier drawnReach, AvelGeometryShadow shadow, Map<String, String> macros) {
    public AvelGeometrySource {
        macros = Map.copyOf(macros);
    }
}
