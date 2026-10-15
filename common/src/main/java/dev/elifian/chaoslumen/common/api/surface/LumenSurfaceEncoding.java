package dev.elifian.chaoslumen.common.api.surface;

import dev.elifian.chaoslib.common.api.ChaosApi;

/** How a pack stores a LumenSurfaceField in the components of its G-buffer target. */
@ChaosApi.Since("0.1.0")
public enum LumenSurfaceEncoding {
    /** Stored as is: colours, lightmap, smoothness, normals in signed or float targets, material ids as floats. */
    RAW,

    /** Signed values mapped to 0..1 as value * 0.5 + 0.5, typical for normals in UNORM targets. */
    SIGNED_UNORM,

    /** Unit normal folded onto an octahedron, two signed components. */
    OCTAHEDRAL,

    /** Unit normal in two 0..1 components with the sphere-map (Lambert azimuthal) projection. */
    SPHEREMAP,

    /** Integer id stored in an 8-bit UNORM component as id / 255. */
    UNORM8_ID;

    /** Number of target components this encoding stores for field. */
    public int storedComponentCount(LumenSurfaceField field) {
        boolean packsNormalIntoTwo = this == OCTAHEDRAL || this == SPHEREMAP;
        return packsNormalIntoTwo ? 2 : field.componentCount();
    }

    public boolean canStore(LumenSurfaceField field) {
        return switch (this) {
            case RAW -> true;
            case SIGNED_UNORM -> field == LumenSurfaceField.NORMAL;
            case OCTAHEDRAL, SPHEREMAP -> field == LumenSurfaceField.NORMAL;
            case UNORM8_ID -> field == LumenSurfaceField.MATERIAL_ID;
        };
    }
}
