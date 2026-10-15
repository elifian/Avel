package dev.elifian.chaoslumen.common.api.surface;

import dev.elifian.chaoslib.common.api.ChaosApi;

/**
 * Fields exposed to SURFACE shader hooks. Mapped fields are written back to pack targets; unsupported writes are
 * discarded except for emission on forward-lit packs.
 */
@ChaosApi.Since("0.1.0")
public enum LumenSurfaceField {
    /** vec4 albedo: the colour the pack wrote to its main target (already lit on forward-lit packs). */
    ALBEDO(4, 3),

    /** vec3 normal: unit normal in world space. */
    NORMAL(3, 2),

    /**
     * vec4 specular: LabPBR-style specular data, r perceptual smoothness, g F0 or metal id,
     * b porosity/subsurface, a reserved.
     */
    SPECULAR(4, 1),

    /** float emission: 0 (lit normally) to 1 (fully self-lit, contributes to bloom). */
    EMISSION(1, 1),

    /**
     * int materialId: the pack's material channel when mapped, otherwise the pack material id of the block
     * (mc_Entity.x), rendered item, entity or block entity.
     */
    MATERIAL_ID(1, 1),

    /** vec2 lightmap: normalised block (x) and sky (y) light. */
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

    /** Fewest target components a pack may store the member in (rgb albedo, smoothness-only specular). */
    public int minimumStoredComponents() {
        return this.minimumStoredComponents;
    }
}
