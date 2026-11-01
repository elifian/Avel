package dev.elifian.avel.common.glsl.layout;

import java.util.List;

/**
 * Vertex inputs and prelude of one geometry source. {@code callerTextureUnits} is a bit mask of texture units the prelude's own
 * samplers occupy; their owner binds them, and pack samplers never land on them. {@code glslVersion} is the lowest GLSL version
 * the prelude compiles under.
 */
public record AvelVertexLayout(String name, List<String> attributes, String prelude, boolean isSodiumTerrain, int callerTextureUnits, int glslVersion) {
    public static final int NO_CALLER_TEXTURE_UNITS = 0;
    public static final int ANY_GLSL_VERSION = 0;

    public AvelVertexLayout(String name, List<String> attributes, String prelude, boolean isSodiumTerrain) {
        this(name, attributes, prelude, isSodiumTerrain, NO_CALLER_TEXTURE_UNITS, ANY_GLSL_VERSION);
    }
}
