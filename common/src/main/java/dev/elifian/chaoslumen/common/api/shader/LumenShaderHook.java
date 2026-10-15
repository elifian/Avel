package dev.elifian.chaoslumen.common.api.shader;

import dev.elifian.chaoslib.common.api.ChaosApi;
import dev.elifian.chaoslumen.common.api.material.LumenMaterialRegistry;
import dev.elifian.chaoslumen.common.api.surface.LumenGbufferLayout;
import dev.elifian.chaoslumen.common.api.surface.LumenSurfaceField;

/**
 * Injection points around pack shader code. Hook files contain function-body statements and can access LumenFrame,
 * injection resources, and declaration files.
 */
@ChaosApi.Since("0.1.0")
public enum LumenShaderHook {
    /**
     * Vertex stage, before the pack runs. In scope: inout vec3 lumen_position (model space relative to the
     * camera), inout vec4 lumen_color, inout vec2 lumen_uv0, inout vec2 lumen_uv2 (normalised
     * lightmap coordinate, (raw + 8) / 256), inout vec3 lumen_normal and, read-only,
     * ivec2 lumen_entity (mc_Entity.xy: on terrain x is the block state's pack material id as
     * resolved by LumenMaterialRegistry.blockStateId, -1 when nothing assigns one) and
     * vec2 lumen_midTexCoord (mc_midTexCoord: centre of the vertex's sprite in the atlas, so
     * lumen_uv0.y < lumen_midTexCoord.y marks the top vertices of a plant).
     */
    VERTEX_BEFORE(Stage.VERTEX),

    /** Vertex stage, after the pack ran. In scope: inout vec4 gl_Position. */
    VERTEX_AFTER(Stage.VERTEX),

    /**
     * Fragment stage, before the pack runs. In scope: inout vec4 lumen_albedo, the texture sample the pack
     * reads through texture(gtexture, ...) when the injection LumenShaderInjection.Builder#replaceAlbedo() replaces
     * the albedo.
     */
    FRAGMENT_BEFORE(Stage.FRAGMENT),

    /**
     * Fragment stage, after the pack wrote its outputs. In scope: inout vec4 lumen_out_N for every output
     * location N the pack writes, whether it uses gl_FragData or declared outputs, and
     * lumen_gcolor for the output the pack's draw buffers route to colortex0 (shadowcolor0 in
     * shadow programs), whatever its location. A hook naming an output the program does not write is skipped with a
     * warning.
     */
    FRAGMENT_AFTER(Stage.FRAGMENT),

    /**
     * Fragment stage of gbuffers programs, after the pack wrote its outputs and before .FRAGMENT_AFTER. In
     * scope: inout LumenSurface lumen_surface, the pack's G-buffer decoded into named members (see
     * LumenSurfaceField); whatever the hook changes is encoded back into the pack's targets after the last
     * surface hook, through the pack's LumenGbufferLayout, so the same hook works on every pack. Injections
     * with this hook are skipped in shadow, sky, fullscreen and geometry-stage programs.
     */
    SURFACE(Stage.FRAGMENT);

    private final Stage stage;

    LumenShaderHook(Stage stage) {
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
