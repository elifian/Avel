package dev.elifian.chaoslumen.common.api.shader;

import dev.elifian.chaoslumen.common.api.material.LumenMaterialRegistry;
import dev.elifian.chaoslumen.common.api.surface.LumenGbufferLayout;
import dev.elifian.chaoslumen.common.api.surface.LumenSurfaceField;

/**
 * Points in a pack program where a {@link LumenShaderInjection} runs its GLSL. ChaosLumen renames the pack's
 * {@code main} to {@code lumen_pack_main} and generates a new {@code main} that runs the hooks around it, so hook code
 * never edits the pack and works with every pack.
 *
 * <p>A hook file holds GLSL statements: the body of a function ChaosLumen generates, not a complete shader. Every
 * hook also sees the {@code LumenFrame} uniforms (for example {@code cameraPosition},
 * {@code gbufferModelViewInverse}), the injection's own uniforms, samplers and varyings, and the functions of its
 * declaration files.</p>
 */
public enum LumenShaderHook {
    /**
     * Vertex stage, before the pack runs. In scope: {@code inout vec3 lumen_position} (model space relative to the
     * camera), {@code inout vec4 lumen_color}, {@code inout vec2 lumen_uv0}, {@code inout vec2 lumen_uv2} (normalised
     * lightmap coordinate, {@code (raw + 8) / 256}), {@code inout vec3 lumen_normal} and, read-only,
     * {@code ivec2 lumen_entity} ({@code mc_Entity.xy}: on terrain {@code x} is the block state's pack material id as
     * resolved by {@link LumenMaterialRegistry#blockStateId}, {@code -1} when nothing assigns one) and
     * {@code vec2 lumen_midTexCoord} ({@code mc_midTexCoord}: centre of the vertex's sprite in the atlas, so
     * {@code lumen_uv0.y < lumen_midTexCoord.y} marks the top vertices of a plant).
     */
    VERTEX_BEFORE(Stage.VERTEX),

    /** Vertex stage, after the pack ran. In scope: {@code inout vec4 gl_Position}. */
    VERTEX_AFTER(Stage.VERTEX),

    /**
     * Fragment stage, before the pack runs. In scope: {@code inout vec4 lumen_albedo}, the texture sample the pack
     * reads through {@code texture(gtexture, ...)} when the injection {@linkplain
     * LumenShaderInjection.Builder#replaceAlbedo() replaces the albedo}.
     */
    FRAGMENT_BEFORE(Stage.FRAGMENT),

    /**
     * Fragment stage, after the pack wrote its outputs. In scope: {@code inout vec4 lumen_out_N} for every output
     * location {@code N} the pack writes, whether it uses {@code gl_FragData} or declared outputs, and
     * {@code lumen_gcolor} for the output the pack's draw buffers route to {@code colortex0} ({@code shadowcolor0} in
     * shadow programs), whatever its location. A hook naming an output the program does not write is skipped with a
     * warning.
     */
    FRAGMENT_AFTER(Stage.FRAGMENT),

    /**
     * Fragment stage of gbuffers programs, after the pack wrote its outputs and before {@link #FRAGMENT_AFTER}. In
     * scope: {@code inout LumenSurface lumen_surface}, the pack's G-buffer decoded into named members (see
     * {@link LumenSurfaceField}); whatever the hook changes is encoded back into the pack's targets after the last
     * surface hook, through the pack's {@link LumenGbufferLayout}, so the same hook works on every pack. Injections
     * with this hook are skipped in shadow, sky, fullscreen and geometry-stage programs.
     */
    SURFACE(Stage.FRAGMENT);

    private final Stage stage;

    LumenShaderHook(Stage stage) {
        this.stage = stage;
    }

    /** Whether the hook runs in the vertex stage; otherwise it runs in the fragment stage. */
    public boolean isVertexStage() {
        return this.stage == Stage.VERTEX;
    }

    private enum Stage {
        VERTEX,
        FRAGMENT
    }
}
