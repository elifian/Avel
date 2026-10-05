package dev.elifian.chaoslumen.common.api.surface;

import dev.elifian.chaoslumen.common.api.shader.LumenShaderHook;

/**
 * A member of the GLSL struct {@code LumenSurface lumen_surface} that {@link LumenShaderHook#SURFACE} hooks read and
 * write. Members the active pack maps to one of its G-buffer targets ({@link LumenGbufferLayout#channel}) are read
 * from and written back to that target; the others start from the interpolated geometry and writes to them are
 * dropped, except {@link #EMISSION}, which brightens {@link #ALBEDO} towards {@code baseColor} on forward-lit packs.
 * The struct also holds the read-only members {@code vec4 baseColor} (main texture times vertex colour, unlit) and
 * {@code vec3 position} (world position relative to the camera, like Iris's player space).
 */
public enum LumenSurfaceField {
    /** {@code vec4 albedo}: the colour the pack wrote to its main target (already lit on forward-lit packs). */
    ALBEDO(4, 3),

    /** {@code vec3 normal}: unit normal in world space. */
    NORMAL(3, 2),

    /**
     * {@code vec4 specular}: LabPBR-style specular data, {@code r} perceptual smoothness, {@code g} F0 or metal id,
     * {@code b} porosity/subsurface, {@code a} reserved.
     */
    SPECULAR(4, 1),

    /** {@code float emission}: 0 (lit normally) to 1 (fully self-lit, contributes to bloom). */
    EMISSION(1, 1),

    /**
     * {@code int materialId}: the pack's material channel when mapped, otherwise the pack material id of the block
     * ({@code mc_Entity.x}), rendered item, entity or block entity.
     */
    MATERIAL_ID(1, 1),

    /** {@code vec2 lightmap}: normalised block ({@code x}) and sky ({@code y}) light. */
    LIGHTMAP(2, 2);

    private final int componentCount;
    private final int minimumStoredComponents;

    LumenSurfaceField(int componentCount, int minimumStoredComponents) {
        this.componentCount = componentCount;
        this.minimumStoredComponents = minimumStoredComponents;
    }

    /** Number of components of the struct member. */
    public int componentCount() {
        return this.componentCount;
    }

    /** Fewest target components a pack may store the member in ({@code rgb} albedo, smoothness-only specular). */
    public int minimumStoredComponents() {
        return this.minimumStoredComponents;
    }
}
