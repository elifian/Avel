package dev.elifian.avel.common.api.shader;

import dev.elifian.avel.common.api.material.AvelMaterialRegistry;
import dev.elifian.avel.common.api.surface.AvelGbufferLayout;
import dev.elifian.avel.common.api.surface.AvelSurfaceField;
import dev.elifian.chaoslib.common.api.ChaosApi;

/**
 * Injection points around pack shader code. Hook files contain function-body statements and can access AvelFrame,
 * injection resources, and declaration files. In native (AvelSL) packs hooks run on OpenGL only, around the entries of
 * scene passes; fragment-stage hooks, varyings and replaced albedo need a pass of exactly a vertex and a fragment entry.
 */
@ChaosApi.Since("0.1.0")
public enum AvelShaderHook {
    /**
     * Vertex stage, before the pack runs. In scope: inout vec3 avel_position (model space relative to the
     * camera), inout vec4 avel_color, inout vec2 avel_uv0, inout vec2 avel_uv2 (normalised
     * lightmap coordinate, (raw + 8) / 256), inout vec3 avel_normal and, read-only,
     * ivec2 avel_entity (mc_Entity.xy: on terrain x is the block state's pack material id as
     * resolved by AvelMaterialRegistry.blockStateId, -1 when nothing assigns one) and
     * vec2 avel_midTexCoord (mc_midTexCoord: centre of the vertex's sprite in the atlas, so
     * avel_uv0.y < avel_midTexCoord.y marks the top vertices of a plant).
     */
    VERTEX_BEFORE(Stage.VERTEX),

    /** Vertex stage, after the pack ran. In scope: inout vec4 gl_Position. */
    VERTEX_AFTER(Stage.VERTEX),

    /**
     * Fragment stage, before the pack runs. In scope: inout vec4 avel_albedo, the texture sample the pack
     * reads through texture(gtexture, ...) when the injection AvelShaderInjection.Builder#replaceAlbedo() replaces
     * the albedo.
     */
    FRAGMENT_BEFORE(Stage.FRAGMENT),

    /**
     * Fragment stage, after the pack wrote its outputs. In scope: inout vec4 avel_out_N for every output
     * location N the pack writes, whether it uses gl_FragData or declared outputs, and
     * avel_gcolor for the output the pack's draw buffers route to colortex0 (shadowcolor0 in
     * shadow programs; in a native pack the target declared surface(color)), whatever its location. A hook naming an
     * output the program does not write is skipped, with a warning in GLSL packs.
     */
    FRAGMENT_AFTER(Stage.FRAGMENT),

    /**
     * Fragment stage of gbuffers programs, after the pack wrote its outputs and before .FRAGMENT_AFTER. In
     * scope: inout AvelSurface avel_surface, the pack's G-buffer decoded into named members (see
     * AvelSurfaceField); whatever the hook changes is encoded back into the pack's targets after the last
     * surface hook, through the pack's AvelGbufferLayout, so the same hook works on every pack; a native pack's
     * layout comes from the surface(...) declarations of its targets. Injections with this hook are skipped in shadow,
     * sky, fullscreen and geometry-stage programs.
     */
    SURFACE(Stage.FRAGMENT);

    private final Stage stage;

    AvelShaderHook(Stage stage) {
        this.stage = stage;
    }

    public boolean isVertexStage() {
        return this.stage == Stage.VERTEX;
    }

    private enum Stage {
        VERTEX,
        FRAGMENT
    }
}
