package dev.elifian.avel.common.shader.reflect;

/**
 * A shader capability that only some targets have. {@code glVersion} is the first GLSL core version with it; Vulkan GLSL
 * has all of them. A linked entry needing a feature its target lacks cannot be emitted for that target, so the graph picks
 * a fallback.
 */
public enum AvelShaderFeature {
    COMPUTE(430, "compute shaders"),
    STORAGE_BUFFER(430, "storage buffers and buffer atomics"),
    IMAGE(430, "image load and store"),
    TESSELLATION(400, "tessellation shaders"),
    CUBE_ARRAY(400, "cube map array samplers"),
    SHADER5(400, "GLSL 4.00 functions (texture gather, bitfield operations, fma, frexp, 4x8 packing, interpolateAt)"),
    PACKING(420, "half float and 2x16 snorm packing"),
    ARRAYS_OF_ARRAYS(430, "arrays of arrays"),
    TEXTURE_QUERY_LEVELS(430, "textureQueryLevels"),
    TEXTURE_SAMPLES(450, "textureSamples and imageSamples"),
    DERIVATIVE_CONTROL(450, "fine and coarse derivatives"),
    SPECIALIZATION_CONSTANT(Integer.MAX_VALUE, "specialization constants"),
    /** Device features beyond the target: Vulkan devices may lack them, GL 4.3 has them with {@link #IMAGE}. */
    VERTEX_STORES(430, "image and buffer writes in vertex, geometry and tessellation stages (Vulkan vertexPipelineStoresAndAtomics)"),
    FRAGMENT_STORES(430, "image and buffer writes in fragment stages (Vulkan fragmentStoresAndAtomics)");

    public final int glVersion;
    public final String description;

    AvelShaderFeature(int glVersion, String description) {
        this.glVersion = glVersion;
        this.description = description;
    }
}
