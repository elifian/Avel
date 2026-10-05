package dev.elifian.chaoslumen.common.api.surface;

/** How a pack stores a {@link LumenSurfaceField} in the components of its G-buffer target. */
public enum LumenSurfaceEncoding {
    /** Stored as is: colours, lightmap, smoothness, normals in signed or float targets, material ids as floats. */
    RAW,

    /** Signed values mapped to {@code 0..1} as {@code value * 0.5 + 0.5}, typical for normals in UNORM targets. */
    SIGNED_UNORM,

    /** Unit normal folded onto an octahedron, two signed components. */
    OCTAHEDRAL,

    /** Unit normal in two {@code 0..1} components with the sphere-map (Lambert azimuthal) projection. */
    SPHEREMAP,

    /** Integer id stored in an 8-bit UNORM component as {@code id / 255}. */
    UNORM8_ID;

    /** Number of target components this encoding stores for {@code field}. */
    public int storedComponentCount(LumenSurfaceField field) {
        boolean packsNormalIntoTwo = this == OCTAHEDRAL || this == SPHEREMAP;
        return packsNormalIntoTwo ? 2 : field.componentCount();
    }

    /** Whether the encoding can store {@code field}. */
    public boolean canStore(LumenSurfaceField field) {
        return switch (this) {
            case RAW -> true;
            case SIGNED_UNORM -> field == LumenSurfaceField.NORMAL;
            case OCTAHEDRAL, SPHEREMAP -> field == LumenSurfaceField.NORMAL;
            case UNORM8_ID -> field == LumenSurfaceField.MATERIAL_ID;
        };
    }
}
